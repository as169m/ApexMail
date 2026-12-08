package com.example.apexmail.feature

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.apexmail.ApexAppContainer
import com.example.apexmail.core.backup.ApexBackupPayload
import com.example.apexmail.core.backup.RestoreSelection
import com.example.apexmail.core.common.AccountClassification
import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.AuthMethod
import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.common.FolderSpecialUse
import com.example.apexmail.core.common.InboxDensity
import com.example.apexmail.core.common.IncomingProtocol
import com.example.apexmail.core.common.MailboxFilter
import com.example.apexmail.core.common.SearchQueryParser
import com.example.apexmail.core.common.SecurityTransport
import com.example.apexmail.core.common.SmartCategory
import com.example.apexmail.core.common.ThemeMode
import com.example.apexmail.core.common.VcfCodec
import com.example.apexmail.core.common.VcfContact
import com.example.apexmail.core.database.AccountCount
import com.example.apexmail.core.database.AccountIdentityEntity
import com.example.apexmail.core.database.AccountSettingsEntity
import com.example.apexmail.core.database.BlockedSenderEntity
import com.example.apexmail.core.database.CategoryCount
import com.example.apexmail.core.database.ContactEntity
import com.example.apexmail.core.database.ContactGroupEntity
import com.example.apexmail.core.database.ContactGroupMemberEntity
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.database.EmailAttachmentEntity
import com.example.apexmail.core.database.EmailDraftEntity
import com.example.apexmail.core.database.EmailFolderEntity
import com.example.apexmail.core.database.EmailLabelEntity
import com.example.apexmail.core.database.EmailMessageEntity
import com.example.apexmail.core.database.EmailReminderEntity
import com.example.apexmail.core.database.EmailRuleActionEntity
import com.example.apexmail.core.database.EmailRuleConditionEntity
import com.example.apexmail.core.database.EmailRuleEntity
import com.example.apexmail.core.database.EmailSignatureEntity
import com.example.apexmail.core.database.EmailTaskEntity
import com.example.apexmail.core.database.EmailTemplateEntity
import com.example.apexmail.core.database.FollowUpRecordEntity
import com.example.apexmail.core.database.OutgoingQueueEntity
import com.example.apexmail.core.database.PendingOperationEntity
import com.example.apexmail.core.database.SavedSearchEntity
import com.example.apexmail.core.database.ScheduledEmailEntity
import com.example.apexmail.core.database.SearchHistoryEntity
import com.example.apexmail.core.database.SenderCount
import com.example.apexmail.core.database.SyncLogEntity
import com.example.apexmail.core.database.VipSenderEntity
import com.example.apexmail.core.datastore.ApexUserPreferences
import com.example.apexmail.core.email.AccountCredentials
import com.example.apexmail.core.email.AutoconfigDiscovery
import com.example.apexmail.core.email.ConnectionTestResult
import com.example.apexmail.core.email.DiscoveredServerConfig
import com.example.apexmail.core.email.ProviderCapabilities
import com.example.apexmail.core.email.RemoteMessage
import com.example.apexmail.core.security.KeystoreVault
import com.example.apexmail.core.security.OAuthProviderType
import com.example.apexmail.core.security.PkceSession
import com.example.apexmail.core.sync.RuleEvaluator
import com.example.apexmail.core.sync.SyncProgressState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class StorageStats(
    val databaseBytes: Long = 0L,
    val attachmentBytes: Long = 0L,
    val imageCacheBytes: Long = 0L,
    val cachedMessageBytes: Long = 0L
) {
    val totalBytes: Long get() = databaseBytes + attachmentBytes + imageCacheBytes
}

data class SearchUiState(
    val query: String = "",
    val localResults: List<EmailMessageEntity> = emptyList(),
    val serverResults: List<RemoteMessage> = emptyList(),
    val isSearchingServer: Boolean = false,
    val serverSearchNotice: String? = null
)

data class AccountDraftInput(
    val editAccountId: Long = 0L,
    val displayName: String = "",
    val emailAddress: String = "",
    val nickname: String = "",
    val providerId: String = "custom_imap",
    val classification: AccountClassification = AccountClassification.PERSONAL,
    val colorHex: Long = 0xFF2563EB,
    val incomingProtocol: IncomingProtocol = IncomingProtocol.IMAP,
    val incomingHost: String = "",
    val incomingPort: Int = 993,
    val incomingSecurity: SecurityTransport = SecurityTransport.SSL_TLS,
    val incomingUsername: String = "",
    val password: String = "",
    val outgoingHost: String = "",
    val outgoingPort: Int = 465,
    val outgoingSecurity: SecurityTransport = SecurityTransport.SSL_TLS,
    val outgoingUsername: String = "",
    val smtpPassword: String = "",
    val useIncomingForSmtp: Boolean = true,
    val authMethod: AuthMethod = AuthMethod.PASSWORD,
    val oauthClientId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val tokenExpiresAt: Long = 0L,
    val replyTo: String = "",
    val connectionTimeoutSec: Int = 20,
    val syncLimitCount: Int = 250
)

@OptIn(ExperimentalCoroutinesApi::class)
class ApexMailViewModel(private val container: ApexAppContainer) : ViewModel() {

    private val db = container.database
    val preferences: StateFlow<ApexUserPreferences> = container.preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ApexUserPreferences())

    val syncState: StateFlow<SyncProgressState> = container.syncEngine.syncState

    val accounts: StateFlow<List<EmailAccountEntity>> = db.accountDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val folders: StateFlow<List<EmailFolderEntity>> = db.folderDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val drafts: StateFlow<List<EmailDraftEntity>> = db.draftOutboxDao().observeDrafts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val outbox: StateFlow<List<OutgoingQueueEntity>> = db.draftOutboxDao().observeOutbox()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scheduledEmails: StateFlow<List<ScheduledEmailEntity>> = db.draftOutboxDao().observeScheduled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingOperations: StateFlow<List<PendingOperationEntity>> = db.draftOutboxDao().observePendingOperations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val attachments: StateFlow<List<EmailAttachmentEntity>> = db.attachmentDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val contacts: StateFlow<List<ContactEntity>> = db.contactDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val frequentContacts: StateFlow<List<ContactEntity>> = db.contactDao().observeFrequent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val contactGroups: StateFlow<List<ContactGroupEntity>> = db.contactDao().observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val blockedSenders: StateFlow<List<BlockedSenderEntity>> = db.contactDao().observeBlockedSenders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val vipSenders: StateFlow<List<VipSenderEntity>> = db.contactDao().observeVipSenders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val templates: StateFlow<List<EmailTemplateEntity>> = db.productivityDao().observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val signatures: StateFlow<List<EmailSignatureEntity>> = db.productivityDao().observeSignatures()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rules: StateFlow<List<EmailRuleEntity>> = db.productivityDao().observeRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val ruleConditions: StateFlow<List<EmailRuleConditionEntity>> = db.productivityDao().observeAllRuleConditions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val ruleActions: StateFlow<List<EmailRuleActionEntity>> = db.productivityDao().observeAllRuleActions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tasks: StateFlow<List<EmailTaskEntity>> = db.productivityDao().observeTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminders: StateFlow<List<EmailReminderEntity>> = db.productivityDao().observeReminders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val followUps: StateFlow<List<FollowUpRecordEntity>> = db.productivityDao().observeFollowUps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncLogs: StateFlow<List<SyncLogEntity>> = db.diagnosticsSearchDao().observeLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = db.diagnosticsSearchDao().observeSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedSearches: StateFlow<List<SavedSearchEntity>> = db.diagnosticsSearchDao().observeSavedSearches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Analytics Flows
    val totalMessageCount: StateFlow<Int> = db.messageDao().observeTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val unreadMessageCount: StateFlow<Int> = db.messageDao().observeUnreadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val receivedTodayCount: StateFlow<Int> = db.messageDao().observeReceivedSinceCount(startOfTodayMillis())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val sentTodayCount: StateFlow<Int> = db.messageDao().observeSentSinceCount(startOfTodayMillis())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val categoryCounts: StateFlow<List<CategoryCount>> = db.messageDao().observeCountsByCategory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val accountCounts: StateFlow<List<AccountCount>> = db.messageDao().observeCountsByAccount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val topSenders: StateFlow<List<SenderCount>> = db.messageDao().observeTopSenders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Mailbox Filter State
    private val _activeFilter = MutableStateFlow(MailboxFilter.UNIFIED_INBOX)
    val activeFilter: StateFlow<MailboxFilter> = _activeFilter.asStateFlow()

    private val _selectedAccountId = MutableStateFlow<Long?>(null)
    val selectedAccountId: StateFlow<Long?> = _selectedAccountId.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<Long?>(null)
    val selectedFolderId: StateFlow<Long?> = _selectedFolderId.asStateFlow()

    private val _selectedCategory = MutableStateFlow<SmartCategory?>(null)
    val selectedCategory: StateFlow<SmartCategory?> = _selectedCategory.asStateFlow()

    private val _selectedMessageIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedMessageIds: StateFlow<Set<Long>> = _selectedMessageIds.asStateFlow()

    val inboxMessages: StateFlow<List<EmailMessageEntity>> = combine(
        _activeFilter,
        _selectedAccountId,
        _selectedFolderId,
        _selectedCategory
    ) { filter, accId, folderId, category ->
        Quad(filter, accId, folderId, category)
    }.flatMapLatest { (filter, accId, folderId, category) ->
        val baseFlow: Flow<List<EmailMessageEntity>> = when {
            folderId != null -> db.messageDao().observeByFolder(folderId)
            accId != null && filter == MailboxFilter.UNIFIED_INBOX -> db.messageDao().observeByAccount(accId)
            else -> when (filter) {
                MailboxFilter.UNIFIED_INBOX -> db.messageDao().observeUnifiedInbox()
                MailboxFilter.PERSONAL -> db.messageDao().observeByClassification(AccountClassification.PERSONAL.name)
                MailboxFilter.OFFICIAL -> db.messageDao().observeByClassification(AccountClassification.BUSINESS.name)
                MailboxFilter.UNREAD -> db.messageDao().observeUnread()
                MailboxFilter.STARRED -> db.messageDao().observeStarred()
                MailboxFilter.IMPORTANT -> db.messageDao().observeImportant()
                MailboxFilter.WITH_ATTACHMENTS -> db.messageDao().observeWithAttachments()
                MailboxFilter.SENT -> db.messageDao().observeSent()
                MailboxFilter.ARCHIVE -> db.messageDao().observeArchived()
                MailboxFilter.SPAM -> db.messageDao().observeSpam()
                MailboxFilter.TRASH -> db.messageDao().observeTrash()
                MailboxFilter.SNOOZED -> db.messageDao().observeSnoozed()
                else -> db.messageDao().observeUnifiedInbox()
            }
        }
        combine(baseFlow, MutableStateFlow(category)) { list, cat ->
            if (cat == null) list else list.filter { it.smartCategory == cat.name }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Search State
    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    // Account Setup & OAuth State
    private val _connectionTestResult = MutableStateFlow<ConnectionTestResult?>(null)
    val connectionTestResult: StateFlow<ConnectionTestResult?> = _connectionTestResult.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _discoveredConfig = MutableStateFlow<DiscoveredServerConfig?>(null)
    val discoveredConfig: StateFlow<DiscoveredServerConfig?> = _discoveredConfig.asStateFlow()

    private val _oauthStatusMessage = MutableStateFlow<String?>(null)
    val oauthStatusMessage: StateFlow<String?> = _oauthStatusMessage.asStateFlow()

    private val _pendingOAuthTokens = MutableStateFlow<Triple<String, String?, Long>?>(null)
    val pendingOAuthTokens: StateFlow<Triple<String, String?, Long>?> = _pendingOAuthTokens.asStateFlow()

    // Storage & Backup State
    private val _storageStats = MutableStateFlow(StorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _backupPreview = MutableStateFlow<ApexBackupPayload?>(null)
    val backupPreview: StateFlow<ApexBackupPayload?> = _backupPreview.asStateFlow()

    // Global User Feedback Banner / Snackbar
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // App Lock State
    private val _isAppUnlocked = MutableStateFlow(false)
    val isAppUnlocked: StateFlow<Boolean> = _isAppUnlocked.asStateFlow()

    init {
        refreshStorageStats()
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun unlockApp() {
        _isAppUnlocked.value = true
    }

    fun verifyPin(pin: String): Boolean {
        val ok = container.appLockManager.verifyPin(pin)
        if (ok) _isAppUnlocked.value = true
        return ok
    }

    fun setPin(pin: String) {
        runCatching {
            container.appLockManager.setPin(pin)
            viewModelScope.launch { container.preferencesRepository.setPinLockEnabled(true) }
            showMessage("PIN lock enabled.")
        }.onFailure { showMessage(it.message ?: "Invalid PIN") }
    }

    fun clearPin() {
        container.appLockManager.clearPin()
        viewModelScope.launch { container.preferencesRepository.setPinLockEnabled(false) }
        showMessage("PIN lock disabled.")
    }

    fun hasPinConfigured(): Boolean = container.appLockManager.hasPinConfigured()

    // --- Mailbox Navigation ---
    fun selectMailboxFilter(filter: MailboxFilter) {
        _activeFilter.value = filter
        _selectedFolderId.value = null
        _selectedAccountId.value = null
        _selectedMessageIds.value = emptySet()
    }

    fun selectAccount(accountId: Long?) {
        _selectedAccountId.value = accountId
        _selectedFolderId.value = null
        _activeFilter.value = MailboxFilter.UNIFIED_INBOX
        _selectedMessageIds.value = emptySet()
    }

    fun selectFolder(folderId: Long) {
        _selectedFolderId.value = folderId
        _selectedMessageIds.value = emptySet()
    }

    fun selectCategory(category: SmartCategory?) {
        _selectedCategory.value = if (_selectedCategory.value == category) null else category
    }

    fun toggleMessageSelection(messageId: Long) {
        val current = _selectedMessageIds.value
        _selectedMessageIds.value = if (messageId in current) current - messageId else current + messageId
    }

    fun clearSelection() {
        _selectedMessageIds.value = emptySet()
    }

    // --- Message Actions ---
    fun observeMessage(messageId: Long): Flow<EmailMessageEntity?> = db.messageDao().observeById(messageId)
    fun observeThread(threadId: Long): Flow<List<EmailMessageEntity>> = db.messageDao().observeThreadMessages(threadId)
    fun observeAttachmentsForMessage(messageId: Long): Flow<List<EmailAttachmentEntity>> = db.attachmentDao().observeForMessage(messageId)
    fun observeIdentities(accountId: Long): Flow<List<AccountIdentityEntity>> = db.accountDao().observeIdentities(accountId)
    fun observeLabels(accountId: Long): Flow<List<EmailLabelEntity>> = db.diagnosticsSearchDao().observeLabels(accountId)
    fun capabilitiesFor(account: EmailAccountEntity): ProviderCapabilities = container.providerRouter.capabilitiesFor(account)

    fun markRead(ids: List<Long>, isRead: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().setRead(ids, isRead)
        ids.forEach { id ->
            db.messageDao().getById(id)?.let { msg ->
                container.syncEngine.enqueuePendingOperation(msg.accountId, id, if (isRead) "MARK_READ" else "MARK_UNREAD")
            }
        }
        _selectedMessageIds.value = emptySet()
    }

    fun toggleStar(msg: EmailMessageEntity) = viewModelScope.launch(Dispatchers.IO) {
        val next = !msg.isStarred
        db.messageDao().setStarred(msg.id, next)
        container.syncEngine.enqueuePendingOperation(msg.accountId, msg.id, if (next) "STAR" else "UNSTAR")
    }

    fun toggleImportant(msg: EmailMessageEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().setImportant(msg.id, !msg.isImportant)
    }

    fun archiveMessages(ids: List<Long>) = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().archiveMessages(ids)
        ids.forEach { id ->
            db.messageDao().getById(id)?.let { msg ->
                container.syncEngine.enqueuePendingOperation(msg.accountId, id, "MOVE", "Archive")
            }
        }
        _selectedMessageIds.value = emptySet()
        showMessage("Archived ${ids.size} message(s)")
    }

    fun moveToTrash(ids: List<Long>) = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().moveToTrash(ids)
        ids.forEach { id ->
            db.messageDao().getById(id)?.let { msg ->
                container.syncEngine.enqueuePendingOperation(msg.accountId, id, "DELETE")
            }
        }
        _selectedMessageIds.value = emptySet()
        showMessage("Moved ${ids.size} message(s) to Trash")
    }

    fun deletePermanently(ids: List<Long>) = viewModelScope.launch(Dispatchers.IO) {
        ids.forEach { id ->
            db.messageDao().getById(id)?.let { msg ->
                container.syncEngine.enqueuePendingOperation(msg.accountId, id, "PERMANENT_DELETE")
            }
        }
        db.messageDao().deletePermanently(ids)
        _selectedMessageIds.value = emptySet()
        showMessage("Permanently deleted ${ids.size} message(s)")
    }

    fun reportSpam(ids: List<Long>) = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().reportSpam(ids)
        _selectedMessageIds.value = emptySet()
        showMessage("Reported ${ids.size} message(s) as Spam")
    }

    fun snoozeMessage(messageId: Long, hours: Int) = viewModelScope.launch(Dispatchers.IO) {
        val until = System.currentTimeMillis() + hours * 3_600_000L
        db.messageDao().snoozeMessage(messageId, until)
        showMessage("Snoozed for $hours hour(s)")
    }

    fun moveMessageToFolder(messageId: Long, targetFolderId: Long) = viewModelScope.launch(Dispatchers.IO) {
        val targetFolder = db.folderDao().getById(targetFolderId) ?: return@launch
        val msg = db.messageDao().getById(messageId) ?: return@launch
        db.messageDao().moveToFolder(listOf(messageId), targetFolderId)
        container.syncEngine.enqueuePendingOperation(msg.accountId, messageId, "MOVE", targetFolder.remotePath)
        showMessage("Moved to ${targetFolder.displayName}")
    }

    fun updateMessageCategory(messageId: Long, category: SmartCategory) = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().updateCategory(messageId, category.name)
        showMessage("Categorized as ${category.label}")
    }

    fun blockSender(email: String) = viewModelScope.launch(Dispatchers.IO) {
        db.contactDao().blockSender(BlockedSenderEntity(emailAddress = email, reason = "Blocked by user"))
        showMessage("Blocked $email locally")
    }

    fun unblockSender(email: String) = viewModelScope.launch(Dispatchers.IO) {
        db.contactDao().unblockSender(email)
        showMessage("Unblocked $email")
    }

    fun toggleVipSender(email: String, name: String) = viewModelScope.launch(Dispatchers.IO) {
        if (db.contactDao().isVipSender(email)) {
            db.contactDao().removeVipSender(email)
            showMessage("Removed $email from VIP")
        } else {
            db.contactDao().addVipSender(VipSenderEntity(emailAddress = email, displayName = name))
            showMessage("Added $email to VIP senders")
        }
    }

    // --- Account Discovery, OAuth PKCE, Connection Testing & CRUD ---
    fun runAutoconfig(email: String) = viewModelScope.launch {
        if (!EmailValidators.isValidEmail(email)) return@launch
        _discoveredConfig.value = AutoconfigDiscovery.discover(email)
    }

    fun clearAccountWizardState() {
        _connectionTestResult.value = null
        _discoveredConfig.value = null
        _oauthStatusMessage.value = null
        _pendingOAuthTokens.value = null
    }

    fun startOAuthFlow(provider: OAuthProviderType, emailHint: String, customClientId: String): ApexResult<PkceSession> {
        val res = container.oauthPkceManager.createAuthorizationSession(provider, emailHint, customClientId)
        if (res is ApexResult.Error) {
            _oauthStatusMessage.value = res.message
        } else {
            _oauthStatusMessage.value = "Waiting for OAuth 2.0 PKCE browser authorization..."
        }
        return res
    }

    fun handleOAuthRedirect(uri: Uri) = viewModelScope.launch {
        _oauthStatusMessage.value = "Exchanging authorization code via PKCE..."
        when (val res = container.oauthPkceManager.exchangeAuthorizationCode(uri)) {
            is ApexResult.Success -> {
                val expiresAt = System.currentTimeMillis() + res.data.expiresInSeconds * 1000L
                _pendingOAuthTokens.value = Triple(res.data.accessToken, res.data.refreshToken, expiresAt)
                _oauthStatusMessage.value = "OAuth 2.0 PKCE authorization succeeded! Verify settings and save."
                showMessage("OAuth tokens securely received.")
            }
            is ApexResult.Error -> {
                _oauthStatusMessage.value = res.message
                showMessage(res.message)
            }
        }
    }

    fun testAccountSettings(input: AccountDraftInput) = viewModelScope.launch {
        _isTestingConnection.value = true
        _connectionTestResult.value = null
        val previewAccount = buildAccountEntity(input)
        val creds = AccountCredentials(
            username = input.incomingUsername.ifBlank { input.emailAddress },
            password = input.password.takeIf { it.isNotBlank() },
            smtpPassword = input.smtpPassword.takeIf { it.isNotBlank() },
            accessToken = input.accessToken.takeIf { it.isNotBlank() } ?: _pendingOAuthTokens.value?.first,
            refreshToken = input.refreshToken.takeIf { it.isNotBlank() } ?: _pendingOAuthTokens.value?.second
        )
        _connectionTestResult.value = container.syncEngine.testAccountConnection(previewAccount, creds)
        _isTestingConnection.value = false
    }

    fun saveAccount(input: AccountDraftInput, onSaved: (Long) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val existingList = db.accountDao().getAllSync()
        val entity = buildAccountEntity(input).copy(
            id = input.editAccountId,
            isDefaultSending = existingList.isEmpty() || input.editAccountId != 0L
        )
        val accountId = db.accountDao().insert(entity)

        // Store credentials strictly inside Android Keystore AES-256-GCM vault
        if (input.password.isNotBlank()) {
            container.keystoreVault.saveSecret(KeystoreVault.passwordKey(accountId), input.password)
        }
        if (!input.useIncomingForSmtp && input.smtpPassword.isNotBlank()) {
            container.keystoreVault.saveSecret(KeystoreVault.smtpPasswordKey(accountId), input.smtpPassword)
        }
        val tokenPair = _pendingOAuthTokens.value
        val access = input.accessToken.ifBlank { tokenPair?.first.orEmpty() }
        val refresh = input.refreshToken.ifBlank { tokenPair?.second.orEmpty() }
        if (access.isNotBlank()) {
            container.keystoreVault.saveSecret(KeystoreVault.accessTokenKey(accountId), access)
        }
        if (refresh.isNotBlank()) {
            container.keystoreVault.saveSecret(KeystoreVault.refreshTokenKey(accountId), refresh)
        }

        // Ensure default settings & standard folder placeholders exist locally
        if (db.accountDao().getSettings(accountId) == null) {
            db.accountDao().upsertSettings(
                AccountSettingsEntity(
                    accountId = accountId,
                    syncLimitCount = input.syncLimitCount
                )
            )
        }
        if (db.folderDao().getForAccount(accountId).isEmpty()) {
            listOf(
                EmailFolderEntity(accountId = accountId, displayName = "Inbox", remotePath = "INBOX", specialUse = FolderSpecialUse.INBOX.name, sortOrder = 0),
                EmailFolderEntity(accountId = accountId, displayName = "Sent", remotePath = "Sent", specialUse = FolderSpecialUse.SENT.name, sortOrder = 1),
                EmailFolderEntity(accountId = accountId, displayName = "Drafts", remotePath = "Drafts", specialUse = FolderSpecialUse.DRAFTS.name, sortOrder = 2),
                EmailFolderEntity(accountId = accountId, displayName = "Archive", remotePath = "Archive", specialUse = FolderSpecialUse.ARCHIVE.name, sortOrder = 3),
                EmailFolderEntity(accountId = accountId, displayName = "Spam", remotePath = "Spam", specialUse = FolderSpecialUse.JUNK.name, sortOrder = 4),
                EmailFolderEntity(accountId = accountId, displayName = "Trash", remotePath = "Trash", specialUse = FolderSpecialUse.TRASH.name, sortOrder = 5)
            ).forEach { db.folderDao().insert(it) }
        }

        container.workScheduler.schedulePeriodicSync(preferences.value.defaultSyncIntervalMinutes)
        withContext(Dispatchers.Main) {
            clearAccountWizardState()
            showMessage("Account '${entity.emailAddress}' saved securely.")
            onSaved(accountId)
        }
        // Trigger initial sync in background
        container.syncEngine.syncAccount(accountId)
    }

    private fun buildAccountEntity(input: AccountDraftInput): EmailAccountEntity {
        val oauthExpires = _pendingOAuthTokens.value?.third ?: input.tokenExpiresAt
        return EmailAccountEntity(
            id = input.editAccountId,
            displayName = input.displayName.ifBlank { input.emailAddress.substringBefore('@') },
            emailAddress = input.emailAddress.trim(),
            nickname = input.nickname.trim(),
            providerId = input.providerId,
            classification = input.classification.name,
            colorHex = input.colorHex,
            incomingProtocol = input.incomingProtocol.name,
            incomingHost = input.incomingHost.trim(),
            incomingPort = input.incomingPort,
            incomingSecurity = input.incomingSecurity.name,
            incomingUsername = input.incomingUsername.ifBlank { input.emailAddress.trim() },
            outgoingHost = input.outgoingHost.trim(),
            outgoingPort = input.outgoingPort,
            outgoingSecurity = input.outgoingSecurity.name,
            outgoingUsername = input.outgoingUsername.ifBlank { input.emailAddress.trim() },
            useIncomingForSmtp = input.useIncomingForSmtp,
            authMethod = input.authMethod.name,
            oauthClientId = input.oauthClientId.trim(),
            tokenExpiresAt = oauthExpires,
            replyTo = input.replyTo.trim(),
            connectionTimeoutSec = input.connectionTimeoutSec
        )
    }

    fun syncAllNow() = viewModelScope.launch(Dispatchers.IO) {
        when (val res = container.syncEngine.syncAllEnabledAccounts()) {
            is ApexResult.Success -> showMessage("Sync complete (${res.data} messages processed).")
            is ApexResult.Error -> showMessage(res.message)
        }
    }

    fun syncAccountNow(accountId: Long) = viewModelScope.launch(Dispatchers.IO) {
        when (val res = container.syncEngine.syncAccount(accountId)) {
            is ApexResult.Success -> showMessage("Synced ${res.data} messages.")
            is ApexResult.Error -> showMessage(res.message)
        }
    }

    fun toggleAccountEnabled(account: EmailAccountEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.accountDao().update(account.copy(isEnabled = !account.isEnabled))
    }

    fun setDefaultSendingAccount(accountId: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.accountDao().clearDefaultSending()
        db.accountDao().markDefaultSending(accountId)
        showMessage("Default sending account updated.")
    }

    fun updateAccountColor(account: EmailAccountEntity, colorHex: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.accountDao().update(account.copy(colorHex = colorHex))
    }

    fun clearAccountCache(accountId: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().clearAccountCache(accountId)
        refreshStorageStats()
        showMessage("Local cache cleared (remote server emails untouched).")
    }

    fun resetAccountSync(accountId: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.diagnosticsSearchDao().clearSyncStateForAccount(accountId)
        db.messageDao().clearAccountCache(accountId)
        showMessage("Sync state reset. Next sync will fetch fresh messages.")
    }

    fun removeAccount(accountId: Long) = viewModelScope.launch(Dispatchers.IO) {
        container.keystoreVault.deleteAccountSecrets(accountId)
        File(container.appContext.filesDir, "attachments/$accountId").deleteRecursively()
        db.accountDao().deleteById(accountId)
        refreshStorageStats()
        showMessage("Account and local credentials removed. Remote emails were not deleted.")
    }

    fun addAccountIdentity(accountId: Long, displayName: String, email: String, replyTo: String) = viewModelScope.launch(Dispatchers.IO) {
        db.accountDao().insertIdentity(
            AccountIdentityEntity(accountId = accountId, displayName = displayName, emailAddress = email, replyTo = replyTo)
        )
        showMessage("Sender identity added.")
    }

    fun deleteAccountIdentity(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.accountDao().deleteIdentity(id)
    }

    // --- Compose, Drafts, Outbox & Scheduled ---
    fun saveDraft(draft: EmailDraftEntity, onSaved: (Long) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val id = db.draftOutboxDao().upsertDraft(draft.copy(updatedAt = System.currentTimeMillis()))
        withContext(Dispatchers.Main) { onSaved(id) }
    }

    fun deleteDraft(draftId: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.draftOutboxDao().deleteDraft(draftId)
    }

    fun sendEmailNow(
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
        requestReadReceipt: Boolean,
        draftIdToDelete: Long? = null
    ) = viewModelScope.launch(Dispatchers.IO) {
        draftIdToDelete?.let { db.draftOutboxDao().deleteDraft(it) }
        // Record recipients in frequent contacts
        EmailValidators.parseAddressList(to).forEach { addr ->
            val existing = db.contactDao().getAllSync().firstOrNull { it.primaryEmail.equals(addr, true) }
            if (existing != null) {
                db.contactDao().upsertContact(existing.copy(interactionCount = existing.interactionCount + 1, lastContactedAt = System.currentTimeMillis()))
            } else if (EmailValidators.isValidEmail(addr)) {
                db.contactDao().upsertContact(
                    ContactEntity(
                        fullName = addr.substringBefore('@'),
                        primaryEmail = addr,
                        interactionCount = 1,
                        lastContactedAt = System.currentTimeMillis()
                    )
                )
            }
        }
        when (val res = container.syncEngine.queueAndSendOutgoing(
            accountId, fromIdentity, to, cc, bcc, subject, bodyPlain, bodyHtml,
            attachmentPaths, inReplyTo, isHighPriority, requestReadReceipt
        )) {
            is ApexResult.Success -> showMessage("Email sent successfully.")
            is ApexResult.Error -> showMessage("Queued in Outbox: ${res.message}")
        }
    }

    fun scheduleEmail(
        accountId: Long,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        bodyPlain: String,
        bodyHtml: String?,
        attachmentPaths: List<String>,
        isHighPriority: Boolean,
        requestReadReceipt: Boolean,
        scheduledAtMillis: Long
    ) = viewModelScope.launch(Dispatchers.IO) {
        val delayMs = (scheduledAtMillis - System.currentTimeMillis()).coerceAtLeast(5_000L)
        val workId = container.workScheduler.scheduleDelayedSend(delayMs)
        db.draftOutboxDao().insertScheduled(
            ScheduledEmailEntity(
                accountId = accountId,
                toRecipients = to,
                ccRecipients = cc,
                bccRecipients = bcc,
                subject = subject,
                bodyPlain = bodyPlain,
                bodyHtml = bodyHtml,
                attachmentPaths = attachmentPaths.joinToString("|"),
                isHighPriority = isHighPriority,
                requestReadReceipt = requestReadReceipt,
                scheduledAt = scheduledAtMillis,
                workId = workId
            )
        )
        showMessage("Email scheduled. Device must remain connected at delivery time.")
    }

    fun retryOutboxItem(item: OutgoingQueueEntity) = viewModelScope.launch(Dispatchers.IO) {
        when (val res = container.syncEngine.sendOutboxItem(item)) {
            is ApexResult.Success -> showMessage("Outbox message delivered.")
            is ApexResult.Error -> showMessage(res.message)
        }
    }

    fun deleteOutboxItem(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.draftOutboxDao().deleteOutbox(id)
    }

    fun changeOutboxAccount(item: OutgoingQueueEntity, newAccountId: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.draftOutboxDao().updateOutbox(item.copy(accountId = newAccountId, status = "PENDING"))
        showMessage("Sending account updated.")
    }

    fun cancelScheduledEmail(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.draftOutboxDao().deleteScheduled(id)
        showMessage("Scheduled email cancelled.")
    }

    fun sendScheduledImmediately(item: ScheduledEmailEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.draftOutboxDao().deleteScheduled(item.id)
        container.syncEngine.queueAndSendOutgoing(
            item.accountId, "", item.toRecipients, item.ccRecipients, item.bccRecipients,
            item.subject, item.bodyPlain, item.bodyHtml,
            item.attachmentPaths.split("|").filter { it.isNotBlank() },
            null, item.isHighPriority, item.requestReadReceipt
        )
        showMessage("Sending scheduled email now.")
    }

    // --- Folders ---
    fun createFolder(accountId: Long, name: String, parentPath: String?) = viewModelScope.launch(Dispatchers.IO) {
        val path = if (parentPath.isNullOrBlank()) name else "$parentPath/$name"
        db.folderDao().insert(EmailFolderEntity(accountId = accountId, displayName = name, remotePath = path, parentPath = parentPath))
        container.syncEngine.enqueuePendingOperation(accountId, null, "CREATE_FOLDER", path)
        showMessage("Folder '$name' created.")
    }

    fun renameFolder(folder: EmailFolderEntity, newName: String) = viewModelScope.launch(Dispatchers.IO) {
        db.folderDao().update(folder.copy(displayName = newName))
        showMessage("Folder renamed to '$newName'.")
    }

    fun deleteFolder(folder: EmailFolderEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.folderDao().deleteById(folder.id)
        showMessage("Folder '${folder.displayName}' deleted.")
    }

    fun toggleFolderPin(folder: EmailFolderEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.folderDao().update(folder.copy(isPinned = !folder.isPinned))
    }

    fun toggleFolderHidden(folder: EmailFolderEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.folderDao().update(folder.copy(isHidden = !folder.isHidden))
    }

    fun toggleFolderSync(folder: EmailFolderEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.folderDao().update(folder.copy(syncEnabled = !folder.syncEnabled))
    }

    fun markFolderAsRead(folderId: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().markFolderAsRead(folderId)
        db.folderDao().recalculateCounts(folderId)
        showMessage("Folder marked as read.")
    }

    fun emptyTrash() = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().emptyTrash()
        showMessage("Trash emptied.")
    }

    fun emptySpam() = viewModelScope.launch(Dispatchers.IO) {
        db.messageDao().emptySpam()
        showMessage("Spam emptied.")
    }

    // --- Advanced Search (Local FTS4 + Operators + Server Search) ---
    fun executeSearch(rawQuery: String, includeServer: Boolean = false) = viewModelScope.launch(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        _searchState.value = _searchState.value.copy(query = trimmed, serverSearchNotice = null)
        if (trimmed.isBlank()) {
            _searchState.value = SearchUiState()
            return@launch
        }
        db.diagnosticsSearchDao().addSearchHistory(SearchHistoryEntity(query = trimmed))
        val parsed = SearchQueryParser.parse(trimmed)

        val candidates = if (parsed.freeText.isNotBlank()) {
            val ftsSafe = parsed.freeText.split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .joinToString(" ") { token -> "${token.replace("\"", "")}*" }
            runCatching { db.messageDao().searchFts(ftsSafe) }.getOrElse { db.messageDao().getRecentForFiltering() }
        } else {
            db.messageDao().getRecentForFiltering()
        }

        val accountMap = db.accountDao().getAllSync().associateBy { it.id }
        val filtered = candidates.filter { msg ->
            (parsed.from == null || msg.senderEmail.contains(parsed.from, true) || msg.senderName.contains(parsed.from, true)) &&
                (parsed.to == null || msg.recipientSummary.contains(parsed.to, true)) &&
                (parsed.subject == null || msg.subject.contains(parsed.subject, true)) &&
                (parsed.hasAttachment == null || msg.hasAttachments == parsed.hasAttachment) &&
                (parsed.isUnread == null || msg.isRead != parsed.isUnread) &&
                (parsed.isStarred == null || msg.isStarred == parsed.isStarred) &&
                (parsed.beforeMillis == null || msg.receivedAt <= parsed.beforeMillis) &&
                (parsed.afterMillis == null || msg.receivedAt >= parsed.afterMillis) &&
                (parsed.largerThanBytes == null || msg.sizeBytes >= parsed.largerThanBytes) &&
                (parsed.accountQuery == null || (accountMap[msg.accountId]?.emailAddress?.contains(parsed.accountQuery, true) == true))
        }
        _searchState.value = _searchState.value.copy(localResults = filtered)

        if (includeServer) {
            _searchState.value = _searchState.value.copy(isSearchingServer = true, serverResults = emptyList())
            val enabled = db.accountDao().getEnabledAccounts()
            val serverHits = mutableListOf<RemoteMessage>()
            val notices = mutableListOf<String>()
            for (acc in enabled) {
                val provider = container.providerRouter.providerFor(acc)
                if (!provider.capabilities.supportsServerSearch) {
                    notices += "${acc.emailAddress} (${acc.incomingProtocol}) does not support server-side search."
                    continue
                }
                val creds = container.syncEngine.loadCredentials(acc)
                when (val res = provider.searchMessages(acc, creds, "INBOX", parsed.freeText.ifBlank { trimmed })) {
                    is ApexResult.Success -> serverHits += res.data
                    is ApexResult.Error -> notices += "${acc.emailAddress}: ${res.message}"
                }
            }
            _searchState.value = _searchState.value.copy(
                isSearchingServer = false,
                serverResults = serverHits,
                serverSearchNotice = notices.joinToString("\n").takeIf { it.isNotBlank() }
            )
        }
    }

    fun saveSearch(name: String, query: String) = viewModelScope.launch(Dispatchers.IO) {
        db.diagnosticsSearchDao().upsertSavedSearch(SavedSearchEntity(name = name, query = query))
        showMessage("Saved search '$name'.")
    }

    fun deleteSavedSearch(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.diagnosticsSearchDao().deleteSavedSearch(id)
    }

    fun clearSearchHistory() = viewModelScope.launch(Dispatchers.IO) {
        db.diagnosticsSearchDao().clearSearchHistory()
    }

    // --- Productivity CRUD ---
    fun saveTemplate(template: EmailTemplateEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().upsertTemplate(template.copy(updatedAt = System.currentTimeMillis()))
        showMessage("Template saved.")
    }

    fun deleteTemplate(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().deleteTemplate(id)
    }

    fun saveSignature(signature: EmailSignatureEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().upsertSignature(signature)
        showMessage("Signature saved.")
    }

    fun deleteSignature(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().deleteSignature(id)
    }

    fun saveRule(
        rule: EmailRuleEntity,
        conditions: List<Pair<String, String>>,
        actions: List<Pair<String, String>>
    ) = viewModelScope.launch(Dispatchers.IO) {
        val ruleId = db.productivityDao().upsertRule(rule)
        db.productivityDao().clearRuleConditions(ruleId)
        db.productivityDao().clearRuleActions(ruleId)
        conditions.forEach { (field, value) ->
            db.productivityDao().insertCondition(EmailRuleConditionEntity(ruleId = ruleId, field = field, value = value))
        }
        actions.forEach { (type, value) ->
            db.productivityDao().insertAction(EmailRuleActionEntity(ruleId = ruleId, actionType = type, actionValue = value))
        }
        showMessage("Rule '${rule.name}' saved.")
    }

    fun toggleRuleEnabled(rule: EmailRuleEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().upsertRule(rule.copy(isEnabled = !rule.isEnabled))
    }

    fun deleteRule(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().deleteRule(id)
    }

    fun applyRulesToExistingMessages() = viewModelScope.launch(Dispatchers.IO) {
        val evaluator = RuleEvaluator()
        val msgs = db.messageDao().getRecentForFiltering()
        var affected = 0
        for (msg in msgs) {
            val outcome = evaluator.evaluateAll(msg, db.productivityDao())
            if (outcome.matchedRuleNames.isNotEmpty()) {
                db.messageDao().update(outcome.updatedMessage)
                outcome.createdReminders.forEach { db.productivityDao().upsertReminder(it) }
                affected++
            }
        }
        showMessage("Applied local rules across ${msgs.size} cached emails ($affected matched).")
    }

    fun saveTask(task: EmailTaskEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().upsertTask(task)
        showMessage("Task saved.")
    }

    fun toggleTaskCompleted(task: EmailTaskEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().setTaskCompleted(task.id, !task.isCompleted)
    }

    fun deleteTask(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().deleteTask(id)
    }

    fun saveReminder(reminder: EmailReminderEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().upsertReminder(reminder)
        showMessage("Reminder saved.")
    }

    fun toggleReminderCompleted(reminder: EmailReminderEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().setReminderCompleted(reminder.id, !reminder.isCompleted)
    }

    fun deleteReminder(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().deleteReminder(id)
    }

    fun saveFollowUp(record: FollowUpRecordEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().upsertFollowUp(record)
        showMessage("Follow-up scheduled.")
    }

    fun toggleFollowUpCompleted(record: FollowUpRecordEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().setFollowUpCompleted(record.id, !record.isCompleted)
    }

    fun deleteFollowUp(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.productivityDao().deleteFollowUp(id)
    }

    // --- Contacts & Groups ---
    fun saveContact(contact: ContactEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.contactDao().upsertContact(contact)
        showMessage("Contact '${contact.fullName}' saved.")
    }

    fun deleteContact(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.contactDao().deleteContact(id)
    }

    fun saveContactGroup(group: ContactGroupEntity) = viewModelScope.launch(Dispatchers.IO) {
        db.contactDao().upsertGroup(group)
        showMessage("Group '${group.name}' saved.")
    }

    fun deleteContactGroup(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.contactDao().deleteGroup(id)
    }

    fun addMemberToGroup(groupId: Long, contactId: Long) = viewModelScope.launch(Dispatchers.IO) {
        db.contactDao().addGroupMember(ContactGroupMemberEntity(groupId, contactId))
    }

    fun exportContactsVcf(): String {
        val list = contacts.value.map {
            VcfContact(it.fullName, listOf(it.primaryEmail), it.phone, it.company, it.designation, it.notes)
        }
        return VcfCodec.exportContacts(list)
    }

    fun importContactsVcf(vcfText: String) = viewModelScope.launch(Dispatchers.IO) {
        val parsed = VcfCodec.importContacts(vcfText)
        parsed.forEach { v ->
            val primary = v.emails.firstOrNull().orEmpty()
            if (primary.isNotBlank()) {
                db.contactDao().upsertContact(
                    ContactEntity(
                        fullName = v.fullName,
                        primaryEmail = primary,
                        company = v.company,
                        designation = v.title,
                        phone = v.phone,
                        notes = v.notes
                    )
                )
            }
        }
        showMessage("Imported ${parsed.size} contact(s) from VCF.")
    }

    // --- Preferences ---
    fun setOnboardingCompleted(completed: Boolean) = viewModelScope.launch { container.preferencesRepository.setOnboardingCompleted(completed) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { container.preferencesRepository.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { container.preferencesRepository.setDynamicColor(enabled) }
    fun setAccentColor(hex: Long) = viewModelScope.launch { container.preferencesRepository.setAccentColor(hex) }
    fun setInboxDensity(density: InboxDensity) = viewModelScope.launch { container.preferencesRepository.setInboxDensity(density) }
    fun setFontScale(scale: Float) = viewModelScope.launch { container.preferencesRepository.setFontScale(scale) }
    fun setBlockRemoteImages(block: Boolean) = viewModelScope.launch { container.preferencesRepository.setBlockRemoteImages(block) }
    fun setUndoSendSeconds(sec: Int) = viewModelScope.launch { container.preferencesRepository.setUndoSendSeconds(sec) }
    fun setBiometricLock(enabled: Boolean) = viewModelScope.launch { container.preferencesRepository.setBiometricLockEnabled(enabled) }
    fun setAutoLockMinutes(min: Int) = viewModelScope.launch { container.preferencesRepository.setAutoLockMinutes(min) }
    fun setScreenshotProtection(enabled: Boolean) = viewModelScope.launch { container.preferencesRepository.setScreenshotProtection(enabled) }
    fun setHideNotificationPreviews(hide: Boolean) = viewModelScope.launch { container.preferencesRepository.setHideNotificationPreviews(hide) }
    fun setQuietHours(enabled: Boolean, start: Int, end: Int) = viewModelScope.launch { container.preferencesRepository.setQuietHours(enabled, start, end) }
    fun setDisablePromoNotifications(disabled: Boolean) = viewModelScope.launch { container.preferencesRepository.setDisablePromotionalNotifications(disabled) }
    fun setWifiOnlyAttachments(wifiOnly: Boolean) = viewModelScope.launch { container.preferencesRepository.setWifiOnlyAttachments(wifiOnly) }
    fun setMaxAutoDownloadKb(kb: Int) = viewModelScope.launch { container.preferencesRepository.setMaxAutoDownloadKb(kb) }
    fun setMaxCacheSizeMb(mb: Int) = viewModelScope.launch { container.preferencesRepository.setMaxCacheSizeMb(mb) }
    fun setAutoCleanupDays(days: Int) = viewModelScope.launch { container.preferencesRepository.setAutoCleanupDays(days) }
    fun setSyncPreferences(intervalMinutes: Int, windowDays: Int) = viewModelScope.launch {
        container.preferencesRepository.setDefaultSyncIntervalMinutes(intervalMinutes)
        container.preferencesRepository.setDefaultSyncWindowDays(windowDays)
        container.workScheduler.schedulePeriodicSync(intervalMinutes)
        showMessage("Sync preferences saved.")
    }
    fun setSwipeActions(left: String, right: String) = viewModelScope.launch { container.preferencesRepository.setSwipeActions(left, right) }
    fun setAndroidContactsSync(enabled: Boolean) = viewModelScope.launch { container.preferencesRepository.setAndroidContactsSyncEnabled(enabled) }

    // --- Storage Management ---
    fun refreshStorageStats() = viewModelScope.launch(Dispatchers.IO) {
        val ctx = container.appContext
        val dbSize = ctx.getDatabasePath("apex_mail.db")?.length() ?: 0L
        val attDir = File(ctx.filesDir, "attachments")
        val attSize = folderSize(attDir)
        val cacheSize = folderSize(ctx.cacheDir)
        _storageStats.value = StorageStats(
            databaseBytes = dbSize,
            attachmentBytes = attSize,
            imageCacheBytes = cacheSize,
            cachedMessageBytes = dbSize
        )
    }

    fun clearAttachmentCache() = viewModelScope.launch(Dispatchers.IO) {
        File(container.appContext.filesDir, "attachments").deleteRecursively()
        db.attachmentDao().clearAllDownloads()
        refreshStorageStats()
        showMessage("Downloaded attachment cache cleared (remote server untouched).")
    }

    fun clearImageCache() = viewModelScope.launch(Dispatchers.IO) {
        container.appContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        refreshStorageStats()
        showMessage("Image & temporary cache cleared.")
    }

    fun clearOldCachedEmails(days: Int) = viewModelScope.launch(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        db.messageDao().deleteOlderThan(cutoff)
        refreshStorageStats()
        showMessage("Cleared non-preserved cached emails older than $days days.")
    }

    // --- Backup & Restore ---
    fun exportBackupToFile(context: Context, password: String?, onExported: (File) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        when (val res = container.backupRestoreManager.createBackup(password)) {
            is ApexResult.Success -> {
                val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
                val file = File(exportDir, "apex_mail_backup_${System.currentTimeMillis()}.apexbackup.json")
                file.writeText(res.data)
                container.syncEngine.log(null, "INFO", "BACKUP", "Exported backup (encrypted=${!password.isNullOrBlank()}, zero credentials included).")
                withContext(Dispatchers.Main) {
                    showMessage("Backup saved cleanly (secrets excluded).")
                    onExported(file)
                }
            }
            is ApexResult.Error -> showMessage(res.message)
        }
    }

    fun inspectBackupContent(json: String, password: String?) = viewModelScope.launch(Dispatchers.IO) {
        when (val res = container.backupRestoreManager.inspectBackup(json, password)) {
            is ApexResult.Success -> {
                _backupPreview.value = res.data
                showMessage("Backup verified (SHA-256 valid). Select sections to restore.")
            }
            is ApexResult.Error -> {
                _backupPreview.value = null
                showMessage(res.message)
            }
        }
    }

    fun applyRestore(selection: RestoreSelection) = viewModelScope.launch(Dispatchers.IO) {
        val payload = _backupPreview.value ?: return@launch
        when (val res = container.backupRestoreManager.restoreBackup(payload, selection)) {
            is ApexResult.Success -> {
                _backupPreview.value = null
                showMessage(res.data)
            }
            is ApexResult.Error -> showMessage(res.message)
        }
    }

    // --- Diagnostics Export ---
    fun buildSanitizedDiagnosticsReport(): String = buildString {
        appendLine("Apex Mail Diagnostic Report")
        appendLine("Note: All passwords, OAuth tokens, and private email bodies are strictly excluded.")
        appendLine("Accounts configured: ${accounts.value.size}")
        accounts.value.forEach { a ->
            appendLine("- ${a.providerId} (${a.incomingProtocol}) enabled=${a.isEnabled} reauth=${a.requiresReauth} lastError=${a.lastSyncError ?: "none"}")
        }
        appendLine("Pending offline operations: ${pendingOperations.value.size}")
        appendLine("Outbox queue items: ${outbox.value.size}")
        appendLine("--- Recent Sanitized Logs ---")
        syncLogs.value.take(40).forEach { l ->
            appendLine("[${l.level}/${l.category}] ${l.message}")
        }
    }

    fun clearSyncLogs() = viewModelScope.launch(Dispatchers.IO) {
        db.diagnosticsSearchDao().clearLogs()
        showMessage("Diagnostics logs cleared.")
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun startOfTodayMillis(): Long {
        val now = System.currentTimeMillis()
        return now - (now % 86_400_000L)
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    class Factory(private val container: ApexAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ApexMailViewModel(container) as T
    }
}
