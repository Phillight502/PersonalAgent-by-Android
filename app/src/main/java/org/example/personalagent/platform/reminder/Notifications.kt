package org.example.personalagent.platform.reminder

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.example.personalagent.MainActivity
import org.example.personalagent.R
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.statusbar.StatusBarContent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Notifications {
    const val CHANNEL_ID = "reminder_events_v2"
    const val STATUS_CHANNEL_ID = "status_bar"
    const val EXTRA_TAB = "notification_tab"
    const val TAB_AGENDA = "Agenda"
    const val TEST_NOTIFICATION_ID = 2_000_000_001
    const val STATUS_NOTIFICATION_ID = 2_000_000_002
    const val ACTION_COMPLETE = "org.example.personalagent.action.NOTIFICATION_COMPLETE"
    const val ACTION_SNOOZE = "org.example.personalagent.action.NOTIFICATION_SNOOZE"
    const val EXTRA_ENTRY_ID = "notification_entry_id"
    private const val LEGACY_CHANNEL_ID = "reminder_events"
    private const val STATUS_REQUEST_CODE = 0x55AA
    private val timeFormat = DateTimeFormatter.ofPattern("M月d日 HH:mm")

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(reminderChannel())
        }
        if (manager.getNotificationChannel(STATUS_CHANNEL_ID) == null) {
            manager.createNotificationChannel(statusChannel())
        }
    }

    private fun reminderChannel(): NotificationChannel =
        NotificationChannel(CHANNEL_ID, "事项提醒", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "事项到达设定时间时响铃并震动提醒"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 200, 300)
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (sound != null) {
                setSound(
                    sound,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
        }

    private fun statusChannel(): NotificationChannel =
        NotificationChannel(STATUS_CHANNEL_ID, "日程状态", NotificationManager.IMPORTANCE_LOW).apply {
            description = "静默显示进行中、下一项与今日安排"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

    @SuppressLint("MissingPermission")
    fun showReminder(context: Context, entry: Entry, triggerAt: Long, zone: ZoneId) {
        if (!canPost(context)) return
        val startAt = entry.startInstant(zone)?.toEpochMilli() ?: triggerAt
        val text = buildString {
            append(timeFormat.format(Instant.ofEpochMilli(startAt).atZone(zone)))
            append(" 开始")
            entry.location?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(entry.title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentPendingIntent(context, entry.id))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(
                R.drawable.ic_notif_done,
                "标记完成",
                actionPendingIntent(context, ACTION_COMPLETE, entry.id)
            )
            .addAction(
                R.drawable.ic_notif_snooze,
                "延后10分钟",
                actionPendingIntent(context, ACTION_SNOOZE, entry.id)
            )
            .build()
        NotificationManagerCompat.from(context).notify(notificationId(entry.id), notification)
    }

    @SuppressLint("MissingPermission")
    fun showStatus(context: Context, content: StatusBarContent) {
        if (!canPost(context)) return
        val notification = NotificationCompat.Builder(context, STATUS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(content.title)
            .setContentText(content.collapsed)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(content.expanded ?: content.collapsed)
            )
            .setContentIntent(statusPendingIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        NotificationManagerCompat.from(context)
            .notify(STATUS_NOTIFICATION_ID, notification)
    }

    @SuppressLint("MissingPermission")
    fun showTest(context: Context) {
        if (!canPost(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("测试通知")
            .setContentText("提醒渠道与点击跳转正常")
            .setContentIntent(contentPendingIntent(context, "test"))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context, entryId: String) {
        NotificationManagerCompat.from(context).cancel(notificationId(entryId))
    }

    fun cancelStatus(context: Context) {
        NotificationManagerCompat.from(context).cancel(STATUS_NOTIFICATION_ID)
    }

    fun cancelAllReminders(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.activeNotifications.forEach { active ->
            if (active.notification.channelId == CHANNEL_ID) {
                manager.cancel(active.id)
            }
        }
    }

    fun canPost(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun notificationId(entryId: String): Int = entryId.hashCode() and 0x7FFFFFFF

    private fun contentPendingIntent(context: Context, requestKey: String): PendingIntent =
        PendingIntent.getActivity(
            context,
            notificationId(requestKey),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_TAB, TAB_AGENDA)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun statusPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            STATUS_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_TAB, TAB_AGENDA)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun actionPendingIntent(
        context: Context,
        action: String,
        entryId: String
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            actionRequestCode(entryId, action),
            Intent(context, ReminderActionReceiver::class.java).apply {
                this.action = action
                putExtra(EXTRA_ENTRY_ID, entryId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun actionRequestCode(entryId: String, action: String): Int {
        val offset = if (action == ACTION_COMPLETE) 0x1111 else 0x2222
        return notificationId(entryId) xor offset
    }
}