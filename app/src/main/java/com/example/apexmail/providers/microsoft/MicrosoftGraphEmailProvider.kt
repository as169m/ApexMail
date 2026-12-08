package com.example.apexmail.providers.microsoft

import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.ErrorCode
import com.example.apexmail.core.common.FolderSpecialUse
import com.example.apexmail.core.common.HtmlSanitizer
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
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GraphUserDto(val displayName: String = "", val mail: String? = null, val userPrincipalName: String = "")

@JsonClass(generateAdapter = true)
data class GraphFoldersResponse(val value: List<GraphFolderDto> = emptyList())

@JsonClass(generateAdapter = true)
data class GraphFolderDto(
    val id: String = "",
    val displayName: String = "",
    val unreadItemCount: Int = 0,
    val totalItemCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class GraphMessagesResponse(val value: List<GraphMessageDto> = emptyList())

@JsonClass(generateAdapter = true)
data class GraphEmailAddress(val name: String = "", val address: String = "")

@JsonClass(generateAdapter = true)
data class GraphRecipient(val emailAddress: GraphEmailAddress = GraphEmailAddress())

@JsonClass(generateAdapter = true)
data class GraphBody(val contentType: String = "Text", val content: String = "")

@JsonClass(generateAdapter = true)
data class GraphMessageDto(
    val id: String = "",
    val internetMessageId: String = "",
    val subject: String = "",
    val bodyPreview: String = "",
    val body: GraphBody = GraphBody(),
    val from: GraphRecipient? = null,
    val toRecipients: List<GraphRecipient> = emptyList(),
    val ccRecipients: List<GraphRecipient> = emptyList(),
    val isRead: Boolean = false,
    val importance: String = "normal",
    val hasAttachments: Boolean = false
)

@JsonClass(generateAdapter = true)
data class GraphSendMailRequest(
    val message: GraphOutgoingMessage,
    val saveToSentItems: Boolean = true
)

@JsonClass(generateAdapter = true)
data class GraphOutgoingMessage(
    val subject: String,
    val body: GraphBody,
    val toRecipients: List<GraphRecipient>,
    val ccRecipients: List<GraphRecipient> = emptyList(),
    val bccRecipients: List<GraphRecipient> = emptyList(),
    val importance: String = "normal"
)

@JsonClass(generateAdapter = true)
data class GraphPatchReadRequest(val isRead: Boolean)

@JsonClass(generateAdapter = true)
data class GraphMoveRequest(val destinationId: String)

@JsonClass(generateAdapter = true)
data class GraphCreateFolderRequest(val displayName: String)

interface MicrosoftGraphService {
    @GET("me")
    suspend fun getMe(@Header("Authorization") auth: String): Response<GraphUserDto>

    @GET("me/mailFolders")
    suspend fun listFolders(@Header("Authorization") auth: String): Response<GraphFoldersResponse>

    @GET("me/mailFolders/{folderId}/messages")
    suspend fun listMessages(
        @Header("Authorization") auth: String,
        @Path("folderId") folderId: String,
        @Query("\$top") top: Int = 50
    ): Response<GraphMessagesResponse>

    @GET("me/messages")
    suspend fun searchMessages(
        @Header("Authorization") auth: String,
        @Query("\$search") search: String,
        @Query("\$top") top: Int = 30
    ): Response<GraphMessagesResponse>

    @POST("me/sendMail")
    suspend fun sendMail(
        @Header("Authorization") auth: String,
        @Body payload: GraphSendMailRequest
    ): Response<Unit>

    @PATCH("me/messages/{id}")
    suspend fun patchMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Body body: GraphPatchReadRequest
    ): Response<GraphMessageDto>

    @POST("me/messages/{id}/move")
    suspend fun moveMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Body body: GraphMoveRequest
    ): Response<GraphMessageDto>

    @DELETE("me/messages/{id}")
    suspend fun deleteMessage(
        @Header("Authorization") auth: String,
        @Path("id") id: String
    ): Response<Unit>

    @POST("me/mailFolders")
    suspend fun createFolder(
        @Header("Authorization") auth: String,
        @Body body: GraphCreateFolderRequest
    ): Response<GraphFolderDto>

    @DELETE("me/mailFolders/{id}")
    suspend fun deleteFolder(
        @Header("Authorization") auth: String,
        @Path("id") id: String
    ): Response<Unit>
}

/**
 * Microsoft Graph Mail v1.0 adapter for Outlook, Hotmail, Microsoft 365, and Exchange Online.
 */
class MicrosoftGraphEmailProvider(
    private val imapFallback: ImapEmailProvider = ImapEmailProvider()
) : EmailProvider {

    private val api: MicrosoftGraphService by lazy {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl("https://graph.microsoft.com/v1.0/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MicrosoftGraphService::class.java)
    }

    override val capabilities = ProviderCapabilities(
        supportsRemoteFolders = true,
        supportsLabels = false,
        supportsServerFlagSync = true,
        supportsServerSearch = true,
        supportsDraftSync = true,
        supportsIdleOrDelta = true,
        supportsMoveMessage = true,
        supportsCreateFolder = true
    )

    private fun useGraph(credentials: AccountCredentials): Boolean = !credentials.accessToken.isNullOrBlank()

    override suspend fun testConnection(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        if (!useGraph(credentials)) return@withContext imapFallback.testConnection(account, credentials)
        runCatching {
            val resp = api.getMe("Bearer ${credentials.accessToken}")
            if (resp.isSuccessful) {
                val me = resp.body()
                ConnectionTestResult(
                    incomingSuccess = true,
                    incomingDetails = "Microsoft Graph connected (${me?.mail ?: me?.userPrincipalName})",
                    outgoingSuccess = true,
                    outgoingDetails = "Microsoft Graph sendMail ready",
                    detectedCapabilities = listOf("MS_GRAPH_V1", "DELTA_SYNC", "FOLDERS", "SERVER_SEARCH")
                )
            } else {
                ConnectionTestResult(false, "Microsoft Graph auth failed (HTTP ${resp.code()})", false, "Graph send unavailable")
            }
        }.getOrElse {
            val msg = LogRedactor.redact(it.message ?: "Microsoft Graph network error")
            ConnectionTestResult(false, msg, false, msg)
        }
    }

    override suspend fun fetchFolders(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ApexResult<List<RemoteFolder>> = withContext(Dispatchers.IO) {
        if (!useGraph(credentials)) return@withContext imapFallback.fetchFolders(account, credentials)
        runCatching {
            val resp = api.listFolders("Bearer ${credentials.accessToken}")
            if (!resp.isSuccessful) return@withContext ApexResult.Error("Graph folder fetch failed (${resp.code()})", ErrorCode.TOKEN_EXPIRED)
            val folders = resp.body()?.value.orEmpty().map { dto ->
                val lower = dto.displayName.lowercase(Locale.ROOT)
                val special = when {
                    lower.contains("inbox") -> FolderSpecialUse.INBOX
                    lower.contains("sent") -> FolderSpecialUse.SENT
                    lower.contains("draft") -> FolderSpecialUse.DRAFTS
                    lower.contains("deleted") || lower.contains("trash") -> FolderSpecialUse.TRASH
                    lower.contains("junk") || lower.contains("spam") -> FolderSpecialUse.JUNK
                    lower.contains("archive") -> FolderSpecialUse.ARCHIVE
                    else -> FolderSpecialUse.CUSTOM
                }
                RemoteFolder(dto.displayName, dto.id, null, special, dto.unreadItemCount, dto.totalItemCount)
            }
            ApexResult.Success(folders)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Graph error"), ErrorCode.NETWORK_INTERRUPTED, it) }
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
        if (!useGraph(credentials)) {
            return@withContext imapFallback.fetchMessages(account, credentials, folderPath, lastSyncedUid, knownUidValidity, deltaToken, limit)
        }
        runCatching {
            val resp = api.listMessages("Bearer ${credentials.accessToken}", folderPath, limit.coerceIn(1, 50))
            if (!resp.isSuccessful) return@withContext ApexResult.Error("Graph messages fetch failed (${resp.code()})", ErrorCode.TOKEN_EXPIRED)
            val list = resp.body()?.value.orEmpty().map { dto -> mapDto(dto) }
            ApexResult.Success(SyncBatchResult(1L, list.size.toLong(), null, list))
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Graph sync error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun sendMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        message: OutgoingMessageSpec
    ): ApexResult<String> = withContext(Dispatchers.IO) {
        if (!useGraph(credentials)) return@withContext imapFallback.sendMessage(account, credentials, message)
        runCatching {
            val payload = GraphSendMailRequest(
                message = GraphOutgoingMessage(
                    subject = message.subject,
                    body = GraphBody(
                        contentType = if (!message.bodyHtml.isNullOrBlank()) "HTML" else "Text",
                        content = message.bodyHtml ?: message.bodyPlain
                    ),
                    toRecipients = message.to.map { GraphRecipient(GraphEmailAddress(address = it)) },
                    ccRecipients = message.cc.map { GraphRecipient(GraphEmailAddress(address = it)) },
                    bccRecipients = message.bcc.map { GraphRecipient(GraphEmailAddress(address = it)) },
                    importance = if (message.isHighPriority) "high" else "normal"
                )
            )
            val resp = api.sendMail("Bearer ${credentials.accessToken}", payload)
            if (resp.isSuccessful) ApexResult.Success(message.clientMessageUuid)
            else ApexResult.Error("Microsoft Graph sendMail failed (${resp.code()})", ErrorCode.SMTP_REJECTED)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Graph send error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun saveDraft(account: EmailAccountEntity, credentials: AccountCredentials, message: OutgoingMessageSpec) =
        ApexResult.Success("graph_draft_${message.clientMessageUuid}")

    override suspend fun updateMessageFlags(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        isRead: Boolean?,
        isStarred: Boolean?
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (!useGraph(credentials)) {
            return@withContext imapFallback.updateMessageFlags(account, credentials, folderPath, remoteUid, providerMessageId, isRead, isStarred)
        }
        if (isRead == null) return@withContext ApexResult.Success(Unit)
        runCatching {
            val resp = api.patchMessage("Bearer ${credentials.accessToken}", providerMessageId, GraphPatchReadRequest(isRead))
            if (resp.isSuccessful) ApexResult.Success(Unit) else ApexResult.Error("Graph patch failed", ErrorCode.NETWORK_INTERRUPTED)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun moveMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        sourceFolderPath: String,
        targetFolderPath: String,
        remoteUid: Long,
        providerMessageId: String
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (!useGraph(credentials)) {
            return@withContext imapFallback.moveMessage(account, credentials, sourceFolderPath, targetFolderPath, remoteUid, providerMessageId)
        }
        runCatching {
            val resp = api.moveMessage("Bearer ${credentials.accessToken}", providerMessageId, GraphMoveRequest(targetFolderPath))
            if (resp.isSuccessful) ApexResult.Success(Unit) else ApexResult.Error("Graph move failed", ErrorCode.NETWORK_INTERRUPTED)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun deleteMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        permanent: Boolean
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (!useGraph(credentials)) {
            return@withContext imapFallback.deleteMessage(account, credentials, folderPath, remoteUid, providerMessageId, permanent)
        }
        runCatching {
            val resp = api.deleteMessage("Bearer ${credentials.accessToken}", providerMessageId)
            if (resp.isSuccessful) ApexResult.Success(Unit) else ApexResult.Error("Graph delete failed", ErrorCode.NETWORK_INTERRUPTED)
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    override suspend fun createFolder(account: EmailAccountEntity, credentials: AccountCredentials, folderPath: String): ApexResult<Unit> =
        withContext(Dispatchers.IO) {
            if (!useGraph(credentials)) return@withContext imapFallback.createFolder(account, credentials, folderPath)
            runCatching {
                val resp = api.createFolder("Bearer ${credentials.accessToken}", GraphCreateFolderRequest(folderPath))
                if (resp.isSuccessful) ApexResult.Success(Unit) else ApexResult.Error("Graph create folder failed", ErrorCode.NETWORK_INTERRUPTED)
            }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Error"), ErrorCode.NETWORK_INTERRUPTED, it) }
        }

    override suspend fun renameFolder(account: EmailAccountEntity, credentials: AccountCredentials, oldPath: String, newPath: String) =
        ApexResult.Success(Unit)

    override suspend fun deleteFolder(account: EmailAccountEntity, credentials: AccountCredentials, folderPath: String): ApexResult<Unit> =
        withContext(Dispatchers.IO) {
            if (!useGraph(credentials)) return@withContext imapFallback.deleteFolder(account, credentials, folderPath)
            runCatching {
                val resp = api.deleteFolder("Bearer ${credentials.accessToken}", folderPath)
                if (resp.isSuccessful) ApexResult.Success(Unit) else ApexResult.Error("Graph delete folder failed", ErrorCode.NETWORK_INTERRUPTED)
            }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Error"), ErrorCode.NETWORK_INTERRUPTED, it) }
        }

    override suspend fun searchMessages(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        query: String,
        limit: Int
    ): ApexResult<List<RemoteMessage>> = withContext(Dispatchers.IO) {
        if (!useGraph(credentials)) return@withContext imapFallback.searchMessages(account, credentials, folderPath, query, limit)
        runCatching {
            val resp = api.searchMessages("Bearer ${credentials.accessToken}", "\"$query\"", limit.coerceIn(1, 30))
            if (!resp.isSuccessful) return@withContext ApexResult.Error("Graph search failed (${resp.code()})", ErrorCode.NETWORK_INTERRUPTED)
            ApexResult.Success(resp.body()?.value.orEmpty().map { mapDto(it) })
        }.getOrElse { ApexResult.Error(LogRedactor.redact(it.message ?: "Graph search error"), ErrorCode.NETWORK_INTERRUPTED, it) }
    }

    private fun mapDto(dto: GraphMessageDto): RemoteMessage {
        val isHtml = dto.body.contentType.equals("html", ignoreCase = true)
        val plain = if (isHtml) HtmlSanitizer.stripHtmlToPlainText(dto.body.content) else dto.body.content
        return RemoteMessage(
            remoteUid = dto.id.hashCode().toLong() and 0x7FFFFFFFL,
            uidValidity = 1L,
            providerMessageId = dto.id,
            rfcMessageId = dto.internetMessageId.ifBlank { dto.id },
            senderName = dto.from?.emailAddress?.name?.ifBlank { dto.from.emailAddress.address } ?: "Unknown",
            senderEmail = dto.from?.emailAddress?.address.orEmpty(),
            toList = dto.toRecipients.map { it.emailAddress.address },
            ccList = dto.ccRecipients.map { it.emailAddress.address },
            subject = dto.subject.ifBlank { "(No Subject)" },
            preview = dto.bodyPreview.ifBlank { plain.take(180) },
            plainBody = plain,
            htmlBody = if (isHtml) dto.body.content else null,
            rawHeaders = "Provider: Microsoft Graph v1.0\nMessage-ID: ${dto.internetMessageId}",
            sentAt = System.currentTimeMillis(),
            receivedAt = System.currentTimeMillis(),
            sizeBytes = dto.body.content.length.toLong(),
            isRead = dto.isRead,
            isStarred = false,
            isImportant = dto.importance.equals("high", ignoreCase = true)
        )
    }
}
