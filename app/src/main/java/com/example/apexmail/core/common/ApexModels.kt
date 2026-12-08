package com.example.apexmail.core.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

sealed class ApexResult<out T> {
    data class Success<T>(val data: T) : ApexResult<T>()
    data class Error(
        val message: String,
        val code: ErrorCode = ErrorCode.UNKNOWN,
        val cause: Throwable? = null
    ) : ApexResult<Nothing>()
}

enum class ErrorCode {
    INVALID_CREDENTIALS,
    TOKEN_EXPIRED,
    INVALID_CONFIG,
    DNS_FAILURE,
    SSL_ERROR,
    TIMEOUT,
    SMTP_REJECTED,
    SMTP_UNCERTAIN,
    QUOTA_EXCEEDED,
    ATTACHMENT_TOO_LARGE,
    RATE_LIMITED,
    NETWORK_INTERRUPTED,
    DUPLICATE_SYNC,
    MISSING_FOLDER,
    UIDVALIDITY_CHANGED,
    UNSUPPORTED_PROVIDER,
    STORAGE_FULL,
    UNKNOWN
}

enum class AccountClassification(val label: String) {
    PERSONAL("Personal"),
    BUSINESS("Business")
}

enum class IncomingProtocol(val label: String) {
    IMAP("IMAP"),
    POP3("POP3"),
    GMAIL_API("Gmail API"),
    MICROSOFT_GRAPH("Microsoft Graph")
}

enum class SecurityTransport(val label: String) {
    SSL_TLS("SSL/TLS"),
    STARTTLS("STARTTLS")
}

enum class AuthMethod(val label: String) {
    OAUTH2_PKCE("OAuth 2.0 (PKCE)"),
    PASSWORD("Password / App Password"),
    XOAUTH2("XOAUTH2")
}

enum class FolderSpecialUse(val label: String) {
    INBOX("Inbox"),
    SENT("Sent"),
    DRAFTS("Drafts"),
    TRASH("Trash"),
    JUNK("Spam"),
    ARCHIVE("Archive"),
    STARRED("Starred"),
    IMPORTANT("Important"),
    ALL_MAIL("All Mail"),
    CUSTOM("Custom")
}

enum class SmartCategory(val label: String) {
    PRIMARY("Primary"),
    BUSINESS("Business"),
    PERSONAL("Personal"),
    FINANCE("Finance"),
    BANKING("Banking"),
    BILLS("Bills"),
    INVOICES("Invoices"),
    RECEIPTS("Receipts"),
    ORDERS("Orders"),
    TRAVEL("Travel"),
    WORK("Work"),
    PROMOTIONS("Promotions"),
    SOCIAL("Social"),
    UPDATES("Updates"),
    NEWSLETTERS("Newsletters"),
    SECURITY_ALERTS("Security Alerts"),
    OTP("OTP Messages")
}

enum class OperationStatus(val label: String) {
    PENDING("Pending"),
    PROCESSING("Processing"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    REQUIRES_AUTH("Requires Authentication"),
    REQUIRES_USER_ACTION("Requires User Action")
}

enum class SyncWindowDays(val days: Int, val label: String) {
    DAYS_7(7, "Last 7 days"),
    DAYS_15(15, "Last 15 days"),
    DAYS_30(30, "Last 30 days"),
    DAYS_90(90, "Last 90 days"),
    DAYS_180(180, "Last 6 months"),
    DAYS_365(365, "Last 1 year"),
    ALL(0, "All emails");

    companion object {
        fun fromDays(days: Int): SyncWindowDays = entries.firstOrNull { it.days == days } ?: DAYS_30
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED Black")
}

enum class InboxDensity(val label: String) {
    COMPACT("Compact"),
    COMFORTABLE("Comfortable")
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    URGENT("Urgent")
}

enum class MailboxFilter(val label: String) {
    UNIFIED_INBOX("All Inboxes"),
    PERSONAL("Personal"),
    OFFICIAL("Official"),
    UNREAD("Unread"),
    STARRED("Starred"),
    IMPORTANT("Important"),
    WITH_ATTACHMENTS("Attachments"),
    DRAFTS("Drafts"),
    SENT("Sent"),
    OUTBOX("Outbox"),
    SCHEDULED("Scheduled"),
    SNOOZED("Snoozed"),
    ARCHIVE("Archive"),
    SPAM("Spam"),
    TRASH("Trash")
}

object EmailValidators {
    private val EMAIL_REGEX = Pattern.compile(
        "^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$",
        Pattern.CASE_INSENSITIVE
    )

    private val DANGEROUS_EXTENSIONS = setOf(
        "apk", "exe", "bat", "cmd", "msi", "scr", "vbs", "js", "jse",
        "ps1", "sh", "jar", "dex", "so", "com", "pif", "reg", "hta", "iso"
    )

    fun isValidEmail(address: String): Boolean =
        address.trim().let { it.isNotEmpty() && EMAIL_REGEX.matcher(it).matches() }

    fun extractDomain(address: String): String =
        address.trim().substringAfter('@', "").lowercase(Locale.ROOT)

    fun parseAddressList(raw: String): List<String> =
        raw.split(",", ";", "\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    fun isDangerousAttachment(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in DANGEROUS_EXTENSIONS
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun formatTimestampShort(epochMillis: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - epochMillis
        val date = Date(epochMillis)
        return when {
            diff < 24 * 60 * 60 * 1000L && diff >= 0 ->
                SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
            diff < 7 * 24 * 60 * 60 * 1000L && diff >= 0 ->
                SimpleDateFormat("EEE", Locale.getDefault()).format(date)
            else ->
                SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
        }
    }

    fun formatTimestampFull(epochMillis: Long): String =
        SimpleDateFormat("EEE, MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(epochMillis))
}
