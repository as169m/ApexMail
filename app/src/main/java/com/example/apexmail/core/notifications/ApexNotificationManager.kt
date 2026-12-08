package com.example.apexmail.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.apexmail.ApexMailApplication
import com.example.apexmail.core.database.EmailMessageEntity
import com.example.apexmail.core.datastore.ApexUserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class ApexNotificationManager(private val context: Context) {

    fun ensureChannels() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(CHANNEL_NEW_MAIL, "New Emails", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Incoming email notifications"
            },
            NotificationChannel(CHANNEL_VIP_MAIL, "VIP & Important Emails", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Priority notifications from VIP senders"
            },
            NotificationChannel(CHANNEL_REMINDERS, "Follow-Ups & Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Follow-up tracker, snoozed email, and task deadline reminders"
            },
            NotificationChannel(CHANNEL_SYNC_ALERTS, "Outbox & Sync Alerts", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Failed sends, expired tokens, and synchronization alerts"
            }
        )
        channels.forEach { nm.createNotificationChannel(it) }
    }

    fun notifyNewMessage(
        message: EmailMessageEntity,
        accountLabel: String,
        isVip: Boolean,
        prefs: ApexUserPreferences
    ) {
        if (!hasNotificationPermission()) return
        if (prefs.disablePromotionalNotifications && message.smartCategory == "PROMOTIONS") return
        if (prefs.quietHoursEnabled && isWithinQuietHours(prefs.quietHoursStartHour, prefs.quietHoursEndHour) && !isVip) return

        ensureChannels()
        val channelId = if (isVip || message.isImportant) CHANNEL_VIP_MAIL else CHANNEL_NEW_MAIL
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_MESSAGE_ID, message.id)
        }
        val contentPi = PendingIntent.getActivity(
            context, message.id.toInt(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (prefs.hideNotificationPreviews) "New email ($accountLabel)" else message.senderName
        val content = if (prefs.hideNotificationPreviews) "Message preview hidden for privacy" else message.subject

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(content)
            .setSubText(accountLabel)
            .setAutoCancel(true)
            .setGroup(GROUP_MAIL)
            .setContentIntent(contentPi)
            .setPriority(if (isVip) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .addAction(0, "Mark Read", buildActionIntent(ACTION_MARK_READ, message.id))
            .addAction(0, "Archive", buildActionIntent(ACTION_ARCHIVE, message.id))
            .addAction(0, "Delete", buildActionIntent(ACTION_DELETE, message.id))

        if (!prefs.hideNotificationPreviews && message.preview.isNotBlank()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText("${message.subject}\n${message.preview}"))
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(message.id.toInt(), builder.build())
        }
    }

    fun notifyAlert(id: Int, title: String, body: String, channelId: String = CHANNEL_SYNC_ALERTS) {
        if (!hasNotificationPermission()) return
        ensureChannels()
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    private fun buildActionIntent(action: String, messageId: Long): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_MESSAGE_ID, messageId)
        }
        return PendingIntent.getBroadcast(
            context,
            (action.hashCode() xor messageId.toInt()),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun isWithinQuietHours(startHour: Int, endHour: Int): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (startHour <= endHour) hour in startHour until endHour
        else hour >= startHour || hour < endHour
    }

    companion object {
        const val CHANNEL_NEW_MAIL = "apex_new_mail"
        const val CHANNEL_VIP_MAIL = "apex_vip_mail"
        const val CHANNEL_REMINDERS = "apex_reminders"
        const val CHANNEL_SYNC_ALERTS = "apex_sync_alerts"
        const val GROUP_MAIL = "apex_mail_group"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        const val ACTION_MARK_READ = "com.example.apexmail.ACTION_MARK_READ"
        const val ACTION_ARCHIVE = "com.example.apexmail.ACTION_ARCHIVE"
        const val ACTION_DELETE = "com.example.apexmail.ACTION_DELETE"
        const val ACTION_SNOOZE = "com.example.apexmail.ACTION_SNOOZE"
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getLongExtra(ApexNotificationManager.EXTRA_MESSAGE_ID, -1L)
        if (messageId <= 0L) return
        val app = context.applicationContext as? ApexMailApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val msgDao = app.container.database.messageDao()
                when (intent.action) {
                    ApexNotificationManager.ACTION_MARK_READ -> msgDao.setRead(listOf(messageId), true)
                    ApexNotificationManager.ACTION_ARCHIVE -> msgDao.archiveMessages(listOf(messageId))
                    ApexNotificationManager.ACTION_DELETE -> msgDao.moveToTrash(listOf(messageId))
                    ApexNotificationManager.ACTION_SNOOZE -> msgDao.snoozeMessage(
                        messageId,
                        System.currentTimeMillis() + 3 * 60 * 60 * 1000L
                    )
                }
                NotificationManagerCompat.from(context).cancel(messageId.toInt())
            } finally {
                pendingResult.finish()
            }
        }
    }
}
