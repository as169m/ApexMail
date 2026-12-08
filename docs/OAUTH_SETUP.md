# Apex Mail — OAuth 2.0 PKCE Setup Guide

Apex Mail implements **OAuth 2.0 Authorization Code Flow with PKCE (RFC 7636)** as a public native Android client. **No OAuth client secret is ever embedded in the APK.**

## Redirect URI
Configure the following custom-scheme redirect URI in your OAuth provider console:
```
com.aistudio.apexmail://oauth2redirect
```

## 1. Google (Gmail & Google Workspace)
1. Open Google Cloud Console -> APIs & Services -> Credentials.
2. Create an **Android** OAuth 2.0 Client ID using package name `com.aistudio.apexmail.vxrqkn` and your signing certificate SHA-1.
3. Enable the **Gmail API** (`https://www.googleapis.com/auth/gmail.modify` and `https://mail.google.com/`).
4. Set `GOOGLE_OAUTH_CLIENT_ID` in the AI Studio Secrets panel.
5. For Google Play publication, complete Google's **Restricted Scope Verification** and CASA Tier 2 security assessment.

## 2. Microsoft (Outlook, Hotmail, Microsoft 365, Exchange Online)
1. Open Microsoft Entra ID (Azure Portal) -> App registrations -> New registration.
2. Add platform **Mobile and desktop applications** with redirect URI `com.aistudio.apexmail://oauth2redirect`.
3. Add Microsoft Graph delegated permissions: `Mail.ReadWrite`, `Mail.Send`, `User.Read`, `offline_access`.
4. Set `MICROSOFT_OAUTH_CLIENT_ID` in the AI Studio Secrets panel.

## 3. Yahoo / AOL
- Supports OAuth 2.0 PKCE (`YAHOO_OAUTH_CLIENT_ID`) or Yahoo/AOL App Passwords over IMAP SSL/TLS (`993`) and SMTP SSL/TLS (`465`).
