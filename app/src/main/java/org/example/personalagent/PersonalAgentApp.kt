package org.example.personalagent

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.example.personalagent.platform.AppContainer
import org.example.personalagent.platform.reminder.Notifications

class PersonalAgentApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.ensureChannels(this)
        appScope.launch {
            runCatching {
                val entries = container.entryRepository.observeAll().first()
                container.reminderScheduler.rescheduleAll(entries)
                container.statusBarScheduler.refresh()
            }
        }
    }
}