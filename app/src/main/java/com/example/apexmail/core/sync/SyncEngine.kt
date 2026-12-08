package com.example.apexmail.core.sync

import android.content.Context
import com.example.apexmail.core.common.AccountClassification
import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.AuthMethod
import com.example.apexmail.core.common.ErrorCode
import com.example.apexmail.core.common.FolderSpecialUse
import com.example.apexmail.core.common.OperationStatus
import com.example.apexmail.core.common.SecurityInspector
import com.example.apexmail.core.common.SmartCategorizer
import com.example.apexmail.core.database.ApexDatabase
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.database.EmailAttachmentEntity
import com.example.apexmail.core.database.EmailFolderEntity
import com.example.apexmail.core.database.EmailMessageEntity
import com.example.apexmail.core.database.EmailThreadEntity
import com.example.apexmail.core.database.OutgoingQueueEntity
import com.example.apexmail.core.database.PendingOperationEntity
import com.example.apexmail.core.database.SyncLogEntity
import com.example.apexmail.core.database.SyncStateEntity
import com.example.apexmail.core.datastore.ApexPreferencesRepository
import com.example.apexmail.core.email.AccountCredentials
import com.example.apexmail.core.email.ConnectionTestResult
import com.example.apexmail.core.email.OutgoingAttachmentFile
import com.example.apexmail.core.email.OutgoingMessageSpec
import com.example.apexmail.core.email.ProviderCatalog
import com.example.apexmail.core.email.ProviderRouter
import com.example.apexmail.core.notifications.ApexNotificationManager
import com.example.apexmail.core.security.KeystoreVault
import com.example.apexmail.core.security.LogRedactor
import com.example.apexmail.core.security.OAuthPkceManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class SyncProgressState(
    val isSyncing: Boolean = false,
    val activeAccountEmail: String? = null,
    val statusMessage: String = "Idle",
    val lastSyncedAt: Long = 0L
)

/**
 * Offline-first incremental synchronization engine with per-account Mutex locks,
 * UIDVALIDITY reset detection, OAuth token refresh, pending operation replay,
 * local rules evaluation, smart categorization, and outbox transmission.
 */
class SyncEngine(
    private val context: Context,
    private val database: ApexDatabase,
    private val vault: KeystoreVault,
    private val oauthPkceManager: OAuthPkceManager,
    private val providerRouter: ProviderRouter,
    private val preferencesRepository: ApexPreferencesRepository,
    private val notificationManager: ApexNotificationManager,
    private val ruleEvaluator: RuleEvaluator = RuleEvaluator()
) {
    private val accountLocks = ConcurrentHashMap<Long, Mutex>()
    private val _syncState = MutableStateFlow(SyncProgressState())
    val syncState: StateFlow<SyncProgressState> = _syncState.asStateFlow()

    private fun lockFor(accountId: Long): Mutex =
        accountLocks.computeIfAbsent(accountId) { Mutex() }

    suspend fun loadCredentials(account: EmailAccountEntity): AccountCredentials {
        var accessToken = vault.getSecret(KeystoreVault.accessTokenKey(account.id))
        val refreshToken = vault.getSecret(KeystoreVault.refreshTokenKey(account.id))

        val authMethod = runCatching { AuthMethod.valueOf(account.authMethod) }.getOrDefault(AuthMethod.PASSWORD)
        if ((authMethod == AuthMethod.OAUTH2_PKCE || authMethod == AuthMethod.XOAUTH2) &&
            !refreshToken.isNullOrBlank() &&
            (accessToken.isNullOrBlank() || System.currentTimeMillis() >= account.tokenExpiresAt - 60_000L)
        ) {
            val providerTemplate = ProviderCatalog.findById(account.providerId)
            val oauthType = providerTemplate.oauthType
            if (oauthType != null) {
                val refreshed = oauthPkceManager.refreshAccessToken(oauthType, refreshToken, account.oauthClientId)
                if (refreshed is ApexResult.Success) {
                    accessToken = refreshed.data.accessToken
                    vault.saveSecret(KeystoreVault.accessTokenKey(account.id), accessToken)
                    refreshed.data.refreshToken?.takeIf { it.isNotBlank() }?.let {
                        vault.saveSecret(KeystoreVault.refreshTokenKey(account.id), it)
                    }
                    database.accountDao().update(
                        account.copy(
                            tokenExpiresAt = System.currentTimeMillis() + refreshed.data.expiresInSeconds * 1000L,
                            requiresReauth = false
                        )
                    )
                    log(account.id, "INFO", "AUTH", "Refreshed OAuth access token cleanly.")
                } else if (refreshed is ApexResult.Error) {
                    database.accountDao().setRequiresReauth(account.id, true)
                    log(account.id, "ERROR", "AUTH", "OAuth refresh failed: ${refreshed.message}")
                }
            }
        }

        return AccountCredentials(
            username = account.incomingUsername,
            password = vault.getSecret(KeystoreVault.passwordKey(account.id)),
            smtpPassword = vault.getSecret(KeystoreVault.smtpPasswordKey(account.id)),
            accessToken = accessToken,
            refreshToken = refreshToken
        )
    }

    suspend fun testAccountConnection(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ConnectionTestResult {
        val provider = providerRouter.providerFor(account)
        val result = provider.testConnection(account, credentials)
        log(
            account.id.takeIf { it > 0 },
            if (result.incomingSuccess && result.outgoingSuccess) "INFO" else "WARN",
            "SYNC",
            "Connection test for ${account.emailAddress}: incoming=${result.incomingSuccess}, outgoing=${result.outgoingSuccess}"
        )
        return result
    }

    suspend fun syncAllEnabledAccounts(): ApexResult<Int> {
        val accounts = database.accountDao().getEnabledAccounts()
        if (accounts.isEmpty()) return ApexResult.Success(0)
        var totalNew = 0
        for (account in accounts) {
            when (val res = syncAccount(account.id)) {
                is ApexResult.Success -> totalNew += res.data
                is ApexResult.Error -> log(account.id, "ERROR", "SYNC", res.message)
            }
        }
        processOutboxQueue()
        processDueScheduledEmails()
        return ApexResult.Success(totalNew)
    }

    suspend fun syncAccount(accountId: Long): ApexResult<Int> {
        val mutex = lockFor(accountId)
        if (!mutex.tryLock()) {
            return ApexResult.Error("Sync already running for this account.", ErrorCode.DUPLICATE_SYNC)
        }
        try {
            val account = database.accountDao().getById(accountId)
                ?: return ApexResult.Error("Account not found.", ErrorCode.INVALID_CONFIG)
            if (!account.isEnabled) return ApexResult.Success(0)

            _syncState.value = SyncProgressState(true, account.emailAddress, "Syncing ${account.emailAddress}...", _syncState.value.lastSyncedAt)
            val credentials = loadCredentials(account)
            val provider = providerRouter.providerFor(account)

            // Step 1: Flush offline pending operations first
            flushPendingOperations(account, credentials)

            // Step 2: Sync folders
            val folderResult = withExponentialBackoff { provider.fetchFolders(account, credentials) }
            if (folderResult is ApexResult.Error) {
                database.accountDao().updateSyncStatus(account.id, System.currentTimeMillis(), folderResult.message)
                if (folderResult.code == ErrorCode.TOKEN_EXPIRED || folderResult.code == ErrorCode.INVALID_CREDENTIALS) {
                    database.accountDao().setRequiresReauth(account.id, true)
                    notificationManager.notifyAlert(
                        2000 + account.id.toInt(),
                        "Reauthentication Required",
                        "${account.emailAddress}: ${folderResult.message}"
                    )
                }
                log(account.id, "ERROR", "SYNC", "Folder sync failed: ${folderResult.message}")
                return folderResult
            }

            val remoteFolders = (folderResult as ApexResult.Success).data
            val folderDao = database.folderDao()
            val existingFolders = folderDao.getForAccount(account.id).associateBy { it.remotePath }

            val syncedFolders = mutableListOf<EmailFolderEntity>()
            remoteFolders.forEachIndexed { index, rf ->
                val existing = existingFolders[rf.remotePath]
                val entity = existing?.copy(
                    displayName = rf.displayName,
                    specialUse = rf.specialUse.name
                ) ?: EmailFolderEntity(
                    accountId = account.id,
                    displayName = rf.displayName,
                    remotePath = rf.remotePath,
                    parentPath = rf.parentPath,
                    specialUse = rf.specialUse.name,
                    sortOrder = if (rf.specialUse == FolderSpecialUse.INBOX) 0 else index + 1
                )
                val folderId = if (existing != null) {
                    folderDao.update(entity); existing.id
                } else {
                    folderDao.insert(entity)
                }
                syncedFolders += entity.copy(id = folderId)
            }

            // Step 3: Incremental sync for enabled folders (Inbox prioritized)
            val settings = database.accountDao().getSettings(account.id)
            val prefs = preferencesRepository.preferences.first()
            val fetchLimit = (settings?.syncLimitCount ?: 50).coerceAtMost(50)
            var newMessagesCount = 0

            val targetFolders = syncedFolders.filter {
                it.syncEnabled && it.specialUse in setOf("INBOX", "SENT", "DRAFTS", "ARCHIVE")
            }.ifEmpty { syncedFolders.take(2) }

            for (folder in targetFolders) {
                val syncState = database.diagnosticsSearchDao().getSyncState(account.id, folder.id)
                val batchRes = withExponentialBackoff {
                    provider.fetchMessages(
                        account = account,
                        credentials = credentials,
                        folderPath = folder.remotePath,
                        lastSyncedUid = syncState?.lastSyncedUid ?: 0L,
                        knownUidValidity = syncState?.uidValidity ?: 0L,
                        deltaToken = syncState?.deltaToken,
                        limit = fetchLimit
                    )
                }
                if (batchRes is ApexResult.Error) {
                    log(account.id, "WARN", "SYNC", "Folder '${folder.displayName}' sync warning: ${batchRes.message}")
                    continue
                }
                val batch = (batchRes as ApexResult.Success).data
                if (batch.uidValidityChanged) {
                    database.messageDao().deleteForFolder(account.id, folder.id)
                    log(account.id, "WARN", "SYNC", "UIDVALIDITY changed for ${folder.displayName}; rebuilt folder cache cleanly.")
                }

                for (remote in batch.messages) {
                    val isBlocked = database.contactDao().isSenderBlocked(remote.senderEmail)
                    val securityReport = SecurityInspector.inspect(
                        senderName = remote.senderName,
                        senderEmail = remote.senderEmail,
                        replyTo = remote.replyTo,
                        rawHeaders = remote.rawHeaders,
                        bodyHtml = remote.htmlBody
                    )
                    val category = SmartCategorizer.classify(
                        senderEmail = remote.senderEmail,
                        subject = remote.subject,
                        bodyPreview = remote.preview,
                        rawHeaders = remote.rawHeaders,
                        isBusinessAccount = account.classification == AccountClassification.BUSINESS.name
                    )

                    val threadKey = (remote.inReplyTo?.takeIf { it.isNotBlank() }
                        ?: remote.subject.replace(Regex("^(Re|Fwd|Fw):\\s*", RegexOption.IGNORE_CASE), "").trim())
                        .lowercase()
                    val existingThread = database.messageDao().getThreadByKey(account.id, threadKey)
                    val threadId = existingThread?.id ?: database.messageDao().upsertThread(
                        EmailThreadEntity(
                            accountId = account.id,
                            threadKey = threadKey,
                            subject = remote.subject,
                            participantSummary = remote.senderName,
                            messageCount = 1,
                            unreadCount = if (remote.isRead) 0 else 1,
                            latestReceivedAt = remote.receivedAt
                        )
                    )

                    var msgEntity = EmailMessageEntity(
                        accountId = account.id,
                        folderId = folder.id,
                        threadId = threadId,
                        remoteUid = remote.remoteUid,
                        uidValidity = remote.uidValidity,
                        providerMessageId = remote.providerMessageId,
                        remoteMessageId = remote.rfcMessageId,
                        inReplyTo = remote.inReplyTo,
                        references = remote.references,
                        senderName = remote.senderName,
                        senderEmail = remote.senderEmail,
                        replyTo = remote.replyTo,
                        recipientSummary = remote.toList.joinToString(", "),
                        ccSummary = remote.ccList.joinToString(", "),
                        subject = remote.subject,
                        preview = remote.preview,
                        bodyPlain = remote.plainBody,
                        bodyHtml = remote.htmlBody,
                        rawHeaders = remote.rawHeaders,
                        sentAt = remote.sentAt,
                        receivedAt = remote.receivedAt,
                        sizeBytes = remote.sizeBytes,
                        isRead = remote.isRead,
                        isStarred = remote.isStarred,
                        isImportant = remote.isImportant,
                        isSent = folder.specialUse == FolderSpecialUse.SENT.name,
                        isDraft = folder.specialUse == FolderSpecialUse.DRAFTS.name,
                        isSpam = isBlocked || folder.specialUse == FolderSpecialUse.JUNK.name,
                        isTrash = folder.specialUse == FolderSpecialUse.TRASH.name,
                        isArchived = folder.specialUse == FolderSpecialUse.ARCHIVE.name,
                        hasAttachments = remote.attachments.isNotEmpty(),
                        smartCategory = category.name,
                        securityRisk = securityReport.riskLevel.name,
                        securitySummary = "SPF:${securityReport.spfResult} DKIM:${securityReport.dkimResult} DMARC:${securityReport.dmarcResult}" +
                            if (securityReport.warnings.isNotEmpty()) " | ${securityReport.warnings.joinToString("; ")}" else "",
                        icsPayload = remote.icsPayload
                    )

                    // Apply local automation rules
                    val ruleOutcome = ruleEvaluator.evaluateAll(msgEntity, database.productivityDao())
                    msgEntity = ruleOutcome.updatedMessage
                    val insertedId = database.messageDao().insert(msgEntity)
                    ruleOutcome.createdReminders.forEach { reminder ->
                        database.productivityDao().upsertReminder(reminder.copy(messageId = insertedId))
                    }

                    // Persist attachment metadata & inline/small payloads safely outside SQLite
                    if (remote.attachments.isNotEmpty()) {
                        val attDir = File(context.filesDir, "attachments/$accountId/$insertedId").apply { mkdirs() }
                        remote.attachments.forEach { att ->
                            val safeName = att.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            var localPath: String? = null
                            var downloaded = false
                            if (att.contentBytes != null && att.contentBytes.size <= prefs.maxAutoDownloadKb * 1024) {
                                val target = File(attDir, safeName)
                                target.writeBytes(att.contentBytes)
                                localPath = target.absolutePath
                                downloaded = true
                            }
                            database.attachmentDao().insert(
                                EmailAttachmentEntity(
                                    messageId = insertedId,
                                    accountId = account.id,
                                    fileName = att.fileName,
                                    mimeType = att.mimeType,
                                    sizeBytes = att.sizeBytes,
                                    contentId = att.contentId,
                                    isInline = att.isInline,
                                    localPath = localPath,
                                    isDownloaded = downloaded
                                )
                            )
                        }
                    }

                    newMessagesCount++
                    if (!msgEntity.isRead && folder.specialUse == FolderSpecialUse.INBOX.name && !ruleOutcome.silenceNotification && !msgEntity.isSpam) {
                        val isVip = database.contactDao().isVipSender(msgEntity.senderEmail)
                        notificationManager.notifyNewMessage(
                            message = msgEntity.copy(id = insertedId),
                            accountLabel = account.nickname.ifBlank { account.emailAddress },
                            isVip = isVip,
                            prefs = prefs
                        )
                    }
                }

                folderDao.recalculateCounts(folder.id)
                database.diagnosticsSearchDao().upsertSyncState(
                    SyncStateEntity(
                        id = syncState?.id ?: 0,
                        accountId = account.id,
                        folderId = folder.id,
                        uidValidity = batch.uidValidity,
                        lastSyncedUid = maxOf(syncState?.lastSyncedUid ?: 0L, batch.highestUid),
                        deltaToken = batch.deltaToken,
                        lastSyncAt = System.currentTimeMillis()
                    )
                )
            }

            val now = System.currentTimeMillis()
            database.accountDao().updateSyncStatus(account.id, now, null)
            log(account.id, "INFO", "SYNC", "Synced ${account.emailAddress}: $newMessagesCount messages processed.")
            _syncState.value = SyncProgressState(false, null, "Synced $newMessagesCount messages", now)
            return ApexResult.Success(newMessagesCount)
        } finally {
            _syncState.value = _syncState.value.copy(isSyncing = false, activeAccountEmail = null)
            mutex.unlock()
        }
    }

    suspend fun queueAndSendOutgoing(
        accountId: Long,
        fromIdentity: String,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        bodyPlain: String,
        bodyHtml: String?,
        attachmentPaths: List<String>,
        inReplyTo: String?,
        isHighPriority: Boolean,
        requestReadReceipt: Boolean
    ): ApexResult<Long> {
        val queueItem = OutgoingQueueEntity(
            clientMessageUuid = UUID.randomUUID().toString(),
            accountId = accountId,
            fromIdentity = fromIdentity,
            toRecipients = to,
            ccRecipients = cc,
            bccRecipients = bcc,
            subject = subject,
            bodyPlain = bodyPlain,
            bodyHtml = bodyHtml,
            attachmentPaths = attachmentPaths.joinToString("|"),
            inReplyTo = inReplyTo,
            isHighPriority = isHighPriority,
            requestReadReceipt = requestReadReceipt,
            status = OperationStatus.PENDING.name
        )
        val queueId = database.draftOutboxDao().insertOutbox(queueItem)
        return sendOutboxItem(queueItem.copy(id = queueId))
    }

    suspend fun processOutboxQueue() {
        val pending = database.draftOutboxDao().getPendingOutbox()
        for (item in pending) {
            if (item.status == OperationStatus.REQUIRES_USER_ACTION.name) continue
            sendOutboxItem(item)
        }
    }

    suspend fun sendOutboxItem(item: OutgoingQueueEntity): ApexResult<Long> {
        val account = database.accountDao().getById(item.accountId)
            ?: return ApexResult.Error("Sending account no longer exists.", ErrorCode.INVALID_CONFIG)
        database.draftOutboxDao().updateOutbox(item.copy(status = OperationStatus.PROCESSING.name, updatedAt = System.currentTimeMillis()))

        val credentials = loadCredentials(account)
        val provider = providerRouter.providerFor(account)
        val attachments = item.attachmentPaths.split("|")
            .filter { it.isNotBlank() }
            .mapNotNull { path ->
                val f = File(path)
                if (f.exists()) OutgoingAttachmentFile(f.name, "application/octet-stream", f) else null
            }

        val spec = OutgoingMessageSpec(
            fromName = account.displayName,
            fromEmail = item.fromIdentity.ifBlank { account.emailAddress },
            replyTo = account.replyTo.takeIf { it.isNotBlank() },
            to = item.toRecipients.split(",", ";").map { it.trim() }.filter { it.isNotBlank() },
            cc = item.ccRecipients.split(",", ";").map { it.trim() }.filter { it.isNotBlank() },
            bcc = item.bccRecipients.split(",", ";").map { it.trim() }.filter { it.isNotBlank() },
            subject = item.subject,
            bodyPlain = item.bodyPlain,
            bodyHtml = item.bodyHtml,
            inReplyTo = item.inReplyTo,
            isHighPriority = item.isHighPriority,
            requestReadReceipt = item.requestReadReceipt,
            clientMessageUuid = item.clientMessageUuid,
            attachments = attachments
        )

        val result = provider.sendMessage(account, credentials, spec)
        return when (result) {
            is ApexResult.Success -> {
                database.draftOutboxDao().deleteOutbox(item.id)
                // Save copy in local Sent folder
                val sentFolder = database.folderDao().getBySpecialUse(account.id, FolderSpecialUse.SENT.name)
                    ?: EmailFolderEntity(
                        accountId = account.id,
                        displayName = "Sent",
                        remotePath = "SENT",
                        specialUse = FolderSpecialUse.SENT.name
                    ).let { it.copy(id = database.folderDao().insert(it)) }

                val sentMsgId = database.messageDao().insert(
                    EmailMessageEntity(
                        accountId = account.id,
                        folderId = sentFolder.id,
                        remoteUid = System.currentTimeMillis(),
                        uidValidity = 1L,
                        providerMessageId = result.data,
                        remoteMessageId = result.data,
                        senderName = account.displayName,
                        senderEmail = spec.fromEmail,
                        recipientSummary = spec.to.joinToString(", "),
                        ccSummary = spec.cc.joinToString(", "),
                        bccSummary = spec.bcc.joinToString(", "),
                        subject = spec.subject,
                        preview = spec.bodyPlain.take(160),
                        bodyPlain = spec.bodyPlain,
                        bodyHtml = spec.bodyHtml,
                        sentAt = System.currentTimeMillis(),
                        receivedAt = System.currentTimeMillis(),
                        sizeBytes = spec.bodyPlain.length.toLong(),
                        isRead = true,
                        isSent = true,
                        hasAttachments = attachments.isNotEmpty(),
                        isHighPriority = spec.isHighPriority
                    )
                )
                log(account.id, "INFO", "SMTP", "Delivered email '${spec.subject}' via ${account.emailAddress}.")
                ApexResult.Success(sentMsgId)
            }
            is ApexResult.Error -> {
                val nextStatus = when (result.code) {
                    ErrorCode.SMTP_UNCERTAIN -> OperationStatus.REQUIRES_USER_ACTION.name
                    ErrorCode.TOKEN_EXPIRED, ErrorCode.INVALID_CREDENTIALS -> OperationStatus.REQUIRES_AUTH.name
                    else -> OperationStatus.FAILED.name
                }
                database.draftOutboxDao().updateOutbox(
                    item.copy(
                        status = nextStatus,
                        retryCount = item.retryCount + 1,
                        failureReason = result.message,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                log(account.id, "ERROR", "SMTP", "Failed sending '${spec.subject}': ${result.message}")
                notificationManager.notifyAlert(
                    3000 + item.id.toInt(),
                    "Email Delivery Failed",
                    "${spec.subject}: ${result.message}"
                )
                result
            }
        }
    }

    suspend fun processDueScheduledEmails() {
        val due = database.draftOutboxDao().getDueScheduled(System.currentTimeMillis())
        for (scheduled in due) {
            database.draftOutboxDao().updateScheduled(scheduled.copy(status = OperationStatus.PROCESSING.name))
            val res = queueAndSendOutgoing(
                accountId = scheduled.accountId,
                fromIdentity = "",
                to = scheduled.toRecipients,
                cc = scheduled.ccRecipients,
                bcc = scheduled.bccRecipients,
                subject = scheduled.subject,
                bodyPlain = scheduled.bodyPlain,
                bodyHtml = scheduled.bodyHtml,
                attachmentPaths = scheduled.attachmentPaths.split("|").filter { it.isNotBlank() },
                inReplyTo = null,
                isHighPriority = scheduled.isHighPriority,
                requestReadReceipt = scheduled.requestReadReceipt
            )
            if (res is ApexResult.Success) {
                database.draftOutboxDao().deleteScheduled(scheduled.id)
            } else {
                database.draftOutboxDao().updateScheduled(scheduled.copy(status = OperationStatus.FAILED.name))
            }
        }
    }

    suspend fun enqueuePendingOperation(
        accountId: Long,
        messageId: Long?,
        operationType: String,
        payload: String = ""
    ) {
        database.draftOutboxDao().insertPendingOp(
            PendingOperationEntity(
                accountId = accountId,
                messageId = messageId,
                operationType = operationType,
                payload = payload,
                status = OperationStatus.PENDING.name
            )
        )
    }

    private suspend fun flushPendingOperations(account: EmailAccountEntity, credentials: AccountCredentials) {
        val provider = providerRouter.providerFor(account)
        val ops = database.draftOutboxDao().getPendingForAccount(account.id)
        for (op in ops) {
            database.draftOutboxDao().updatePendingOp(op.copy(status = OperationStatus.PROCESSING.name))
            val msg = op.messageId?.let { database.messageDao().getById(it) }
            val folder = msg?.let { database.folderDao().getById(it.folderId) }
            val result: ApexResult<Unit> = when (op.operationType) {
                "MARK_READ", "MARK_UNREAD" -> if (msg != null && folder != null && provider.capabilities.supportsServerFlagSync) {
                    provider.updateMessageFlags(account, credentials, folder.remotePath, msg.remoteUid, msg.providerMessageId, isRead = op.operationType == "MARK_READ")
                } else ApexResult.Success(Unit)
                "STAR", "UNSTAR" -> if (msg != null && folder != null && provider.capabilities.supportsServerFlagSync) {
                    provider.updateMessageFlags(account, credentials, folder.remotePath, msg.remoteUid, msg.providerMessageId, isStarred = op.operationType == "STAR")
                } else ApexResult.Success(Unit)
                "DELETE", "PERMANENT_DELETE" -> if (msg != null && folder != null) {
                    provider.deleteMessage(account, credentials, folder.remotePath, msg.remoteUid, msg.providerMessageId, permanent = op.operationType == "PERMANENT_DELETE")
                } else ApexResult.Success(Unit)
                "MOVE" -> if (msg != null && folder != null && provider.capabilities.supportsMoveMessage && op.payload.isNotBlank()) {
                    provider.moveMessage(account, credentials, folder.remotePath, op.payload, msg.remoteUid, msg.providerMessageId)
                } else ApexResult.Success(Unit)
                "CREATE_FOLDER" -> if (provider.capabilities.supportsCreateFolder && op.payload.isNotBlank()) {
                    provider.createFolder(account, credentials, op.payload)
                } else ApexResult.Success(Unit)
                else -> ApexResult.Success(Unit)
            }

            when (result) {
                is ApexResult.Success -> database.draftOutboxDao().updatePendingOp(op.copy(status = OperationStatus.COMPLETED.name))
                is ApexResult.Error -> database.draftOutboxDao().updatePendingOp(
                    op.copy(
                        status = OperationStatus.FAILED.name,
                        retryCount = op.retryCount + 1,
                        lastError = result.message
                    )
                )
            }
        }
        database.draftOutboxDao().pruneCompletedOps()
    }

    private suspend fun <T> withExponentialBackoff(
        maxAttempts: Int = 2,
        initialDelayMs: Long = 800L,
        block: suspend () -> ApexResult<T>
    ): ApexResult<T> {
        var attempt = 0
        var delayMs = initialDelayMs
        while (true) {
            val res = block()
            attempt++
            val retryable = res is ApexResult.Error && res.code in setOf(
                ErrorCode.NETWORK_INTERRUPTED, ErrorCode.TIMEOUT, ErrorCode.RATE_LIMITED
            )
            if (!retryable || attempt >= maxAttempts) return res
            delay(delayMs)
            delayMs *= 2
        }
    }

    suspend fun log(accountId: Long?, level: String, category: String, message: String) {
        database.diagnosticsSearchDao().insertLog(
            SyncLogEntity(
                accountId = accountId,
                level = level,
                category = category,
                message = LogRedactor.redact(message)
            )
        )
    }
}
