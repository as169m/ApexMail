# Apex Mail — Privacy Policy & Google Play Data Safety Draft

## Privacy Policy Summary
- **Direct Connection Model**: Apex Mail connects directly from your Android device to the email servers you configure (IMAP, SMTP, POP3, Gmail API, Microsoft Graph). Apex Mail operates no central relay server and never collects, sells, or uploads your emails.
- **Local Storage**: Cached messages, attachments, templates, contacts, tasks, and analytics are stored locally on your device. Credentials are encrypted using Android Keystore.
- **Permissions**:
  - `INTERNET` / `ACCESS_NETWORK_STATE`: Required for email synchronization and sending.
  - `POST_NOTIFICATIONS` (optional runtime): New email and follow-up alerts.
  - `READ_CONTACTS` (optional runtime): Only requested if you enable Android Contacts autocomplete.
  - `USE_BIOMETRIC`: Optional biometric app lock.
  - Attachments use Android Storage Access Framework (SAF) and Photo Picker — no broad storage permissions are requested.
- **Account Removal**: Removing an account deletes its local encrypted credentials and cached database rows without deleting emails on your remote server.

## Google Play Data Safety Declaration Checklist
- **Data shared with third parties**: None (direct device-to-mail-provider communication only).
- **Data collected by developer**: None.
- **Data encrypted in transit**: Yes (TLS / HTTPS enforced).
- **Users can request data deletion**: Yes (local removal & cache wipe available in-app).
