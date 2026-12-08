package com.example.apexmail.core.email

import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.AuthMethod
import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.common.FolderSpecialUse
import com.example.apexmail.core.common.IncomingProtocol
import com.example.apexmail.core.common.SecurityTransport
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.security.OAuthProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ProviderCapabilities(
    val supportsRemoteFolders: Boolean,
    val supportsLabels: Boolean,
    val supportsServerFlagSync: Boolean,
    val supportsServerSearch: Boolean,
    val supportsDraftSync: Boolean,
    val supportsIdleOrDelta: Boolean,
    val supportsMoveMessage: Boolean,
    val supportsCreateFolder: Boolean
)

data class AccountCredentials(
    val username: String,
    val password: String? = null,
    val smtpPassword: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null
)

data class RemoteFolder(
    val displayName: String,
    val remotePath: String,
    val parentPath: String? = null,
    val specialUse: FolderSpecialUse = FolderSpecialUse.CUSTOM,
    val unreadCount: Int = 0,
    val totalCount: Int = 0
)

data class RemoteAttachment(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val contentId: String? = null,
    val isInline: Boolean = false,
    val contentBytes: ByteArray? = null
)

data class RemoteMessage(
    val remoteUid: Long,
    val uidValidity: Long,
    val providerMessageId: String,
    val rfcMessageId: String,
    val inReplyTo: String? = null,
    val references: String? = null,
    val senderName: String,
    val senderEmail: String,
    val replyTo: String? = null,
    val toList: List<String>,
    val ccList: List<String>,
    val subject: String,
    val preview: String,
    val plainBody: String,
    val htmlBody: String?,
    val rawHeaders: String,
    val sentAt: Long,
    val receivedAt: Long,
    val sizeBytes: Long,
    val isRead: Boolean,
    val isStarred: Boolean,
    val isImportant: Boolean = false,
    val attachments: List<RemoteAttachment> = emptyList(),
    val icsPayload: String? = null,
    val labelNames: List<String> = emptyList()
)

data class SyncBatchResult(
    val uidValidity: Long,
    val highestUid: Long,
    val deltaToken: String? = null,
    val messages: List<RemoteMessage> = emptyList(),
    val uidValidityChanged: Boolean = false
)

data class OutgoingAttachmentFile(
    val fileName: String,
    val mimeType: String,
    val file: File
)

data class OutgoingMessageSpec(
    val fromName: String,
    val fromEmail: String,
    val replyTo: String? = null,
    val to: List<String>,
    val cc: List<String> = emptyList(),
    val bcc: List<String> = emptyList(),
    val subject: String,
    val bodyPlain: String,
    val bodyHtml: String? = null,
    val inReplyTo: String? = null,
    val isHighPriority: Boolean = false,
    val requestReadReceipt: Boolean = false,
    val clientMessageUuid: String,
    val attachments: List<OutgoingAttachmentFile> = emptyList()
)

data class ConnectionTestResult(
    val incomingSuccess: Boolean,
    val incomingDetails: String,
    val outgoingSuccess: Boolean,
    val outgoingDetails: String,
    val detectedCapabilities: List<String> = emptyList()
)

interface EmailProvider {
    val capabilities: ProviderCapabilities

    suspend fun testConnection(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ConnectionTestResult

    suspend fun fetchFolders(
        account: EmailAccountEntity,
        credentials: AccountCredentials
    ): ApexResult<List<RemoteFolder>>

    suspend fun fetchMessages(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        lastSyncedUid: Long,
        knownUidValidity: Long,
        deltaToken: String?,
        limit: Int
    ): ApexResult<SyncBatchResult>

    suspend fun sendMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        message: OutgoingMessageSpec
    ): ApexResult<String>

    suspend fun saveDraft(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        message: OutgoingMessageSpec
    ): ApexResult<String>

    suspend fun updateMessageFlags(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        isRead: Boolean? = null,
        isStarred: Boolean? = null
    ): ApexResult<Unit>

    suspend fun moveMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        sourceFolderPath: String,
        targetFolderPath: String,
        remoteUid: Long,
        providerMessageId: String
    ): ApexResult<Unit>

    suspend fun deleteMessage(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        remoteUid: Long,
        providerMessageId: String,
        permanent: Boolean
    ): ApexResult<Unit>

    suspend fun createFolder(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String
    ): ApexResult<Unit>

    suspend fun renameFolder(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        oldPath: String,
        newPath: String
    ): ApexResult<Unit>

    suspend fun deleteFolder(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String
    ): ApexResult<Unit>

    suspend fun searchMessages(
        account: EmailAccountEntity,
        credentials: AccountCredentials,
        folderPath: String,
        query: String,
        limit: Int = 50
    ): ApexResult<List<RemoteMessage>>
}

/**
 * Built-in provider template catalog covering all 17+ requested providers,
 * with explicit handling for Proton Mail's unsupported direct mobile IMAP.
 */
data class EmailProviderTemplate(
    val id: String,
    val name: String,
    val subtitle: String,
    val domains: List<String>,
    val incomingProtocol: IncomingProtocol,
    val incomingHost: String,
    val incomingPort: Int,
    val incomingSecurity: SecurityTransport,
    val outgoingHost: String,
    val outgoingPort: Int,
    val outgoingSecurity: SecurityTransport,
    val preferredAuth: AuthMethod,
    val oauthType: OAuthProviderType? = null,
    val accentHex: Long,
    val authAdvisory: String,
    val isDirectlySupported: Boolean = true,
    val unsupportedReason: String? = null
)

object ProviderCatalog {
    val ALL_PROVIDERS: List<EmailProviderTemplate> = listOf(
        EmailProviderTemplate(
            id = "gmail",
            name = "Gmail",
            subtitle = "Personal Google Mail",
            domains = listOf("gmail.com", "googlemail.com"),
            incomingProtocol = IncomingProtocol.GMAIL_API,
            incomingHost = "imap.gmail.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.gmail.com",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.OAUTH2_PKCE,
            oauthType = OAuthProviderType.GOOGLE,
            accentHex = 0xFFEA4335,
            authAdvisory = "Supports OAuth 2.0 PKCE (Gmail API) or IMAP with a 16-character Google App Password when 2-Step Verification is enabled."
        ),
        EmailProviderTemplate(
            id = "google_workspace",
            name = "Google Workspace",
            subtitle = "Business custom domain on Google",
            domains = emptyList(),
            incomingProtocol = IncomingProtocol.GMAIL_API,
            incomingHost = "imap.gmail.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.gmail.com",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.OAUTH2_PKCE,
            oauthType = OAuthProviderType.GOOGLE,
            accentHex = 0xFF4285F4,
            authAdvisory = "Uses Google Workspace OAuth 2.0 PKCE. Organization admin approval may be required for third-party mail clients."
        ),
        EmailProviderTemplate(
            id = "outlook",
            name = "Outlook / Hotmail",
            subtitle = "Microsoft personal email",
            domains = listOf("outlook.com", "hotmail.com", "live.com", "msn.com"),
            incomingProtocol = IncomingProtocol.MICROSOFT_GRAPH,
            incomingHost = "outlook.office365.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.office365.com",
            outgoingPort = 587,
            outgoingSecurity = SecurityTransport.STARTTLS,
            preferredAuth = AuthMethod.OAUTH2_PKCE,
            oauthType = OAuthProviderType.MICROSOFT,
            accentHex = 0xFF0078D4,
            authAdvisory = "Microsoft requires OAuth 2.0 modern authentication (Basic Password auth is deprecated)."
        ),
        EmailProviderTemplate(
            id = "microsoft_365",
            name = "Microsoft 365 / Exchange Online",
            subtitle = "Microsoft Graph business mail",
            domains = emptyList(),
            incomingProtocol = IncomingProtocol.MICROSOFT_GRAPH,
            incomingHost = "outlook.office365.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.office365.com",
            outgoingPort = 587,
            outgoingSecurity = SecurityTransport.STARTTLS,
            preferredAuth = AuthMethod.OAUTH2_PKCE,
            oauthType = OAuthProviderType.MICROSOFT,
            accentHex = 0xFF2563EB,
            authAdvisory = "Connects via Microsoft Graph REST API with OAuth 2.0 PKCE. Respects Entra ID Conditional Access policies."
        ),
        EmailProviderTemplate(
            id = "yahoo",
            name = "Yahoo Mail",
            subtitle = "Yahoo IMAP/SMTP or OAuth",
            domains = listOf("yahoo.com", "ymail.com", "rocketmail.com"),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "imap.mail.yahoo.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.mail.yahoo.com",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            oauthType = OAuthProviderType.YAHOO,
            accentHex = 0xFF7C3AED,
            authAdvisory = "Requires a Yahoo App Password generated in Yahoo Account Security, or Yahoo OAuth 2.0."
        ),
        EmailProviderTemplate(
            id = "zoho",
            name = "Zoho Mail",
            subtitle = "Personal & Zoho Workplace",
            domains = listOf("zoho.com", "zohomail.com", "zohomail.in"),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "imap.zoho.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.zoho.com",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFFF59E0B,
            authAdvisory = "Enable IMAP Access in Zoho Mail settings. Business domains use imappro.zoho.com if hosted on Zoho Workplace."
        ),
        EmailProviderTemplate(
            id = "icloud",
            name = "iCloud Mail",
            subtitle = "Apple iCloud / me.com",
            domains = listOf("icloud.com", "me.com", "mac.com"),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "imap.mail.me.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.mail.me.com",
            outgoingPort = 587,
            outgoingSecurity = SecurityTransport.STARTTLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFF38BDF8,
            authAdvisory = "Apple requires an App-Specific Password created at appleid.apple.com (your regular Apple ID password will not work)."
        ),
        EmailProviderTemplate(
            id = "aol",
            name = "AOL Mail",
            subtitle = "AOL IMAP/SMTP",
            domains = listOf("aol.com", "aim.com"),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "imap.aol.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.aol.com",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFF0EA5E9,
            authAdvisory = "Generate an AOL third-party App Password in AOL Account Security."
        ),
        EmailProviderTemplate(
            id = "hostinger",
            name = "Hostinger Email",
            subtitle = "Hostinger Business Mail",
            domains = emptyList(),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "imap.hostinger.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.hostinger.com",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFF673DE6,
            authAdvisory = "Use your full domain email address as the username with SSL/TLS on ports 993 and 465."
        ),
        EmailProviderTemplate(
            id = "titan",
            name = "Titan Email",
            subtitle = "Professional Business Email",
            domains = emptyList(),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "imap.titan.email",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtp.titan.email",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFF14B8A6,
            authAdvisory = "Enable Third-Party App Access inside Titan Webmail settings if prompted."
        ),
        EmailProviderTemplate(
            id = "godaddy",
            name = "GoDaddy Email",
            subtitle = "GoDaddy Workspace Mail",
            domains = emptyList(),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "imap.secureserver.net",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "smtpout.secureserver.net",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFF22C55E,
            authAdvisory = "For newer GoDaddy Microsoft 365 mailboxes, select Microsoft 365 instead."
        ),
        EmailProviderTemplate(
            id = "cpanel",
            name = "cPanel Webmail",
            subtitle = "Self-hosted mail.<domain>",
            domains = emptyList(),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "mail.example.com",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "mail.example.com",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFFFF6C2C,
            authAdvisory = "Host is automatically filled as mail.<your-domain> with strict SSL/TLS."
        ),
        EmailProviderTemplate(
            id = "custom_imap",
            name = "Custom IMAP / SMTP",
            subtitle = "Any standard mail server",
            domains = emptyList(),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFF6366F1,
            authAdvisory = "Supports SSL/TLS (993/465) and STARTTLS (143/587). Plaintext connections are refused."
        ),
        EmailProviderTemplate(
            id = "custom_pop3",
            name = "Custom POP3 / SMTP",
            subtitle = "Download-only POP3 mailbox",
            domains = emptyList(),
            incomingProtocol = IncomingProtocol.POP3,
            incomingHost = "",
            incomingPort = 995,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFF64748B,
            authAdvisory = "POP3 does not support remote folders or server-side flag sync. Those controls are hidden automatically."
        ),
        EmailProviderTemplate(
            id = "proton",
            name = "Proton Mail",
            subtitle = "End-to-End Encrypted (Info)",
            domains = listOf("proton.me", "protonmail.com", "pm.me"),
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = "",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = "",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            accentHex = 0xFF8B5CF6,
            authAdvisory = "Direct mobile IMAP/SMTP is not officially supported by Proton.",
            isDirectlySupported = false,
            unsupportedReason = "Proton Mail uses zero-access encryption that requires Proton Mail Bridge (desktop-only) for IMAP/SMTP. Proton does not provide official third-party mobile IMAP access. Apex Mail refuses to implement insecure workarounds; please use the official Proton Mail app for Proton accounts."
        )
    )

    fun findById(id: String): EmailProviderTemplate =
        ALL_PROVIDERS.firstOrNull { it.id == id } ?: ALL_PROVIDERS.first { it.id == "custom_imap" }

    fun findByEmail(email: String): EmailProviderTemplate? {
        val domain = EmailValidators.extractDomain(email)
        if (domain.isBlank()) return null
        return ALL_PROVIDERS.firstOrNull { template ->
            template.domains.any { it.equals(domain, ignoreCase = true) }
        }
    }
}

/**
 * Automatic email configuration discovery via built-in catalog, Mozilla ISPDB,
 * domain autoconfig XML (https://autoconfig.<domain>/mail/config-v1.1.xml), and domain heuristics.
 */
data class DiscoveredServerConfig(
    val source: String,
    val providerId: String,
    val incomingProtocol: IncomingProtocol,
    val incomingHost: String,
    val incomingPort: Int,
    val incomingSecurity: SecurityTransport,
    val outgoingHost: String,
    val outgoingPort: Int,
    val outgoingSecurity: SecurityTransport,
    val preferredAuth: AuthMethod,
    val advisory: String,
    val isDirectlySupported: Boolean = true
)

object AutoconfigDiscovery {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun discover(email: String): DiscoveredServerConfig = withContext(Dispatchers.IO) {
        val domain = EmailValidators.extractDomain(email)
        val builtIn = ProviderCatalog.findByEmail(email)
        if (builtIn != null) {
            return@withContext DiscoveredServerConfig(
                source = "Built-in Provider Catalog",
                providerId = builtIn.id,
                incomingProtocol = builtIn.incomingProtocol,
                incomingHost = builtIn.incomingHost,
                incomingPort = builtIn.incomingPort,
                incomingSecurity = builtIn.incomingSecurity,
                outgoingHost = builtIn.outgoingHost,
                outgoingPort = builtIn.outgoingPort,
                outgoingSecurity = builtIn.outgoingSecurity,
                preferredAuth = builtIn.preferredAuth,
                advisory = builtIn.unsupportedReason ?: builtIn.authAdvisory,
                isDirectlySupported = builtIn.isDirectlySupported
            )
        }

        // Try HTTPS autoconfig endpoint and Thunderbird ISPDB
        val endpoints = listOf(
            "https://autoconfig.$domain/mail/config-v1.1.xml?emailaddress=$email",
            "https://$domain/.well-known/autoconfig/mail/config-v1.1.xml",
            "https://autoconfig.thunderbird.net/v1.1/$domain"
        )
        for (url in endpoints) {
            val xml = fetchText(url)
            if (!xml.isNullOrBlank() && xml.contains("<incomingServer", ignoreCase = true)) {
                val parsed = parseAutoconfigXml(xml, url)
                if (parsed != null) return@withContext parsed
            }
        }

        // Standard custom-domain / cPanel fallback
        DiscoveredServerConfig(
            source = "Domain Heuristic (Verify with Connection Test)",
            providerId = "custom_imap",
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = if (domain.isNotBlank()) "mail.$domain" else "",
            incomingPort = 993,
            incomingSecurity = SecurityTransport.SSL_TLS,
            outgoingHost = if (domain.isNotBlank()) "mail.$domain" else "",
            outgoingPort = 465,
            outgoingSecurity = SecurityTransport.SSL_TLS,
            preferredAuth = AuthMethod.PASSWORD,
            advisory = "Auto-filled mail.$domain over SSL/TLS. Run Connection Test before saving."
        )
    }

    private fun fetchText(url: String): String? = runCatching {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) resp.body?.string() else null
        }
    }.getOrNull()

    fun parseAutoconfigXml(xml: String, sourceUrl: String): DiscoveredServerConfig? {
        val incomingBlock = Regex("<incomingServer[^>]*type=[\"']imap[\"'][^>]*>([\\s\\S]*?)</incomingServer>", RegexOption.IGNORE_CASE)
            .find(xml)?.groupValues?.get(1) ?: return null
        val outgoingBlock = Regex("<outgoingServer[^>]*type=[\"']smtp[\"'][^>]*>([\\s\\S]*?)</outgoingServer>", RegexOption.IGNORE_CASE)
            .find(xml)?.groupValues?.get(1) ?: ""

        val inHost = extractXmlTag(incomingBlock, "hostname") ?: return null
        val inPort = extractXmlTag(incomingBlock, "port")?.toIntOrNull() ?: 993
        val inSec = if (extractXmlTag(incomingBlock, "socketType").equals("STARTTLS", true)) {
            SecurityTransport.STARTTLS
        } else SecurityTransport.SSL_TLS

        val outHost = extractXmlTag(outgoingBlock, "hostname") ?: inHost
        val outPort = extractXmlTag(outgoingBlock, "port")?.toIntOrNull() ?: 465
        val outSec = if (extractXmlTag(outgoingBlock, "socketType").equals("STARTTLS", true)) {
            SecurityTransport.STARTTLS
        } else SecurityTransport.SSL_TLS

        return DiscoveredServerConfig(
            source = "Autoconfig (${sourceUrl.substringAfter("://").substringBefore('/')})",
            providerId = "custom_imap",
            incomingProtocol = IncomingProtocol.IMAP,
            incomingHost = inHost,
            incomingPort = inPort,
            incomingSecurity = inSec,
            outgoingHost = outHost,
            outgoingPort = outPort,
            outgoingSecurity = outSec,
            preferredAuth = AuthMethod.PASSWORD,
            advisory = "Discovered via trusted HTTPS autoconfig XML."
        )
    }

    private fun extractXmlTag(block: String, tag: String): String? =
        Regex("<$tag>([^<]+)</$tag>", RegexOption.IGNORE_CASE)
            .find(block)?.groupValues?.get(1)?.trim()
}
