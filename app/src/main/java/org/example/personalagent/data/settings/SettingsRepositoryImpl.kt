package org.example.personalagent.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.repository.SettingsRepository

class SettingsRepositoryImpl(
    private val dataStore: DataStore<Preferences>
) : SettingsRepository {
    override val settings: Flow<Settings> = dataStore.data.map { it.toSettings() }

    override suspend fun read(): Settings = settings.first()

    override suspend fun update(settings: Settings) {
        dataStore.edit { preferences ->
            preferences[Keys.TEXT_MODEL] = settings.textModel
            preferences[Keys.IMAGE_MODEL] = settings.imageModel
            preferences[Keys.REMINDERS_ENABLED] = settings.remindersEnabled
            preferences[Keys.STATUS_BAR_ENABLED] = settings.statusBarEnabled
            preferences[Keys.CONFIRM_CREATE] = settings.confirmCreate
            preferences[Keys.CONFIRM_MODIFY_CANCEL] = settings.confirmModifyCancel
            preferences[Keys.BUFFER_MINUTES] = settings.bufferMinutes
            preferences[Keys.TTS_ENABLED] = settings.ttsEnabled
            preferences[Keys.DEEP_THINKING_ENABLED] = settings.deepThinkingEnabled
            preferences[Keys.AGREEMENT_ACCEPTED] = settings.agreementAccepted
            preferences[Keys.NOTIFICATION_PERMISSION_REQUESTED] = settings.notificationPermissionRequested
            val engine = settings.ttsEngine
            if (engine == null) {
                preferences.remove(Keys.TTS_ENGINE)
            } else {
                preferences[Keys.TTS_ENGINE] = engine
            }
            val lastRead = settings.lastReadMessageId
            if (lastRead == null) {
                preferences.remove(Keys.LAST_READ_MESSAGE_ID)
            } else {
                preferences[Keys.LAST_READ_MESSAGE_ID] = lastRead
            }
        }
    }

    override fun apiKey(): String = ""

    override suspend fun setLastReadMessageId(id: String?) {
        dataStore.edit { preferences ->
            if (id == null) {
                preferences.remove(Keys.LAST_READ_MESSAGE_ID)
            } else {
                preferences[Keys.LAST_READ_MESSAGE_ID] = id
            }
        }
    }

    private fun Preferences.toSettings(): Settings {
        val storedBuffer = this[Keys.BUFFER_MINUTES] ?: DEFAULT_BUFFER_MINUTES
        return Settings(
            textModel = this[Keys.TEXT_MODEL] ?: "",
            imageModel = this[Keys.IMAGE_MODEL] ?: "",
            remindersEnabled = this[Keys.REMINDERS_ENABLED] ?: true,
            statusBarEnabled = this[Keys.STATUS_BAR_ENABLED] ?: true,
            confirmCreate = this[Keys.CONFIRM_CREATE] ?: true,
            confirmModifyCancel = this[Keys.CONFIRM_MODIFY_CANCEL] ?: true,
            bufferMinutes = if (storedBuffer in Settings.BUFFER_OPTIONS) storedBuffer else DEFAULT_BUFFER_MINUTES,
            ttsEnabled = this[Keys.TTS_ENABLED] ?: false,
            ttsEngine = this[Keys.TTS_ENGINE],
            deepThinkingEnabled = this[Keys.DEEP_THINKING_ENABLED] ?: false,
            agreementAccepted = this[Keys.AGREEMENT_ACCEPTED] ?: false,
            notificationPermissionRequested = this[Keys.NOTIFICATION_PERMISSION_REQUESTED] ?: false,
            lastReadMessageId = this[Keys.LAST_READ_MESSAGE_ID]
        )
    }

    private object Keys {
        val API_KEY = stringPreferencesKey("api_key")
        val TEXT_MODEL = stringPreferencesKey("text_model")
        val IMAGE_MODEL = stringPreferencesKey("image_model")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val STATUS_BAR_ENABLED = booleanPreferencesKey("status_bar_enabled")
        val CONFIRM_CREATE = booleanPreferencesKey("confirm_create")
        val CONFIRM_MODIFY_CANCEL = booleanPreferencesKey("confirm_modify_cancel")
        val BUFFER_MINUTES = intPreferencesKey("buffer_minutes")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val TTS_ENGINE = stringPreferencesKey("tts_engine")
        val DEEP_THINKING_ENABLED = booleanPreferencesKey("deep_thinking_enabled")
        val AGREEMENT_ACCEPTED = booleanPreferencesKey("agreement_accepted")
        val NOTIFICATION_PERMISSION_REQUESTED = booleanPreferencesKey("notification_permission_requested")
        val LAST_READ_MESSAGE_ID = stringPreferencesKey("last_read_message_id")
    }

    companion object {
        private const val DEFAULT_BUFFER_MINUTES = 30
    }
}