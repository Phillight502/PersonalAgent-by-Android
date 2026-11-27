package org.example.personalagent.platform.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.domain.repository.StatusBarGateway
import org.example.personalagent.domain.statusbar.StatusBarContent
import org.example.personalagent.domain.statusbar.StatusBarDeriver
import org.example.personalagent.platform.clock.ClockProvider
import java.time.LocalDateTime

class StatusBarScheduler(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val clock: ClockProvider,
    private val entriesProvider: suspend () -> List<Entry>
) : StatusBarGateway {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private var lastKey: String? = null

    override suspend fun refresh() {
        val settings = settingsRepository.read()
        if (!settings.statusBarEnabled) {
            cancel()
            return
        }
        val now = clock.now()
        val content = StatusBarDeriver.derive(entriesProvider(), now)
        if (content.key != lastKey) {
            Notifications.showStatus(appContext, content)
            lastKey = content.key
        }
        scheduleNext(content, now)
    }

    override fun cancel() {
        Notifications.cancelStatus(appContext)
        alarmManager.cancel(refreshPendingIntent())
        lastKey = null
    }

    suspend fun refreshQuietly() {
        runCatching { refresh() }
            .onFailure { Log.w(TAG, "刷新常驻状态失败", it) }
    }

    private fun scheduleNext(content: StatusBarContent, now: LocalDateTime) {
        val next = StatusBarDeriver.nextRefreshAt(content, now)
        val triggerAt = next.atZone(clock.zone()).toInstant().toEpochMilli()
        if (triggerAt <= System.currentTimeMillis() + 1_000L) return
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            refreshPendingIntent()
        )
    }

    private fun refreshPendingIntent(): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            Intent(appContext, StatusBarReceiver::class.java).apply {
                action = StatusBarReceiver.ACTION_REFRESH
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private companion object {
        const val REQUEST_CODE = 0x4A4A
        const val TAG = "StatusBarScheduler"
    }
}