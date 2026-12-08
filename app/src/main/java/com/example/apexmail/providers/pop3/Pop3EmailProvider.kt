package com.example.apexmail.providers.pop3

import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.ErrorCode
import com.example.apexmail.core.common.FolderSpecialUse
import com.example.apexmail.core.common.MimeParser
import com.example.apexmail.core.common.SecurityTransport
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.email.AccountCredentials
import com.example.apexmail.core.email.ConnectionTestResult
import com.example.apexmail.core.email.EmailProvider
import com.example.apexmail.core.email.OutgoingMessageSpec
import com.example.apexmail.core.email.ProviderCapabilities
import com.example.apexmail.core.email.RemoteAttachment
import com.example.apexmail.core.email.RemoteFolder
import com.example.apexmail.core.email.RemoteMessage
import com.example.apexmail.core.email.SyncBatchResult
import com.example.apexmail.core.security.LogRedactor
import com.example.apexmail.providers.smtp.SmtpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Native RFC 1939 POP3 TLS/STLS provider.
 * Accurately exposes POP3 capabilities: remote folder management and server flag sync are disabled.
 */
class Pop3EmailProvider(
    private val smtpClient: SmtpClient = SmtpClient()
) : EmailProvider {

    override val capabilities = ProviderCapabilities(
        supportsRemoteFolders = false,
        supportsLabels = false,
        supportsServerFlagSync = false,
        supportsServerSearch = false,
        supportsDraftSync = false,
        supportsIdleOrDelta = false,
        supportsMoveMessage = false,
        supportsCreateFolder = false
    )

    override suspend fun testConnection(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        val incoming = executePop3(account, credentials) { reader, writer ->
            writer.write("STAT\r\n"); writer.flush()
            val stat = reader.readLine().orEmpty()
            ApexResult.Success("POP3 authenticated (${account.incomingHost}:${account.incomingPort}, $stat)")
        }
        val outgoing = smtpClient.testConnection(account, credentials)
        ConnectionTestResult(
            incomingSuccess = incoming is ApexResult.Success,
            incomingDetails = when (incoming) {
                is ApexResult.Success -> incoming.data
                is ApexResult.Error -> incoming.message
            },
            outgoingSuccess = outgoing is ApexResult.Success,
            outgoingDetails = when (outgoing) {
                is ApexResult.Success -> outgoing.data
                is ApexResult.Error -> outgoing.message
            },
            detectedCapabilities = listOf("POP3", "UIDL", "LOCAL_FOLDERS_ONLY")
        )
    }

    override suspend fun fetchFolders(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ApexResult<List<RemoteFolder>> = ApexResult.Success(
        listOf(
            RemoteFolder("Inbox", "INBOX", null, FolderSpecialUse.INBOX),
            RemoteFolder("Sent", "LOCAL_SENT", null, FolderSpecialUse.SENT),
            RemoteFolder("Drafts", "LOCAL_DRAFTS", null, FolderSpecialUse.DRAFTS),
            RemoteFolder("Trash", "LOCAL_TRASH", null, FolderSpecialUse.TRASH)
        )
    )

    override suspend fun fetchMessages(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        lastSyncedUid: Long,
        knownUidValidity: Long,
        deltaToken: String?,
        limit: Int
    ): ApexResult<SyncBatchResult> = withContext(Dispatchers.IO) {
        if (!folderPath.equals("INBOX", ignoreCase = true)) {
            return@withContext ApexResult.Success(SyncBatchResult(1L, lastSyncedUid, null, emptyList()))
        }
        executePop3(account, credentials) { reader, writer ->
            writer.write("UIDL\r\n"); writer.flush()
            val uidlHeader = reader.readLine().orEmpty()
            if (!uidlHeader.startsWith("+OK")) {
                return@executePop3 ApexResult.Error("POP3 UIDL failed: $uidlHeader", ErrorCode.INVALID_CONFIG)
            }
            val pairs = mutableListOf<Pair<Int, String>>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line == ".") break
                val parts = line.trim().split(Regex("\\s+"), limit = 2)
                val msgNum = parts.getOrNull(0)?.toIntOrNull()
                val uidStr = parts.getOrNull(1)
                if (msgNum != null && !uidStr.isNullOrBlank()) {
                    pairs += msgNum to uidStr
                }
            }

            val toFetch = pairs.filter { it.first.toLong() > lastSyncedUid }.takeLast(limit.coerceIn(1, 50))
            val messages = mutableListOf<RemoteMessage>()
            var highest = lastSyncedUid

            for ((num, uidStr) in toFetch) {
                writer.write("RETR $num\r\n"); writer.flush()
                val retrHeader = reader.readLine().orEmpty()
                if (!retrHeader.startsWith("+OK")) continue
                val sb = StringBuilder()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line == ".") break
                    sb.appendLine(if (line.startsWith("..")) line.drop(1) else line)
                }
                val parsed = MimeParser.parse(sb.toString())
                if (num.toLong() > highest) highest = num.toLong()
                messages += RemoteMessage(
                    remoteUid = num.toLong(),
                    uidValidity = 1L,
                    providerMessageId = "pop3:$uidStr",
                    rfcMessageId = parsed.messageId ?: "pop3_${account.id}_$uidStr",
                    inReplyTo = parsed.inReplyTo,
                    references = parsed.references,
                    senderName = parsed.fromName,
                    senderEmail = parsed.fromEmail,
                    replyTo = parsed.replyTo,
                    toList = parsed.toList,
                    ccList = parsed.ccList,
                    subject = parsed.subject,
                    preview = parsed.plainBody.replace("\n", " ").trim().take(180),
                    plainBody = parsed.plainBody,
                    htmlBody = parsed.htmlBody,
                    rawHeaders = parsed.rawHeaders,
                    sentAt = System.currentTimeMillis(),
                    receivedAt = System.currentTimeMillis(),
                    sizeBytes = sb.length.toLong(),
                    isRead = false,
                    isStarred = false,
                    attachments = parsed.attachments.map {
                        RemoteAttachment(it.fileName, it.mimeType, it.sizeBytes, it.contentId, it.isInline, it.bytes)
                    },
                    icsPayload = parsed.icsContent
                )
            }
            ApexResult.Success(SyncBatchResult(1L, highest, null, messages))
        }
    }

    override suspend fun sendMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        message: OutgoingMessageSpec
    ): ApexResult<String> = smtpClient.sendEmail(account, credentials, message)

    override suspend fun saveDraft(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        message: OutgoingMessageSpec
    ): ApexResult<String> = ApexResult.Success("local_draft_${message.clientMessageUuid}")

    override suspend fun updateMessageFlags(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        isRead: Boolean?,
        isStarred: Boolean?
    ): ApexResult<Unit> = ApexResult.Success(Unit) // Local-only on POP3

    override suspend fun moveMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        sourceFolderPath: String,
        targetFolderPath: String,
        remoteUid: Long,
        providerMessageId: String
    ): ApexResult<Unit> = ApexResult.Error("POP3 does not support remote folders.", ErrorCode.UNSUPPORTED_PROVIDER)

    override suspend fun deleteMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        permanent: Boolean
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (!permanent || remoteUid <= 0L) return@withContext ApexResult.Success(Unit)
        executePop3(account, credentials) { reader, writer ->
            writer.write("DELE $remoteUid\r\n"); writer.flush()
            val resp = reader.readLine().orEmpty()
            if (resp.startsWith("+OK")) ApexResult.Success(Unit)
            else ApexResult.Error("POP3 DELE failed: $resp", ErrorCode.NETWORK_INTERRUPTED)
        }
    }

    override suspend fun createFolder(account: EmailAccountEntity, credentials: AccountCredentials, folderPath: String) =
        ApexResult.Error("POP3 does not support remote folders.", ErrorCode.UNSUPPORTED_PROVIDER)

    override suspend fun renameFolder(account: EmailAccountEntity, credentials: AccountCredentials, oldPath: String, newPath: String) =
        ApexResult.Error("POP3 does not support remote folders.", ErrorCode.UNSUPPORTED_PROVIDER)

    override suspend fun deleteFolder(account: EmailAccountEntity, credentials: AccountCredentials, folderPath: String) =
        ApexResult.Error("POP3 does not support remote folders.", ErrorCode.UNSUPPORTED_PROVIDER)

    override suspend fun searchMessages(account: EmailAccountEntity, credentials: AccountCredentials, folderPath: String, query: String, limit: Int) =
        ApexResult.Error("POP3 does not support server-side search. Use fast local search.", ErrorCode.UNSUPPORTED_PROVIDER)

    private fun <T> executePop3(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        block: (BufferedReader, BufferedWriter) -> ApexResult<T>
    ): ApexResult<T> {
        val timeoutMs = (account.connectionTimeoutSec.coerceIn(5, 60)) * 1000
        val security = runCatching { SecurityTransport.valueOf(account.incomingSecurity) }
            .getOrDefault(SecurityTransport.SSL_TLS)
        var socket: Socket? = null
        return try {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            socket = if (security == SecurityTransport.SSL_TLS) {
                (sslFactory.createSocket() as SSLSocket).apply {
                    connect(InetSocketAddress(account.incomingHost, account.incomingPort), timeoutMs)
                    soTimeout = timeoutMs
                    startHandshake()
                    if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(account.incomingHost, session)) {
                        throw SSLHandshakeException("Certificate mismatch for ${account.incomingHost}")
                    }
                }
            } else {
                Socket().apply {
                    connect(InetSocketAddress(account.incomingHost, account.incomingPort), timeoutMs)
                    soTimeout = timeoutMs
                }
            }
            var reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
            var writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))

            val banner = reader.readLine().orEmpty()
            if (!banner.startsWith("+OK")) {
                return ApexResult.Error("Unexpected POP3 banner: $banner", ErrorCode.INVALID_CONFIG)
            }

            if (security == SecurityTransport.STARTTLS) {
                writer.write("STLS\r\n"); writer.flush()
                val stlsResp = reader.readLine().orEmpty()
                if (!stlsResp.startsWith("+OK")) {
                    return ApexResult.Error("POP3 STLS rejected. Refusing plaintext credentials.", ErrorCode.SSL_ERROR)
                }
                val upgraded = (sslFactory.createSocket(socket, account.incomingHost, account.incomingPort, true) as SSLSocket).apply {
                    soTimeout = timeoutMs
                    startHandshake()
                    if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(account.incomingHost, session)) {
                        throw SSLHandshakeException("Certificate mismatch for ${account.incomingHost}")
                    }
                }
                socket = upgraded
                reader = BufferedReader(InputStreamReader(upgraded.getInputStream(), StandardCharsets.UTF_8))
                writer = BufferedWriter(OutputStreamWriter(upgraded.getOutputStream(), StandardCharsets.UTF_8))
            }

            val user = account.incomingUsername.ifBlank { credentials.username }
            val pass = credentials.password
                ?: return ApexResult.Error("POP3 password missing.", ErrorCode.INVALID_CREDENTIALS)
            writer.write("USER $user\r\n"); writer.flush()
            if (!reader.readLine().orEmpty().startsWith("+OK")) {
                return ApexResult.Error("POP3 username rejected.", ErrorCode.INVALID_CREDENTIALS)
            }
            writer.write("PASS $pass\r\n"); writer.flush()
            if (!reader.readLine().orEmpty().startsWith("+OK")) {
                return ApexResult.Error("POP3 authentication failed.", ErrorCode.INVALID_CREDENTIALS)
            }

            val result = block(reader, writer)
            runCatching { writer.write("QUIT\r\n"); writer.flush() }
            result
        } catch (e: UnknownHostException) {
            ApexResult.Error("Cannot resolve POP3 host '${account.incomingHost}'.", ErrorCode.DNS_FAILURE, e)
        } catch (e: SSLHandshakeException) {
            ApexResult.Error("POP3 TLS certificate validation failed.", ErrorCode.SSL_ERROR, e)
        } catch (e: SocketTimeoutException) {
            ApexResult.Error("POP3 connection timed out.", ErrorCode.TIMEOUT, e)
        } catch (e: Exception) {
            ApexResult.Error(LogRedactor.redact(e.message ?: "POP3 error"), ErrorCode.NETWORK_INTERRUPTED, e)
        } finally {
            runCatching { socket?.close() }
        }
    }
}
