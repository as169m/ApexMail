package com.example.apexmail.core.database

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class CategoryCount(val smartCategory: String, val count: Int)
data class AccountCount(val accountId: Long, val count: Int, val unreadCount: Int)
data class SenderCount(val senderEmail: String, val senderName: String, val count: Int)
data class AccountStorageSummary(val accountId: Long, val messageBytes: Long, val attachmentBytes: Long)

@Dao
interface AccountDao {
    @Query("SELECT * FROM email_accounts ORDER BY is_default_sending DESC, created_at ASC")
    fun observeAll(): Flow<List<EmailAccountEntity>>

    @Query("SELECT * FROM email_accounts WHERE is_enabled = 1 ORDER BY is_default_sending DESC, created_at ASC")
    suspend fun getEnabledAccounts(): List<EmailAccountEntity>

    @Query("SELECT * FROM email_accounts")
    suspend fun getAllSync(): List<EmailAccountEntity>

    @Query("SELECT * FROM email_accounts WHERE id = :id")
    suspend fun getById(id: Long): EmailAccountEntity?

    @Query("SELECT * FROM email_accounts WHERE email_address = :email LIMIT 1")
    suspend fun getByEmail(email: String): EmailAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: EmailAccountEntity): Long

    @Update
    suspend fun update(account: EmailAccountEntity)

    @Query("UPDATE email_accounts SET is_default_sending = 0")
    suspend fun clearDefaultSending()

    @Query("UPDATE email_accounts SET is_default_sending = 1 WHERE id = :accountId")
    suspend fun markDefaultSending(accountId: Long)

    @Query("UPDATE email_accounts SET last_synced_at = :timestamp, last_sync_error = :error WHERE id = :accountId")
    suspend fun updateSyncStatus(accountId: Long, timestamp: Long, error: String?)

    @Query("UPDATE email_accounts SET requires_reauth = :requiresReauth WHERE id = :accountId")
    suspend fun setRequiresReauth(accountId: Long, requiresReauth: Boolean)

    @Query("DELETE FROM email_accounts WHERE id = :accountId")
    suspend fun deleteById(accountId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: AccountSettingsEntity): Long

    @Query("SELECT * FROM account_settings WHERE account_id = :accountId LIMIT 1")
    suspend fun getSettings(accountId: Long): AccountSettingsEntity?

    @Query("SELECT * FROM account_identities WHERE account_id = :accountId ORDER BY is_default DESC")
    fun observeIdentities(accountId: Long): Flow<List<AccountIdentityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIdentity(identity: AccountIdentityEntity): Long

    @Query("DELETE FROM account_identities WHERE id = :id")
    suspend fun deleteIdentity(id: Long)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM email_folders ORDER BY is_pinned DESC, sort_order ASC, display_name ASC")
    fun observeAll(): Flow<List<EmailFolderEntity>>

    @Query("SELECT * FROM email_folders WHERE account_id = :accountId ORDER BY is_pinned DESC, sort_order ASC, display_name ASC")
    fun observeForAccount(accountId: Long): Flow<List<EmailFolderEntity>>

    @Query("SELECT * FROM email_folders WHERE account_id = :accountId")
    suspend fun getForAccount(accountId: Long): List<EmailFolderEntity>

    @Query("SELECT * FROM email_folders WHERE account_id = :accountId AND special_use = :specialUse LIMIT 1")
    suspend fun getBySpecialUse(accountId: Long, specialUse: String): EmailFolderEntity?

    @Query("SELECT * FROM email_folders WHERE id = :folderId")
    suspend fun getById(folderId: Long): EmailFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: EmailFolderEntity): Long

    @Update
    suspend fun update(folder: EmailFolderEntity)

    @Query("DELETE FROM email_folders WHERE id = :folderId")
    suspend fun deleteById(folderId: Long)

    @Query("UPDATE email_folders SET unread_count = (SELECT COUNT(*) FROM email_messages WHERE folder_id = :folderId AND is_read = 0 AND is_trash = 0), total_count = (SELECT COUNT(*) FROM email_messages WHERE folder_id = :folderId) WHERE id = :folderId")
    suspend fun recalculateCounts(folderId: Long)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM email_messages WHERE is_trash = 0 AND is_spam = 0 AND is_archived = 0 AND is_draft = 0 AND is_sent = 0 AND (snoozed_until IS NULL OR snoozed_until <= :now) ORDER BY received_at DESC LIMIT :limit")
    fun observeUnifiedInbox(now: Long = System.currentTimeMillis(), limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE is_trash = 0 AND is_spam = 0 ORDER BY received_at DESC")
    fun pagingUnifiedInbox(): PagingSource<Int, EmailMessageEntity>

    @Query("""
        SELECT m.* FROM email_messages m
        INNER JOIN email_accounts a ON a.id = m.account_id
        WHERE a.classification = :classification AND a.is_enabled = 1
          AND m.is_trash = 0 AND m.is_spam = 0 AND m.is_archived = 0 AND m.is_draft = 0 AND m.is_sent = 0
        ORDER BY m.received_at DESC LIMIT :limit
    """)
    fun observeByClassification(classification: String, limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE account_id = :accountId AND is_trash = 0 AND is_spam = 0 AND is_archived = 0 AND is_draft = 0 AND is_sent = 0 ORDER BY received_at DESC LIMIT :limit")
    fun observeByAccount(accountId: Long, limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE folder_id = :folderId ORDER BY received_at DESC LIMIT :limit")
    fun observeByFolder(folderId: Long, limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE is_read = 0 AND is_trash = 0 AND is_spam = 0 ORDER BY received_at DESC LIMIT :limit")
    fun observeUnread(limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE is_starred = 1 AND is_trash = 0 ORDER BY received_at DESC LIMIT :limit")
    fun observeStarred(limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE is_important = 1 AND is_trash = 0 ORDER BY received_at DESC LIMIT :limit")
    fun observeImportant(limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE has_attachments = 1 AND is_trash = 0 ORDER BY received_at DESC LIMIT :limit")
    fun observeWithAttachments(limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE is_sent = 1 AND is_trash = 0 ORDER BY sent_at DESC LIMIT :limit")
    fun observeSent(limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE is_archived = 1 AND is_trash = 0 ORDER BY received_at DESC LIMIT :limit")
    fun observeArchived(limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE is_spam = 1 ORDER BY received_at DESC LIMIT :limit")
    fun observeSpam(limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE is_trash = 1 ORDER BY received_at DESC LIMIT :limit")
    fun observeTrash(limit: Int = 250): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE snoozed_until IS NOT NULL AND snoozed_until > :now AND is_trash = 0 ORDER BY snoozed_until ASC")
    fun observeSnoozed(now: Long = System.currentTimeMillis()): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE id = :messageId")
    fun observeById(messageId: Long): Flow<EmailMessageEntity?>

    @Query("SELECT * FROM email_messages WHERE id = :messageId")
    suspend fun getById(messageId: Long): EmailMessageEntity?

    @Query("SELECT * FROM email_messages WHERE thread_id = :threadId ORDER BY received_at ASC")
    fun observeThreadMessages(threadId: Long): Flow<List<EmailMessageEntity>>

    @Query("SELECT * FROM email_messages WHERE account_id = :accountId ORDER BY received_at DESC")
    suspend fun getAllForAccount(accountId: Long): List<EmailMessageEntity>

    @Query("""
        SELECT m.* FROM email_messages m
        JOIN email_messages_fts fts ON m.id = fts.rowid
        WHERE email_messages_fts MATCH :ftsQuery
        ORDER BY m.received_at DESC LIMIT 150
    """)
    suspend fun searchFts(ftsQuery: String): List<EmailMessageEntity>

    @Query("SELECT * FROM email_messages ORDER BY received_at DESC LIMIT 500")
    suspend fun getRecentForFiltering(): List<EmailMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: EmailMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<EmailMessageEntity>): List<Long>

    @Update
    suspend fun update(message: EmailMessageEntity)

    @Query("UPDATE email_messages SET is_read = :isRead WHERE id IN (:ids)")
    suspend fun setRead(ids: List<Long>, isRead: Boolean)

    @Query("UPDATE email_messages SET is_read = 1 WHERE folder_id = :folderId")
    suspend fun markFolderAsRead(folderId: Long)

    @Query("UPDATE email_messages SET is_starred = :starred WHERE id = :id")
    suspend fun setStarred(id: Long, starred: Boolean)

    @Query("UPDATE email_messages SET is_important = :important WHERE id = :id")
    suspend fun setImportant(id: Long, important: Boolean)

    @Query("UPDATE email_messages SET is_archived = 1, is_trash = 0, is_spam = 0 WHERE id IN (:ids)")
    suspend fun archiveMessages(ids: List<Long>)

    @Query("UPDATE email_messages SET is_trash = 1, is_archived = 0 WHERE id IN (:ids)")
    suspend fun moveToTrash(ids: List<Long>)

    @Query("UPDATE email_messages SET is_spam = 1, is_archived = 0 WHERE id IN (:ids)")
    suspend fun reportSpam(ids: List<Long>)

    @Query("UPDATE email_messages SET snoozed_until = :snoozedUntil WHERE id = :id")
    suspend fun snoozeMessage(id: Long, snoozedUntil: Long?)

    @Query("UPDATE email_messages SET folder_id = :folderId, is_trash = 0, is_spam = 0, is_archived = 0 WHERE id IN (:ids)")
    suspend fun moveToFolder(ids: List<Long>, folderId: Long)

    @Query("UPDATE email_messages SET smart_category = :category WHERE id = :id")
    suspend fun updateCategory(id: Long, category: String)

    @Query("DELETE FROM email_messages WHERE id IN (:ids)")
    suspend fun deletePermanently(ids: List<Long>)

    @Query("DELETE FROM email_messages WHERE is_trash = 1")
    suspend fun emptyTrash()

    @Query("DELETE FROM email_messages WHERE is_spam = 1")
    suspend fun emptySpam()

    @Query("DELETE FROM email_messages WHERE account_id = :accountId AND preserve_offline = 0")
    suspend fun clearAccountCache(accountId: Long)

    @Query("DELETE FROM email_messages WHERE received_at < :cutoffMillis AND preserve_offline = 0")
    suspend fun deleteOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM email_messages WHERE account_id = :accountId AND folder_id = :folderId")
    suspend fun deleteForFolder(accountId: Long, folderId: Long)

    // Analytics & unread counters
    @Query("SELECT COUNT(*) FROM email_messages WHERE is_trash = 0 AND is_spam = 0")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM email_messages WHERE is_read = 0 AND is_trash = 0 AND is_spam = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM email_messages WHERE received_at >= :sinceMillis AND is_sent = 0 AND is_trash = 0")
    fun observeReceivedSinceCount(sinceMillis: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM email_messages WHERE sent_at >= :sinceMillis AND is_sent = 1 AND is_trash = 0")
    fun observeSentSinceCount(sinceMillis: Long): Flow<Int>

    @Query("SELECT smart_category AS smartCategory, COUNT(*) AS count FROM email_messages WHERE is_trash = 0 GROUP BY smart_category ORDER BY count DESC")
    fun observeCountsByCategory(): Flow<List<CategoryCount>>

    @Query("SELECT account_id AS accountId, COUNT(*) AS count, SUM(CASE WHEN is_read = 0 THEN 1 ELSE 0 END) AS unreadCount FROM email_messages WHERE is_trash = 0 GROUP BY account_id")
    fun observeCountsByAccount(): Flow<List<AccountCount>>

    @Query("SELECT sender_email AS senderEmail, sender_name AS senderName, COUNT(*) AS count FROM email_messages WHERE is_sent = 0 AND is_trash = 0 GROUP BY sender_email ORDER BY count DESC LIMIT 10")
    fun observeTopSenders(): Flow<List<SenderCount>>

    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM email_messages")
    fun observeTotalMessageBytes(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThread(thread: EmailThreadEntity): Long

    @Query("SELECT * FROM email_threads WHERE account_id = :accountId AND thread_key = :threadKey LIMIT 1")
    suspend fun getThreadByKey(accountId: Long, threadKey: String): EmailThreadEntity?
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM email_attachments ORDER BY created_at DESC")
    fun observeAll(): Flow<List<EmailAttachmentEntity>>

    @Query("SELECT * FROM email_attachments WHERE message_id = :messageId")
    fun observeForMessage(messageId: Long): Flow<List<EmailAttachmentEntity>>

    @Query("SELECT * FROM email_attachments WHERE message_id = :messageId")
    suspend fun getForMessage(messageId: Long): List<EmailAttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(attachment: EmailAttachmentEntity): Long

    @Query("UPDATE email_attachments SET is_downloaded = 1, local_path = :localPath WHERE id = :id")
    suspend fun markDownloaded(id: Long, localPath: String)

    @Query("UPDATE email_attachments SET is_downloaded = 0, local_path = NULL")
    suspend fun clearAllDownloads()

    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM email_attachments WHERE is_downloaded = 1")
    fun observeDownloadedBytes(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownloadedFile(file: DownloadedFileEntity)
}

@Dao
interface DraftOutboxDao {
    @Query("SELECT * FROM email_drafts ORDER BY updated_at DESC")
    fun observeDrafts(): Flow<List<EmailDraftEntity>>

    @Query("SELECT * FROM email_drafts WHERE id = :id")
    suspend fun getDraft(id: Long): EmailDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(draft: EmailDraftEntity): Long

    @Query("DELETE FROM email_drafts WHERE id = :id")
    suspend fun deleteDraft(id: Long)

    @Query("SELECT * FROM outgoing_queue ORDER BY created_at DESC")
    fun observeOutbox(): Flow<List<OutgoingQueueEntity>>

    @Query("SELECT * FROM outgoing_queue WHERE status IN ('PENDING', 'FAILED') ORDER BY created_at ASC")
    suspend fun getPendingOutbox(): List<OutgoingQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOutbox(item: OutgoingQueueEntity): Long

    @Update
    suspend fun updateOutbox(item: OutgoingQueueEntity)

    @Query("DELETE FROM outgoing_queue WHERE id = :id")
    suspend fun deleteOutbox(id: Long)

    @Query("SELECT * FROM scheduled_emails ORDER BY scheduled_at ASC")
    fun observeScheduled(): Flow<List<ScheduledEmailEntity>>

    @Query("SELECT * FROM scheduled_emails WHERE status = 'PENDING' AND scheduled_at <= :now")
    suspend fun getDueScheduled(now: Long): List<ScheduledEmailEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduled(item: ScheduledEmailEntity): Long

    @Update
    suspend fun updateScheduled(item: ScheduledEmailEntity)

    @Query("DELETE FROM scheduled_emails WHERE id = :id")
    suspend fun deleteScheduled(id: Long)

    @Query("SELECT * FROM pending_operations ORDER BY created_at DESC")
    fun observePendingOperations(): Flow<List<PendingOperationEntity>>

    @Query("SELECT * FROM pending_operations WHERE account_id = :accountId AND status = 'PENDING' ORDER BY created_at ASC")
    suspend fun getPendingForAccount(accountId: Long): List<PendingOperationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingOp(op: PendingOperationEntity): Long

    @Update
    suspend fun updatePendingOp(op: PendingOperationEntity)

    @Query("DELETE FROM pending_operations WHERE status = 'COMPLETED'")
    suspend fun pruneCompletedOps()
}

@Dao
interface ProductivityDao {
    // Templates
    @Query("SELECT * FROM email_templates ORDER BY is_default DESC, name ASC")
    fun observeTemplates(): Flow<List<EmailTemplateEntity>>

    @Query("SELECT * FROM email_templates")
    suspend fun getTemplatesSync(): List<EmailTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: EmailTemplateEntity): Long

    @Query("DELETE FROM email_templates WHERE id = :id")
    suspend fun deleteTemplate(id: Long)

    // Signatures
    @Query("SELECT * FROM email_signatures ORDER BY default_for_new DESC, name ASC")
    fun observeSignatures(): Flow<List<EmailSignatureEntity>>

    @Query("SELECT * FROM email_signatures")
    suspend fun getSignaturesSync(): List<EmailSignatureEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSignature(signature: EmailSignatureEntity): Long

    @Query("DELETE FROM email_signatures WHERE id = :id")
    suspend fun deleteSignature(id: Long)

    // Rules
    @Query("SELECT * FROM email_rules ORDER BY priority ASC, id ASC")
    fun observeRules(): Flow<List<EmailRuleEntity>>

    @Query("SELECT * FROM email_rules WHERE is_enabled = 1 ORDER BY priority ASC")
    suspend fun getEnabledRules(): List<EmailRuleEntity>

    @Query("SELECT * FROM email_rule_conditions WHERE rule_id = :ruleId")
    suspend fun getRuleConditions(ruleId: Long): List<EmailRuleConditionEntity>

    @Query("SELECT * FROM email_rule_actions WHERE rule_id = :ruleId")
    suspend fun getRuleActions(ruleId: Long): List<EmailRuleActionEntity>

    @Query("SELECT * FROM email_rule_conditions")
    fun observeAllRuleConditions(): Flow<List<EmailRuleConditionEntity>>

    @Query("SELECT * FROM email_rule_actions")
    fun observeAllRuleActions(): Flow<List<EmailRuleActionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: EmailRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCondition(condition: EmailRuleConditionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAction(action: EmailRuleActionEntity): Long

    @Query("DELETE FROM email_rule_conditions WHERE rule_id = :ruleId")
    suspend fun clearRuleConditions(ruleId: Long)

    @Query("DELETE FROM email_rule_actions WHERE rule_id = :ruleId")
    suspend fun clearRuleActions(ruleId: Long)

    @Query("DELETE FROM email_rules WHERE id = :id")
    suspend fun deleteRule(id: Long)

    @Query("UPDATE email_rules SET execution_count = execution_count + 1, last_executed_at = :timestamp WHERE id = :ruleId")
    suspend fun recordRuleExecution(ruleId: Long, timestamp: Long)

    // Tasks
    @Query("SELECT * FROM email_tasks ORDER BY is_completed ASC, due_at ASC, created_at DESC")
    fun observeTasks(): Flow<List<EmailTaskEntity>>

    @Query("SELECT * FROM email_tasks")
    suspend fun getTasksSync(): List<EmailTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: EmailTaskEntity): Long

    @Query("UPDATE email_tasks SET is_completed = :completed WHERE id = :id")
    suspend fun setTaskCompleted(id: Long, completed: Boolean)

    @Query("DELETE FROM email_tasks WHERE id = :id")
    suspend fun deleteTask(id: Long)

    // Reminders
    @Query("SELECT * FROM email_reminders ORDER BY is_completed ASC, remind_at ASC")
    fun observeReminders(): Flow<List<EmailReminderEntity>>

    @Query("SELECT * FROM email_reminders")
    suspend fun getRemindersSync(): List<EmailReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: EmailReminderEntity): Long

    @Query("UPDATE email_reminders SET is_completed = :completed WHERE id = :id")
    suspend fun setReminderCompleted(id: Long, completed: Boolean)

    @Query("DELETE FROM email_reminders WHERE id = :id")
    suspend fun deleteReminder(id: Long)

    // Follow-Ups
    @Query("SELECT * FROM follow_up_records ORDER BY is_completed ASC, follow_up_at ASC")
    fun observeFollowUps(): Flow<List<FollowUpRecordEntity>>

    @Query("SELECT * FROM follow_up_records")
    suspend fun getFollowUpsSync(): List<FollowUpRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFollowUp(record: FollowUpRecordEntity): Long

    @Query("UPDATE follow_up_records SET is_completed = :completed WHERE id = :id")
    suspend fun setFollowUpCompleted(id: Long, completed: Boolean)

    @Query("DELETE FROM follow_up_records WHERE id = :id")
    suspend fun deleteFollowUp(id: Long)
}

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY is_favorite DESC, full_name ASC")
    fun observeAll(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts ORDER BY interaction_count DESC, last_contacted_at DESC LIMIT 12")
    fun observeFrequent(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts")
    suspend fun getAllSync(): List<ContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContact(contact: ContactEntity): Long

    @Query("DELETE FROM contacts WHERE id = :id")
    suspend fun deleteContact(id: Long)

    @Query("SELECT * FROM contact_email_addresses WHERE contact_id = :contactId")
    suspend fun getExtraEmails(contactId: Long): List<ContactEmailAddressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExtraEmail(email: ContactEmailAddressEntity)

    @Query("SELECT * FROM contact_groups ORDER BY name ASC")
    fun observeGroups(): Flow<List<ContactGroupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: ContactGroupEntity): Long

    @Query("DELETE FROM contact_groups WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addGroupMember(member: ContactGroupMemberEntity)

    @Query("DELETE FROM contact_group_members WHERE group_id = :groupId AND contact_id = :contactId")
    suspend fun removeGroupMember(groupId: Long, contactId: Long)

    @Query("""
        SELECT c.* FROM contacts c
        INNER JOIN contact_group_members m ON m.contact_id = c.id
        WHERE m.group_id = :groupId ORDER BY c.full_name ASC
    """)
    fun observeGroupMembers(groupId: Long): Flow<List<ContactEntity>>

    @Query("SELECT * FROM blocked_senders ORDER BY created_at DESC")
    fun observeBlockedSenders(): Flow<List<BlockedSenderEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun blockSender(blocked: BlockedSenderEntity)

    @Query("DELETE FROM blocked_senders WHERE email_address = :email")
    suspend fun unblockSender(email: String)

    @Query("SELECT EXISTS(SELECT 1 FROM blocked_senders WHERE LOWER(email_address) = LOWER(:email))")
    suspend fun isSenderBlocked(email: String): Boolean

    @Query("SELECT * FROM vip_senders ORDER BY display_name ASC")
    fun observeVipSenders(): Flow<List<VipSenderEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addVipSender(vip: VipSenderEntity)

    @Query("DELETE FROM vip_senders WHERE email_address = :email")
    suspend fun removeVipSender(email: String)

    @Query("SELECT EXISTS(SELECT 1 FROM vip_senders WHERE LOWER(email_address) = LOWER(:email))")
    suspend fun isVipSender(email: String): Boolean
}

@Dao
interface DiagnosticsSearchDao {
    @Query("SELECT * FROM sync_state WHERE account_id = :accountId AND folder_id = :folderId LIMIT 1")
    suspend fun getSyncState(accountId: Long, folderId: Long): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncState(state: SyncStateEntity)

    @Query("DELETE FROM sync_state WHERE account_id = :accountId")
    suspend fun clearSyncStateForAccount(accountId: Long)

    @Query("SELECT * FROM sync_logs ORDER BY timestamp DESC LIMIT 150")
    fun observeLogs(): Flow<List<SyncLogEntity>>

    @Query("SELECT * FROM sync_logs ORDER BY timestamp DESC LIMIT 200")
    suspend fun getLogsSync(): List<SyncLogEntity>

    @Insert
    suspend fun insertLog(log: SyncLogEntity)

    @Query("DELETE FROM sync_logs")
    suspend fun clearLogs()

    @Query("SELECT * FROM search_history ORDER BY searched_at DESC LIMIT 15")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addSearchHistory(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    @Query("SELECT * FROM saved_searches ORDER BY created_at DESC")
    fun observeSavedSearches(): Flow<List<SavedSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedSearch(saved: SavedSearchEntity)

    @Query("DELETE FROM saved_searches WHERE id = :id")
    suspend fun deleteSavedSearch(id: Long)

    @Query("SELECT * FROM email_labels WHERE account_id = :accountId ORDER BY name ASC")
    fun observeLabels(accountId: Long): Flow<List<EmailLabelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLabel(label: EmailLabelEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun attachLabel(mapping: MessageLabelMappingEntity)

    @Query("DELETE FROM message_label_mappings WHERE message_id = :messageId AND label_id = :labelId")
    suspend fun detachLabel(messageId: Long, labelId: Long)
}
