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

class StatusBarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REFRESH) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val container = (appContext as PersonalAgentApp).container
                container.statusBarScheduler.refresh()
            } catch (e: Exception) {
                Log.e(TAG, "刷新常驻状态失败", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "org.example.personalagent.action.REFRESH_STATUS_BAR"
        private const val TAG = "StatusBarReceiver"
    }
}