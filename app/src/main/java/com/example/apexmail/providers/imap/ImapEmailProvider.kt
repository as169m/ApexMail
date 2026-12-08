package com.example.apexmail.providers.imap

import android.util.Base64
import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.AuthMethod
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
import java.io.BufferedInputStream
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Native RFC 3501 IMAP4rev1 TLS/STARTTLS provider implementing UID/UIDVALIDITY tracking,
 * special-use folder discovery, incremental message fetch, flag sync, folder CRUD,
 * server search, and SMTP sending.
 */
class ImapEmailProvider(
    private val smtpClient: SmtpClient = SmtpClient()
) : EmailProvider {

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

    override suspend fun testConnection(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        val detectedCaps = mutableListOf<String>()
        val incomingResult = executeImap(account, credentials) { session ->
            detectedCaps += session.serverCapabilities
            ApexResult.Success("IMAP authenticated (${account.incomingHost}:${account.incomingPort})")
        }
        val outgoingResult = smtpClient.testConnection(account, credentials)

        ConnectionTestResult(
            incomingSuccess = incomingResult is ApexResult.Success,
            incomingDetails = when (incomingResult) {
                is ApexResult.Success -> incomingResult.data
                is ApexResult.Error -> incomingResult.message
            },
            outgoingSuccess = outgoingResult is ApexResult.Success,
            outgoingDetails = when (outgoingResult) {
                is ApexResult.Success -> outgoingResult.data
                is ApexResult.Error -> outgoingResult.message
            },
            detectedCapabilities = detectedCaps.distinct()
        )
    }

    override suspend fun fetchFolders(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ApexResult<List<RemoteFolder>> = withContext(Dispatchers.IO) {
        executeImap(account, credentials) { session ->
            val lines = session.command("LIST \"\" \"*\"")
            val folders = mutableListOf<RemoteFolder>()
            for (line in lines) {
                if (!line.startsWith("* LIST", ignoreCase = true)) continue
                val parsed = parseListLine(line) ?: continue
                folders += parsed
            }
            if (folders.none { it.specialUse == FolderSpecialUse.INBOX }) {
                folders.add(0, RemoteFolder("Inbox", "INBOX", null, FolderSpecialUse.INBOX))
            }
            ApexResult.Success(folders.distinctBy { it.remotePath })
        }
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
        executeImap(account, credentials) { session ->
            val selectLines = session.command("SELECT \"${escapeImap(folderPath)}\"")
            val uidValidity = selectLines.firstNotNullOfOrNull { line ->
                Regex("UIDVALIDITY\\s+(\\d+)", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)?.toLongOrNull()
            } ?: 0L

            val validityChanged = knownUidValidity > 0L && uidValidity > 0L && knownUidValidity != uidValidity
            val effectiveLastUid = if (validityChanged) 0L else lastSyncedUid

            val searchCmd = if (effectiveLastUid > 0L) {
                "UID SEARCH UID ${effectiveLastUid + 1}:*"
            } else {
                "UID SEARCH ALL"
            }
            val searchLines = session.command(searchCmd)
            val allUids = searchLines
                .filter { it.startsWith("* SEARCH", ignoreCase = true) }
                .flatMap { it.removePrefix("* SEARCH").trim().split(Regex("\\s+")) }
                .mapNotNull { it.toLongOrNull() }
                .filter { it > effectiveLastUid }
                .sorted()

            val targetUids = allUids.takeLast(limit.coerceIn(1, 100))
            val messages = mutableListOf<RemoteMessage>()
            var highestUid = effectiveLastUid

            for (uid in targetUids) {
                val rawFetch = session.fetchRawMessage(uid) ?: continue
                val parsed = MimeParser.parse(rawFetch.rawMime)
                if (uid > highestUid) highestUid = uid
                messages += RemoteMessage(
                    remoteUid = uid,
                    uidValidity = uidValidity,
                    providerMessageId = "${folderPath}:$uidValidity:$uid",
                    rfcMessageId = parsed.messageId ?: "imap_${account.id}_${folderPath}_$uid",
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
                    sentAt = rawFetch.internalDateMillis,
                    receivedAt = rawFetch.internalDateMillis,
                    sizeBytes = rawFetch.rawMime.length.toLong(),
                    isRead = rawFetch.flags.any { it.equals("\\Seen", true) },
                    isStarred = rawFetch.flags.any { it.equals("\\Flagged", true) },
                    attachments = parsed.attachments.map { att ->
                        RemoteAttachment(
                            fileName = att.fileName,
                            mimeType = att.mimeType,
                            sizeBytes = att.sizeBytes,
                            contentId = att.contentId,
                            isInline = att.isInline,
                            contentBytes = att.bytes
                        )
                    },
                    icsPayload = parsed.icsContent
                )
            }

            ApexResult.Success(
                SyncBatchResult(
                    uidValidity = uidValidity,
                    highestUid = highestUid,
                    messages = messages,
                    uidValidityChanged = validityChanged
                )
            )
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
    ): ApexResult<String> = withContext(Dispatchers.IO) {
        executeImap(account, credentials) { session ->
            val mime = smtpClient.buildMimeMessage(message, "<${message.clientMessageUuid}@apexmail.local>")
            val bytes = mime.toByteArray(StandardCharsets.UTF_8)
            session.appendMessage("Drafts", "(\\Draft \\Seen)", bytes)
            ApexResult.Success(message.clientMessageUuid)
        }
    }

    override suspend fun updateMessageFlags(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        isRead: Boolean?,
        isStarred: Boolean?
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (remoteUid <= 0L) return@withContext ApexResult.Success(Unit)
        executeImap(account, credentials) { session ->
            session.command("SELECT \"${escapeImap(folderPath)}\"")
            isRead?.let { read ->
                val op = if (read) "+FLAGS.SILENT (\\Seen)" else "-FLAGS.SILENT (\\Seen)"
                session.command("UID STORE $remoteUid $op")
            }
            isStarred?.let { star ->
                val op = if (star) "+FLAGS.SILENT (\\Flagged)" else "-FLAGS.SILENT (\\Flagged)"
                session.command("UID STORE $remoteUid $op")
            }
            ApexResult.Success(Unit)
        }
    }

    override suspend fun moveMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        sourceFolderPath: String,
        targetFolderPath: String,
        remoteUid: Long,
        providerMessageId: String
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (remoteUid <= 0L) return@withContext ApexResult.Success(Unit)
        executeImap(account, credentials) { session ->
            session.command("SELECT \"${escapeImap(sourceFolderPath)}\"")
            if (session.serverCapabilities.any { it.equals("MOVE", true) }) {
                session.command("UID MOVE $remoteUid \"${escapeImap(targetFolderPath)}\"")
            } else {
                session.command("UID COPY $remoteUid \"${escapeImap(targetFolderPath)}\"")
                session.command("UID STORE $remoteUid +FLAGS.SILENT (\\Deleted)")
                session.command("EXPUNGE")
            }
            ApexResult.Success(Unit)
        }
    }

    override suspend fun deleteMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        permanent: Boolean
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        if (remoteUid <= 0L) return@withContext ApexResult.Success(Unit)
        executeImap(account, credentials) { session ->
            session.command("SELECT \"${escapeImap(folderPath)}\"")
            session.command("UID STORE $remoteUid +FLAGS.SILENT (\\Deleted)")
            if (permanent) {
                session.command("EXPUNGE")
            }
            ApexResult.Success(Unit)
        }
    }

    override suspend fun createFolder(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        executeImap(account, credentials) { session ->
            session.command("CREATE \"${escapeImap(folderPath)}\"")
            ApexResult.Success(Unit)
        }
    }

    override suspend fun renameFolder(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        oldPath: String,
        newPath: String
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        executeImap(account, credentials) { session ->
            session.command("RENAME \"${escapeImap(oldPath)}\" \"${escapeImap(newPath)}\"")
            ApexResult.Success(Unit)
        }
    }

    override suspend fun deleteFolder(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String
    ): ApexResult<Unit> = withContext(Dispatchers.IO) {
        executeImap(account, credentials) { session ->
            session.command("DELETE \"${escapeImap(folderPath)}\"")
            ApexResult.Success(Unit)
        }
    }

    override suspend fun searchMessages(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        query: String,
        limit: Int
    ): ApexResult<List<RemoteMessage>> = withContext(Dispatchers.IO) {
        executeImap(account, credentials) { session ->
            session.command("SELECT \"${escapeImap(folderPath)}\"")
            val escaped = escapeImap(query)
            val lines = session.command("UID SEARCH TEXT \"$escaped\"")
            val uids = lines
                .filter { it.startsWith("* SEARCH", true) }
                .flatMap { it.removePrefix("* SEARCH").trim().split(Regex("\\s+")) }
                .mapNotNull { it.toLongOrNull() }
                .takeLast(limit.coerceIn(1, 30))

            val results = mutableListOf<RemoteMessage>()
            for (uid in uids) {
                val fetched = session.fetchRawMessage(uid) ?: continue
                val parsed = MimeParser.parse(fetched.rawMime)
                results += RemoteMessage(
                    remoteUid = uid,
                    uidValidity = 0L,
                    providerMessageId = "$folderPath:0:$uid",
                    rfcMessageId = parsed.messageId ?: "imap_search_$uid",
                    senderName = parsed.fromName,
                    senderEmail = parsed.fromEmail,
                    replyTo = parsed.replyTo,
                    toList = parsed.toList,
                    ccList = parsed.ccList,
                    subject = parsed.subject,
                    preview = parsed.plainBody.take(160),
                    plainBody = parsed.plainBody,
                    htmlBody = parsed.htmlBody,
                    rawHeaders = parsed.rawHeaders,
                    sentAt = fetched.internalDateMillis,
                    receivedAt = fetched.internalDateMillis,
                    sizeBytes = fetched.rawMime.length.toLong(),
                    isRead = fetched.flags.any { it.equals("\\Seen", true) },
                    isStarred = fetched.flags.any { it.equals("\\Flagged", true) }
                )
            }
            ApexResult.Success(results)
        }
    }

    private fun <T> executeImap(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        block: (ImapSession) -> ApexResult<T>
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
                    verifyHostname(this, account.incomingHost)
                }
            } else {
                Socket().apply {
                    connect(InetSocketAddress(account.incomingHost, account.incomingPort), timeoutMs)
                    soTimeout = timeoutMs
                }
            }

            var session = ImapSession(socket)
            session.readLine() // initial * OK banner

            val capLines = session.command("CAPABILITY")
            val caps = parseCapabilities(capLines)

            if (security == SecurityTransport.STARTTLS) {
                if (caps.none { it.equals("STARTTLS", true) }) {
                    return ApexResult.Error(
                        "IMAP server does not support STARTTLS. Refusing unencrypted login.",
                        ErrorCode.SSL_ERROR
                    )
                }
                session.command("STARTTLS")
                val upgraded = (sslFactory.createSocket(socket, account.incomingHost, account.incomingPort, true) as SSLSocket).apply {
                    soTimeout = timeoutMs
                    startHandshake()
                    verifyHostname(this, account.incomingHost)
                }
                socket = upgraded
                session = ImapSession(upgraded)
            }

            val authMethod = runCatching { AuthMethod.valueOf(account.authMethod) }.getOrDefault(AuthMethod.PASSWORD)
            val user = account.incomingUsername.ifBlank { credentials.username }
            if ((authMethod == AuthMethod.OAUTH2_PKCE || authMethod == AuthMethod.XOAUTH2) && !credentials.accessToken.isNullOrBlank()) {
                val sasl = "user=$user\u0001auth=Bearer ${credentials.accessToken}\u0001\u0001"
                val b64 = Base64.encodeToString(sasl.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
                val authResp = session.command("AUTHENTICATE XOAUTH2 $b64")
                if (!authResp.lastOrNull().orEmpty().contains(" OK", ignoreCase = true)) {
                    return ApexResult.Error("IMAP XOAUTH2 rejected. Token may be expired.", ErrorCode.TOKEN_EXPIRED)
                }
            } else {
                val pass = credentials.password
                    ?: return ApexResult.Error("Incoming password missing.", ErrorCode.INVALID_CREDENTIALS)
                val loginResp = session.command("LOGIN \"${escapeImap(user)}\" \"${escapeImap(pass)}\"")
                if (!loginResp.lastOrNull().orEmpty().contains(" OK", ignoreCase = true)) {
                    return ApexResult.Error("IMAP authentication failed. Verify email and app password.", ErrorCode.INVALID_CREDENTIALS)
                }
            }

            session.serverCapabilities = parseCapabilities(session.command("CAPABILITY"))
            val result = block(session)
            runCatching { session.command("LOGOUT") }
            result
        } catch (e: UnknownHostException) {
            ApexResult.Error("Cannot resolve IMAP host '${account.incomingHost}'.", ErrorCode.DNS_FAILURE, e)
        } catch (e: SSLHandshakeException) {
            ApexResult.Error("TLS certificate check failed for '${account.incomingHost}'.", ErrorCode.SSL_ERROR, e)
        } catch (e: SocketTimeoutException) {
            ApexResult.Error("IMAP connection timed out (${account.incomingHost}:${account.incomingPort}).", ErrorCode.TIMEOUT, e)
        } catch (e: Exception) {
            ApexResult.Error(LogRedactor.redact(e.message ?: "IMAP error"), ErrorCode.NETWORK_INTERRUPTED, e)
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun verifyHostname(sslSocket: SSLSocket, expectedHost: String) {
        if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(expectedHost, sslSocket.session)) {
            throw SSLHandshakeException("TLS certificate hostname mismatch for $expectedHost")
        }
    }

    private fun parseCapabilities(lines: List<String>): List<String> =
        lines.filter { it.contains("CAPABILITY", ignoreCase = true) }
            .flatMap { it.substringAfter("CAPABILITY", "").trim().split(Regex("\\s+")) }
            .filter { it.isNotBlank() && !it.startsWith("A0") }

    private fun parseListLine(line: String): RemoteFolder? {
        val attrs = Regex("\\(([^)]*)\\)").find(line)?.groupValues?.get(1).orEmpty()
        if (attrs.contains("\\Noselect", ignoreCase = true)) return null
        val afterAttrs = line.substringAfter(")").trim()
        val path = afterAttrs.substringAfter(" ").trim().trim('"')
        if (path.isBlank()) return null

        val lowerAttrs = attrs.lowercase(Locale.ROOT)
        val lowerPath = path.lowercase(Locale.ROOT)
        val specialUse = when {
            lowerPath == "inbox" -> FolderSpecialUse.INBOX
            lowerAttrs.contains("\\sent") || lowerPath.contains("sent") -> FolderSpecialUse.SENT
            lowerAttrs.contains("\\drafts") || lowerPath.contains("draft") -> FolderSpecialUse.DRAFTS
            lowerAttrs.contains("\\trash") || lowerPath.contains("trash") || lowerPath.contains("deleted") -> FolderSpecialUse.TRASH
            lowerAttrs.contains("\\junk") || lowerPath.contains("spam") || lowerPath.contains("junk") -> FolderSpecialUse.JUNK
            lowerAttrs.contains("\\archive") || lowerPath.contains("archive") -> FolderSpecialUse.ARCHIVE
            lowerAttrs.contains("\\flagged") || lowerPath.contains("starred") -> FolderSpecialUse.STARRED
            lowerAttrs.contains("\\all") -> FolderSpecialUse.ALL_MAIL
            else -> FolderSpecialUse.CUSTOM
        }
        val displayName = path.substringAfterLast('/').substringAfterLast('.')
        val parentPath = if (path.contains('/')) path.substringBeforeLast('/') else null
        return RemoteFolder(
            displayName = displayName.ifBlank { path },
            remotePath = path,
            parentPath = parentPath,
            specialUse = specialUse
        )
    }

    private fun escapeImap(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    private data class FetchedRawMessage(
        val flags: List<String>,
        val internalDateMillis: Long,
        val rawMime: String
    )

    private class ImapSession(socket: Socket) {
        private val input = BufferedInputStream(socket.getInputStream())
        private val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))
        private var tagCounter = 1
        var serverCapabilities: List<String> = emptyList()

        fun readLine(): String? {
            val sb = StringBuilder()
            while (true) {
                val b = input.read()
                if (b == -1) return if (sb.isEmpty()) null else sb.toString()
                if (b == '\n'.code) break
                if (b != '\r'.code) sb.append(b.toChar())
            }
            return sb.toString()
        }

        private fun readBytesExact(count: Int): ByteArray {
            val buffer = ByteArray(count)
            var offset = 0
            while (offset < count) {
                val read = input.read(buffer, offset, count - offset)
                if (read <= 0) break
                offset += read
            }
            return buffer.copyOf(offset)
        }

        fun command(cmd: String): List<String> {
            val tag = "A%04d".format(Locale.US, tagCounter++)
            writer.write("$tag $cmd\r\n")
            writer.flush()
            val lines = mutableListOf<String>()
            while (true) {
                val line = readLine() ?: break
                lines += line
                if (line.startsWith("$tag ")) break
            }
            return lines
        }

        fun fetchRawMessage(uid: Long): FetchedRawMessage? {
            val tag = "A%04d".format(Locale.US, tagCounter++)
            writer.write("$tag UID FETCH $uid (FLAGS BODY.PEEK[])\r\n")
            writer.flush()

            var flags = emptyList<String>()
            var mimeText = ""
            while (true) {
                val line = readLine() ?: break
                if (line.startsWith("$tag ")) break
                if (line.contains("FLAGS (", ignoreCase = true)) {
                    val fStr = Regex("FLAGS \\(([^)]*)\\)", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1).orEmpty()
                    flags = fStr.split(Regex("\\s+")).filter { it.isNotBlank() }
                }
                val literalSize = Regex("\\{(\\d+)\\}$").find(line)?.groupValues?.get(1)?.toIntOrNull()
                if (literalSize != null && literalSize in 1..(10 * 1024 * 1024)) {
                    val literalBytes = readBytesExact(literalSize)
                    mimeText = String(literalBytes, StandardCharsets.UTF_8)
                }
            }
            if (mimeText.isBlank()) return null
            return FetchedRawMessage(
                flags = flags,
                internalDateMillis = System.currentTimeMillis(),
                rawMime = mimeText
            )
        }

        fun appendMessage(folder: String, flags: String, mimeBytes: ByteArray) {
            val tag = "A%04d".format(Locale.US, tagCounter++)
            writer.write("$tag APPEND \"$folder\" $flags {${mimeBytes.size}}\r\n")
            writer.flush()
            val cont = readLine()
            if (cont?.startsWith("+") == true) {
                writer.write(String(mimeBytes, StandardCharsets.UTF_8))
                writer.write("\r\n")
                writer.flush()
                while (true) {
                    val line = readLine() ?: break
                    if (line.startsWith("$tag ")) break
                }
            }
        }
    }
}
