package org.example.personalagent.platform

import android.content.Context
import kotlinx.coroutines.flow.first
import org.example.personalagent.data.local.PersonalAgentDatabase
import org.example.personalagent.data.remote.ModelClient
import org.example.personalagent.data.repository.AuditLogRepositoryImpl
import org.example.personalagent.data.repository.EntryRepositoryImpl
import org.example.personalagent.data.repository.MemoryRepositoryImpl
import org.example.personalagent.data.repository.MessageRepositoryImpl
import org.example.personalagent.data.repository.ProviderProfileRepositoryImpl
import org.example.personalagent.data.repository.RejectedFingerprintRepositoryImpl
import org.example.personalagent.data.settings.SettingsRepositoryImpl
import org.example.personalagent.data.settings.settingsDataStore
import org.example.personalagent.domain.provider.ProviderProfileRepository
import org.example.personalagent.domain.repository.AuditLogRepository
import org.example.personalagent.domain.repository.EntryRepository
import org.example.personalagent.domain.repository.MemoryRepository
import org.example.personalagent.domain.repository.MessageRepository
import org.example.personalagent.domain.repository.RejectedFingerprintRepository
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.platform.clock.ClockProvider
import org.example.personalagent.platform.clock.SystemClockProvider
import org.example.personalagent.platform.reminder.ReminderScheduler
import org.example.personalagent.platform.reminder.StatusBarScheduler
import org.example.personalagent.platform.security.ApiKeyCipher

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val clockProvider: ClockProvider = SystemClockProvider()
    val apiKeyCipher: ApiKeyCipher = ApiKeyCipher()
    val modelClient: ModelClient = ModelClient()

    private val database: PersonalAgentDatabase by lazy {
        PersonalAgentDatabase.build(appContext)
    }

    val auditLogRepository: AuditLogRepository by lazy {
        AuditLogRepositoryImpl(database.auditLogDao())
    }

    val entryRepository: EntryRepository by lazy {
        EntryRepositoryImpl(
            database.entryDao(),
            clockProvider,
            auditLogRepository,
            reminderScheduler,
            statusBarScheduler
        )
    }

    val messageRepository: MessageRepository by lazy {
        MessageRepositoryImpl(database.messageDao())
    }

    val memoryRepository: MemoryRepository by lazy {
        MemoryRepositoryImpl(database.memoryDao(), clockProvider)
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepositoryImpl(appContext.settingsDataStore)
    }

    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(appContext, settingsRepository, clockProvider)
    }

    val statusBarScheduler: StatusBarScheduler by lazy {
        StatusBarScheduler(appContext, settingsRepository, clockProvider) {
            entryRepository.observeAll().first()
        }
    }

    val rejectedFingerprintRepository: RejectedFingerprintRepository by lazy {
        RejectedFingerprintRepositoryImpl(database.rejectedFingerprintDao())
    }

    val providerProfileRepository: ProviderProfileRepository by lazy {
        ProviderProfileRepositoryImpl(
            dao = database.providerProfileDao(),
            cipher = apiKeyCipher,
            modelClient = modelClient,
            clock = clockProvider
        )
    }
}