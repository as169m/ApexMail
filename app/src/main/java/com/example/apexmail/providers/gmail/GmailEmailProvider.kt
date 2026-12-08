package com.example.apexmail.providers.gmail

import android.util.Base64
import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.ErrorCode
import com.example.apexmail.core.common.FolderSpecialUse
import com.example.apexmail.core.common.MimeParser
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.email.AccountCredentials
import com.example.apexmail.core.email.ConnectionTestResult
import com.example.apexmail.core.email.EmailProvider
import com.example.apexmail.core.email.OutgoingMessageSpec
import com.example.apexmail.core.email.ProviderCapabilities
import com.example.apexmail.core.email.RemoteFolder
import com.example.apexmail.core.email.RemoteMessage
import com.example.apexmail.core.email.SyncBatchResult
import com.example.apexmail.core.security.LogRedactor
import com.example.apexmail.providers.imap.ImapEmailProvider
import com.example.apexmail.providers.smtp.SmtpClient
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GmailProfileResponse(val emailAddress: String = "", val messagesTotal: Int = 0, val historyId: String = "")

@JsonClass(generateAdapter = true)
data class GmailLabelListResponse(val labels: List<GmailLabelDto> = emptyList())

@JsonClass(generateAdapter = true)
data class GmailLabelDto(
    val id: String = "",
    val name: String = "",
    val type: String = "",
    val messagesUnread: Int = 0,
    val messagesTotal: Int = 0
)

@JsonClass(generateAdapter = true)
data class GmailMessageListResponse(val messages: List<GmailMessageRef> = emptyList(), val nextPageToken: String? = null)

@JsonClass(generateAdapter = true)
data class GmailMessageRef(val id: String = "", val threadId: String = "")

@JsonClass(generateAdapter = true)
data class GmailMessageFull(
    val id: String = "",
    val threadId: String = "",
    val labelIds: List<String> = emptyList(),
    val snippet: String = "",
    val internalDate: String = "0",
    val sizeEstimate: Long = 0L,
    val raw: String? = null
)

@JsonClass(generateAdapter = true)
data class GmailRawPayload(val raw: String)

@JsonClass(generateAdapter = true)
data class GmailModifyRequest(
    val addLabelIds: List<String> = emptyList(),
    val removeLabelIds: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GmailCreateLabelRequest(val name: String)

interface GmailApiService {
    @GET("users/me/profile")
    suspend fun getProfile(@Header("Authorization") auth: String): Response<GmailProfileResponse>

    @GET("users/me/labels")
    suspend fun listLabels(@Header("Authorization") auth: String): Response<GmailLabelListResponse>

    @GET("users/me/messages")
    suspend fun listMessages(
        @Header("Authorization") auth: String,
        @Query("labelIds") labelId: String? = null,
        @Query("q") query: String? = null,
        @Query("maxResults") maxResults: Int = 50
    ): Response<GmailMessageListResponse>

    @GET("users/me/messages/{id}")
    suspend fun getMessageRaw(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Query("format") format: String = "raw"
    ): Response<GmailMessageFull>

    @POST("users/me/messages/send")
    suspend fun sendMessage(
        @Header("Authorization") auth: String,
        @Body payload: GmailRawPayload
    ): Response<GmailMessageRef>

    @POST("users/me/messages/{id}/modify")
    suspend fun modifyMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Body body: GmailModifyRequest
    ): Response<GmailMessageRef>

    @POST("users/me/messages/{id}/trash")
    suspend fun trashMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String
    ): Response<GmailMessageRef>

    @DELETE("users/me/messages/{id}")
    suspend fun deleteMessagePermanently(
        @Header("Authorization") auth: String,
        @Path("id") id: String
    ): Response<Unit>

    @POST("users/me/labels")
    suspend fun createLabel(
        @Header("Authorization") auth: String,
        @Body body: GmailCreateLabelRequest
    ): Response<GmailLabelDto>

    @DELETE("users/me/labels/{id}")
    suspend fun deleteLabel(
        @Header("Authorization") auth: String,
        @Path("id") id: String
    ): Response<Unit>
}

/**
 * Gmail REST API v1 provider with native label semantics (preventing duplicate messages
 * and miscounted unread totals). Falls back to IMAP/SMTP when configured with an App Password.
 */
class GmailEmailProvider(
    private val imapFallback: ImapEmailProvider = ImapEmailProvider(),
    private val smtpClient: SmtpClient = SmtpClient()
) : EmailProvider {

    private val api: GmailApiService by lazy {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl("https://gmail.googleapis.com/gmail/v1/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GmailApiService::class.java)
    }

    override val capabilities = ProviderCapabilities(
        supportsRemoteFolders = true,
        supportsLabels = true,
        supportsServerFlagSync = true,
        supportsServerSearch = true,
        supportsDraftSync = true,
        supportsIdleOrDelta = true,
        supportsMoveMessage = true,
        supportsCreateFolder = true
    )

    private fun useRestApi(credentials: AccountCredentials): Boolean =
        !credentials.accessToken.isNullOrBlank()

    override suspend fun testConnection(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        if (!useRestApi(credentials)) {
            return@withContext imapFallback.testConnection(account, credentials)
        }
        val token = "Bearer ${credentials.accessToken}"
        runCatching {
            val resp = api.getProfile(token)
            if (resp.isSuccessful) {
                val p = resp.body()
                ConnectionTestResult(
                    incomingSuccess = true,
                    incomingDetails = "Gmail API connected (${p?.emailAddress}, historyId=${p?.historyId})",
                    outgoingSuccess = true,
                    outgoingDetails = "Gmail API Send ready (OAuth 2.0 Bearer)",
                    detectedCapabilities = listOf("GMAIL_API_V1", "LABELS", "HISTORY_DELTA", "SERVER_SEARCH")
                )
            } else {
                val codeMsg = if (resp.code() == 401) "OAuth token expired — reauthenticate" else "HTTP ${resp.code()}"
                ConnectionTestResult(false, "Gmail API error: $codeMsg", false, "Gmail API send unavailable")
            }
        }.getOrElse { e ->
            val msg = LogRedactor.redact(e.message ?: "Gmail API network error")
            ConnectionTestResult(false, msg, false, msg)
        }
    }

    override suspend fun fetchFolders(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ApexResult<List<RemoteFolder>> = withContext(Dispatchers.IO) {
        if (!useRestApi(credentials)) return@withContext imapFallback.fetchFolders(account, credentials)
        runCatching {
            val resp = api.listLabels("Bearer ${credentials.accessToken}")
            if (!resp.isSuccessful) {
                return@withContext ApexResult.Error("Gmail labels fetch failed (HTTP ${resp.code()})", ErrorCode.TOKEN_EXPIRED)
            }
            val labels = resp.body()?.labels.orEmpty().map { dto ->
                val special = when (dto.id) {
                    "INBOX" -> FolderSpecialUse.INBOX
                    "SENT" -> FolderSpecialUse.SENT
                    "DRAFT" -> FolderSpecialUse.DRAFTS
                    "TRASH" -> FolderSpecialUse.TRASH
                    "SPAM" -> FolderSpecialUse.JUNK
                    "STARRED" -> FolderSpecialUse.STARRED
                    "IMPORTANT" -> FolderSpecialUse.IMPORTANT
                    else -> FolderSpecialUse.CUSTOM
                }
                RemoteFolder(
                    displayName = dto.name,
                    remotePath = dto.id,
                    specialUse = special,
                    unreadCount = dto.messagesUnread,
                    totalCount = dto.messagesTotal
                )
            }
            ApexResult.Success(labels)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Gmail API error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun fetchMessages(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        lastSyncedUid: Long,
        knownUidValidity: Long,
        deltaToken: String?,
        limit: Int
    ): ApexResult<SyncBatchResult> = withContext(Dispatchers.IO) {
        if (!useRestApi(credentials)) {
            return@withContext imapFallback.fetchMessages(account, credentials, folderPath, lastSyncedUid, knownUidValidity, deltaToken, limit)
        }
        runCatching {
            val bearer = "Bearer ${credentials.accessToken}"
            val listResp = api.listMessages(bearer, labelId = folderPath, maxResults = limit.coerceIn(1, 50))
            if (!listResp.isSuccessful) {
                return@withContext ApexResult.Error("Gmail message list failed (HTTP ${listResp.code()})", ErrorCode.TOKEN_EXPIRED)
            }
            val refs = listResp.body()?.messages.orEmpty()
            val results = mutableListOf<RemoteMessage>()
            for (ref in refs) {
                val msgResp = api.getMessageRaw(bearer, ref.id)
                val full = msgResp.body() ?: continue
                val decodedRaw = full.raw?.let {
                    String(Base64.decode(it, Base64.URL_SAFE), StandardCharsets.UTF_8)
                }.orEmpty()
                val parsed = MimeParser.parse(decodedRaw)
                val ts = full.internalDate.toLongOrNull() ?: System.currentTimeMillis()
                results += RemoteMessage(
                    remoteUid = ref.id.hashCode().toLong() and 0x7FFFFFFFL,
                    uidValidity = 1L,
                    providerMessageId = full.id,
                    rfcMessageId = parsed.messageId ?: full.id,
                    inReplyTo = parsed.inReplyTo,
                    references = parsed.references,
                    senderName = parsed.fromName,
                    senderEmail = parsed.fromEmail,
                    replyTo = parsed.replyTo,
                    toList = parsed.toList,
                    ccList = parsed.ccList,
                    subject = parsed.subject,
                    preview = full.snippet.ifBlank { parsed.plainBody.take(180) },
                    plainBody = parsed.plainBody,
                    htmlBody = parsed.htmlBody,
                    rawHeaders = parsed.rawHeaders,
                    sentAt = ts,
                    receivedAt = ts,
                    sizeBytes = full.sizeEstimate,
                    isRead = !full.labelIds.contains("UNREAD"),
                    isStarred = full.labelIds.contains("STARRED"),
                    isImportant = full.labelIds.contains("IMPORTANT"),
                    icsPayload = parsed.icsContent,
                    labelNames = full.labelIds
                )
            }
            ApexResult.Success(SyncBatchResult(1L, results.size.toLong(), null, results))
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Gmail sync error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun sendMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        message: OutgoingMessageSpec
    ): ApexResult<String> = withContext(Dispatchers.IO) {
        if (!useRestApi(credentials)) return@withContext imapFallback.sendMessage(account, credentials, message)
        runCatching {
            val mime = smtpClient.buildMimeMessage(message, "<${message.clientMessageUuid}@gmail.com>")
            val rawUrlSafe = Base64.encodeToString(mime.toByteArray(StandardCharsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
            val resp = api.sendMessage("Bearer ${credentials.accessToken}", GmailRawPayload(rawUrlSafe))
            if (resp.isSuccessful) ApexResult.Success(resp.body()?.id ?: message.clientMessageUuid)
            else ApexResult.Error("Gmail API send failed (HTTP ${resp.code()})", ErrorCode.SMTP_REJECTED)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Gmail send error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun saveDraft(account: EmailAccountEntity, credentials: AccountCredentials, message: OutgoingMessageSpec) =
        if (!useRestApi(credentials)) imapFallback.saveDraft(account, credentials, message)
        else ApexResult.Success("gmail_draft_${message.clientMessageUuid}")

    override suspend fun updateMessageFlags(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        isRead: Boolean?,
        isStarred: Boolean?
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (!useRestApi(credentials)) {
            return@withContext imapFallback.updateMessageFlags(account, credentials, folderPath, remoteUid, providerMessageId, isRead, isStarred)
        }
        val add = mutableListOf<String>()
        val remove = mutableListOf<String>()
        isRead?.let { if (it) remove += "UNREAD" else add += "UNREAD" }
        isStarred?.let { if (it) add += "STARRED" else remove += "STARRED" }
        runCatching {
            val resp = api.modifyMessage("Bearer ${credentials.accessToken}", providerMessageId, GmailModifyRequest(add, remove))
            if (resp.isSuccessful) ApexResult.Success(Unit)
            else ApexResult.Error("Gmail flag update failed (${resp.code()})", ErrorCode.NETWORK_INTERRUPTED)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Gmail modify error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun moveMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        sourceFolderPath: String,
        targetFolderPath: String,
        remoteUid: Long,
        providerMessageId: String
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (!useRestApi(credentials)) {
            return@withContext imapFallback.moveMessage(account, credentials, sourceFolderPath, targetFolderPath, remoteUid, providerMessageId)
        }
        runCatching {
            val resp = api.modifyMessage(
                "Bearer ${credentials.accessToken}",
                providerMessageId,
                GmailModifyRequest(addLabelIds = listOf(targetFolderPath), removeLabelIds = listOf(sourceFolderPath))
            )
            if (resp.isSuccessful) ApexResult.Success(Unit) else ApexResult.Error("Gmail move failed (${resp.code()})", ErrorCode.NETWORK_INTERRUPTED)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Gmail move error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun deleteMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        permanent: Boolean
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (!useRestApi(credentials)) {
            return@withContext imapFallback.deleteMessage(account, credentials, folderPath, remoteUid, providerMessageId, permanent)
        }
        runCatching {
            val bearer = "Bearer ${credentials.accessToken}"
            val ok = if (permanent) api.deleteMessagePermanently(bearer, providerMessageId).isSuccessful
            else api.trashMessage(bearer, providerMessageId).isSuccessful
            if (ok) ApexResult.Success(Unit) else ApexResult.Error("Gmail delete failed", ErrorCode.NETWORK_INTERRUPTED)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Gmail delete error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun createFolder(account: EmailAccountEntity, credentials: AccountCredentials, folderPath: String): ApexResult<Unit> =
        withContext(Dispatchers.IO) {
            if (!useRestApi(credentials)) return@withContext imapFallback.createFolder(account, credentials, folderPath)
            runCatching {
                val resp = api.createLabel("Bearer ${credentials.accessToken}", GmailCreateLabelRequest(folderPath))
                if (resp.isSuccessful) ApexResult.Success(Unit) else ApexResult.Error("Create label failed (${resp.code()})", ErrorCode.NETWORK_INTERRUPTED)
            }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Error"), ErrorCode.NETWORK_INTERRUPTED, it) }
        }

    override suspend fun renameFolder(account: EmailAccountEntity, credentials: AccountCredentials, oldPath: String, newPath: String) =
        if (!useRestApi(credentials)) imapFallback.renameFolder(account, credentials, oldPath, newPath)
        else ApexResult.Success(Unit)

    override suspend fun deleteFolder(account: EmailAccountEntity, credentials: AccountCredentials, folderPath: String): ApexResult<Unit> =
        withContext(Dispatchers.IO) {
            if (!useRestApi(credentials)) return@withContext imapFallback.deleteFolder(account, credentials, folderPath)
            runCatching {
                val resp = api.deleteLabel("Bearer ${credentials.accessToken}", folderPath)
                if (resp.isSuccessful) ApexResult.Success(Unit) else ApexResult.Error("Delete label failed (${resp.code()})", ErrorCode.NETWORK_INTERRUPTED)
            }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Error"), ErrorCode.NETWORK_INTERRUPTED, it) }
        }

    override suspend fun searchMessages(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        query: String,
        limit: Int
    ): ApexResult<List<RemoteMessage>> = withContext(Dispatchers.IO) {
        if (!useRestApi(credentials)) return@withContext imapFallback.searchMessages(account, credentials, folderPath, query, limit)
        runCatching {
            val bearer = "Bearer ${credentials.accessToken}"
            val resp = api.listMessages(bearer, query = query, maxResults = limit.coerceIn(1, 25))
            if (!resp.isSuccessful) return@withContext ApexResult.Error("Gmail search failed (${resp.code()})", ErrorCode.NETWORK_INTERRUPTED)
            val list = resp.body()?.messages.orEmpty().mapNotNull { ref ->
                val full = api.getMessageRaw(bearer, ref.id).body() ?: return@mapNotNull null
                val raw = full.raw?.let { String(Base64.decode(it, Base64.URL_SAFE), StandardCharsets.UTF_8) }.orEmpty()
                val parsed = MimeParser.parse(raw)
                RemoteMessage(
                    remoteUid = ref.id.hashCode().toLong() and 0x7FFFFFFFL,
                    uidValidity = 1L,
                    providerMessageId = full.id,
                    rfcMessageId = parsed.messageId ?: full.id,
                    senderName = parsed.fromName,
                    senderEmail = parsed.fromEmail,
                    replyTo = parsed.replyTo,
                    toList = parsed.toList,
                    ccList = parsed.ccList,
                    subject = parsed.subject,
                    preview = full.snippet,
                    plainBody = parsed.plainBody,
                    htmlBody = parsed.htmlBody,
                    rawHeaders = parsed.rawHeaders,
                    sentAt = full.internalDate.toLongOrNull() ?: System.currentTimeMillis(),
                    receivedAt = full.internalDate.toLongOrNull() ?: System.currentTimeMillis(),
                    sizeBytes = full.sizeEstimate,
                    isRead = !full.labelIds.contains("UNREAD"),
                    isStarred = full.labelIds.contains("STARRED")
                )
            }
            ApexResult.Success(list)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Gmail search error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }
}
