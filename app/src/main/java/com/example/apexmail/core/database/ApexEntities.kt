package com.example.apexmail.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "email_accounts",
    indices = [Index(value = ["email_address"], unique = true)]
)
data class EmailAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "email_address") val emailAddress: String,
    val nickname: String = "",
    @ColumnInfo(name = "avatar_uri") val avatarUri: String? = null,
    @ColumnInfo(name = "provider_id") val providerId: String,
    val classification: String = "PERSONAL", // PERSONAL | BUSINESS
    @ColumnInfo(name = "color_hex") val colorHex: Long = 0xFF2563EB,
    @ColumnInfo(name = "incoming_protocol") val incomingProtocol: String = "IMAP",
    @ColumnInfo(name = "incoming_host") val incomingHost: String,
    @ColumnInfo(name = "incoming_port") val incomingPort: Int = 993,
    @ColumnInfo(name = "incoming_security") val incomingSecurity: String = "SSL_TLS",
    @ColumnInfo(name = "incoming_username") val incomingUsername: String,
    @ColumnInfo(name = "outgoing_host") val outgoingHost: String,
    @ColumnInfo(name = "outgoing_port") val outgoingPort: Int = 465,
    @ColumnInfo(name = "outgoing_security") val outgoingSecurity: String = "SSL_TLS",
    @ColumnInfo(name = "outgoing_username") val outgoingUsername: String,
    @ColumnInfo(name = "use_incoming_credentials_for_smtp") val useIncomingForSmtp: Boolean = true,
    @ColumnInfo(name = "auth_method") val authMethod: String = "PASSWORD",
    @ColumnInfo(name = "oauth_client_id") val oauthClientId: String = "",
    @ColumnInfo(name = "token_expires_at") val tokenExpiresAt: Long = 0L,
    @ColumnInfo(name = "reply_to") val replyTo: String = "",
    @ColumnInfo(name = "default_signature_id") val defaultSignatureId: Long? = null,
    @ColumnInfo(name = "is_default_sending") val isDefaultSending: Boolean = false,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "requires_reauth") val requiresReauth: Boolean = false,
    @ColumnInfo(name = "connection_timeout_sec") val connectionTimeoutSec: Int = 20,
    @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long = 0L,
    @ColumnInfo(name = "last_sync_error") val lastSyncError: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "account_settings",
    foreignKeys = [ForeignKey(
        entity = EmailAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["account_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["account_id"], unique = true)]
)
data class AccountSettingsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "sync_frequency_minutes") val syncFrequencyMinutes: Int = 15,
    @ColumnInfo(name = "sync_window_days") val syncWindowDays: Int = 30,
    @ColumnInfo(name = "sync_limit_count") val syncLimitCount: Int = 250,
    @ColumnInfo(name = "notifications_enabled") val notificationsEnabled: Boolean = true,
    @ColumnInfo(name = "vibrate_enabled") val vibrateEnabled: Boolean = true,
    @ColumnInfo(name = "wifi_only_download") val wifiOnlyDownload: Boolean = true,
    @ColumnInfo(name = "auto_download_max_kb") val autoDownloadMaxKb: Int = 2048
)

@Entity(
    tableName = "account_identities",
    foreignKeys = [ForeignKey(
        entity = EmailAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["account_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["account_id"])]
)
data class AccountIdentityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "email_address") val emailAddress: String,
    @ColumnInfo(name = "reply_to") val replyTo: String = "",
    @ColumnInfo(name = "signature_id") val signatureId: Long? = null,
    @ColumnInfo(name = "is_default") val isDefault: Boolean = false
)

@Entity(
    tableName = "email_folders",
    foreignKeys = [ForeignKey(
        entity = EmailAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["account_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [
        Index(value = ["account_id"]),
        Index(value = ["account_id", "remote_path"], unique = true)
    ]
)
data class EmailFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "remote_path") val remotePath: String,
    @ColumnInfo(name = "parent_path") val parentPath: String? = null,
    @ColumnInfo(name = "special_use") val specialUse: String = "CUSTOM",
    @ColumnInfo(name = "unread_count") val unreadCount: Int = 0,
    @ColumnInfo(name = "total_count") val totalCount: Int = 0,
    @ColumnInfo(name = "is_subscribed") val isSubscribed: Boolean = true,
    @ColumnInfo(name = "is_pinned") val isPinned: Boolean = false,
    @ColumnInfo(name = "is_hidden") val isHidden: Boolean = false,
    @ColumnInfo(name = "sync_enabled") val syncEnabled: Boolean = true,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0
)

@Entity(
    tableName = "email_threads",
    foreignKeys = [ForeignKey(
        entity = EmailAccountEntity::class,
        parentColumns = ["id"],
        childColumns = ["account_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [
        Index(value = ["account_id"]),
        Index(value = ["account_id", "thread_key"], unique = true)
    ]
)
data class EmailThreadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "thread_key") val threadKey: String,
    val subject: String,
    @ColumnInfo(name = "participant_summary") val participantSummary: String,
    @ColumnInfo(name = "message_count") val messageCount: Int = 1,
    @ColumnInfo(name = "unread_count") val unreadCount: Int = 0,
    @ColumnInfo(name = "latest_received_at") val latestReceivedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "email_messages",
    foreignKeys = [
        ForeignKey(
            entity = EmailAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = EmailFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folder_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["account_id", "folder_id", "received_at"]),
        Index(value = ["folder_id"]),
        Index(value = ["thread_id"]),
        Index(value = ["remote_message_id"]),
        Index(value = ["account_id", "folder_id", "uid_validity", "remote_uid"], unique = true),
        Index(value = ["received_at"]),
        Index(value = ["smart_category"])
    ]
)
data class EmailMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "folder_id") val folderId: Long,
    @ColumnInfo(name = "thread_id") val threadId: Long? = null,
    @ColumnInfo(name = "remote_uid") val remoteUid: Long = 0L,
    @ColumnInfo(name = "uid_validity") val uidValidity: Long = 0L,
    @ColumnInfo(name = "provider_message_id") val providerMessageId: String = "",
    @ColumnInfo(name = "remote_message_id") val remoteMessageId: String = "",
    @ColumnInfo(name = "in_reply_to") val inReplyTo: String? = null,
    val references: String? = null,
    @ColumnInfo(name = "sender_name") val senderName: String,
    @ColumnInfo(name = "sender_email") val senderEmail: String,
    @ColumnInfo(name = "reply_to") val replyTo: String? = null,
    @ColumnInfo(name = "recipient_summary") val recipientSummary: String = "",
    @ColumnInfo(name = "cc_summary") val ccSummary: String = "",
    @ColumnInfo(name = "bcc_summary") val bccSummary: String = "",
    val subject: String,
    val preview: String,
    @ColumnInfo(name = "body_plain") val bodyPlain: String = "",
    @ColumnInfo(name = "body_html") val bodyHtml: String? = null,
    @ColumnInfo(name = "raw_headers") val rawHeaders: String = "",
    @ColumnInfo(name = "sent_at") val sentAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "received_at") val receivedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long = 0L,
    @ColumnInfo(name = "is_read") val isRead: Boolean = false,
    @ColumnInfo(name = "is_starred") val isStarred: Boolean = false,
    @ColumnInfo(name = "is_important") val isImportant: Boolean = false,
    @ColumnInfo(name = "is_draft") val isDraft: Boolean = false,
    @ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
    @ColumnInfo(name = "is_spam") val isSpam: Boolean = false,
    @ColumnInfo(name = "is_trash") val isTrash: Boolean = false,
    @ColumnInfo(name = "is_sent") val isSent: Boolean = false,
    @ColumnInfo(name = "has_attachments") val hasAttachments: Boolean = false,
    @ColumnInfo(name = "is_high_priority") val isHighPriority: Boolean = false,
    @ColumnInfo(name = "snoozed_until") val snoozedUntil: Long? = null,
    @ColumnInfo(name = "smart_category") val smartCategory: String = "PRIMARY",
    @ColumnInfo(name = "security_risk") val securityRisk: String = "SAFE",
    @ColumnInfo(name = "security_summary") val securitySummary: String = "",
    @ColumnInfo(name = "ics_payload") val icsPayload: String? = null,
    @ColumnInfo(name = "preserve_offline") val preserveOffline: Boolean = false,
    @ColumnInfo(name = "thread_message_count") val threadMessageCount: Int = 1
)

@Fts4(contentEntity = EmailMessageEntity::class)
@Entity(tableName = "email_messages_fts")
data class EmailMessageFtsEntity(
    val subject: String,
    @ColumnInfo(name = "sender_name") val senderName: String,
    @ColumnInfo(name = "sender_email") val senderEmail: String,
    @ColumnInfo(name = "recipient_summary") val recipientSummary: String,
    val preview: String,
    @ColumnInfo(name = "body_plain") val bodyPlain: String
)

@Entity(
    tableName = "message_folder_mappings",
    primaryKeys = ["message_id", "folder_id"],
    foreignKeys = [
        ForeignKey(entity = EmailMessageEntity::class, parentColumns = ["id"], childColumns = ["message_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = EmailFolderEntity::class, parentColumns = ["id"], childColumns = ["folder_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["folder_id"])]
)
data class MessageFolderMappingEntity(
    @ColumnInfo(name = "message_id") val messageId: Long,
    @ColumnInfo(name = "folder_id") val folderId: Long
)

@Entity(
    tableName = "email_recipients",
    foreignKeys = [ForeignKey(entity = EmailMessageEntity::class, parentColumns = ["id"], childColumns = ["message_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["message_id"]), Index(value = ["email_address"])]
)
data class EmailRecipientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "message_id") val messageId: Long,
    @ColumnInfo(name = "recipient_type") val recipientType: String, // TO | CC | BCC
    @ColumnInfo(name = "display_name") val displayName: String = "",
    @ColumnInfo(name = "email_address") val emailAddress: String
)

@Entity(
    tableName = "email_attachments",
    foreignKeys = [ForeignKey(entity = EmailMessageEntity::class, parentColumns = ["id"], childColumns = ["message_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["message_id"]), Index(value = ["file_name"])]
)
data class EmailAttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "message_id") val messageId: Long,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long = 0L,
    @ColumnInfo(name = "content_id") val contentId: String? = null,
    @ColumnInfo(name = "is_inline") val isInline: Boolean = false,
    @ColumnInfo(name = "local_path") val localPath: String? = null,
    @ColumnInfo(name = "is_downloaded") val isDownloaded: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "email_labels",
    foreignKeys = [ForeignKey(entity = EmailAccountEntity::class, parentColumns = ["id"], childColumns = ["account_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["account_id"])]
)
data class EmailLabelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    val name: String,
    @ColumnInfo(name = "remote_id") val remoteId: String = "",
    @ColumnInfo(name = "color_hex") val colorHex: Long = 0xFF7C3AED
)

@Entity(
    tableName = "message_label_mappings",
    primaryKeys = ["message_id", "label_id"],
    foreignKeys = [
        ForeignKey(entity = EmailMessageEntity::class, parentColumns = ["id"], childColumns = ["message_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = EmailLabelEntity::class, parentColumns = ["id"], childColumns = ["label_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["label_id"])]
)
data class MessageLabelMappingEntity(
    @ColumnInfo(name = "message_id") val messageId: Long,
    @ColumnInfo(name = "label_id") val labelId: Long
)

@Entity(
    tableName = "email_drafts",
    foreignKeys = [ForeignKey(entity = EmailAccountEntity::class, parentColumns = ["id"], childColumns = ["account_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["account_id"])]
)
data class EmailDraftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "from_identity") val fromIdentity: String = "",
    @ColumnInfo(name = "to_recipients") val toRecipients: String = "",
    @ColumnInfo(name = "cc_recipients") val ccRecipients: String = "",
    @ColumnInfo(name = "bcc_recipients") val bccRecipients: String = "",
    val subject: String = "",
    @ColumnInfo(name = "body_plain") val bodyPlain: String = "",
    @ColumnInfo(name = "body_html") val bodyHtml: String = "",
    @ColumnInfo(name = "is_html") val isHtml: Boolean = true,
    @ColumnInfo(name = "attachment_paths") val attachmentPaths: String = "",
    @ColumnInfo(name = "in_reply_to") val inReplyTo: String? = null,
    @ColumnInfo(name = "is_high_priority") val isHighPriority: Boolean = false,
    @ColumnInfo(name = "request_read_receipt") val requestReadReceipt: Boolean = false,
    @ColumnInfo(name = "remote_draft_id") val remoteDraftId: String? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "email_signatures",
    indices = [Index(value = ["account_id"])]
)
data class EmailSignatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long? = null,
    val name: String,
    @ColumnInfo(name = "signature_type") val signatureType: String = "PERSONAL", // PERSONAL | OFFICIAL | COMPANY
    @ColumnInfo(name = "content_text") val contentText: String,
    @ColumnInfo(name = "content_html") val contentHtml: String = "",
    @ColumnInfo(name = "is_html") val isHtml: Boolean = false,
    @ColumnInfo(name = "website_url") val websiteUrl: String = "",
    @ColumnInfo(name = "social_links") val socialLinks: String = "",
    @ColumnInfo(name = "logo_uri") val logoUri: String? = null,
    @ColumnInfo(name = "default_for_new") val defaultForNew: Boolean = false,
    @ColumnInfo(name = "default_for_reply") val defaultForReply: Boolean = false,
    @ColumnInfo(name = "default_for_forward") val defaultForForward: Boolean = false
)

@Entity(tableName = "email_templates")
data class EmailTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val subject: String,
    val body: String,
    @ColumnInfo(name = "is_default") val isDefault: Boolean = false,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "email_rules")
data class EmailRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "account_id") val accountId: Long? = null,
    @ColumnInfo(name = "match_all") val matchAll: Boolean = true, // true = AND, false = OR
    val priority: Int = 10,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "stop_processing") val stopProcessing: Boolean = false,
    @ColumnInfo(name = "execution_count") val executionCount: Int = 0,
    @ColumnInfo(name = "last_executed_at") val lastExecutedAt: Long = 0L
)

@Entity(
    tableName = "email_rule_conditions",
    foreignKeys = [ForeignKey(entity = EmailRuleEntity::class, parentColumns = ["id"], childColumns = ["rule_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["rule_id"])]
)
data class EmailRuleConditionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "rule_id") val ruleId: Long,
    val field: String, // SENDER_CONTAINS | SENDER_DOMAIN | RECIPIENT | SUBJECT_CONTAINS | BODY_CONTAINS | HAS_ATTACHMENT | ACCOUNT_ID | SIZE_EXCEEDS_KB
    val value: String
)

@Entity(
    tableName = "email_rule_actions",
    foreignKeys = [ForeignKey(entity = EmailRuleEntity::class, parentColumns = ["id"], childColumns = ["rule_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["rule_id"])]
)
data class EmailRuleActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "rule_id") val ruleId: Long,
    @ColumnInfo(name = "action_type") val actionType: String, // MOVE_FOLDER | APPLY_LABEL | MARK_READ | MARK_IMPORTANT | STAR | ARCHIVE | DELETE | SILENCE | CREATE_REMINDER | CATEGORIZE
    @ColumnInfo(name = "action_value") val actionValue: String = ""
)

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "full_name") val fullName: String,
    @ColumnInfo(name = "primary_email") val primaryEmail: String,
    val company: String = "",
    val designation: String = "",
    val phone: String = "",
    val notes: String = "",
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean = false,
    @ColumnInfo(name = "interaction_count") val interactionCount: Int = 0,
    @ColumnInfo(name = "last_contacted_at") val lastContactedAt: Long = 0L
)

@Entity(
    tableName = "contact_email_addresses",
    foreignKeys = [ForeignKey(entity = ContactEntity::class, parentColumns = ["id"], childColumns = ["contact_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["contact_id"]), Index(value = ["email_address"])]
)
data class ContactEmailAddressEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "contact_id") val contactId: Long,
    @ColumnInfo(name = "email_address") val emailAddress: String,
    val label: String = "Work"
)

@Entity(tableName = "contact_groups")
data class ContactGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = ""
)

@Entity(
    tableName = "contact_group_members",
    primaryKeys = ["group_id", "contact_id"],
    foreignKeys = [
        ForeignKey(entity = ContactGroupEntity::class, parentColumns = ["id"], childColumns = ["group_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ContactEntity::class, parentColumns = ["id"], childColumns = ["contact_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["contact_id"])]
)
data class ContactGroupMemberEntity(
    @ColumnInfo(name = "group_id") val groupId: Long,
    @ColumnInfo(name = "contact_id") val contactId: Long
)

@Entity(
    tableName = "scheduled_emails",
    foreignKeys = [ForeignKey(entity = EmailAccountEntity::class, parentColumns = ["id"], childColumns = ["account_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["account_id"]), Index(value = ["scheduled_at"])]
)
data class ScheduledEmailEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "to_recipients") val toRecipients: String,
    @ColumnInfo(name = "cc_recipients") val ccRecipients: String = "",
    @ColumnInfo(name = "bcc_recipients") val bccRecipients: String = "",
    val subject: String,
    @ColumnInfo(name = "body_plain") val bodyPlain: String,
    @ColumnInfo(name = "body_html") val bodyHtml: String? = null,
    @ColumnInfo(name = "attachment_paths") val attachmentPaths: String = "",
    @ColumnInfo(name = "is_high_priority") val isHighPriority: Boolean = false,
    @ColumnInfo(name = "request_read_receipt") val requestReadReceipt: Boolean = false,
    @ColumnInfo(name = "scheduled_at") val scheduledAt: Long,
    val status: String = "PENDING",
    @ColumnInfo(name = "work_id") val workId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "outgoing_queue",
    foreignKeys = [ForeignKey(entity = EmailAccountEntity::class, parentColumns = ["id"], childColumns = ["account_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["account_id"]), Index(value = ["status"])]
)
data class OutgoingQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "client_message_uuid") val clientMessageUuid: String,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "from_identity") val fromIdentity: String = "",
    @ColumnInfo(name = "to_recipients") val toRecipients: String,
    @ColumnInfo(name = "cc_recipients") val ccRecipients: String = "",
    @ColumnInfo(name = "bcc_recipients") val bccRecipients: String = "",
    val subject: String,
    @ColumnInfo(name = "body_plain") val bodyPlain: String,
    @ColumnInfo(name = "body_html") val bodyHtml: String? = null,
    @ColumnInfo(name = "attachment_paths") val attachmentPaths: String = "",
    @ColumnInfo(name = "in_reply_to") val inReplyTo: String? = null,
    @ColumnInfo(name = "is_high_priority") val isHighPriority: Boolean = false,
    @ColumnInfo(name = "request_read_receipt") val requestReadReceipt: Boolean = false,
    val status: String = "PENDING", // PENDING | PROCESSING | COMPLETED | FAILED | REQUIRES_AUTH | REQUIRES_USER_ACTION
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "failure_reason") val failureReason: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "pending_operations",
    foreignKeys = [ForeignKey(entity = EmailAccountEntity::class, parentColumns = ["id"], childColumns = ["account_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["account_id"]), Index(value = ["status"])]
)
data class PendingOperationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "message_id") val messageId: Long? = null,
    @ColumnInfo(name = "operation_type") val operationType: String, // MARK_READ | MARK_UNREAD | STAR | UNSTAR | ARCHIVE | MOVE | DELETE | PERMANENT_DELETE | CREATE_FOLDER
    val payload: String = "",
    val status: String = "PENDING",
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sync_state",
    foreignKeys = [ForeignKey(entity = EmailAccountEntity::class, parentColumns = ["id"], childColumns = ["account_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["account_id", "folder_id"], unique = true)]
)
data class SyncStateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "folder_id") val folderId: Long,
    @ColumnInfo(name = "uid_validity") val uidValidity: Long = 0L,
    @ColumnInfo(name = "last_synced_uid") val lastSyncedUid: Long = 0L,
    @ColumnInfo(name = "highest_modseq") val highestModSeq: Long = 0L,
    @ColumnInfo(name = "delta_token") val deltaToken: String? = null,
    @ColumnInfo(name = "last_sync_at") val lastSyncAt: Long = 0L
)

@Entity(
    tableName = "sync_logs",
    indices = [Index(value = ["account_id"]), Index(value = ["timestamp"])]
)
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long? = null,
    val level: String, // INFO | WARN | ERROR
    val category: String, // SYNC | SMTP | AUTH | RULE | BACKUP
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "email_reminders",
    indices = [Index(value = ["remind_at"])]
)
data class EmailReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "message_id") val messageId: Long? = null,
    val title: String,
    val notes: String = "",
    @ColumnInfo(name = "remind_at") val remindAt: Long,
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false
)

@Entity(
    tableName = "email_tasks",
    indices = [Index(value = ["due_at"]), Index(value = ["is_completed"])]
)
data class EmailTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "message_id") val messageId: Long? = null,
    val title: String,
    val description: String = "",
    val priority: String = "MEDIUM",
    @ColumnInfo(name = "due_at") val dueAt: Long? = null,
    @ColumnInfo(name = "remind_at") val remindAt: Long? = null,
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
    val notes: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "follow_up_records",
    indices = [Index(value = ["message_id"]), Index(value = ["follow_up_at"])]
)
data class FollowUpRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "message_id") val messageId: Long? = null,
    @ColumnInfo(name = "account_id") val accountId: Long? = null,
    @ColumnInfo(name = "recipient_email") val recipientEmail: String,
    val subject: String,
    val notes: String = "",
    @ColumnInfo(name = "follow_up_at") val followUpAt: Long,
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "blocked_senders",
    indices = [Index(value = ["email_address"], unique = true)]
)
data class BlockedSenderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "email_address") val emailAddress: String,
    val reason: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "vip_senders",
    indices = [Index(value = ["email_address"], unique = true)]
)
data class VipSenderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "email_address") val emailAddress: String,
    @ColumnInfo(name = "display_name") val displayName: String = ""
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val query: String,
    @ColumnInfo(name = "searched_at") val searchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_searches")
data class SavedSearchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val query: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "downloaded_files",
    foreignKeys = [ForeignKey(entity = EmailAttachmentEntity::class, parentColumns = ["id"], childColumns = ["attachment_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["attachment_id"], unique = true)]
)
data class DownloadedFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "attachment_id") val attachmentId: Long,
    @ColumnInfo(name = "local_path") val localPath: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "downloaded_at") val downloadedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "application_settings")
data class ApplicationSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)
