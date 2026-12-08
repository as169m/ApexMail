package com.example

import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.common.HtmlSanitizer
import com.example.apexmail.core.common.IcsParser
import com.example.apexmail.core.common.SearchQueryParser
import com.example.apexmail.core.common.SecurityInspector
import com.example.apexmail.core.common.SecurityRiskLevel
import com.example.apexmail.core.common.SecurityTransport
import com.example.apexmail.core.common.SmartCategorizer
import com.example.apexmail.core.common.SmartCategory
import com.example.apexmail.core.common.TemplateEngine
import com.example.apexmail.core.common.VcfCodec
import com.example.apexmail.core.common.VcfContact
import com.example.apexmail.core.database.EmailMessageEntity
import com.example.apexmail.core.database.EmailRuleConditionEntity
import com.example.apexmail.core.database.EmailRuleEntity
import com.example.apexmail.core.email.AutoconfigDiscovery
import com.example.apexmail.core.email.ProviderCatalog
import com.example.apexmail.core.security.LogRedactor
import com.example.apexmail.core.sync.RuleEvaluator
import com.example.apexmail.providers.imap.ImapEmailProvider
import com.example.apexmail.providers.pop3.Pop3EmailProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fast local JVM unit tests covering Apex Mail core intelligence, security sanitization,
 * protocol capability modeling, autoconfig XML parsing, and automation rules.
 */
class ExampleUnitTest {

    @Test
    fun htmlSanitizer_stripsDangerousTagsHandlersSchemesAndBlocksTrackingImages() {
        val malicious = """
            <div>Hello <script>alert('xss')</script>
            <iframe src="https://evil.test"></iframe>
            <a href="javascript:steal()" onclick="evil()">Click</a>
            <img src="https://tracker.example.com/pixel.gif" width="1" height="1" />
            <img src="http://cdn.example.com/banner.png" /></div>
        """.trimIndent()

        val result = HtmlSanitizer.sanitize(malicious, blockRemoteImages = true)

        assertFalse(result.sanitizedHtml.contains("<script", ignoreCase = true))
        assertFalse(result.sanitizedHtml.contains("<iframe", ignoreCase = true))
        assertFalse(result.sanitizedHtml.contains("onclick=", ignoreCase = true))
        assertFalse(result.sanitizedHtml.contains("javascript:", ignoreCase = true))
        assertEquals(2, result.blockedRemoteImages)
        assertTrue(result.sanitizedHtml.contains("[Remote image blocked for privacy]"))
        assertTrue(result.sanitizedHtml.contains("Content-Security-Policy"))
    }

    @Test
    fun securityInspector_detectsSpfFailReplyToMismatchAndDeceptiveLink() {
        val rawHeaders = "Authentication-Results: mx.example.com; spf=fail; dkim=pass; dmarc=fail"
        val html = """<a href="https://phishing.bad.test/login">https://bank.example.com/login</a>"""

        val report = SecurityInspector.inspect(
            senderName = "ceo@trusted-corp.com",
            senderEmail = "alerts@untrusted.test",
            replyTo = "collector@another-domain.test",
            rawHeaders = rawHeaders,
            bodyHtml = html
        )

        assertEquals("fail", report.spfResult)
        assertEquals("pass", report.dkimResult)
        assertEquals("fail", report.dmarcResult)
        assertEquals(SecurityRiskLevel.HIGH_CAUTION, report.riskLevel)
        assertTrue(report.warnings.any { it.contains("Reply-To domain") })
        assertTrue(report.warnings.any { it.contains("Display name references") })
        assertTrue(report.warnings.any { it.contains("bank.example.com") && it.contains("phishing.bad.test") })
    }

    @Test
    fun smartCategorizer_classifiesOtpInvoicesSecurityAlertsAndPromotions() {
        assertEquals(
            SmartCategory.OTP,
            SmartCategorizer.classify("noreply@auth.test", "Your verification code is 492811", "Use this OTP within 5 minutes")
        )
        assertEquals(
            SmartCategory.SECURITY_ALERTS,
            SmartCategorizer.classify("security@service.test", "Security alert: New sign-in detected", "Unusual activity on your account")
        )
        assertEquals(
            SmartCategory.INVOICES,
            SmartCategorizer.classify("billing@vendor.test", "Tax Invoice #INV-2026-88", "Please find attached invoice")
        )
        assertEquals(
            SmartCategory.PROMOTIONS,
            SmartCategorizer.classify("deals@shop.test", "Flash Sale: 40% off today", "Use promo code SAVE40")
        )
        assertEquals(
            SmartCategory.BUSINESS,
            SmartCategorizer.classify("partner@client.test", "Quarterly Proposal & Contract", "Updated deliverable schedule", isBusinessAccount = true)
        )
    }

    @Test
    fun searchQueryParser_extractsOperatorsAndFreeText() {
        val parsed = SearchQueryParser.parse(
            """from:alice@acme.com to:finance@corp.com subject:"Q4 Budget" has:attachment is:unread is:starred larger:2MB before:2026-12-31 after:2026-01-01 filename:report.pdf invoice"""
        )

        assertEquals("alice@acme.com", parsed.from)
        assertEquals("finance@corp.com", parsed.to)
        assertEquals("Q4 Budget", parsed.subject)
        assertEquals(true, parsed.hasAttachment)
        assertEquals(true, parsed.isUnread)
        assertEquals(true, parsed.isStarred)
        assertEquals(2L * 1024L * 1024L, parsed.largerThanBytes)
        assertNotNull(parsed.beforeMillis)
        assertNotNull(parsed.afterMillis)
        assertEquals("report.pdf", parsed.filename)
        assertEquals("invoice", parsed.freeText)
    }

    @Test
    fun templateEngine_rendersBusinessVariables() {
        val rendered = TemplateEngine.render(
            "Hello {{customer_name}}, Invoice {{invoice_number}} for {{amount}} is ready from {{company_name}}.",
            mapOf(
                "customer_name" to "Maya Patel",
                "invoice_number" to "INV-409",
                "amount" to "$3,200",
                "company_name" to "Apex Studio"
            )
        )
        assertEquals("Hello Maya Patel, Invoice INV-409 for $3,200 is ready from Apex Studio.", rendered)
    }

    @Test
    fun icsParser_parsesStandardVEvent() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:evt-9001@apexmail.test
            SUMMARY:Architecture Review
            LOCATION:Conference Room B
            ORGANIZER:mailto:lead@apexmail.test
            DTSTART:20261215T100000Z
            DTEND:20261215T110000Z
            DESCRIPTION:Review Q1 roadmap
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val event = IcsParser.parse(ics)
        assertNotNull(event)
        assertEquals("evt-9001@apexmail.test", event!!.uid)
        assertEquals("Architecture Review", event.summary)
        assertEquals("Conference Room B", event.location)
        assertEquals("lead@apexmail.test", event.organizer)
        assertTrue(event.endMillis > event.startMillis)
    }

    @Test
    fun vcfCodec_exportsAndImportsRoundTrip() {
        val original = listOf(
            VcfContact(
                fullName = "Jordan Rivera",
                emails = listOf("jordan@northstar.io"),
                phone = "+1-555-0199",
                company = "Northstar Labs",
                title = "VP Engineering",
                notes = "Primary client contact"
            )
        )
        val vcf = VcfCodec.exportContacts(original)
        val imported = VcfCodec.importContacts(vcf)

        assertEquals(1, imported.size)
        assertEquals("Jordan Rivera", imported[0].fullName)
        assertEquals(listOf("jordan@northstar.io"), imported[0].emails)
        assertEquals("Northstar Labs", imported[0].company)
        assertEquals("VP Engineering", imported[0].title)
    }

    @Test
    fun logRedactor_stripsCredentialsAndBearerTokens() {
        val raw = """
            Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.secret.token
            PASS superSecretAppPassword123
            {"access_token":"abc123secret","refresh_token":"ref999secret"}
        """.trimIndent()

        val redacted = LogRedactor.redact(raw)

        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("superSecretAppPassword123"))
        assertFalse(redacted.contains("abc123secret"))
        assertFalse(redacted.contains("ref999secret"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun providerCatalog_marksProtonMailUnsupportedWithClearExplanation() {
        val proton = ProviderCatalog.findByEmail("user@proton.me")
        assertNotNull(proton)
        assertFalse(proton!!.isDirectlySupported)
        assertTrue(proton.unsupportedReason.orEmpty().contains("Bridge", ignoreCase = true))

        val gmail = ProviderCatalog.findByEmail("alex@gmail.com")
        assertNotNull(gmail)
        assertTrue(gmail!!.isDirectlySupported)
        assertEquals("imap.gmail.com", gmail.incomingHost)
    }

    @Test
    fun providerCapabilities_distinguishPop3LimitationsFromImap() {
        val pop3 = Pop3EmailProvider().capabilities
        val imap = ImapEmailProvider().capabilities

        assertFalse(pop3.supportsRemoteFolders)
        assertFalse(pop3.supportsServerFlagSync)
        assertFalse(pop3.supportsCreateFolder)
        assertFalse(pop3.supportsMoveMessage)

        assertTrue(imap.supportsRemoteFolders)
        assertTrue(imap.supportsServerFlagSync)
        assertTrue(imap.supportsCreateFolder)
        assertTrue(imap.supportsMoveMessage)
    }

    @Test
    fun autoconfigDiscovery_parsesThunderbirdStyleXml() {
        val xml = """
            <clientConfig version="1.1">
              <emailProvider id="example.org">
                <incomingServer type="imap">
                  <hostname>imap.example.org</hostname>
                  <port>993</port>
                  <socketType>SSL</socketType>
                </incomingServer>
                <outgoingServer type="smtp">
                  <hostname>smtp.example.org</hostname>
                  <port>587</port>
                  <socketType>STARTTLS</socketType>
                </outgoingServer>
              </emailProvider>
            </clientConfig>
        """.trimIndent()

        val config = AutoconfigDiscovery.parseAutoconfigXml(xml, "https://autoconfig.example.org/mail/config-v1.1.xml")
        assertNotNull(config)
        assertEquals("imap.example.org", config!!.incomingHost)
        assertEquals(993, config.incomingPort)
        assertEquals(SecurityTransport.SSL_TLS, config.incomingSecurity)
        assertEquals("smtp.example.org", config.outgoingHost)
        assertEquals(587, config.outgoingPort)
        assertEquals(SecurityTransport.STARTTLS, config.outgoingSecurity)
    }

    @Test
    fun ruleEvaluator_respectsAllAndAnyConditionLogic() {
        val evaluator = RuleEvaluator()
        val msg = EmailMessageEntity(
            accountId = 1L,
            folderId = 1L,
            remoteUid = 42L,
            uidValidity = 100L,
            senderName = "Billing Team",
            senderEmail = "billing@stripe.com",
            subject = "Invoice #9921 Attached",
            preview = "Your invoice is attached.",
            hasAttachments = true,
            sizeBytes = 512_000L
        )
        val allRule = EmailRuleEntity(id = 1, name = "Finance", matchAll = true)
        val anyRule = EmailRuleEntity(id = 2, name = "Any Match", matchAll = false)
        val conditions = listOf(
            EmailRuleConditionEntity(ruleId = 1, field = "SENDER_DOMAIN", value = "stripe.com"),
            EmailRuleConditionEntity(ruleId = 1, field = "SUBJECT_CONTAINS", value = "invoice"),
            EmailRuleConditionEntity(ruleId = 1, field = "HAS_ATTACHMENT", value = "true")
        )
        assertTrue(evaluator.matchesRule(msg, allRule, conditions))

        val mixedConditions = listOf(
            EmailRuleConditionEntity(ruleId = 2, field = "SENDER_DOMAIN", value = "other.com"),
            EmailRuleConditionEntity(ruleId = 2, field = "SIZE_EXCEEDS_KB", value = "100")
        )
        assertFalse(evaluator.matchesRule(msg, allRule, mixedConditions))
        assertTrue(evaluator.matchesRule(msg, anyRule, mixedConditions))
    }

    @Test
    fun emailValidators_validateAddressesAndDangerousAttachments() {
        assertTrue(EmailValidators.isValidEmail("ops.team+billing@company-domain.co.uk"))
        assertFalse(EmailValidators.isValidEmail("not-an-email"))
        assertTrue(EmailValidators.isDangerousAttachment("payload.apk"))
        assertTrue(EmailValidators.isDangerousAttachment("invoice.exe"))
        assertFalse(EmailValidators.isDangerousAttachment("statement.pdf"))
    }
}
