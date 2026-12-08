package com.example.apexmail.core.common

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.regex.Pattern

/**
 * Hardened HTML sanitizer for rendering untrusted email bodies in a locked-down WebView.
 * Removes scripts, frames, forms, inline JS handlers, unsafe URI schemes, and optionally
 * blocks remote tracking pixels / external images.
 */
object HtmlSanitizer {
    private val SCRIPT_STYLE_DANGEROUS_TAGS = Regex(
        "<(script|iframe|frame|frameset|object|embed|applet|meta|base|form|input|button|textarea|select)[^>]*>[\\s\\S]*?</\\1>",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val SELF_CLOSING_DANGEROUS = Regex(
        "<(script|iframe|frame|object|embed|applet|meta|base|link|input)[^>]*/?>",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val EVENT_HANDLERS = Regex(
        "\\son[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val UNSAFE_SCHEMES = Regex(
        "(href|src|action)\\s*=\\s*([\"']?)\\s*(javascript|vbscript|file|data:text/html)[^\"'\\s>]*\\2",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val REMOTE_IMG_SRC = Regex(
        "<img([^>]*?)\\ssrc\\s*=\\s*([\"'])(https?://[^\"']+)\\2([^>]*)>",
        setOf(RegexOption.IGNORE_CASE)
    )

    fun sanitize(rawHtml: String, blockRemoteImages: Boolean): SanitizedHtmlResult {
        var html = rawHtml
        html = SCRIPT_STYLE_DANGEROUS_TAGS.replace(html, "")
        html = SELF_CLOSING_DANGEROUS.replace(html, "")
        html = EVENT_HANDLERS.replace(html, "")
        html = UNSAFE_SCHEMES.replace(html, "$1=\"#blocked\"")

        var blockedImageCount = 0
        if (blockRemoteImages) {
            html = REMOTE_IMG_SRC.replace(html) { match ->
                blockedImageCount++
                val before = match.groupValues[1]
                val after = match.groupValues[4]
                "<span class=\"apex-blocked-img\" $before $after>[Remote image blocked for privacy]</span>"
            }
        }
        return SanitizedHtmlResult(
            sanitizedHtml = wrapWithSafeShell(html),
            blockedRemoteImages = blockedImageCount
        )
    }

    fun stripHtmlToPlainText(html: String): String {
        return html
            .replace(SCRIPT_STYLE_DANGEROUS_TAGS, " ")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun wrapWithSafeShell(bodyHtml: String): String {
        return """
            <!DOCTYPE html>
            <html>
            <head>
            <meta charset="utf-8" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0" />
            <meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src https: cid: data:; style-src 'unsafe-inline';" />
            <style>
              body { font-family: -apple-system, Roboto, sans-serif; line-height: 1.55; margin: 0; padding: 12px; word-wrap: break-word; overflow-wrap: anywhere; }
              img { max-width: 100%; height: auto; }
              a { color: #2563EB; }
              pre, code { white-space: pre-wrap; font-family: monospace; }
              blockquote { border-left: 3px solid #64748B; margin: 8px 0; padding-left: 12px; opacity: 0.85; }
              .apex-blocked-img { display: inline-block; padding: 4px 8px; border-radius: 6px; border: 1px dashed #64748B; font-size: 12px; color: #94A3B8; }
            </style>
            </head>
            <body>$bodyHtml</body>
            </html>
        """.trimIndent()
    }
}

data class SanitizedHtmlResult(
    val sanitizedHtml: String,
    val blockedRemoteImages: Int
)

/**
 * Advisory security inspector for authentication results (SPF/DKIM/DMARC),
 * reply-to domain mismatch, spoofing indicators, and deceptive links.
 */
data class MessageSecurityReport(
    val spfResult: String,
    val dkimResult: String,
    val dmarcResult: String,
    val warnings: List<String>,
    val riskLevel: SecurityRiskLevel
)

enum class SecurityRiskLevel { SAFE, ADVISORY, HIGH_CAUTION }

object SecurityInspector {
    private val HREF_PATTERN = Regex(
        "<a[^>]*href=[\"'](https?://[^\"']+)[\"'][^>]*>([^<]+)</a>",
        RegexOption.IGNORE_CASE
    )

    fun inspect(
        senderName: String,
        senderEmail: String,
        replyTo: String?,
        rawHeaders: String,
        bodyHtml: String?
    ): MessageSecurityReport {
        val warnings = mutableListOf<String>()
        val lowerHeaders = rawHeaders.lowercase(Locale.ROOT)
        val spf = extractAuthResult(lowerHeaders, "spf")
        val dkim = extractAuthResult(lowerHeaders, "dkim")
        val dmarc = extractAuthResult(lowerHeaders, "dmarc")

        if (spf == "fail" || spf == "softfail") {
            warnings += "SPF check reported '$spf' (sender server may not be authorized)."
        }
        if (dkim == "fail") {
            warnings += "DKIM signature verification failed."
        }
        if (dmarc == "fail") {
            warnings += "DMARC alignment check failed."
        }

        val senderDomain = EmailValidators.extractDomain(senderEmail)
        if (!replyTo.isNullOrBlank()) {
            val replyDomain = EmailValidators.extractDomain(replyTo)
            if (replyDomain.isNotEmpty() && senderDomain.isNotEmpty() && replyDomain != senderDomain) {
                warnings += "Reply-To domain ($replyDomain) differs from sender domain ($senderDomain)."
            }
        }

        // Check if display name contains a different email address (impersonation heuristic)
        if (senderName.contains("@")) {
            val nameDomain = EmailValidators.extractDomain(senderName)
            if (nameDomain.isNotEmpty() && nameDomain != senderDomain) {
                warnings += "Display name references a different email domain ($nameDomain) than the actual sender."
            }
        }

        // Check for mismatched hyperlink display URL vs actual href
        if (!bodyHtml.isNullOrBlank()) {
            HREF_PATTERN.findAll(bodyHtml).take(20).forEach { match ->
                val actualUrl = match.groupValues[1].lowercase(Locale.ROOT)
                val visibleText = match.groupValues[2].trim().lowercase(Locale.ROOT)
                if (visibleText.startsWith("http://") || visibleText.startsWith("https://")) {
                    val actualHost = actualUrl.substringAfter("://").substringBefore('/')
                    val visibleHost = visibleText.substringAfter("://").substringBefore('/')
                    if (actualHost.isNotEmpty() && visibleHost.isNotEmpty() && actualHost != visibleHost) {
                        warnings += "Link text displays '$visibleHost' but points to '$actualHost'."
                    }
                }
            }
        }

        val risk = when {
            spf == "fail" || dkim == "fail" || dmarc == "fail" || warnings.size >= 2 -> SecurityRiskLevel.HIGH_CAUTION
            warnings.isNotEmpty() -> SecurityRiskLevel.ADVISORY
            else -> SecurityRiskLevel.SAFE
        }
        return MessageSecurityReport(
            spfResult = spf,
            dkimResult = dkim,
            dmarcResult = dmarc,
            warnings = warnings.distinct(),
            riskLevel = risk
        )
    }

    private fun extractAuthResult(lowerHeaders: String, mechanism: String): String {
        val match = Regex("$mechanism=(pass|fail|softfail|neutral|none|temperror|permerror)")
            .find(lowerHeaders)
        return match?.groupValues?.get(1) ?: "unverified"
    }
}

/**
 * Local on-device keyword & header classifier across all 17 configurable categories.
 * Never transmits email content off-device.
 */
object SmartCategorizer {
    fun classify(
        senderEmail: String,
        subject: String,
        bodyPreview: String,
        rawHeaders: String = "",
        isBusinessAccount: Boolean = false
    ): SmartCategory {
        val text = "${senderEmail.lowercase(Locale.ROOT)} ${subject.lowercase(Locale.ROOT)} ${bodyPreview.lowercase(Locale.ROOT)}"
        val headers = rawHeaders.lowercase(Locale.ROOT)

        return when {
            containsAny(text, "one-time password", "verification code", "otp", "2fa code", "passcode", "security code") ->
                SmartCategory.OTP
            containsAny(text, "security alert", "new sign-in", "unusual activity", "password changed", "login attempt", "unauthorized") ->
                SmartCategory.SECURITY_ALERTS
            containsAny(text, "invoice #", "invoice no", "tax invoice", "proforma invoice", "attached invoice") ->
                SmartCategory.INVOICES
            containsAny(text, "receipt for", "payment receipt", "your receipt", "order receipt") ->
                SmartCategory.RECEIPTS
            containsAny(text, "bank statement", "account balance", "wire transfer", "credit card", "debit alert", "bank") ->
                SmartCategory.BANKING
            containsAny(text, "electricity bill", "utility bill", "monthly bill", "bill due", "statement due", "autopay") ->
                SmartCategory.BILLS
            containsAny(text, "portfolio", "dividend", "tax return", "payroll", "expense report", "accounting") ->
                SmartCategory.FINANCE
            containsAny(text, "order confirmed", "shipped", "tracking number", "out for delivery", "package delivered") ->
                SmartCategory.ORDERS
            containsAny(text, "boarding pass", "flight confirmation", "hotel reservation", "itinerary", "check-in") ->
                SmartCategory.TRAVEL
            headers.contains("list-unsubscribe") && containsAny(text, "digest", "newsletter", "weekly edition", "issue #") ->
                SmartCategory.NEWSLETTERS
            containsAny(text, "% off", "limited offer", "flash sale", "promo code", "discount", "black friday", "deal") ->
                SmartCategory.PROMOTIONS
            containsAny(text, "linkedin", "twitter", "facebook", "instagram", "mentioned you", "new follower", "commented on") ->
                SmartCategory.SOCIAL
            headers.contains("list-unsubscribe") || containsAny(text, "notification", "status update", "changelog", "release notes") ->
                SmartCategory.UPDATES
            containsAny(text, "proposal", "quotation", "contract", "client", "retainer", "meeting agenda", "deliverable") ->
                SmartCategory.BUSINESS
            containsAny(text, "standup", "sprint", "pull request", "jira", "timesheet", "hr ", "leave request") ->
                SmartCategory.WORK
            isBusinessAccount -> SmartCategory.BUSINESS
            else -> SmartCategory.PRIMARY
        }
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }
}

/**
 * Advanced search query parser supporting Gmail/IMAP-style operators:
 * from:, to:, subject:, has:attachment, is:unread, is:starred, before:, after:, filename:, account:, larger:
 */
data class ParsedSearchQuery(
    val freeText: String = "",
    val from: String? = null,
    val to: String? = null,
    val subject: String? = null,
    val hasAttachment: Boolean? = null,
    val isUnread: Boolean? = null,
    val isStarred: Boolean? = null,
    val beforeMillis: Long? = null,
    val afterMillis: Long? = null,
    val filename: String? = null,
    val accountQuery: String? = null,
    val largerThanBytes: Long? = null
)

object SearchQueryParser {
    private val TOKEN_REGEX = Regex("([a-z]+:(?:\"[^\"]+\"|\\S+)|\"[^\"]+\"|\\S+)", RegexOption.IGNORE_CASE)

    fun parse(raw: String): ParsedSearchQuery {
        var from: String? = null
        var to: String? = null
        var subject: String? = null
        var hasAttachment: Boolean? = null
        var isUnread: Boolean? = null
        var isStarred: Boolean? = null
        var beforeMillis: Long? = null
        var afterMillis: Long? = null
        var filename: String? = null
        var accountQuery: String? = null
        var largerBytes: Long? = null
        val freeTokens = mutableListOf<String>()

        TOKEN_REGEX.findAll(raw.trim()).forEach { match ->
            val token = match.value
            val colonIdx = token.indexOf(':')
            if (colonIdx > 0) {
                val key = token.substring(0, colonIdx).lowercase(Locale.ROOT)
                val value = token.substring(colonIdx + 1).trim('"')
                when (key) {
                    "from" -> from = value
                    "to" -> to = value
                    "subject" -> subject = value
                    "has" -> if (value.equals("attachment", ignoreCase = true)) hasAttachment = true
                    "is" -> when (value.lowercase(Locale.ROOT)) {
                        "unread" -> isUnread = true
                        "read" -> isUnread = false
                        "starred" -> isStarred = true
                    }
                    "before" -> beforeMillis = parseDateToMillis(value)
                    "after" -> afterMillis = parseDateToMillis(value)
                    "filename" -> filename = value
                    "account" -> accountQuery = value
                    "larger" -> largerBytes = parseSizeToBytes(value)
                    else -> freeTokens += token.trim('"')
                }
            } else {
                freeTokens += token.trim('"')
            }
        }

        return ParsedSearchQuery(
            freeText = freeTokens.joinToString(" ").trim(),
            from = from,
            to = to,
            subject = subject,
            hasAttachment = hasAttachment,
            isUnread = isUnread,
            isStarred = isStarred,
            beforeMillis = beforeMillis,
            afterMillis = afterMillis,
            filename = filename,
            accountQuery = accountQuery,
            largerThanBytes = largerBytes
        )
    }

    private fun parseDateToMillis(value: String): Long? {
        val formats = listOf("yyyy-MM-dd", "yyyy/MM/dd")
        for (fmt in formats) {
            runCatching {
                return SimpleDateFormat(fmt, Locale.US).parse(value)?.time
            }
        }
        return null
    }

    private fun parseSizeToBytes(value: String): Long? {
        val clean = value.uppercase(Locale.ROOT)
        return when {
            clean.endsWith("MB") -> clean.removeSuffix("MB").toLongOrNull()?.times(1024L * 1024L)
            clean.endsWith("M") -> clean.removeSuffix("M").toLongOrNull()?.times(1024L * 1024L)
            clean.endsWith("KB") -> clean.removeSuffix("KB").toLongOrNull()?.times(1024L)
            clean.endsWith("K") -> clean.removeSuffix("K").toLongOrNull()?.times(1024L)
            else -> clean.toLongOrNull()
        }
    }
}

/**
 * Business template variable renderer supporting {{customer_name}}, {{company_name}},
 * {{sender_name}}, {{date}}, {{invoice_number}}, {{project_name}}, {{amount}}.
 */
object TemplateEngine {
    val SUPPORTED_VARIABLES = listOf(
        "customer_name",
        "company_name",
        "sender_name",
        "date",
        "invoice_number",
        "project_name",
        "amount"
    )

    fun render(templateText: String, values: Map<String, String>): String {
        var result = templateText
        values.forEach { (key, value) ->
            if (value.isNotBlank()) {
                result = result.replace("{{$key}}", value, ignoreCase = true)
            }
        }
        return result
    }
}

/**
 * Lightweight RFC 5545 ICS calendar invitation parser for meeting RSVP cards.
 */
data class ParsedIcsEvent(
    val uid: String,
    val summary: String,
    val description: String,
    val location: String,
    val organizer: String,
    val startMillis: Long,
    val endMillis: Long
)

object IcsParser {
    fun parse(icsContent: String): ParsedIcsEvent? {
        if (!icsContent.contains("BEGIN:VEVENT", ignoreCase = true)) return null
        val unfolded = icsContent.replace("\r\n ", "").replace("\n ", "")
        val lines = unfolded.lines()
        var uid = ""
        var summary = "Meeting Invitation"
        var description = ""
        var location = ""
        var organizer = ""
        var startMillis = System.currentTimeMillis()
        var endMillis = startMillis + 3600_000L

        for (line in lines) {
            when {
                line.startsWith("UID:", true) -> uid = line.substringAfter(':').trim()
                line.startsWith("SUMMARY", true) -> summary = line.substringAfter(':').trim()
                line.startsWith("DESCRIPTION", true) -> description = line.substringAfter(':').replace("\\n", "\n").trim()
                line.startsWith("LOCATION", true) -> location = line.substringAfter(':').trim()
                line.startsWith("ORGANIZER", true) -> organizer = line.substringAfter("mailto:", line.substringAfter(':')).trim()
                line.startsWith("DTSTART", true) -> parseIcsDate(line.substringAfter(':').trim())?.let { startMillis = it }
                line.startsWith("DTEND", true) -> parseIcsDate(line.substringAfter(':').trim())?.let { endMillis = it }
            }
        }
        return ParsedIcsEvent(
            uid = uid.ifBlank { "ics_${summary.hashCode()}" },
            summary = summary,
            description = description,
            location = location,
            organizer = organizer,
            startMillis = startMillis,
            endMillis = endMillis
        )
    }

    private fun parseIcsDate(raw: String): Long? {
        val clean = raw.replace("Z", "")
        val patterns = listOf("yyyyMMdd'T'HHmmss", "yyyyMMdd")
        for (p in patterns) {
            runCatching {
                return SimpleDateFormat(p, Locale.US).parse(clean)?.time
            }
        }
        return null
    }
}

/**
 * vCard 3.0 contact import / export codec.
 */
data class VcfContact(
    val fullName: String,
    val emails: List<String>,
    val phone: String = "",
    val company: String = "",
    val title: String = "",
    val notes: String = ""
)

object VcfCodec {
    fun exportContacts(contacts: List<VcfContact>): String = buildString {
        contacts.forEach { c ->
            appendLine("BEGIN:VCARD")
            appendLine("VERSION:3.0")
            appendLine("FN:${c.fullName}")
            if (c.company.isNotBlank()) appendLine("ORG:${c.company}")
            if (c.title.isNotBlank()) appendLine("TITLE:${c.title}")
            if (c.phone.isNotBlank()) appendLine("TEL;TYPE=CELL:${c.phone}")
            c.emails.forEach { email -> appendLine("EMAIL;TYPE=INTERNET:$email") }
            if (c.notes.isNotBlank()) appendLine("NOTE:${c.notes.replace("\n", "\\n")}")
            appendLine("END:VCARD")
        }
    }

    fun importContacts(vcfText: String): List<VcfContact> {
        val result = mutableListOf<VcfContact>()
        val cards = vcfText.split("BEGIN:VCARD", ignoreCase = true).drop(1)
        for (card in cards) {
            var name = ""
            var company = ""
            var title = ""
            var phone = ""
            var notes = ""
            val emails = mutableListOf<String>()
            card.lines().forEach { rawLine ->
                val line = rawLine.trim()
                when {
                    line.startsWith("FN:", true) -> name = line.substringAfter(':').trim()
                    line.startsWith("ORG:", true) -> company = line.substringAfter(':').trim().trimEnd(';')
                    line.startsWith("TITLE:", true) -> title = line.substringAfter(':').trim()
                    line.startsWith("TEL", true) -> phone = line.substringAfter(':').trim()
                    line.startsWith("EMAIL", true) -> {
                        val e = line.substringAfter(':').trim()
                        if (EmailValidators.isValidEmail(e)) emails += e
                    }
                    line.startsWith("NOTE:", true) -> notes = line.substringAfter(':').replace("\\n", "\n").trim()
                }
            }
            if (name.isNotBlank() || emails.isNotEmpty()) {
                result += VcfContact(
                    fullName = name.ifBlank { emails.firstOrNull().orEmpty() },
                    emails = emails.distinct(),
                    phone = phone,
                    company = company,
                    title = title,
                    notes = notes
                )
            }
        }
        return result
    }
}

/**
 * Memory-efficient RFC 5322 / MIME message parser supporting multipart/alternative,
 * multipart/mixed, Base64, Quoted-Printable, RFC 2047 encoded words, and attachments.
 */
data class ParsedMimeMessage(
    val headers: Map<String, String>,
    val rawHeaders: String,
    val subject: String,
    val fromName: String,
    val fromEmail: String,
    val toList: List<String>,
    val ccList: List<String>,
    val replyTo: String?,
    val messageId: String?,
    val inReplyTo: String?,
    val references: String?,
    val plainBody: String,
    val htmlBody: String?,
    val attachments: List<ParsedMimeAttachment>,
    val icsContent: String?
)

data class ParsedMimeAttachment(
    val fileName: String,
    val mimeType: String,
    val contentId: String?,
    val isInline: Boolean,
    val sizeBytes: Long,
    val bytes: ByteArray?
)

object MimeParser {
    private val RFC2047_REGEX = Regex("=\\?([^?]+)\\?([QBqb])\\?([^?]+)\\?=")

    fun parse(rawMessage: String): ParsedMimeMessage {
        val normalized = rawMessage.replace("\r\n", "\n")
        val splitIndex = normalized.indexOf("\n\n")
        val rawHeaderBlock = if (splitIndex >= 0) normalized.substring(0, splitIndex) else normalized
        val rawBodyBlock = if (splitIndex >= 0) normalized.substring(splitIndex + 2) else ""

        val headers = parseHeaders(rawHeaderBlock)
        val subject = decodeRfc2047(headers["subject"].orEmpty()).ifBlank { "(No Subject)" }
        val (fromName, fromEmail) = parseSender(decodeRfc2047(headers["from"].orEmpty()))
        val toList = parseRecipients(headers["to"].orEmpty())
        val ccList = parseRecipients(headers["cc"].orEmpty())
        val replyTo = headers["reply-to"]?.let { parseSender(it).second }?.takeIf { it.isNotBlank() }

        val contentType = headers["content-type"] ?: "text/plain; charset=utf-8"
        val encoding = headers["content-transfer-encoding"] ?: "7bit"

        val plainParts = mutableListOf<String>()
        val htmlParts = mutableListOf<String>()
        val attachments = mutableListOf<ParsedMimeAttachment>()
        var icsContent: String? = null

        extractPart(
            contentType = contentType,
            transferEncoding = encoding,
            disposition = headers["content-disposition"],
            contentId = headers["content-id"],
            body = rawBodyBlock,
            plainParts = plainParts,
            htmlParts = htmlParts,
            attachments = attachments,
            onIcs = { icsContent = it }
        )

        val htmlBody = htmlParts.joinToString("\n").takeIf { it.isNotBlank() }
        val plainBody = plainParts.joinToString("\n").ifBlank {
            htmlBody?.let { HtmlSanitizer.stripHtmlToPlainText(it) }.orEmpty()
        }

        return ParsedMimeMessage(
            headers = headers,
            rawHeaders = rawHeaderBlock,
            subject = subject,
            fromName = fromName,
            fromEmail = fromEmail,
            toList = toList,
            ccList = ccList,
            replyTo = replyTo,
            messageId = headers["message-id"]?.trim('<', '>', ' '),
            inReplyTo = headers["in-reply-to"]?.trim('<', '>', ' '),
            references = headers["references"],
            plainBody = plainBody,
            htmlBody = htmlBody,
            attachments = attachments,
            icsContent = icsContent
        )
    }

    private fun extractPart(
        contentType: String,
        transferEncoding: String,
        disposition: String?,
        contentId: String?,
        body: String,
        plainParts: MutableList<String>,
        htmlParts: MutableList<String>,
        attachments: MutableList<ParsedMimeAttachment>,
        onIcs: (String) -> Unit
    ) {
        val lowerCt = contentType.lowercase(Locale.ROOT)
        if (lowerCt.startsWith("multipart/")) {
            val boundary = extractParam(contentType, "boundary") ?: return
            val sections = body.split("--$boundary")
            for (section in sections.drop(1)) {
                val trimmed = section.trimStart('\r', '\n')
                if (trimmed.startsWith("--") || trimmed.isBlank()) continue
                val sep = trimmed.indexOf("\n\n")
                if (sep < 0) continue
                val partHeaders = parseHeaders(trimmed.substring(0, sep))
                val partBody = trimmed.substring(sep + 2).trimEnd('\n', '\r')
                extractPart(
                    contentType = partHeaders["content-type"] ?: "text/plain",
                    transferEncoding = partHeaders["content-transfer-encoding"] ?: "7bit",
                    disposition = partHeaders["content-disposition"],
                    contentId = partHeaders["content-id"],
                    body = partBody,
                    plainParts = plainParts,
                    htmlParts = htmlParts,
                    attachments = attachments,
                    onIcs = onIcs
                )
            }
            return
        }

        val isAttachment = disposition?.lowercase(Locale.ROOT)?.contains("attachment") == true
        val isInline = disposition?.lowercase(Locale.ROOT)?.contains("inline") == true && !lowerCt.startsWith("text/")
        val fileName = extractParam(disposition.orEmpty(), "filename")
            ?: extractParam(contentType, "name")

        if (isAttachment || isInline || (fileName != null && !lowerCt.startsWith("text/"))) {
            val decodedBytes = decodeBodyBytes(body, transferEncoding)
            attachments += ParsedMimeAttachment(
                fileName = decodeRfc2047(fileName ?: "attachment.bin"),
                mimeType = lowerCt.substringBefore(';').trim(),
                contentId = contentId?.trim('<', '>', ' '),
                isInline = isInline,
                sizeBytes = decodedBytes.size.toLong(),
                bytes = decodedBytes
            )
            if (lowerCt.contains("text/calendar")) {
                onIcs(String(decodedBytes, StandardCharsets.UTF_8))
            }
            return
        }

        val decodedText = decodeBodyText(body, transferEncoding)
        when {
            lowerCt.startsWith("text/calendar") -> onIcs(decodedText)
            lowerCt.startsWith("text/html") -> htmlParts += decodedText
            lowerCt.startsWith("text/plain") -> plainParts += decodedText
        }
    }

    fun parseHeaders(rawHeaderBlock: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var currentKey: String? = null
        rawHeaderBlock.lines().forEach { line ->
            if ((line.startsWith(" ") || line.startsWith("\t")) && currentKey != null) {
                result[currentKey!!] = (result[currentKey!!] ?: "") + " " + line.trim()
            } else {
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim().lowercase(Locale.ROOT)
                    val value = line.substring(idx + 1).trim()
                    currentKey = key
                    result[key] = if (result.containsKey(key)) "${result[key]}\n$value" else value
                }
            }
        }
        return result
    }

    fun decodeRfc2047(input: String): String {
        return RFC2047_REGEX.replace(input) { match ->
            val charsetName = match.groupValues[1]
            val encoding = match.groupValues[2].uppercase(Locale.ROOT)
            val payload = match.groupValues[3]
            runCatching {
                val bytes = when (encoding) {
                    "B" -> Base64.decode(payload, Base64.DEFAULT)
                    "Q" -> decodeQuotedPrintable(payload.replace('_', ' ')).toByteArray(StandardCharsets.ISO_8859_1)
                    else -> payload.toByteArray()
                }
                String(bytes, runCatching { java.nio.charset.Charset.forName(charsetName) }.getOrDefault(StandardCharsets.UTF_8))
            }.getOrDefault(match.value)
        }
    }

    fun decodeQuotedPrintable(input: String): String {
        val cleaned = input.replace("=\n", "").replace("=\r\n", "")
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < cleaned.length) {
            if (cleaned[i] == '=' && i + 2 < cleaned.length) {
                val hex = cleaned.substring(i + 1, i + 3)
                val byteVal = hex.toIntOrNull(16)
                if (byteVal != null) {
                    out.write(byteVal)
                    i += 3
                    continue
                }
            }
            out.write(cleaned[i].code)
            i++
        }
        return String(out.toByteArray(), StandardCharsets.UTF_8)
    }

    private fun decodeBodyText(body: String, encoding: String): String {
        return when (encoding.trim().lowercase(Locale.ROOT)) {
            "base64" -> runCatching {
                String(Base64.decode(body.replace("\n", "").replace("\r", ""), Base64.DEFAULT), StandardCharsets.UTF_8)
            }.getOrDefault(body)
            "quoted-printable" -> decodeQuotedPrintable(body)
            else -> body
        }
    }

    private fun decodeBodyBytes(body: String, encoding: String): ByteArray {
        return when (encoding.trim().lowercase(Locale.ROOT)) {
            "base64" -> runCatching {
                Base64.decode(body.replace("\n", "").replace("\r", ""), Base64.DEFAULT)
            }.getOrDefault(ByteArray(0))
            "quoted-printable" -> decodeQuotedPrintable(body).toByteArray(StandardCharsets.UTF_8)
            else -> body.toByteArray(StandardCharsets.UTF_8)
        }
    }

    fun parseSender(raw: String): Pair<String, String> {
        val angleMatch = Regex("^(.*)<([^>]+)>").find(raw.trim())
        return if (angleMatch != null) {
            val name = angleMatch.groupValues[1].trim().trim('"')
            val email = angleMatch.groupValues[2].trim()
            (name.ifBlank { email.substringBefore('@') }) to email
        } else {
            val email = raw.trim()
            email.substringBefore('@') to email
        }
    }

    private fun parseRecipients(raw: String): List<String> =
        raw.split(",").mapNotNull { entry ->
            val (_, email) = parseSender(entry)
            email.takeIf { it.isNotBlank() }
        }

    private fun extractParam(header: String, paramName: String): String? {
        val regex = Regex("$paramName\\s*=\\s*(?:\"([^\"]+)\"|([^;\\s]+))", RegexOption.IGNORE_CASE)
        val match = regex.find(header) ?: return null
        return match.groupValues[1].ifBlank { match.groupValues[2] }.trim()
    }
}
