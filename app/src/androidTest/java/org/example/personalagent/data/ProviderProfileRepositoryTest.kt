package org.example.personalagent.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.example.personalagent.data.local.PersonalAgentDatabase
import org.example.personalagent.data.remote.ModelClient
import org.example.personalagent.data.repository.ProviderProfileRepositoryImpl
import org.example.personalagent.domain.provider.ProviderProfileDraft
import org.example.personalagent.platform.clock.FixedClockProvider
import org.example.personalagent.platform.security.ApiKeyCipher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class ProviderProfileRepositoryTest {
    private lateinit var database: PersonalAgentDatabase
    private lateinit var repository: ProviderProfileRepositoryImpl

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PersonalAgentDatabase::class.java
        ).allowMainThreadQueries().build()
        val clock = FixedClockProvider(
            LocalDateTime.of(2026, 11, 21, 10, 0),
            ZoneId.of("Asia/Shanghai")
        )
        repository = ProviderProfileRepositoryImpl(
            dao = database.providerProfileDao(),
            cipher = ApiKeyCipher(),
            modelClient = ModelClient(),
            clock = clock
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun draft(
        name: String = "Test",
        baseUrl: String = "https://example.com/v1",
        apiKey: String? = "sk-test",
        textModel: String = "test-model"
    ) = ProviderProfileDraft(
        name = name,
        presetKey = "custom",
        baseUrl = baseUrl,
        apiKey = apiKey,
        textModel = textModel,
        imageModel = null
    )

    @Test
    fun firstProfileBecomesCurrentAndKeyIsHidden() = runBlocking {
        repository.save(null, draft())
        val profiles = repository.observeAll().first()
        assertEquals(1, profiles.size)
        assertTrue(profiles.single().isCurrent)
        assertTrue(profiles.single().hasApiKey)
        assertEquals("Test", repository.getCurrent()?.name)
    }

    @Test
    fun secondProfileIsNotCurrentUntilSelected() = runBlocking {
        repository.save(null, draft(name = "A"))
        repository.save(null, draft(name = "B"))
        val before = repository.observeAll().first()
        assertEquals("A", before.first { it.isCurrent }.name)

        val second = before.first { it.name == "B" }
        repository.setCurrent(second.id)
        val after = repository.observeAll().first()
        assertEquals("B", after.first { it.isCurrent }.name)
        assertEquals(1, after.count { it.isCurrent })
    }

    @Test
    fun updateWithoutKeyKeepsExistingCipher() = runBlocking {
        repository.save(null, draft())
        val id = repository.getCurrent()!!.id
        val cipherBefore = database.providerProfileDao().getById(id)!!.apiKeyCipher

        repository.save(id, draft(name = "Renamed", apiKey = null))
        val cipherAfter = database.providerProfileDao().getById(id)!!.apiKeyCipher
        assertEquals(cipherBefore, cipherAfter)
        assertEquals("Renamed", repository.getById(id)?.name)
        assertTrue(repository.getById(id)!!.hasApiKey)
    }

    @Test
    fun deletingCurrentLeavesUnconfigured() = runBlocking {
        repository.save(null, draft())
        val id = repository.getCurrent()!!.id
        repository.delete(id)
        assertNull(repository.getCurrent())
        assertTrue(repository.observeAll().first().isEmpty())
    }

    @Test
    fun httpBaseUrlIsRejected() = runBlocking {
        var rejected = false
        try {
            repository.save(null, draft(baseUrl = "http://example.com/v1"))
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
        assertTrue(repository.observeAll().first().isEmpty())
    }

    @Test
    fun blankKeyOnCreateIsRejected() = runBlocking {
        var rejected = false
        try {
            repository.save(null, draft(apiKey = "   "))
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
        assertFalse(repository.observeAll().first().isNotEmpty())
    }
}