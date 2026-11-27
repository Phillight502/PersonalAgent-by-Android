package org.example.personalagent.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.example.personalagent.data.settings.SettingsRepositoryImpl
import org.example.personalagent.domain.model.Settings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SettingsRepositoryTest {
    private lateinit var scope: CoroutineScope
    private lateinit var file: File
    private lateinit var repository: SettingsRepositoryImpl

    @Before
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val context = ApplicationProvider.getApplicationContext<Context>()
        file = File(context.cacheDir, "settings-test-${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        repository = SettingsRepositoryImpl(dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
        file.delete()
    }

    @Test
    fun defaultsMatchWhenStoreIsEmpty() = runBlocking {
        val settings = repository.read()
        assertTrue(settings.remindersEnabled)
        assertTrue(settings.statusBarEnabled)
        assertTrue(settings.confirmCreate)
        assertEquals(30, settings.bufferMinutes)
        assertFalse(settings.agreementAccepted)
        assertNull(settings.lastReadMessageId)
        assertEquals("", repository.apiKey())
    }

    @Test
    fun updatePersistsAndReadsBack() = runBlocking {
        val target = Settings(
            textModel = "text-model",
            imageModel = "image-model",
            remindersEnabled = false,
            statusBarEnabled = false,
            confirmCreate = false,
            confirmModifyCancel = false,
            bufferMinutes = 15,
            ttsEnabled = true,
            ttsEngine = "engine",
            deepThinkingEnabled = true,
            agreementAccepted = true,
            notificationPermissionRequested = true,
            lastReadMessageId = "msg-1"
        )
        repository.update(target)

        val stored = repository.read()
        assertEquals("text-model", stored.textModel)
        assertEquals("image-model", stored.imageModel)
        assertEquals(15, stored.bufferMinutes)
        assertFalse(stored.remindersEnabled)
        assertTrue(stored.ttsEnabled)
        assertEquals("engine", stored.ttsEngine)
        assertEquals("msg-1", stored.lastReadMessageId)

        repository.setLastReadMessageId(null)
        assertNull(repository.read().lastReadMessageId)
    }
}