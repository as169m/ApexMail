package com.example.apexmail.core.backup

import android.util.Base64
import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.ErrorCode
import com.example.apexmail.core.database.ApexDatabase
import com.example.apexmail.core.database.ContactEntity
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.database.EmailReminderEntity
import com.example.apexmail.core.database.EmailRuleEntity
import com.example.apexmail.core.database.EmailSignatureEntity
import com.example.apexmail.core.database.EmailTaskEntity
import com.example.apexmail.core.database.EmailTemplateEntity
import com.example.apexmail.core.database.FollowUpRecordEntity
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@JsonClass(generateAdapter = true)
data class BackupAccountMetadata(
    val displayName: String,
    val emailAddress: String,
    val nickname: String,
    val providerId: String,
    val classification: String,
    val colorHex: Long,
    val incomingProtocol: String,
    val incomingHost: String,
    val incomingPort: Int,
    val incomingSecurity: String,
    val incomingUsername: String,
    val outgoingHost: String,
    val outgoingPort: Int,
    val outgoingSecurity: String,
    val outgoingUsername: String,
    val authMethod: String,
    val replyTo: String
)

@JsonClass(generateAdapter = true)
data class ApexBackupPayload(
    val formatVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val accounts: List<BackupAccountMetadata> = emptyList(),
    val templates: List<EmailTemplateEntity> = emptyList(),
    val signatures: List<EmailSignatureEntity> = emptyList(),
    val rules: List<EmailRuleEntity> = emptyList(),
    val contacts: List<ContactEntity> = emptyList(),
    val tasks: List<EmailTaskEntity> = emptyList(),
    val reminders: List<EmailReminderEntity> = emptyList(),
    val followUps: List<FollowUpRecordEntity> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ApexBackupEnvelope(
    val formatVersion: Int = 1,
    val encrypted: Boolean = false,
    val saltBase64: String? = null,
    val ivBase64: String? = null,
    val payloadSha256: String,
    val payloadData: String
)

data class RestoreSelection(
    val restoreAccounts: Boolean = true,
    val restoreTemplates: Boolean = true,
    val restoreSignatures: Boolean = true,
    val restoreRules: Boolean = true,
    val restoreContacts: Boolean = true,
    val restoreTasksAndReminders: Boolean = true
)

/**
 * Portable backup and selective restore manager.
 * SECURITY GUARANTEE: Never exports passwords, OAuth refresh tokens, or Android Keystore keys.
 * Restored account configurations are automatically marked requiresReauth = true.
 */
class BackupRestoreManager(private val database: ApexDatabase) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val payloadAdapter = moshi.adapter(ApexBackupPayload::class.java)
    private val envelopeAdapter = moshi.adapter(ApexBackupEnvelope::class.java)

    suspend fun createBackup(password: String?): ApexResult<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = ApexBackupPayload(
                accounts = database.accountDao().getAllSync().map { a ->
                    // Explicitly strip all credential tokens / secrets
                    BackupAccountMetadata(
                        displayName = a.displayName,
                        emailAddress = a.emailAddress,
                        nickname = a.nickname,
                        providerId = a.providerId,
                        classification = a.classification,
                        colorHex = a.colorHex,
                        incomingProtocol = a.incomingProtocol,
                        incomingHost = a.incomingHost,
                        incomingPort = a.incomingPort,
                        incomingSecurity = a.incomingSecurity,
                        incomingUsername = a.incomingUsername,
                        outgoingHost = a.outgoingHost,
                        outgoingPort = a.outgoingPort,
                        outgoingSecurity = a.outgoingSecurity,
                        outgoingUsername = a.outgoingUsername,
                        authMethod = a.authMethod,
                        replyTo = a.replyTo
                    )
                },
                templates = database.productivityDao().getTemplatesSync(),
                signatures = database.productivityDao().getSignaturesSync(),
                rules = database.productivityDao().getEnabledRules(),
                contacts = database.contactDao().getAllSync(),
                tasks = database.productivityDao().getTasksSync(),
                reminders = database.productivityDao().getRemindersSync(),
                followUps = database.productivityDao().getFollowUpsSync()
            )

            val plainJson = payloadAdapter.toJson(payload)
            val sha256 = sha256Hex(plainJson)

            val envelope = if (!password.isNullOrBlank()) {
                val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                val key = deriveKey(password, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val encryptedBytes = cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))
                ApexBackupEnvelope(
                    formatVersion = 1,
                    encrypted = true,
                    saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
                    ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
                    payloadSha256 = sha256,
                    payloadData = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
                )
            } else {
                ApexBackupEnvelope(
                    formatVersion = 1,
                    encrypted = false,
                    payloadSha256 = sha256,
                    payloadData = plainJson
                )
            }
            ApexResult.Success(envelopeAdapter.toJson(envelope))
        }.getOrElse {
            ApexResult.Error("Backup export failed: ${it.message}", ErrorCode.UNKNOWN, it)
        }
    }

    suspend fun inspectBackup(backupJson: String, password: String?): ApexResult<ApexBackupPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val envelope = envelopeAdapter.fromJson(backupJson)
                ?: return@withContext ApexResult.Error("Invalid backup file format.", ErrorCode.INVALID_CONFIG)

            val plainJson = if (envelope.encrypted) {
                if (password.isNullOrBlank()) {
                    return@withContext ApexResult.Error("This backup is password-protected. Enter the backup password.", ErrorCode.INVALID_CREDENTIALS)
                }
                val salt = Base64.decode(envelope.saltBase64.orEmpty(), Base64.NO_WRAP)
                val iv = Base64.decode(envelope.ivBase64.orEmpty(), Base64.NO_WRAP)
                val cipherBytes = Base64.decode(envelope.payloadData, Base64.NO_WRAP)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
                String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
            } else {
                envelope.payloadData
            }

            if (sha256Hex(plainJson) != envelope.payloadSha256) {
                return@withContext ApexResult.Error("Backup integrity check (SHA-256) failed. File may be corrupted.", ErrorCode.INVALID_CONFIG)
            }

            val payload = payloadAdapter.fromJson(plainJson)
                ?: return@withContext ApexResult.Error("Failed to parse backup contents.", ErrorCode.INVALID_CONFIG)
            ApexResult.Success(payload)
        }.getOrElse {
            ApexResult.Error("Failed to open backup (check password or file integrity).", ErrorCode.INVALID_CREDENTIALS, it)
        }
    }

    suspend fun restoreBackup(payload: ApexBackupPayload, selection: RestoreSelection): ApexResult<String> = withContext(Dispatchers.IO) {
        runCatching {
            var restoredItems = 0
            if (selection.restoreAccounts) {
                payload.accounts.forEach { a ->
                    if (database.accountDao().getByEmail(a.emailAddress) == null) {
                        database.accountDao().insert(
                            EmailAccountEntity(
                                displayName = a.displayName,
                                emailAddress = a.emailAddress,
                                nickname = a.nickname,
                                providerId = a.providerId,
                                classification = a.classification,
                                colorHex = a.colorHex,
                                incomingProtocol = a.incomingProtocol,
                                incomingHost = a.incomingHost,
                                incomingPort = a.incomingPort,
                                incomingSecurity = a.incomingSecurity,
                                incomingUsername = a.incomingUsername,
                                outgoingHost = a.outgoingHost,
                                outgoingPort = a.outgoingPort,
                                outgoingSecurity = a.outgoingSecurity,
                                outgoingUsername = a.outgoingUsername,
                                authMethod = a.authMethod,
                                replyTo = a.replyTo,
                                requiresReauth = true // Mandatory reauthentication after restore
                            )
                        )
                        restoredItems++
                    }
                }
            }
            if (selection.restoreTemplates) {
                payload.templates.forEach { database.productivityDao().upsertTemplate(it.copy(id = 0)); restoredItems++ }
            }
            if (selection.restoreSignatures) {
                payload.signatures.forEach { database.productivityDao().upsertSignature(it.copy(id = 0)); restoredItems++ }
            }
            if (selection.restoreRules) {
                payload.rules.forEach { database.productivityDao().upsertRule(it.copy(id = 0)); restoredItems++ }
            }
            if (selection.restoreContacts) {
                payload.contacts.forEach { database.contactDao().upsertContact(it.copy(id = 0)); restoredItems++ }
            }
            if (selection.restoreTasksAndReminders) {
                payload.tasks.forEach { database.productivityDao().upsertTask(it.copy(id = 0)); restoredItems++ }
                payload.reminders.forEach { database.productivityDao().upsertReminder(it.copy(id = 0)); restoredItems++ }
                payload.followUps.forEach { database.productivityDao().upsertFollowUp(it.copy(id = 0)); restoredItems++ }
            }
            ApexResult.Success("Restored $restoredItems items cleanly. Restored accounts require reauthentication.")
        }.getOrElse {
            ApexResult.Error("Restore failed: ${it.message}", ErrorCode.UNKNOWN, it)
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, 65_536, 256)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
