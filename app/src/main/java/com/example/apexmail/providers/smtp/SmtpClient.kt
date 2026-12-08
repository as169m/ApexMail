package com.example.apexmail.providers.smtp

import android.util.Base64
import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.AuthMethod
import com.example.apexmail.core.common.ErrorCode
import com.example.apexmail.core.common.SecurityTransport
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.email.AccountCredentials
import com.example.apexmail.core.email.OutgoingMessageSpec
import com.example.apexmail.core.security.LogRedactor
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Native RFC 5321 SMTP client with strict TLS/STARTTLS certificate & hostname verification.
 * Supports AUTH PLAIN, AUTH LOGIN, AUTH XOAUTH2, MIME multipart/alternative + multipart/mixed,
 * priority headers, optional read receipts, and uncertain-delivery detection.
 */
class SmtpClient {

    suspend fun testConnection(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ApexResult<String> = withContext(Dispatchers.IO) {
        executeSession(account, credentials) { _, _, greeting ->
            ApexResult.Success("SMTP authenticated cleanly (${account.outgoingHost}:${account.outgoingPort}, $greeting)")
        }
    }

    suspend fun sendEmail(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        spec: OutgoingMessageSpec
    ): ApexResult<String> = withContext(Dispatchers.IO) {
        val messageId = "<${spec.clientMessageUuid}@${spec.fromEmail.substringAfter('@', "apexmail.local")}>"
        val mimePayload = buildMimeMessage(spec, messageId)

        executeSession(account, credentials) { reader, writer, _ ->
            sendCommand(writer, "MAIL FROM:<${spec.fromEmail}>")
            val mailResp = readResponse(reader)
            if (!mailResp.startsWith("250")) {
                return@executeSession ApexResult.Error("SMTP MAIL FROM rejected: $mailResp", ErrorCode.SMTP_REJECTED)
            }

            val allRecipients = (spec.to + spec.cc + spec.bcc).distinct()
            if (allRecipients.isEmpty()) {
                return@executeSession ApexResult.Error("No recipients specified.", ErrorCode.INVALID_CONFIG)
            }

            for (rcpt in allRecipients) {
                sendCommand(writer, "RCPT TO:<$rcpt>")
                val rcptResp = readResponse(reader)
                if (!rcptResp.startsWith("250") && !rcptResp.startsWith("251")) {
                    return@executeSession ApexResult.Error("Recipient rejected ($rcpt): $rcptResp", ErrorCode.SMTP_REJECTED)
                }
            }

            sendCommand(writer, "DATA")
            val dataResp = readResponse(reader)
            if (!dataResp.startsWith("354")) {
                return@executeSession ApexResult.Error("SMTP DATA refused: $dataResp", ErrorCode.SMTP_REJECTED)
            }

            // Dot-stuff lines beginning with '.' per RFC 5321 section 4.5.2
            mimePayload.lines().forEach { line ->
                val safeLine = if (line.startsWith(".")) ".$line" else line
                writer.write(safeLine)
                writer.write("\r\n")
            }
            writer.write(".\r\n")
            writer.flush()

            // If network drops here, delivery status is uncertain — inform user instead of blindly resending
            val finalResp = try {
                readResponse(reader)
            } catch (e: Exception) {
                return@executeSession ApexResult.Error(
                    "Connection dropped after transmitting message body. Delivery status is uncertain; check Sent folder before retrying.",
                    ErrorCode.SMTP_UNCERTAIN,
                    e
                )
            }

            if (finalResp.startsWith("250")) {
                ApexResult.Success(messageId)
            } else {
                ApexResult.Error("SMTP server rejected message: $finalResp", ErrorCode.SMTP_REJECTED)
            }
        }
    }

    private fun <T> executeSession(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        action: (BufferedReader, BufferedWriter, String) -> ApexResult<T>
    ): ApexResult<T> {
        val timeoutMs = (account.connectionTimeoutSec.coerceIn(5, 60)) * 1000
        val security = runCatching { SecurityTransport.valueOf(account.outgoingSecurity) }
            .getOrDefault(SecurityTransport.SSL_TLS)
        var socket: Socket? = null
        return try {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            socket = if (security == SecurityTransport.SSL_TLS) {
                (sslFactory.createSocket() as SSLSocket).apply {
                    connect(InetSocketAddress(account.outgoingHost, account.outgoingPort), timeoutMs)
                    soTimeout = timeoutMs
                    startHandshake()
                    verifyHostname(this, account.outgoingHost)
                }
            } else {
                Socket().apply {
                    connect(InetSocketAddress(account.outgoingHost, account.outgoingPort), timeoutMs)
                    soTimeout = timeoutMs
                }
            }

            var reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
            var writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))

            val greeting = readResponse(reader)
            if (!greeting.startsWith("220")) {
                return ApexResult.Error("Unexpected SMTP greeting: $greeting", ErrorCode.INVALID_CONFIG)
            }

            sendCommand(writer, "EHLO apexmail.local")
            var ehlo = readResponse(reader)
            if (!ehlo.startsWith("250")) {
                return ApexResult.Error("SMTP EHLO failed: $ehlo", ErrorCode.INVALID_CONFIG)
            }

            if (security == SecurityTransport.STARTTLS) {
                if (!ehlo.contains("STARTTLS", ignoreCase = true)) {
                    // Never silently downgrade encrypted connections to plaintext
                    return ApexResult.Error(
                        "Server does not advertise STARTTLS. Apex Mail refuses to send credentials over an unencrypted connection.",
                        ErrorCode.SSL_ERROR
                    )
                }
                sendCommand(writer, "STARTTLS")
                val tlsResp = readResponse(reader)
                if (!tlsResp.startsWith("220")) {
                    return ApexResult.Error("SMTP STARTTLS rejected: $tlsResp", ErrorCode.SSL_ERROR)
                }
                val upgraded = (sslFactory.createSocket(socket, account.outgoingHost, account.outgoingPort, true) as SSLSocket).apply {
                    soTimeout = timeoutMs
                    startHandshake()
                    verifyHostname(this, account.outgoingHost)
                }
                socket = upgraded
                reader = BufferedReader(InputStreamReader(upgraded.getInputStream(), StandardCharsets.UTF_8))
                writer = BufferedWriter(OutputStreamWriter(upgraded.getOutputStream(), StandardCharsets.UTF_8))

                sendCommand(writer, "EHLO apexmail.local")
                ehlo = readResponse(reader)
            }

            val authResult = authenticate(account, credentials, reader, writer)
            if (authResult is ApexResult.Error) return authResult

            val result = action(reader, writer, greeting.take(80))
            runCatching {
                sendCommand(writer, "QUIT")
                readResponse(reader)
            }
            result
        } catch (e: UnknownHostException) {
            ApexResult.Error("Cannot resolve SMTP host '${account.outgoingHost}'. Check hostname or DNS.", ErrorCode.DNS_FAILURE, e)
        } catch (e: SSLHandshakeException) {
            ApexResult.Error("TLS certificate verification failed for '${account.outgoingHost}'.", ErrorCode.SSL_ERROR, e)
        } catch (e: SocketTimeoutException) {
            ApexResult.Error("SMTP connection timed out (${account.outgoingHost}:${account.outgoingPort}).", ErrorCode.TIMEOUT, e)
        } catch (e: Exception) {
            ApexResult.Error(LogRedactor.redact(e.message ?: "SMTP connection error"), ErrorCode.NETWORK_INTERRUPTED, e)
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun authenticate(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        reader: BufferedReader,
        writer: BufferedWriter
    ): ApexResult<Unit> {
        val authMethod = runCatching { AuthMethod.valueOf(account.authMethod) }.getOrDefault(AuthMethod.PASSWORD)
        val user = account.outgoingUsername.ifBlank { credentials.username }

        if ((authMethod == AuthMethod.OAUTH2_PKCE || authMethod == AuthMethod.XOAUTH2) && !credentials.accessToken.isNullOrBlank()) {
            val raw = "user=$user\u0001auth=Bearer ${credentials.accessToken}\u0001\u0001"
            val b64 = Base64.encodeToString(raw.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            sendCommand(writer, "AUTH XOAUTH2 $b64")
            val resp = readResponse(reader)
            return if (resp.startsWith("235")) {
                ApexResult.Success(Unit)
            } else {
                ApexResult.Error("SMTP XOAUTH2 failed: ${LogRedactor.redact(resp)}", ErrorCode.TOKEN_EXPIRED)
            }
        }

        val pass = if (account.useIncomingForSmtp) credentials.password else (credentials.smtpPassword ?: credentials.password)
        if (pass.isNullOrEmpty()) {
            return ApexResult.Error("SMTP password is missing. Re-enter credentials.", ErrorCode.INVALID_CREDENTIALS)
        }

        val plainPayload = "\u0000$user\u0000$pass"
        val encoded = Base64.encodeToString(plainPayload.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        sendCommand(writer, "AUTH PLAIN $encoded")
        val resp = readResponse(reader)
        if (resp.startsWith("235")) return ApexResult.Success(Unit)

        // Fallback to AUTH LOGIN
        sendCommand(writer, "AUTH LOGIN")
        val loginPrompt = readResponse(reader)
        if (loginPrompt.startsWith("334")) {
            sendCommand(writer, Base64.encodeToString(user.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP))
            val passPrompt = readResponse(reader)
            if (passPrompt.startsWith("334")) {
                sendCommand(writer, Base64.encodeToString(pass.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP))
                val finalAuth = readResponse(reader)
                if (finalAuth.startsWith("235")) return ApexResult.Success(Unit)
            }
        }
        return ApexResult.Error("SMTP authentication rejected. Verify username/app password.", ErrorCode.INVALID_CREDENTIALS)
    }

    private fun verifyHostname(sslSocket: SSLSocket, expectedHost: String) {
        val verified = HttpsURLConnection.getDefaultHostnameVerifier().verify(expectedHost, sslSocket.session)
        if (!verified) {
            throw SSLHandshakeException("Server TLS certificate does not match host '$expectedHost'")
        }
    }

    private fun sendCommand(writer: BufferedWriter, cmd: String) {
        writer.write(cmd)
        writer.write("\r\n")
        writer.flush()
    }

    private fun readResponse(reader: BufferedReader): String {
        val sb = StringBuilder()
        while (true) {
            val line = reader.readLine() ?: break
            sb.appendLine(line)
            if (line.length >= 4 && line[3] == ' ') break
            if (line.length < 4) break
        }
        return sb.toString().trim()
    }

    fun buildMimeMessage(spec: OutgoingMessageSpec, messageId: String): String {
        val dateStr = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(Date())
        val mixedBoundary = "apex_mixed_${UUID.randomUUID().toString().replace("-", "")}"
        val altBoundary = "apex_alt_${UUID.randomUUID().toString().replace("-", "")}"

        return buildString {
            appendLine("From: \"${spec.fromName.replace("\"", "")}\" <${spec.fromEmail}>")
            appendLine("To: ${spec.to.joinToString(", ")}")
            if (spec.cc.isNotEmpty()) appendLine("Cc: ${spec.cc.joinToString(", ")}")
            if (!spec.replyTo.isNullOrBlank()) appendLine("Reply-To: ${spec.replyTo}")
            appendLine("Subject: ${spec.subject.replace("\r", "").replace("\n", " ")}")
            appendLine("Date: $dateStr")
            appendLine("Message-ID: $messageId")
            if (!spec.inReplyTo.isNullOrBlank()) {
                appendLine("In-Reply-To: <${spec.inReplyTo.trim('<', '>')}>")
                appendLine("References: <${spec.inReplyTo.trim('<', '>')}>")
            }
            if (spec.isHighPriority) {
                appendLine("X-Priority: 1 (Highest)")
                appendLine("Importance: High")
            }
            if (spec.requestReadReceipt) {
                appendLine("Disposition-Notification-To: <${spec.fromEmail}>")
            }
            appendLine("X-Mailer: Apex Mail Android")
            appendLine("MIME-Version: 1.0")

            if (spec.attachments.isNotEmpty()) {
                appendLine("Content-Type: multipart/mixed; boundary=\"$mixedBoundary\"")
                appendLine()
                appendLine("--$mixedBoundary")
                appendBodyPart(spec, altBoundary)
                spec.attachments.forEach { att ->
                    if (att.file.exists()) {
                        appendLine("--$mixedBoundary")
                        appendLine("Content-Type: ${att.mimeType}; name=\"${att.fileName}\"")
                        appendLine("Content-Transfer-Encoding: base64")
                        appendLine("Content-Disposition: attachment; filename=\"${att.fileName}\"")
                        appendLine()
                        val b64 = Base64.encodeToString(att.file.readBytes(), Base64.CRLF)
                        appendLine(b64)
                    }
                }
                appendLine("--$mixedBoundary--")
            } else {
                appendBodyPart(spec, altBoundary)
            }
        }
    }

    private fun StringBuilder.appendBodyPart(spec: OutgoingMessageSpec, altBoundary: String) {
        if (!spec.bodyHtml.isNullOrBlank()) {
            appendLine("Content-Type: multipart/alternative; boundary=\"$altBoundary\"")
            appendLine()
            appendLine("--$altBoundary")
            appendLine("Content-Type: text/plain; charset=UTF-8")
            appendLine("Content-Transfer-Encoding: base64")
            appendLine()
            appendLine(Base64.encodeToString(spec.bodyPlain.toByteArray(StandardCharsets.UTF_8), Base64.CRLF))
            appendLine("--$altBoundary")
            appendLine("Content-Type: text/html; charset=UTF-8")
            appendLine("Content-Transfer-Encoding: base64")
            appendLine()
            appendLine(Base64.encodeToString(spec.bodyHtml.toByteArray(StandardCharsets.UTF_8), Base64.CRLF))
            appendLine("--$altBoundary--")
        } else {
            appendLine("Content-Type: text/plain; charset=UTF-8")
            appendLine("Content-Transfer-Encoding: base64")
            appendLine()
            appendLine(Base64.encodeToString(spec.bodyPlain.toByteArray(StandardCharsets.UTF_8), Base64.CRLF))
        }
    }
}
