package com.example.apexmail.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        EmailAccountEntity::class,
        AccountSettingsEntity::class,
        AccountIdentityEntity::class,
        EmailFolderEntity::class,
        EmailThreadEntity::class,
        EmailMessageEntity::class,
        EmailMessageFtsEntity::class,
        MessageFolderMappingEntity::class,
        EmailRecipientEntity::class,
        EmailAttachmentEntity::class,
        EmailLabelEntity::class,
        MessageLabelMappingEntity::class,
        EmailDraftEntity::class,
        EmailSignatureEntity::class,
        EmailTemplateEntity::class,
        EmailRuleEntity::class,
        EmailRuleConditionEntity::class,
        EmailRuleActionEntity::class,
        ContactEntity::class,
        ContactEmailAddressEntity::class,
        ContactGroupEntity::class,
        ContactGroupMemberEntity::class,
        ScheduledEmailEntity::class,
        OutgoingQueueEntity::class,
        PendingOperationEntity::class,
        SyncStateEntity::class,
        SyncLogEntity::class,
        EmailReminderEntity::class,
        EmailTaskEntity::class,
        FollowUpRecordEntity::class,
        BlockedSenderEntity::class,
        VipSenderEntity::class,
        SearchHistoryEntity::class,
        SavedSearchEntity::class,
        DownloadedFileEntity::class,
        ApplicationSettingEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ApexDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun folderDao(): FolderDao
    abstract fun messageDao(): MessageDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun draftOutboxDao(): DraftOutboxDao
    abstract fun productivityDao(): ProductivityDao
    abstract fun contactDao(): ContactDao
    abstract fun diagnosticsSearchDao(): DiagnosticsSearchDao

    companion object {
        const val DATABASE_NAME = "apex_mail.db"

        /**
         * Explicit non-destructive migration registry.
         * Never use fallbackToDestructiveMigration() in production.
         */
        val ALL_MIGRATIONS: Array<Migration> = emptyArray()

        fun create(context: Context, inMemory: Boolean = false): ApexDatabase {
            val builder = if (inMemory) {
                Room.inMemoryDatabaseBuilder(context, ApexDatabase::class.java)
            } else {
                Room.databaseBuilder(context.applicationContext, ApexDatabase::class.java, DATABASE_NAME)
            }
            lateinit var instance: ApexDatabase
            instance = builder
                .addMigrations(*ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaultTemplates(instance.productivityDao())
                        }
                    }
                })
                .build()
            return instance
        }

        private val seedMutex = kotlinx.coroutines.sync.Mutex()

        suspend fun seedDefaultTemplates(dao: ProductivityDao) {
            seedMutex.lock()
            try {
                if (dao.getTemplatesSync().isNotEmpty()) return
                DEFAULT_BUSINESS_TEMPLATES.forEach { dao.upsertTemplate(it) }
            } finally {
                seedMutex.unlock()
            }
        }

        val DEFAULT_BUSINESS_TEMPLATES = listOf(
            EmailTemplateEntity(
                name = "Business Introduction",
                category = "Business",
                subject = "Introduction: {{sender_name}} from {{company_name}}",
                body = "Dear {{customer_name}},\n\nI hope this message finds you well. My name is {{sender_name}} with {{company_name}}. I would welcome the opportunity to introduce our services and explore how we can support {{project_name}}.\n\nWould you have 15 minutes this week for a brief call?\n\nBest regards,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Client Follow-Up",
                category = "Follow-Up",
                subject = "Following up on {{project_name}}",
                body = "Hi {{customer_name}},\n\nI wanted to follow up on my previous email regarding {{project_name}}. Please let me know if you need any additional information or have any questions from {{company_name}}.\n\nLooking forward to your response.\n\nBest regards,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Quotation Submission",
                category = "Sales",
                subject = "Quotation for {{project_name}} — {{company_name}}",
                body = "Dear {{customer_name}},\n\nThank you for the opportunity to quote on {{project_name}}. Please find our detailed quotation attached for {{amount}}, valid as of {{date}}.\n\nPlease review and let us know if you would like any adjustments.\n\nWarm regards,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Invoice Submission",
                category = "Finance",
                subject = "Invoice {{invoice_number}} — {{project_name}}",
                body = "Dear {{customer_name}},\n\nPlease find attached Invoice {{invoice_number}} dated {{date}} for {{project_name}} in the amount of {{amount}}.\n\nKindly confirm receipt and let us know if any additional documentation is needed.\n\nThank you for your business,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Payment Reminder",
                category = "Finance",
                subject = "Friendly Reminder: Invoice {{invoice_number}} ({{amount}})",
                body = "Dear {{customer_name}},\n\nThis is a courteous reminder regarding Invoice {{invoice_number}} for {{amount}} related to {{project_name}}. If payment has already been processed, please disregard this message.\n\nOtherwise, we would appreciate an update on the expected settlement date.\n\nKind regards,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Project Update",
                category = "Operations",
                subject = "Status Update: {{project_name}} ({{date}})",
                body = "Hi {{customer_name}},\n\nHere is our progress update for {{project_name}} as of {{date}}:\n\n• Completed milestones:\n• In progress:\n• Upcoming next steps:\n\nPlease share any feedback or priorities.\n\nBest regards,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Meeting Request",
                category = "Scheduling",
                subject = "Meeting Request: {{project_name}}",
                body = "Hi {{customer_name}},\n\nCould we schedule a brief meeting regarding {{project_name}}? Please share a few dates and times that work best for your team at {{company_name}}.\n\nBest regards,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Leave Application",
                category = "HR",
                subject = "Leave Request — {{sender_name}} ({{date}})",
                body = "Dear {{customer_name}},\n\nI am writing to request leave starting {{date}}. All urgent tasks for {{project_name}} have been documented and coordinated prior to my absence.\n\nThank you for your consideration.\n\nBest regards,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Customer Support Response",
                category = "Support",
                subject = "Re: Your Support Inquiry — {{company_name}}",
                body = "Hello {{customer_name}},\n\nThank you for contacting {{company_name}} support. We have reviewed your request regarding {{project_name}} and are actively assisting you.\n\nPlease reply directly if you observe any further issues.\n\nWarm regards,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Renewal Reminder",
                category = "Sales",
                subject = "Upcoming Renewal Notice: {{project_name}}",
                body = "Dear {{customer_name}},\n\nYour service agreement for {{project_name}} is approaching renewal on {{date}} ({{amount}}). Please let us know if you would like to proceed with renewal or discuss updated plan options.\n\nBest regards,\n{{sender_name}}",
                isDefault = true
            ),
            EmailTemplateEntity(
                name = "Thank-You Email",
                category = "General",
                subject = "Thank you — {{project_name}}",
                body = "Dear {{customer_name}},\n\nThank you for your time and collaboration on {{project_name}}. We truly value our partnership with {{company_name}} and look forward to working together again.\n\nWarm regards,\n{{sender_name}}",
                isDefault = true
            )
        )
    }
}
