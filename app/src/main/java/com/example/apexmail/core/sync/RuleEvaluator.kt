package com.example.apexmail.core.sync

import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.database.EmailMessageEntity
import com.example.apexmail.core.database.EmailReminderEntity
import com.example.apexmail.core.database.EmailRuleActionEntity
import com.example.apexmail.core.database.EmailRuleConditionEntity
import com.example.apexmail.core.database.EmailRuleEntity
import com.example.apexmail.core.database.ProductivityDao
import java.util.Locale

data class RuleEvaluationOutcome(
    val updatedMessage: EmailMessageEntity,
    val silenceNotification: Boolean = false,
    val createdReminders: List<EmailReminderEntity> = emptyList(),
    val matchedRuleNames: List<String> = emptyList()
)

class RuleEvaluator {

    fun matchesRule(
        message: EmailMessageEntity,
        rule: EmailRuleEntity,
        conditions: List<EmailRuleConditionEntity>
    ): Boolean {
        if (rule.accountId != null && rule.accountId != message.accountId) return false
        if (conditions.isEmpty()) return false
        return if (rule.matchAll) {
            conditions.all { matchesCondition(message, it) }
        } else {
            conditions.any { matchesCondition(message, it) }
        }
    }

    fun matchesCondition(message: EmailMessageEntity, condition: EmailRuleConditionEntity): Boolean {
        val target = condition.value.trim().lowercase(Locale.ROOT)
        return when (condition.field.uppercase(Locale.ROOT)) {
            "SENDER_CONTAINS" -> message.senderEmail.lowercase(Locale.ROOT).contains(target) ||
                message.senderName.lowercase(Locale.ROOT).contains(target)
            "SENDER_DOMAIN" -> EmailValidators.extractDomain(message.senderEmail).equals(target.removePrefix("@"), true)
            "RECIPIENT" -> message.recipientSummary.lowercase(Locale.ROOT).contains(target)
            "SUBJECT_CONTAINS" -> message.subject.lowercase(Locale.ROOT).contains(target)
            "BODY_CONTAINS" -> message.bodyPlain.lowercase(Locale.ROOT).contains(target) ||
                message.preview.lowercase(Locale.ROOT).contains(target)
            "HAS_ATTACHMENT" -> message.hasAttachments == (target != "false")
            "ACCOUNT_ID" -> message.accountId.toString() == target
            "SIZE_EXCEEDS_KB" -> {
                val kb = target.toLongOrNull() ?: 0L
                message.sizeBytes > kb * 1024L
            }
            else -> false
        }
    }

    suspend fun evaluateAll(
        message: EmailMessageEntity,
        productivityDao: ProductivityDao
    ): RuleEvaluationOutcome {
        val rules = productivityDao.getEnabledRules()
        var current = message
        var silence = false
        val reminders = mutableListOf<EmailReminderEntity>()
        val matchedNames = mutableListOf<String>()

        for (rule in rules) {
            val conditions = productivityDao.getRuleConditions(rule.id)
            if (!matchesRule(current, rule, conditions)) continue

            matchedNames += rule.name
            val actions = productivityDao.getRuleActions(rule.id)
            for (action in actions) {
                current = applyAction(current, action, onSilence = { silence = true }, onReminder = { reminders += it })
            }
            productivityDao.recordRuleExecution(rule.id, System.currentTimeMillis())
            if (rule.stopProcessing) break
        }
        return RuleEvaluationOutcome(
            updatedMessage = current,
            silenceNotification = silence,
            createdReminders = reminders,
            matchedRuleNames = matchedNames
        )
    }

    private fun applyAction(
        message: EmailMessageEntity,
        action: EmailRuleActionEntity,
        onSilence: () -> Unit,
        onReminder: (EmailReminderEntity) -> Unit
    ): EmailMessageEntity {
        return when (action.actionType.uppercase(Locale.ROOT)) {
            "MARK_READ" -> message.copy(isRead = true)
            "MARK_IMPORTANT" -> message.copy(isImportant = true)
            "STAR" -> message.copy(isStarred = true)
            "ARCHIVE" -> message.copy(isArchived = true)
            "DELETE" -> message.copy(isTrash = true)
            "CATEGORIZE" -> if (action.actionValue.isNotBlank()) message.copy(smartCategory = action.actionValue) else message
            "SILENCE" -> { onSilence(); message }
            "CREATE_REMINDER" -> {
                onReminder(
                    EmailReminderEntity(
                        messageId = message.id.takeIf { it > 0 },
                        title = action.actionValue.ifBlank { "Follow up: ${message.subject}" },
                        notes = "Auto-created by rule",
                        remindAt = System.currentTimeMillis() + 24 * 60 * 60 * 1000L
                    )
                )
                message
            }
            else -> message
        }
    }
}
