package com.example.apexmail.core.email

import com.example.apexmail.core.common.IncomingProtocol
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.providers.gmail.GmailEmailProvider
import com.example.apexmail.providers.imap.ImapEmailProvider
import com.example.apexmail.providers.microsoft.MicrosoftGraphEmailProvider
import com.example.apexmail.providers.pop3.Pop3EmailProvider
import com.example.apexmail.providers.smtp.SmtpClient

class ProviderRouter(
    val smtpClient: SmtpClient = SmtpClient(),
    val imapProvider: ImapEmailProvider = ImapEmailProvider(smtpClient),
    val pop3Provider: Pop3EmailProvider = Pop3EmailProvider(smtpClient),
    val gmailProvider: GmailEmailProvider = GmailEmailProvider(imapProvider, smtpClient),
    val microsoftProvider: MicrosoftGraphEmailProvider = MicrosoftGraphEmailProvider(imapProvider)
) {
    fun providerFor(account: EmailAccountEntity): EmailProvider {
        return when (runCatching { IncomingProtocol.valueOf(account.incomingProtocol) }.getOrDefault(IncomingProtocol.IMAP)) {
            IncomingProtocol.POP3 -> pop3Provider
            IncomingProtocol.GMAIL_API -> gmailProvider
            IncomingProtocol.MICROSOFT_GRAPH -> microsoftProvider
            IncomingProtocol.IMAP -> imapProvider
        }
    }

    fun capabilitiesFor(account: EmailAccountEntity): ProviderCapabilities =
        providerFor(account).capabilities
}
