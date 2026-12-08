# Apex Mail — Unified Personal & Business Email Client

**Apex Mail** is a native Android email management application built with Kotlin, Jetpack Compose, Material Design 3, Room SQLite, WorkManager, Android Keystore encryption, and native protocol engines (IMAP4rev1, SMTP, POP3, Gmail REST API, Microsoft Graph).

## Key Highlights
- **Zero-Backend Privacy Architecture**: Connects directly to your mail servers over strict TLS/STARTTLS or official OAuth 2.0 PKCE APIs. No proprietary server touches your emails or credentials.
- **Multi-Account Unified Inbox**: Manage unlimited personal, official, and custom-domain accounts with color indicators, category filters, multi-select, swipe gestures, and offline-first caching.
- **Full Protocol & Provider Coverage**: Gmail, Google Workspace, Outlook/Hotmail/Microsoft 365/Exchange Online (Microsoft Graph), Yahoo, Zoho, iCloud, AOL, Hostinger, cPanel, GoDaddy, Titan, custom IMAP/POP3/SMTP domains, and clear advisory handling for Proton Mail.
- **Hardened Security**: Android Keystore AES-256-GCM credential vault, OAuth 2.0 PKCE (zero embedded client secrets), strict TLS certificate validation, sandboxed HTML reader (JS disabled, tracking pixel blocking), phishing/mismatched Reply-To/SPF-DKIM-DMARC advisory inspection, biometric + PIN lock, optional screenshot protection, and encrypted portable backups without secrets.
- **Business Productivity Suite**: Email Follow-Up Tracker, Reusable Templates with `{{variable}}` substitution, Multi-Signature Manager, Local Automation Rules (AND/OR), Smart On-Device Categorizer, Email-to-Task Manager, Calendar & ICS Agenda, Contacts & Distribution Groups, Local Analytics Dashboard, Outbox & Scheduled Sending, and Diagnostics.

## Documentation Index
- [System Architecture, Diagrams & Roadmap](docs/ARCHITECTURE.md)
- [Database Schema & Migrations](docs/DATABASE.md)
- [OAuth 2.0 PKCE Setup Guide](docs/OAUTH_SETUP.md)
- [Email Provider Configuration Guide](docs/PROVIDER_GUIDE.md)
- [Security Architecture & Threat Model](docs/SECURITY.md)
- [Privacy Policy & Play Data Safety Draft](docs/PRIVACY_POLICY.md)

## Build & Test
```bash
# Assemble debug APK
gradle :app:assembleDebug

# Run JUnit & Robolectric test suite
gradle :app:testDebugUnitTest
```
