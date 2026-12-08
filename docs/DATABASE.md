# Apex Mail — Database Documentation

## Schema Overview
Apex Mail uses a normalized **Room SQLite** database (`apex_mail.db`, schema version 1) with foreign keys, composite indexes, unique constraints, and an FTS4 virtual table (`email_messages_fts`) for sub-millisecond full-text local search.

### Core Tables (35 Entities)
1. `email_accounts` — Account metadata, protocol type, host/port/TLS settings, encrypted credential key aliases (never raw secrets), classification (`PERSONAL` / `BUSINESS`), accent color, sync & active flags.
2. `account_settings` — Per-account sync window, frequency, notification channel preferences, Wi-Fi-only attachment toggle, auto-download limit.
3. `account_identities` — Authorized sender aliases and reply-to addresses per account.
4. `email_folders` — Normalized folder hierarchy with `specialUse` (`INBOX`, `SENT`, `DRAFTS`, `TRASH`, `JUNK`, `ARCHIVE`, `CUSTOM`), parent path, unread/total counts, pinned/hidden/subscribed/sync flags.
5. `email_threads` — Conversation grouping with participant summary, latest timestamp, unread count, message count.
6. `email_messages` — Message headers, sender/recipients, preview, cached plain/HTML body, remote UID, UIDVALIDITY, flags (`isRead`, `isStarred`, `isImportant`, `isDraft`, `isSnoozed`, `isArchived`), smart category, security verdict (SPF/DKIM/DMARC/phishing score), snooze timestamp. Indexed on `(accountId, folderId, receivedAt)`, `(threadId)`, `(remoteMessageId)`, and unique on `(accountId, folderId, uidValidity, remoteUid)` when remoteUid > 0.
7. `email_messages_fts` — Room `@Fts4(contentEntity = EmailMessageEntity::class)` indexing subject, senderName, senderEmail, recipientSummary, bodyPlain, and preview.
8. `message_folder_mappings` / `email_labels` / `message_label_mappings` — Multi-label support (essential for Gmail so one message is never duplicated across folders).
9. `email_recipients`, `email_attachments`, `downloaded_files` — Normalized recipient lists and attachment metadata; binary payloads are stored on disk under `filesDir/attachments/` and never as SQLite BLOBs.
10. `email_drafts`, `outgoing_queue`, `scheduled_emails`, `pending_operations` — Offline-first composition, retry tracking, uncertain delivery detection, and queued remote operations.
11. `email_signatures`, `email_templates`, `email_rules`, `email_rule_conditions`, `email_rule_actions` — Business productivity and local automation.
12. `contacts`, `contact_email_addresses`, `contact_groups`, `contact_group_members` — Local address book and distribution lists.
13. `email_reminders`, `email_tasks`, `follow_up_records` — Action tracking linked to emails.
14. `blocked_senders`, `vip_senders`, `search_history`, `saved_searches`, `sync_state`, `sync_logs`, `application_settings`.

## Migration Policy
- Never use `fallbackToDestructiveMigration()` in production builds.
- Explicit `Migration(from, to)` objects are registered in `ApexDatabaseMigrations.ALL_MIGRATIONS`.
