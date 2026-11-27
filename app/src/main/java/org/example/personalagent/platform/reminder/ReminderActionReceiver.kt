package org.example.personalagent.platform.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.example.personalagent.PersonalAgentApp
import org.example.personalagent.domain.model.EntryStatus

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val entryId = intent.getStringExtra(Notifications.EXTRA_ENTRY_ID) ?: return
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val container = (appContext as PersonalAgentApp).container
                when (action) {
                    Notifications.ACTION_COMPLETE -> complete(appContext, container.entryRepository, entryId, container)
                    Notifications.ACTION_SNOOZE -> snooze(appContext, container, entryId)
                    ReminderScheduler.ACTION_SNOOZE_ALARM -> deliverSnooze(appContext, container, entryId)
                }
            } catch (e: Exception) {
                Log.e(TAG, "处理通知动作失败", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun complete(
        context: Context,
        repository: org.example.personalagent.domain.repository.EntryRepository,
        entryId: String,
        container: org.example.personalagent.platform.AppContainer
    ) {
        repository.setStatus(entryId, EntryStatus.COMPLETED)
        Notifications.cancel(context, entryId)
        container.reminderScheduler.clearSnooze(entryId)
        container.statusBarScheduler.refreshQuietly()
    }

    private suspend fun snooze(
        context: Context,
        container: org.example.personalagent.platform.AppContainer,
        entryId: String
    ) {
        Notifications.cancel(context, entryId)
        val entry = container.entryRepository.getById(entryId)
        val enabled = container.settingsRepository.read().remindersEnabled
        if (entry == null || entry.status != EntryStatus.ACTIVE || !entry.reminderEnabled || !enabled) {
            container.reminderScheduler.clearSnooze(entryId)
            return
        }
        container.reminderScheduler.scheduleSnooze(entryId)
    }

    private suspend fun deliverSnooze(
        context: Context,
        container: org.example.personalagent.platform.AppContainer,
        entryId: String
    ) {
        container.reminderScheduler.snoozeFired(entryId)
        val entry = container.entryRepository.getById(entryId)
        val enabled = container.settingsRepository.read().remindersEnabled
        if (entry == null || entry.status != EntryStatus.ACTIVE || !entry.reminderEnabled || !enabled) {
            Notifications.cancel(context, entryId)
            return
        }
        val zone = container.clockProvider.zone()
        val now = container.clockProvider.now().atZone(zone).toInstant().toEpochMilli()
        Notifications.showReminder(context, entry, now, zone)
        container.statusBarScheduler.refreshQuietly()
    }

    private companion object {
        const val TAG = "ReminderActionReceiver"
    }
}