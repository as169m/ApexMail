# Apex Mail — Security Architecture

## Core Protections
1. **Android Keystore AES-256-GCM Vault**: All passwords, app passwords, OAuth access tokens, and OAuth refresh tokens are encrypted using hardware-backed `AndroidKeyStore` AES-256-GCM keys with random 96-bit IVs before writing to app-private storage.
2. **Strict Transport Security**: `network_security_config.xml` disables cleartext HTTP traffic. IMAP, SMTP, and POP3 sockets enforce TLS 1.2+ with system `X509TrustManager` and strict hostname verification. Silent downgrade to unencrypted connections is prohibited.
3. **Hardened Email Rendering**: HTML messages are sanitized via `HtmlSanitizer` (stripping `<script>`, `<iframe>`, `<object>`, `<embed>`, event handlers `on*`, `javascript:`/`data:` URIs, and optionally blocking remote tracking images) and displayed inside a locked-down `WebView` with `javaScriptEnabled = false`, `allowFileAccess = false`, and `allowContentAccess = false`.
4. **Advisory Threat Indicators**: `SecurityInspector` analyzes `Authentication-Results` (SPF/DKIM/DMARC), mismatched `Reply-To` vs `From` domains, suspicious display-name spoofing, and link-text vs destination URL mismatches, presenting transparent advisory banners.
5. **App Lock & Privacy**: Supports Android `BiometricPrompt`, salted SHA-256 PIN lock, configurable auto-lock timeout, `FLAG_SECURE` screenshot blocking, and redacted sensitive notification previews.
6. **Zero-Secret Portable Backups**: Backups can be password-encrypted with PBKDF2-HMAC-SHA256 + AES-256-GCM and validated via SHA-256 checksums. Passwords, OAuth refresh tokens, and Keystore keys are strictly excluded; restored accounts require reauthentication.
7. **Credential Redaction**: All diagnostic logs pass through `LogRedactor` to strip authorization headers, tokens, passwords, and message bodies before persistence or export.
