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
import org.example.personalagent.platform.AppContainer

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMIND) return
        val entryId = intent.getStringExtra(EXTRA_ENTRY_ID) ?: return
        val triggerAt = intent.getLongExtra(EXTRA_TRIGGER_AT, -1L)
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val container = (appContext as PersonalAgentApp).container
                handle(appContext, container, entryId, triggerAt)
            } catch (e: Exception) {
                Log.e(TAG, "处理提醒广播失败", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handle(
        context: Context,
        container: AppContainer,
        entryId: String,
        triggerAt: Long
    ) {
        val entry = container.entryRepository.getById(entryId)
        if (entry == null || !ReminderTimes.isReminderItem(entry) || triggerAt <= 0L) {
            container.reminderScheduler.remove(entryId)
            return
        }
        if (!container.settingsRepository.read().remindersEnabled) {
            container.reminderScheduler.remove(entryId)
            return
        }
        val zone = container.clockProvider.zone()
        val expected = ReminderTimes.nextTriggerAt(entry, triggerAt - 1L, zone)
        if (expected != triggerAt) return
        Notifications.showReminder(context, entry, triggerAt, zone)
        container.reminderScheduler.rescheduleAfterFire(entry)
        container.statusBarScheduler.refreshQuietly()
    }

    companion object {
        const val ACTION_REMIND = "org.example.personalagent.action.REMIND"
        const val EXTRA_ENTRY_ID = "entry_id"
        const val EXTRA_TRIGGER_AT = "trigger_at"
        private const val TAG = "ReminderReceiver"
    }
}