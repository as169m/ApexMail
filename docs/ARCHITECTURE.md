# Apex Mail — System Architecture & Technical Blueprint

## 1. Complete System Architecture

```text
+------------------------------------------------------------------------------+
|                         PRESENTATION LAYER (Compose M3)                      |
|  Splash/AppLock | Onboarding | Unified Inbox | Reader/Thread | Composer      |
|  Search | Attachments | Outbox/Scheduled | Folders | Contacts | Calendar     |
|  Templates | Signatures | Rules | Follow-Up | Tasks | Analytics | Settings   |
+--------------------------------------+---------------------------------------+
                                       | StateFlow / UiEvents
+--------------------------------------v---------------------------------------+
|                         DOMAIN & ORCHESTRATION LAYER                         |
|  ViewModels (MVVM) | SyncEngine (per-account Mutex) | RuleEvaluator          |
|  SmartCategorizer | SearchQueryParser | HtmlSanitizer | SecurityInspector    |
|  TemplateEngine | BackupRestoreManager | NotificationManager                 |
+--------------------+---------------------------------------+-----------------+
                     |                                       |
+--------------------v-----------------+  +------------------v-----------------+
|       LOCAL PERSISTENCE LAYER        |  |     PROTOCOL & NETWORK LAYER       |
|  Room SQLite (ApexDatabase v1 + FTS4)|  |  EmailProvider Interface           |
|  Jetpack DataStore (Preferences)     |  |   ├── ImapEmailProvider (RFC3501)  |
|  KeystoreVault (AES-256-GCM)         |  |   ├── SmtpClient (RFC5321/MIME)    |
|  FileProvider (Attachments/Exports)  |  |   ├── Pop3EmailProvider (RFC1939)  |
|  WorkManager (Sync & Scheduled Send) |  |   ├── GmailEmailProvider (REST)    |
|                                      |  |   └── MicrosoftGraphProvider       |
|                                      |  |  OAuthPkceManager (RFC 7636)       |
+--------------------------------------+  +------------------------------------+
```

## 2. Module / Package Dependency Diagram

```text
app (MainActivity, ApexMailApplication, ApexAppContainer, NavigationGraph)
 ├── feature.* (onboarding, accounts, inbox, reader, compose, folders, search,
 │              attachments, contacts, templates, signatures, rules, outbox,
 │              scheduled, followup, tasks, calendar, analytics, backup, settings)
 │     ├── depends on -> core.designsystem
 │     ├── depends on -> core.common
 │     ├── depends on -> core.database (via repositories)
 │     ├── depends on -> core.datastore
 │     ├── depends on -> core.sync
 │     └── depends on -> core.security
 ├── core.sync (SyncEngine, WorkManager workers, PendingOperationQueue)
 │     ├── depends on -> core.email (EmailProvider abstraction)
 │     ├── depends on -> providers.{imap, smtp, pop3, gmail, microsoft}
 │     ├── depends on -> core.database
 │     ├── depends on -> core.security
 │     └── depends on -> core.notifications
 └── providers.*
       ├── depends on -> core.email
       ├── depends on -> core.security
       └── depends on -> core.common
```

## 3. Database Entity Relationship Diagram (Normalized Room Schema)

```text
email_accounts (PK id)
  ├── 1:1 account_settings (FK account_id)
  ├── 1:N account_identities (FK account_id)
  ├── 1:N email_folders (FK account_id, UNIQUE(account_id, remote_path))
  │         └── 1:N sync_state (FK account_id, folder_id)
  ├── 1:N email_threads (FK account_id)
  ├── 1:N email_messages (FK account_id, folder_id, thread_id;
  │         UNIQUE(account_id, folder_id, uid_validity, remote_uid))
  │         ├── FTS4 email_messages_fts (contentEntity = email_messages)
  │         ├── N:M message_folder_mappings (FK message_id, folder_id)
  │         ├── N:M message_label_mappings (FK message_id, label_id)
  │         ├── 1:N email_recipients (FK message_id)
  │         ├── 1:N email_attachments (FK message_id)
  │         │         └── 0:1 downloaded_files (FK attachment_id)
  │         ├── 0:N email_reminders (FK message_id)
  │         ├── 0:N email_tasks (FK message_id)
  │         └── 0:1 follow_up_records (FK message_id)
  ├── 1:N email_labels (FK account_id)
  ├── 1:N email_drafts (FK account_id)
  ├── 1:N email_signatures (FK account_id)
  ├── 1:N scheduled_emails (FK account_id)
  ├── 1:N outgoing_queue (FK account_id)
  ├── 1:N pending_operations (FK account_id)
  └── 1:N sync_logs (FK account_id)

Global Tables:
  email_templates
  email_rules ── 1:N email_rule_conditions, 1:N email_rule_actions
  contacts ── 1:N contact_email_addresses
  contact_groups ── N:M contact_group_members (FK group_id, contact_id)
  blocked_senders | vip_senders | search_history | saved_searches | application_settings
```

## 4. Email Synchronization Workflow

1. Acquire per-account `Mutex` lock to prevent concurrent duplicate syncs.
2. Check network connectivity and token validity; refresh OAuth 2.0 access token via PKCE refresh token if expired.
3. Flush `pending_operations` queue (flag updates, moves, deletes) before pulling remote state.
4. Call `EmailProvider.fetchFolders()` and reconcile special-use attributes (`INBOX`, `SENT`, `DRAFTS`, `TRASH`, `JUNK`, `ARCHIVE`).
5. For each synchronized folder:
   - Inspect `UIDVALIDITY` (IMAP) or `historyId`/`deltaLink` (Gmail/Graph).
   - If `UIDVALIDITY` changed, clear stale UID mappings for that folder and trigger clean incremental re-index.
   - Fetch only new UIDs above `lastSyncedUid` within the configured sync window (7d..All).
   - Deduplicate by `(accountId, folderId, uidValidity, remoteUid)`.
   - Run `SmartCategorizer`, `SecurityInspector`, and local `RuleEvaluator`.
   - Update `sync_state` and write sanitized entry to `sync_logs`.
   - Dispatch notifications for new unread inbox messages respecting VIP, quiet hours, and channel settings.
6. On transient errors, apply exponential backoff (`2^attempt * baseDelay`, capped) and mark status honestly.

## 5. Authentication Workflow

- **OAuth 2.0 + PKCE (Gmail, Google Workspace, Outlook/Microsoft 365, Yahoo)**:
  1. Generate cryptographically random 64-byte `code_verifier` and `BASE64URL(SHA-256(code_verifier))` `code_challenge`.
  2. Open Chrome Custom Tabs to provider authorization endpoint with `state` CSRF nonce and `com.aistudio.apexmail://oauth2redirect`.
  3. Handle callback in `MainActivity.onNewIntent`, verify `state`, exchange code at token endpoint (no client secret embedded in APK).
  4. Encrypt access & refresh tokens with Android Keystore AES-256-GCM before persisting.
- **App Password / Credentials (iCloud, Zoho, Hostinger, cPanel, GoDaddy, Titan, Custom IMAP/SMTP/POP3)**:
  1. Auto-discover host/port via provider catalog, autoconfig XML, or DNS SRV.
  2. Validate TLS/STARTTLS connection for BOTH incoming and outgoing servers before saving.
  3. Encrypt password via Android Keystore AES-256-GCM; never log or store plaintext.

## 6. Provider Capability Matrix

| Provider | Protocol | Auth | Remote Folders | Labels | Server Flag Sync | Server Search | Delta/IDLE | Notes |
|---|---|---|---|---|---|---|---|---|
| Gmail / Workspace | Gmail API / IMAP | OAuth 2.0 PKCE / App Password | Virtual Labels | Yes | Yes | Yes | HistoryId / IDLE | Labels mapped without duplicate unread counts |
| Outlook / M365 / Exchange | Microsoft Graph / IMAP | OAuth 2.0 PKCE | Yes | Categories | Yes | Yes | DeltaLink | Supports shared/delegated extension |
| Yahoo / AOL | IMAP + SMTP | OAuth 2.0 / App Password | Yes | No | Yes | Yes | UID / IDLE | App password required if 2FA enabled |
| iCloud Mail | IMAP + SMTP | App-Specific Password | Yes | No | Yes | Yes | UID / IDLE | Requires Apple app-specific password |
| Zoho / Hostinger / cPanel / GoDaddy / Titan | IMAP + SMTP | Password / App Password | Yes | No | Yes | Yes | UID / IDLE | TLS 993 / 465 or STARTTLS 587 |
| Custom POP3 | POP3 + SMTP | Password | Local Only | No | Local Only | Local Only | UIDL | Remote folder & server flag actions disabled in UI |
| Proton Mail | Unsupported Directly | N/A | N/A | N/A | N/A | N/A | N/A | Clearly informs user Proton Bridge is desktop-only |

## 7. Screen Navigation Map

- **Entry**: `Splash` -> `AppLock` (if enabled) -> `Onboarding` (first launch) -> `MainShell`
- **MainShell Bottom Bar**: `Mail` | `Search` | `Tasks` | `Calendar` | `Settings`
- **Navigation Drawer**: Account Switcher, Unified/Personal/Official Inboxes, Unread, Starred, Important, Snoozed, Scheduled, Sent, Drafts, Outbox, Archive, Spam, Trash, Custom Folders, Attachments, Contacts, Templates, Signatures, Rules, Follow-Ups, Analytics, Manage Accounts.
- **Secondary Screens**: `EmailDetail` (Thread + Source + Security), `Compose`, `AddAccount` (Provider Select -> OAuth / Manual + Connection Test), `FolderManager`, `ContactGroups`, `SyncSettings`, `NotificationSettings`, `SecuritySettings`, `StorageManager`, `BackupRestore`, `GeneralSettings`, `Diagnostics`, `HelpSupport`, `About`.

## 8. Dependency Compatibility Matrix

| Component | Artifact / Library | Version |
|---|---|---|
| AGP / Kotlin / KSP | `com.android.application` / `kotlin` / `ksp` | `9.1.1` / `2.4.21` / `2.3.14` |
| Compose BOM | `androidx.compose:compose-bom` | `2024.09.00` |
| Navigation Compose | `androidx.navigation:navigation-compose` | `2.8.9` |
| Room + KTX + Paging | `androidx.room:room-*` | `2.7.0` |
| DataStore | `androidx.datastore:datastore-preferences` | `1.1.7` |
| WorkManager | `androidx.work:work-runtime-ktx` | `2.10.0` |
| Biometric | `androidx.biometric:biometric` | `1.1.0` |
| Custom Tabs | `androidx.browser:browser` | `1.8.0` |
| Paging 3 | `androidx.paging:paging-*` | `3.3.6` |
| Retrofit / OkHttp / Moshi | `retrofit` / `okhttp` / `moshi` | `2.12.0` / `4.10.0` / `1.15.2` |
| Coil | `io.coil-kt:coil-compose` | `2.7.0` |
| Testing | `junit` / `robolectric` / `coroutines-test` | `4.13.2` / `4.16.1` / `1.10.2` |

## 9. Development Roadmap & 10. Phase Acceptance Criteria

- **Phase 1 (Foundation)**: Normalized Room DB, DataStore, KeystoreVault, M3 Theme, Navigation, Account CRUD -> *Criteria*: App boots with zero crashes, encrypted credential round-trip passes tests.
- **Phase 2 (Core Email)**: IMAP4rev1, SMTP, POP3, Autoconfig, Connection Tester, Unified Inbox, Reader, Rich Composer, Folders -> *Criteria*: Real socket TLS/STARTTLS validation, sanitized WebView rendering, draft autosave, attachment management.
- **Phase 3 (Providers)**: Gmail REST API, Microsoft Graph, OAuth 2.0 PKCE, Capability Matrix -> *Criteria*: POP3 hides unsupported remote folder operations; Gmail labels prevent double-counting; Proton displays clear explanation.
- **Phase 4 (Offline & Background)**: Pending Operations Queue, Outbox, Scheduled Send, WorkManager, Notifications -> *Criteria*: Offline actions persist & replay cleanly; uncertain SMTP delivery prompts user rather than duplicating.
- **Phase 5 (Productivity)**: Templates, Signatures, Rules, Smart Categories, Follow-Ups, Tasks, Calendar/ICS, Contacts/VCF, Local Analytics -> *Criteria*: All productivity modules persist in Room and integrate with Inbox/Composer.
- **Phase 6 (Security & Optimization)**: Biometric/PIN Lock, HTML Sanitizer, Tracking Block, Encrypted Backup/Restore (no secrets), Storage Dashboard -> *Criteria*: No secrets in backups/logs, strict TLS, sanitized HTML.
- **Phase 7 (Verification & Release)**: JUnit + Robolectric test suite, R8/ProGuard rules, Privacy Policy, Play Data Safety, build verification -> *Criteria*: `compile_applet` and `gradle :app:testDebugUnitTest` pass 100%.
