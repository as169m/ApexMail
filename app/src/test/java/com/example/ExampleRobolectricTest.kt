package com.example

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.apexmail.core.backup.BackupRestoreManager
import com.example.apexmail.core.backup.RestoreSelection
import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.MimeParser
import com.example.apexmail.core.database.ApexDatabase
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.database.EmailFolderEntity
import com.example.apexmail.core.database.EmailMessageEntity
import com.example.apexmail.core.email.OutgoingMessageSpec
import com.example.apexmail.core.security.AppLockManager
import com.example.apexmail.core.security.KeystoreVault
import com.example.apexmail.core.security.OAuthPkceManager
import com.example.apexmail.core.security.OAuthProviderType
import com.example.apexmail.providers.smtp.SmtpClient
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: ApexDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = ApexDatabase.create(context, inMemory = true)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun appNameResource_matchesApexMail() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Apex Mail", appName)
    }

    @Test
    fun keystoreVault_encryptsDecryptsAndDeletesAccountSecrets() {
        val vault = KeystoreVault(context)
        val secret = "app-pass-xyz-9876"

        val cipher = vault.encrypt(secret)
        assertNotEquals(secret, cipher)
        assertEquals(secret, vault.decrypt(cipher))

        vault.saveSecret(KeystoreVault.passwordKey(7L), secret)
        vault.saveSecret(KeystoreVault.refreshTokenKey(7L), "refresh-token-123")
        assertEquals(secret, vault.getSecret(KeystoreVault.passwordKey(7L)))

        vault.deleteAccountSecrets(7L)
        assertNull(vault.getSecret(KeystoreVault.passwordKey(7L)))
        assertNull(vault.getSecret(KeystoreVault.refreshTokenKey(7L)))
    }

    @Test
    fun appLockManager_setsVerifiesAndClearsSaltedPin() {
        val vault = KeystoreVault(context)
        val lock = AppLockManager(vault)

        assertFalse(lock.hasPinConfigured())
        lock.setPin("2580")
        assertTrue(lock.hasPinConfigured())
        assertTrue(lock.verifyPin("2580"))
        assertFalse(lock.verifyPin("1234"))

        lock.clearPin()
        assertFalse(lock.hasPinConfigured())
        assertFalse(lock.verifyPin("2580"))
    }

    @Test
    fun oauthPkceManager_buildsValidS256PkceUriWithoutClientSecret() {
        val manager = OAuthPkceManager()
        val result = manager.createAuthorizationSession(
            provider = OAuthProviderType.GOOGLE,
            loginHint = "dev@acme.com",
            customClientId = "public-native-client-id.apps.googleusercontent.com"
        )
        assertTrue(result is ApexResult.Success)
        val session = (result as ApexResult.Success).data

        assertTrue(session.codeVerifier.length >= 43)
        assertEquals(manager.computeS256Challenge(session.codeVerifier), session.codeChallenge)
        assertEquals("S256", session.authUri.getQueryParameter("code_challenge_method"))
        assertEquals("code", session.authUri.getQueryParameter("response_type"))
        assertNull(session.authUri.getQueryParameter("client_secret"))
        assertEquals(OAuthPkceManager.REDIRECT_URI, session.authUri.getQueryParameter("redirect_uri"))
    }

    @Test
    fun mimeParser_decodesMultipartAlternativeBase64AndAttachments() {
        val plainB64 = Base64.encodeToString("Hello from Apex Mail".toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        val htmlB64 = Base64.encodeToString("<p>Hello <b>Apex</b></p>".toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        val pdfB64 = Base64.encodeToString("%PDF-1.7 sample".toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        val rawMime = """
            From: "Elena Vance" <elena@northstar.io>
            To: ops@apex.io
            Subject: =?UTF-8?B?UXVhcnRlcmx5IFJlcG9ydA==?=
            Message-ID: <msg-77@northstar.io>
            Content-Type: multipart/mixed; boundary="mix123"

            --mix123
            Content-Type: multipart/alternative; boundary="alt456"

            --alt456
            Content-Type: text/plain; charset=UTF-8
            Content-Transfer-Encoding: base64

            $plainB64
            --alt456
            Content-Type: text/html; charset=UTF-8
            Content-Transfer-Encoding: base64

            $htmlB64
            --alt456--
            --mix123
            Content-Type: application/pdf; name="q4.pdf"
            Content-Transfer-Encoding: base64
            Content-Disposition: attachment; filename="q4.pdf"

            $pdfB64
            --mix123--
        """.trimIndent()

        val parsed = MimeParser.parse(rawMime)
        assertEquals("Quarterly Report", parsed.subject)
        assertEquals("Elena Vance", parsed.fromName)
        assertEquals("elena@northstar.io", parsed.fromEmail)
        assertEquals("Hello from Apex Mail", parsed.plainBody)
        assertEquals("<p>Hello <b>Apex</b></p>", parsed.htmlBody)
        assertEquals(1, parsed.attachments.size)
        assertEquals("q4.pdf", parsed.attachments[0].fileName)
        assertTrue(parsed.attachments[0].sizeBytes > 0)
    }

    @Test
    fun smtpClient_buildsValidMimePayloadWithPriorityAndReadReceipt() {
        val client = SmtpClient()
        val spec = OutgoingMessageSpec(
            fromName = "Alex Mercer",
            fromEmail = "alex@apex.io",
            to = listOf("client@partner.com"),
            cc = listOf("finance@apex.io"),
            subject = "Contract Execution",
            bodyPlain = "Please review the attached agreement.",
            bodyHtml = "<p>Please review the attached agreement.</p>",
            isHighPriority = true,
            requestReadReceipt = true,
            clientMessageUuid = "uuid-test-123"
        )
        val mime = client.buildMimeMessage(spec, "<uuid-test-123@apex.io>")
        assertTrue(mime.contains("X-Priority: 1 (Highest)"))
        assertTrue(mime.contains("Disposition-Notification-To: <alex@apex.io>"))
        assertTrue(mime.contains("Content-Type: multipart/alternative"))
        assertTrue(mime.contains("Subject: Contract Execution"))
    }

    @Test
    fun roomDatabase_seedsTemplatesPreventsDuplicateUidAndSupportsFtsSearch() = runTest {
        ApexDatabase.seedDefaultTemplates(database.productivityDao())
        val templates = database.productivityDao().getTemplatesSync()
        assertEquals(11, templates.size)

        val accountId = database.accountDao().insert(
            EmailAccountEntity(
                displayName = "Work Account",
                emailAddress = "work@acme.io",
                providerId = "custom_imap",
                incomingHost = "imap.acme.io",
                outgoingHost = "smtp.acme.io",
                incomingUsername = "work@acme.io",
                outgoingUsername = "work@acme.io"
            )
        )
        val folderId = database.folderDao().insert(
            EmailFolderEntity(
                accountId = accountId,
                displayName = "Inbox",
                remotePath = "INBOX",
                specialUse = "INBOX"
            )
        )

        database.messageDao().insert(
            EmailMessageEntity(
                accountId = accountId,
                folderId = folderId,
                remoteUid = 501L,
                uidValidity = 777L,
                senderName = "Nadia Lin",
                senderEmail = "nadia@vendor.io",
                subject = "Annual Cloud Contract Renewal",
                preview = "Attached is our updated enterprise agreement.",
                bodyPlain = "Attached is our updated enterprise agreement for Q4."
            )
        )
        // Re-inserting the same (accountId, folderId, uidValidity, remoteUid) must deduplicate via unique index
        database.messageDao().insert(
            EmailMessageEntity(
                accountId = accountId,
                folderId = folderId,
                remoteUid = 501L,
                uidValidity = 777L,
                senderName = "Nadia Lin",
                senderEmail = "nadia@vendor.io",
                subject = "Annual Cloud Contract Renewal",
                preview = "Attached is our updated enterprise agreement.",
                bodyPlain = "Attached is our updated enterprise agreement for Q4."
            )
        )
        val storedMessages = database.messageDao().getAllForAccount(accountId)
        assertEquals(1, storedMessages.size)

        val ftsHits = database.messageDao().searchFts("enterprise*")
        assertEquals(1, ftsHits.size)
        assertEquals("Annual Cloud Contract Renewal", ftsHits[0].subject)
    }

    @Test
    fun backupRestoreManager_exportsZeroSecretEncryptedBackupDetectsTamperAndMarksReauth() = runTest {
        val vault = KeystoreVault(context)
        val acctId = database.accountDao().insert(
            EmailAccountEntity(
                displayName = "Founder Mail",
                emailAddress = "founder@studio.io",
                providerId = "custom_imap",
                incomingHost = "imap.studio.io",
                outgoingHost = "smtp.studio.io",
                incomingUsername = "founder@studio.io",
                outgoingUsername = "founder@studio.io",
                requiresReauth = false
            )
        )
        vault.saveSecret(KeystoreVault.passwordKey(acctId), "TopSecretMailboxPassword!")
        ApexDatabase.seedDefaultTemplates(database.productivityDao())

        val manager = BackupRestoreManager(database)
        val exported = manager.createBackup(password = "BackupPass#2026")
        assertTrue(exported is ApexResult.Success)
        val json = (exported as ApexResult.Success).data

        // Zero-secret verification
        assertFalse(json.contains("TopSecretMailboxPassword!"))
        assertTrue(json.contains("\"encrypted\":true"))

        // Wrong password must fail
        val wrongPwd = manager.inspectBackup(json, password = "WrongPassword")
        assertTrue(wrongPwd is ApexResult.Error)

        // Tampered payload must fail
        val tampered = json.replace("\"payloadSha256\":\"", "\"payloadSha256\":\"00")
        val tamperResult = manager.inspectBackup(tampered, password = "BackupPass#2026")
        assertTrue(tamperResult is ApexResult.Error)

        // Valid decrypt + inspect
        val inspected = manager.inspectBackup(json, password = "BackupPass#2026")
        assertTrue(inspected is ApexResult.Success)
        val payload = (inspected as ApexResult.Success).data
        assertEquals(1, payload.accounts.size)
        assertEquals(11, payload.templates.size)

        // Restore into a fresh DB and verify requiresReauth = true
        val freshDb = ApexDatabase.create(context, inMemory = true)
        try {
            val freshManager = BackupRestoreManager(freshDb)
            val restoreRes = freshManager.restoreBackup(payload, RestoreSelection())
            assertTrue(restoreRes is ApexResult.Success)
            val restoredAccount = freshDb.accountDao().getByEmail("founder@studio.io")
            assertNotNull(restoredAccount)
            assertTrue(restoredAccount!!.requiresReauth)
        } finally {
            freshDb.close()
        }
    }
}
