package org.example.personalagent.platform.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.repository.ReminderGateway
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.platform.clock.ClockProvider

class ReminderScheduler(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val clock: ClockProvider
) : ReminderGateway {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override suspend fun sync(entry: Entry) {
        val enabled = settingsRepository.read().remindersEnabled
        if (!enabled || !ReminderTimes.isEligible(entry, nowMillis(), clock.zone())) {
            cancel(entry.id)
            return
        }
        schedule(entry)
    }

    override suspend fun remove(entryId: String) {
        cancel(entryId)
    }

    override suspend fun rescheduleAll(entries: List<Entry>) {
        scheduledIds().forEach { cancelAlarm(it) }
        saveScheduledIds(emptySet())
        if (!settingsRepository.read().remindersEnabled) return
        val now = nowMillis()
        entries.forEach { entry ->
            if (ReminderTimes.isEligible(entry, now, clock.zone())) {
                schedule(entry, cancelSnoozeBeforeSchedule = false)
            }
        }
    }

    override suspend fun cancelAll() {
        scheduledIds().forEach { cancelAlarm(it) }
        snoozedIds().forEach { cancelSnoozeAlarm(it) }
        Notifications.cancelAllReminders(appContext)
        saveScheduledIds(emptySet())
        saveSnoozedIds(emptySet())
    }

    suspend fun rescheduleAfterFire(entry: Entry) {
        if (settingsRepository.read().remindersEnabled &&
            ReminderTimes.nextTriggerAt(entry, nowMillis(), clock.zone()) != null
        ) {
            schedule(entry)
            return
        }
        forget(entry.id)
    }

    fun scheduleSnooze(entryId: String) {
        cancelSnoozeAlarm(entryId)
        val triggerAt = nowMillis() + SNOOZE_MILLIS
        setPreciseAlarm(triggerAt, snoozePendingIntent(entryId))
        saveSnoozedIds(snoozedIds() + entryId)
    }

    fun snoozeFired(entryId: String) {
        saveSnoozedIds(snoozedIds() - entryId)
    }

    fun clearSnooze(entryId: String) {
        cancelSnoozeAlarm(entryId)
        saveSnoozedIds(snoozedIds() - entryId)
    }

    fun sendTestNotification() {
        Notifications.showTest(appContext)
    }

    fun canPostNotifications(): Boolean = Notifications.canPost(appContext)

    private fun schedule(entry: Entry, cancelSnoozeBeforeSchedule: Boolean = true) {
        if (cancelSnoozeBeforeSchedule) clearSnooze(entry.id)
        val triggerAt = ReminderTimes.nextTriggerAt(entry, nowMillis(), clock.zone()) ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCode(entry.id),
            reminderIntent(entry.id, triggerAt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setPreciseAlarm(triggerAt, pendingIntent)
        saveScheduledIds(scheduledIds() + entry.id)
    }

    private fun setPreciseAlarm(triggerAt: Long, pendingIntent: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !alarmManager.canScheduleExactAlarms()
        ) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
            return
        }
        alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, null), pendingIntent)
    }

    private fun cancel(entryId: String) {
        cancelAlarm(entryId)
        cancelSnoozeAlarm(entryId)
        Notifications.cancel(appContext, entryId)
        saveScheduledIds(scheduledIds() - entryId)
        saveSnoozedIds(snoozedIds() - entryId)
    }

    private fun forget(entryId: String) {
        cancelAlarm(entryId)
        saveScheduledIds(scheduledIds() - entryId)
    }

    private fun cancelAlarm(entryId: String) {
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCode(entryId),
            reminderIntent(entryId, 0L),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun cancelSnoozeAlarm(entryId: String) {
        val pendingIntent = snoozePendingIntent(entryId)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun reminderIntent(entryId: String, triggerAt: Long): Intent =
        Intent(appContext, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_REMIND
            putExtra(ReminderReceiver.EXTRA_ENTRY_ID, entryId)
            putExtra(ReminderReceiver.EXTRA_TRIGGER_AT, triggerAt)
        }

    private fun snoozePendingIntent(entryId: String): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            snoozeRequestCode(entryId),
            Intent(appContext, ReminderActionReceiver::class.java).apply {
                action = ACTION_SNOOZE_ALARM
                putExtra(Notifications.EXTRA_ENTRY_ID, entryId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun requestCode(entryId: String): Int = entryId.hashCode() and 0x3FFFFFFF

    private fun snoozeRequestCode(entryId: String): Int =
        (entryId.hashCode() and 0x3FFFFFFF) xor 0x0B0B

    private fun nowMillis(): Long = clock.now().atZone(clock.zone()).toInstant().toEpochMilli()

    private fun scheduledIds(): Set<String> =
        prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet())?.toSet() ?: emptySet()

    private fun saveScheduledIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_SCHEDULED_IDS, ids).apply()
    }

    private fun snoozedIds(): Set<String> =
        prefs.getStringSet(KEY_SNOOZED_IDS, emptySet())?.toSet() ?: emptySet()

    private fun saveSnoozedIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_SNOOZED_IDS, ids).apply()
    }

    companion object {
        const val ACTION_SNOOZE_ALARM = "org.example.personalagent.action.SNOOZE_ALARM"
        private const val SNOOZE_MILLIS = 10 * 60_000L
        private const val PREFS_NAME = "reminder_schedule"
        private const val KEY_SCHEDULED_IDS = "scheduled_entry_ids"
        private const val KEY_SNOOZED_IDS = "snoozed_entry_ids"
    }
}