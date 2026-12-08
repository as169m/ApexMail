# Apex Mail — Email Provider Configuration Guide

| Provider | Incoming Server | Port / Security | Outgoing Server | Port / Security | Auth Notes |
|---|---|---|---|---|---|
| **Gmail / Workspace** | `imap.gmail.com` / Gmail API | 993 SSL/TLS | `smtp.gmail.com` | 465 SSL/TLS (587 STARTTLS) | OAuth 2.0 PKCE recommended; App Password if 2FA enabled |
| **Outlook / Hotmail / M365** | `outlook.office365.com` / Graph API | 993 SSL/TLS | `smtp.office365.com` | 587 STARTTLS | OAuth 2.0 PKCE required (Basic Auth deprecated by Microsoft) |
| **Yahoo Mail** | `imap.mail.yahoo.com` | 993 SSL/TLS | `smtp.mail.yahoo.com` | 465 SSL/TLS | OAuth 2.0 or Yahoo App Password required |
| **iCloud Mail** | `imap.mail.me.com` | 993 SSL/TLS | `smtp.mail.me.com` | 587 STARTTLS | Apple App-Specific Password required |
| **Zoho Mail** | `imap.zoho.com` (`imappro.zoho.com` business) | 993 SSL/TLS | `smtp.zoho.com` | 465 SSL/TLS | Enable IMAP in Zoho settings; App Password if MFA enabled |
| **AOL Mail** | `imap.aol.com` | 993 SSL/TLS | `smtp.aol.com` | 465 SSL/TLS | AOL App Password required |
| **Hostinger** | `imap.hostinger.com` | 993 SSL/TLS | `smtp.hostinger.com` | 465 SSL/TLS | Full email address as username |
| **Titan Email** | `imap.titan.email` | 993 SSL/TLS | `smtp.titan.email` | 465 SSL/TLS | Full email address as username |
| **GoDaddy** | `imap.secureserver.net` | 993 SSL/TLS | `smtpout.secureserver.net` | 465 SSL/TLS | For GoDaddy M365 accounts, use Microsoft 365 preset |
| **cPanel Webmail** | `mail.<yourdomain>` | 993 SSL/TLS | `mail.<yourdomain>` | 465 SSL/TLS | Auto-discovered from domain |
| **Proton Mail** | Not directly supported | N/A | Not directly supported | N/A | Proton Mail Bridge is desktop-only; direct mobile IMAP is unsupported by Proton |

## Security Guarantee
Apex Mail never silently downgrades TLS/STARTTLS connections to plaintext. Connections with untrusted or expired certificates are rejected.
