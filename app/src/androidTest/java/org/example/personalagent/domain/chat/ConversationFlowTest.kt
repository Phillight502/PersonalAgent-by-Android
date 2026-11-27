package org.example.personalagent.domain.chat

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.example.personalagent.data.local.PersonalAgentDatabase
import org.example.personalagent.data.repository.AuditLogRepositoryImpl
import org.example.personalagent.data.repository.EntryRepositoryImpl
import org.example.personalagent.data.repository.MemoryRepositoryImpl
import org.example.personalagent.data.repository.MessageRepositoryImpl
import org.example.personalagent.data.repository.RejectedFingerprintRepositoryImpl
import org.example.personalagent.domain.model.AuditActor
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.MessageRole
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.model.time.RemindBefore
import org.example.personalagent.domain.provider.ChatCredentials
import org.example.personalagent.domain.provider.ModelConnectionResult
import org.example.personalagent.domain.provider.ProviderProfile
import org.example.personalagent.domain.provider.ProviderProfileDraft
import org.example.personalagent.domain.provider.ProviderProfileRepository
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.platform.clock.FixedClockProvider
import org.json.JSONArray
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
class ConversationFlowTest {
    private lateinit var database: PersonalAgentDatabase
    private lateinit var entryRepository: EntryRepositoryImpl
    private lateinit var messageRepository: MessageRepositoryImpl
    private lateinit var memoryRepository: MemoryRepositoryImpl
    private lateinit var controller: ConversationController
    private lateinit var scope: CoroutineScope
    private lateinit var gateway: FakeGateway
    private lateinit var clock: FixedClockProvider
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var rejectedFingerprintRepository: RejectedFingerprintRepositoryImpl

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PersonalAgentDatabase::class.java
        ).allowMainThreadQueries().build()
        clock = FixedClockProvider(
            LocalDateTime.of(2026, 11, 21, 10, 0),
            ZoneId.of("Asia/Shanghai")
        )
        val audit = AuditLogRepositoryImpl(database.auditLogDao())
        entryRepository = EntryRepositoryImpl(database.entryDao(), clock, audit)
        messageRepository = MessageRepositoryImpl(database.messageDao())
        memoryRepository = MemoryRepositoryImpl(database.memoryDao(), clock)
        gateway = FakeGateway()
        settingsRepository = FakeSettingsRepository()
        rejectedFingerprintRepository =
            RejectedFingerprintRepositoryImpl(database.rejectedFingerprintDao())
        scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        controller = ConversationController(
            scope = scope,
            clock = clock,
            messageRepository = messageRepository,
            entryRepository = entryRepository,
            memoryRepository = memoryRepository,
            providerProfileRepository = FakeProviderRepository,
            settingsRepository = settingsRepository,
            rejectedFingerprintRepository = rejectedFingerprintRepository,
            modelGateway = gateway
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun multiIntentProducesTwoDraftsAndExecutesBoth() = runBlocking {
        gateway.response = """
            {"reply":"请确认","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"},
              {"type":"create_memory","category":"CONTACT","title":"小王","content":"电话 138"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会，顺便记下小王的电话 138")
        await { it.drafts.size == 2 }
        assertEquals(2, controller.state.value.drafts.size)

        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }

        assertEquals(1, entryRepository.observeAll().first().size)
        assertEquals(1, memoryRepository.observeAll().first().size)
        val messages = messageRepository.observeRecent(20).first()
        assertTrue(
            messages.any {
                it.role == MessageRole.ASSISTANT && it.text?.contains("已创建") == true
            }
        )
        assertTrue(
            messages.any {
                it.role == MessageRole.ASSISTANT && it.text?.contains("已记住") == true
            }
        )
    }

    @Test
    fun untimedTodoAsksOnceAndNotNowStops() = runBlocking {
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"TODO","title":"要交材料"}
            ]}
        """.trimIndent()
        controller.send("记一下要交材料")
        await { it.drafts.isNotEmpty() }
        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }

        val afterCreate = messageRepository.observeRecent(20).first()
        assertTrue(afterCreate.any { it.text?.contains("想安排在什么时间") == true })

        val callsBefore = gateway.calls
        controller.send("先不急")
        await { !it.sending }
        assertEquals(callsBefore, gateway.calls)
        val afterNotNow = messageRepository.observeRecent(20).first()
        assertTrue(afterNotNow.any { it.text?.contains("先不安排时间") == true })
    }

    @Test
    fun updateOnlyChangesStartTime() = runBlocking {
        entryRepository.create(entry(start = 10), AuditActor.USER)
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"update_entry","targetTitle":"周会","startTimeText":"下午四点"}
            ]}
        """.trimIndent()
        controller.send("把周会改到下午四点")
        await { it.drafts.isNotEmpty() }

        val draft = controller.state.value.drafts.single() as PendingDraft.UpdateEntry
        assertEquals(MinuteOfDay.of(16, 0), draft.after.startTime)
        assertTrue(draft.changes.any { it.contains("开始时刻") })

        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }

        val updated = entryRepository.observeAll().first().single()
        assertEquals(MinuteOfDay.of(16, 0), updated.startTime)
        assertEquals("A", updated.location)
        assertTrue(updated.reminderEnabled)
        assertEquals(15, updated.remindBefore?.minutes)
    }

    @Test
    fun commitmentWithoutActionRetriesAndCreatesDraft() = runBlocking {
        gateway.response = """{"reply":"已安排","actions":[]}"""
        gateway.retryResponse = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"一小时后"}
            ]}
        """.trimIndent()
        controller.send("安排一小时后开会")
        await { it.drafts.isNotEmpty() }

        val draft = controller.state.value.drafts.single() as PendingDraft.CreateEntry
        assertEquals(MinuteOfDay.of(11, 0), draft.entry.startTime)
        assertEquals(2, gateway.calls)
    }

    @Test
    fun commitmentWithoutActionShowsExplicitFailure() = runBlocking {
        gateway.response = """{"reply":"已安排","actions":[]}"""
        gateway.retryResponse = """{"reply":"已安排","actions":[]}"""
        controller.send("安排明天下午三点")
        await { it.messages.any { message -> message.text?.contains("没有实际执行成功") == true } }
        assertEquals(2, gateway.calls)
    }

    @Test
    fun modelNeverEmitsActionsFallsBackToMultiIntentDrafts() = runBlocking {
        gateway.response =
            """{"reply":"明天下午三点开会，已记下。小王的电话13800001111也已记下。","actions":[]}"""
        gateway.retryResponse =
            """{"reply":"明天下午三点开会已记下，小王的电话13800001111也已记下。","actions":[]}"""
        controller.send("明天下午三点开会，顺便记下小王的电话13800001111")
        await { it.drafts.size == 2 }

        val drafts = controller.state.value.drafts
        assertTrue(drafts.any { it is PendingDraft.CreateEntry })
        assertTrue(drafts.any { it is PendingDraft.CreateMemory })
        val assistant = messageRepository.observeRecent(20).first()
            .last { it.role == MessageRole.ASSISTANT }
        assertFalse(assistant.text?.contains("已记下") == true)
    }

    @Test
    fun noteMemoryForTodoRequestIsNormalizedToTodoDraft() = runBlocking {
        gateway.response = """
            {"reply":"已记下要交材料的提醒，请确认。","actions":[
              {"type":"create_memory","category":"NOTE","title":"交材料提醒","content":"要交材料"}
            ]}
        """.trimIndent()
        controller.send("记一下要交材料")
        await { it.drafts.isNotEmpty() }

        val draft = controller.state.value.drafts.single() as PendingDraft.CreateEntry
        assertEquals(EntryCategory.TODO, draft.entry.category)
        assertEquals("交材料", draft.entry.title)

        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }

        assertTrue(
            messageRepository.observeRecent(20).first().any {
                it.text?.contains("想安排在什么时间") == true
            }
        )
    }

    @Test
    fun pastTimeClarificationRecoversFromConfirmationWord() = runBlocking {
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"洗袜子","dateText":"今早八点"}
            ]}
        """.trimIndent()
        controller.send("今早八点提醒我洗袜子")
        await { it.messages.any { message -> message.text?.contains("已经过去") == true } }
        assertTrue(entryRepository.observeAll().first().isEmpty())

        gateway.response = """{"reply":"将创建一条提醒","actions":[]}"""
        gateway.clarificationResponse = """
            {"reply":"好的，改为明天早上八点。","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"洗袜子","dateText":"明天","startTimeText":"早上八点"}
            ]}
        """.trimIndent()
        controller.send("是的")
        await { it.drafts.isNotEmpty() }

        val draft = controller.state.value.drafts.single() as PendingDraft.CreateEntry
        assertEquals(EntryDate.of(2026, 11, 22), draft.entry.date)
        assertEquals(MinuteOfDay.of(8, 0), draft.entry.startTime)
    }

    @Test
    fun clarificationDropsCommitmentReply() = runBlocking {
        gateway.response = """
            {"reply":"已为您设置今早八点提醒洗衣服，请确认。","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"洗衣服","dateText":"今天","startTimeText":"八点"}
            ]}
        """.trimIndent()
        controller.send("今早八点提醒我洗衣服")
        await { it.messages.any { message -> message.text?.contains("已经过去") == true } }

        val assistant = messageRepository.observeRecent(20).first()
            .last { it.role == MessageRole.ASSISTANT }
        assertFalse(assistant.text?.contains("已为您设置") == true)
        assertTrue(assistant.text?.contains("已经过去") == true)
    }

    @Test
    fun periodWithoutClockAsksForSpecificHour() = runBlocking {
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"洗衣服","dateText":"今天","startTimeText":"早上"}
            ]}
        """.trimIndent()
        controller.send("今天早上提醒我洗衣服")
        await { it.messages.any { message -> message.text?.contains("今天早上几点") == true } }

        gateway.response = """{"reply":"好的","actions":[]}"""
        controller.send("8点")
        await { it.messages.any { message -> message.text?.contains("已经过去") == true } }

        controller.send("是的")
        await { it.drafts.isNotEmpty() }

        val draft = controller.state.value.drafts.single() as PendingDraft.CreateEntry
        assertEquals(EntryDate.of(2026, 11, 22), draft.entry.date)
        assertEquals(MinuteOfDay.of(8, 0), draft.entry.startTime)
    }

    @Test
    fun meaninglessTargetAsksWhichItem() = runBlocking {
        entryRepository.create(entry(start = 10), AuditActor.USER)
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"update_entry","targetTitle":"把","clearFields":["location"]}
            ]}
        """.trimIndent()
        controller.send("把地点去掉")
        await { it.messages.any { message -> message.text?.contains("要修改哪一条") == true } }

        assertEquals("A", entryRepository.observeAll().first().single().location)
    }

    @Test
    fun completeTimeWithoutModelActionFallsBackToLocalDraft() = runBlocking {
        gateway.response =
            """{"reply":"请告诉我具体的时间，比如是明天早上八点还是其他日期。","actions":[]}"""
        controller.send("明天早上八点提醒我写作业")
        await { it.drafts.isNotEmpty() }

        val draft = controller.state.value.drafts.single() as PendingDraft.CreateEntry
        assertEquals("写作业", draft.entry.title)
        assertEquals(EntryDate.of(2026, 11, 22), draft.entry.date)
        assertEquals(MinuteOfDay.of(8, 0), draft.entry.startTime)
    }

    @Test
    fun receiptWithUnparsableJsonFallsBackToSystemText() = runBlocking {
        gateway.response = """
            {"reply":"请确认","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会")
        await { it.drafts.isNotEmpty() }

        gateway.retryResponse =
            "{\"reply\":\"已创建待办'交材料'，但具体时间还没有确定\"，\"actions\":[]}"
        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }

        val assistant = messageRepository.observeRecent(20).first()
            .last { it.role == MessageRole.ASSISTANT }
        assertTrue(assistant.text?.contains("已创建") == true)
        assertFalse(assistant.text?.contains("\"reply\"") == true)
    }

    @Test
    fun clarifiedAnswerUsesAiCompletionBeforeSystemFallback() = runBlocking {
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"洗衣服","dateText":"今早八点"}
            ]}
        """.trimIndent()
        controller.send("今早八点提醒我洗衣服")
        await { it.messages.any { message -> message.text?.contains("已经过去") == true } }

        gateway.retryResponse = """{"reply":"请再确认一下时间。","actions":[]}"""
        gateway.clarificationResponse = """
            {"reply":"好的，改为后天八点。","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"洗衣服","dateText":"后天","startTimeText":"早上八点"}
            ]}
        """.trimIndent()
        controller.send("后天八点")
        await { it.drafts.isNotEmpty() }

        val draft = controller.state.value.drafts.single() as PendingDraft.CreateEntry
        assertEquals(EntryDate.of(2026, 11, 23), draft.entry.date)
        assertEquals(MinuteOfDay.of(8, 0), draft.entry.startTime)
    }

    @Test
    fun clarificationRequestIncludesUserText() = runBlocking {
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"洗衣服","dateText":"今天","startTimeText":"早上"}
            ]}
        """.trimIndent()
        controller.send("今天早上提醒我洗衣服")
        await { it.messages.any { message -> message.text?.contains("今天早上几点") == true } }

        assertTrue(
            gateway.lastPrompt.any { message ->
                message.content.orEmpty().contains("本轮用户原话") &&
                    message.content.orEmpty().contains("今天早上提醒我洗衣服")
            }
        )
    }

    @Test
    fun receiptRequestIncludesUserText() = runBlocking {
        gateway.response = """
            {"reply":"请确认","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会")
        await { it.drafts.isNotEmpty() }

        gateway.retryResponse = """{"reply":"已建好，明天下午三点。","actions":[]}"""
        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }

        assertTrue(
            gateway.lastPrompt.any { message ->
                message.content.orEmpty().contains("本轮用户原话") &&
                    message.content.orEmpty().contains("明天下午三点开会") &&
                    message.content.orEmpty().contains("操作结果")
            }
        )
    }

    @Test
    fun confirmationOfSystemClarificationProducesDraft() = runBlocking {
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"写作业","dateText":"今天","startTimeText":"早上八点"}
            ]}
        """.trimIndent()
        controller.send("今早八点提醒我写作业")
        await { it.messages.any { message -> message.text?.contains("已经过去") == true } }

        gateway.retryResponse = """{"reply":"请再确认一下时间。","actions":[]}"""
        gateway.clarificationResponse = """
            {"reply":"好的，改为明天早上八点。","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"写作业","dateText":"明天","startTimeText":"早上八点"}
            ]}
        """.trimIndent()
        val assistantBefore = messageRepository.observeRecent(20).first()
            .count { it.role == MessageRole.ASSISTANT }
        controller.send("可以")
        await { it.drafts.isNotEmpty() }
        val assistantAfter = messageRepository.observeRecent(20).first()
            .count { it.role == MessageRole.ASSISTANT }
        assertEquals(assistantBefore, assistantAfter)

        val draft = controller.state.value.drafts.single() as PendingDraft.CreateEntry
        assertEquals(EntryDate.of(2026, 11, 22), draft.entry.date)
        assertEquals(MinuteOfDay.of(8, 0), draft.entry.startTime)
    }

    @Test
    fun aiFollowUpIsRecordedAndCompleted() = runBlocking {
        gateway.response = """{"reply":"是否需要改到明天早上八点？","actions":[]}"""
        controller.send("提醒我今天早上八点")
        await { it.messages.any { message -> message.text?.contains("明天早上八点") == true } }

        gateway.retryResponse = """{"reply":"请确认时间。","actions":[]}"""
        gateway.clarificationResponse = """
            {"reply":"好的。","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"提醒事项","dateText":"明天","startTimeText":"早上八点"}
            ]}
        """.trimIndent()
        controller.send("可以")
        await { it.drafts.isNotEmpty() }

        val draft = controller.state.value.drafts.single() as PendingDraft.CreateEntry
        assertEquals(EntryDate.of(2026, 11, 22), draft.entry.date)
        assertEquals(MinuteOfDay.of(8, 0), draft.entry.startTime)
    }

    @Test
    fun fakeConfirmationWithoutActionShowsExplicitFailure() = runBlocking {
        entryRepository.create(entry(start = 10), AuditActor.USER)
        gateway.response =
            """{"reply":"请确认以下操作：将日程「周会」的地点信息清除。","actions":[]}"""
        gateway.retryResponse =
            """{"reply":"请确认以下操作：将日程「周会」的地点信息清除。","actions":[]}"""
        controller.send("把地点去掉")
        await {
            it.messages.any { message -> message.text?.contains("没有实际执行成功") == true }
        }

        val assistant = messageRepository.observeRecent(20).first()
            .last { it.role == MessageRole.ASSISTANT }
        assertFalse(assistant.text?.contains("请确认以下操作") == true)
        assertEquals("A", entryRepository.observeAll().first().single().location)
        assertEquals(2, gateway.calls)
    }

    @Test
    fun clearFieldRetryProducesDraftAndClearsLocation() = runBlocking {
        entryRepository.create(entry(start = 10), AuditActor.USER)
        gateway.response =
            """{"reply":"请确认以下操作：将日程「周会」的地点信息清除。","actions":[]}"""
        gateway.retryResponse = """
            {"reply":"将清除周会的地点，请确认。","actions":[
              {"type":"update_entry","targetTitle":"周会","clearFields":["location"]}
            ]}
        """.trimIndent()
        controller.send("把地点去掉")
        await { it.drafts.isNotEmpty() }

        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }

        assertNull(entryRepository.observeAll().first().single().location)
        assertEquals(3, gateway.calls)
    }

    @Test
    fun confirmSelectedUsesAiGeneratedReceipt() = runBlocking {
        gateway.response = """
            {"reply":"我将为你创建明天下午三点的开会日程，请在卡片上确认。","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会")
        await { it.drafts.isNotEmpty() }

        gateway.retryResponse =
            """{"reply":"搞定啦，日程「开会」已经建好，明天下午3点见。","actions":[]}"""
        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }

        val assistant = messageRepository.observeRecent(20).first()
            .last { it.role == MessageRole.ASSISTANT }
        assertTrue(assistant.text?.contains("搞定啦") == true)
        assertFalse(assistant.text?.contains("已创建日程") == true)
        assertEquals(1, entryRepository.observeAll().first().size)
    }

    @Test
    fun confirmReceiptFallsBackWhenAiReturnsActions() = runBlocking {
        gateway.response = """
            {"reply":"我将创建开会日程，请确认。","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会")
        await { it.drafts.isNotEmpty() }

        gateway.retryResponse = """
            {"reply":"又要创建。","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"另一个","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }

        val assistant = messageRepository.observeRecent(20).first()
            .last { it.role == MessageRole.ASSISTANT }
        assertTrue(assistant.text?.contains("已创建日程") == true)
        assertEquals(1, entryRepository.observeAll().first().size)
        assertEquals("开会", entryRepository.observeAll().first().single().title)
    }

    @Test
    fun modelFailureFallsBackToLocalCreateDraft() = runBlocking {
        gateway.response = "好的，已将您的会议安排在明天下午三点。"
        gateway.retryResponse = "好的，已将您的会议安排在明天下午三点。"
        controller.send("明天下午三点开会")
        await { it.drafts.isNotEmpty() }
        val draft = controller.state.value.drafts.single() as PendingDraft.CreateEntry
        assertEquals("开会", draft.entry.title)
        assertEquals(MinuteOfDay.of(15, 0), draft.entry.startTime)
        assertEquals(2, gateway.calls)
    }

    @Test
    fun plainTextCompletionReplyRetriesAndCreatesDraft() = runBlocking {
        gateway.response = "好的，已将您的会议安排在明天下午三点。"
        gateway.retryResponse = """
            {"reply":"请确认","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会")
        await { it.drafts.isNotEmpty() }
        val assistant = messageRepository.observeRecent(20).first()
            .last { it.role == MessageRole.ASSISTANT }
        assertTrue(assistant.text?.contains("请确认") == true)
        assertFalse(assistant.text?.contains("已将") == true)
        assertEquals(2, gateway.calls)
    }

    @Test
    fun confirmationCardDoesNotAddTextBubble() = runBlocking {
        gateway.response = """
            {"intent":"action","reply":"好的，已将您的会议安排在明天下午三点。","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会")
        await { it.drafts.isNotEmpty() }
        val assistants = messageRepository.observeRecent(20).first()
            .filter { it.role == MessageRole.ASSISTANT }
        assertTrue(assistants.isEmpty())
        assertEquals(1, gateway.calls)
    }

    @Test
    fun updateWithNewValuesAppliesNewTime() = runBlocking {
        entryRepository.create(entry(start = 10), AuditActor.USER)
        gateway.response = """
            {"intent":"update_entry","reply":"将周会的开始时间改为下午三点，请确认。","actions":[
              {"type":"update_entry","targetTitle":"周会","clearFields":["startTimeText"],"newValues":{"startTimeText":"下午三点"}}
            ]}
        """.trimIndent()
        controller.send("把周会改到下午三点")
        await { it.drafts.isNotEmpty() }

        val draft = controller.state.value.drafts.single() as PendingDraft.UpdateEntry
        assertEquals(MinuteOfDay.of(15, 0), draft.after.startTime)
        assertTrue(
            messageRepository.observeRecent(20).first()
                .filter { it.role == MessageRole.ASSISTANT }
                .isEmpty()
        )
    }

    @Test
    fun createExecutesDirectlyWhenSwitchIsOff() = runBlocking {
        settingsRepository.update(
            Settings(confirmCreate = false, confirmModifyCancel = false)
        )
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会")
        await { it.messages.any { message -> message.text?.contains("已创建") == true } }
        assertTrue(entryRepository.observeAll().first().isNotEmpty())
        assertTrue(controller.state.value.drafts.isEmpty())
    }

    @Test
    fun duplicateCreateIsNotRepeated() = runBlocking {
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会")
        await { it.drafts.isNotEmpty() }
        controller.confirmSelected()
        await { it.drafts.isEmpty() && !it.sending }
        assertEquals(1, entryRepository.observeAll().first().size)

        controller.send("明天下午三点开会")
        await { it.messages.any { message -> message.text?.contains("已存在") == true } }
        assertEquals(1, entryRepository.observeAll().first().size)
    }

    @Test
    fun rejectedCreateIsBlockedOnRetry() = runBlocking {
        gateway.response = """
            {"reply":"好的","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"}
            ]}
        """.trimIndent()
        controller.send("明天下午三点开会")
        await { it.drafts.isNotEmpty() }
        controller.discardAll()
        await {
            it.drafts.isEmpty() &&
                it.messages.any { message ->
                    message.text?.contains("已放弃全部操作") == true
                }
        }
        assertTrue(entryRepository.observeAll().first().isEmpty())

        controller.send("明天下午三点开会")
        await { it.messages.any { message -> message.text?.contains("已被取消") == true } }
        assertTrue(entryRepository.observeAll().first().isEmpty())
    }

    @Test
    fun queryFallbackAnswersFromRealData() = runBlocking {
        entryRepository.create(entry(start = 10), AuditActor.USER)
        gateway.response = "今天没有安排。"
        gateway.retryResponse = "今天没有安排。"
        controller.send("今天有什么安排")
        await { it.messages.any { message -> message.text?.contains("周会") == true } }
    }

    @Test
    fun falselyEmptyQueryAnswerIsReplacedByRealData() = runBlocking {
        entryRepository.create(entry(start = 10), AuditActor.USER)
        gateway.response = """
            {"reply":"我看看","actions":[
              {"type":"query_entries","dateText":"今天"}
            ]}
        """.trimIndent()
        gateway.retryResponse = """{"reply":"今天没有安排。","actions":[]}"""
        controller.send("今天有什么安排")
        await { it.messages.any { message -> message.text?.contains("周会") == true } }
    }

    private suspend fun await(predicate: (ConversationUiState) -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (predicate(controller.state.value)) return
            delay(20)
        }
        val state = controller.state.value
        throw AssertionError(
            "timeout waiting for state; " +
                "messages=${state.messages.map { it.role.name to it.text }}; " +
                "drafts=${state.drafts.map { it.id }}; " +
                "sending=${state.sending}; " +
                "error=${state.transientError}; " +
                "config=${state.configurationIssue}"
        )
    }

    private fun entry(start: Int): Entry = Entry(
        id = "schedule-1",
        category = EntryCategory.SCHEDULE,
        title = "周会",
        date = EntryDate.of(2026, 11, 21),
        startTime = MinuteOfDay.of(start, 0),
        endTime = MinuteOfDay.of(start + 1, 0),
        location = "A",
        reminderEnabled = true,
        remindBefore = RemindBefore(15),
        createdAt = AbsoluteInstant(1),
        updatedAt = AbsoluteInstant(2)
    )

    private class FakeGateway : ChatModelGateway {
        var response: String = """{"reply":"","actions":[]}"""
        var retryResponse: String? = null
        var clarificationResponse: String? = null
        var calls: Int = 0
        var lastPrompt: List<ChatMessage> = emptyList()

        override suspend fun complete(
            baseUrl: String,
            apiKey: String,
            model: String,
            messages: List<ChatMessage>,
            maxTokens: Int,
            presetKey: String?,
            deepThinking: Boolean
        ): ChatCompletionResult {
            calls += 1
            lastPrompt = messages
            val instruction = messages.lastOrNull()?.content.orEmpty()
            val content = if (instruction.contains("补全动作") && clarificationResponse != null) {
                clarificationResponse!!
            } else if (calls == 1) {
                response
            } else {
                retryResponse ?: response
            }
            return ChatCompletionResult(success = true, content = content)
        }

        override suspend fun chatWithTools(
            baseUrl: String,
            apiKey: String,
            model: String,
            messages: List<ChatMessage>,
            tools: JSONArray,
            maxTokens: Int,
            presetKey: String?,
            deepThinking: Boolean
        ): ChatCompletionOutcome {
            calls += 1
            lastPrompt = messages
            val content = if (calls == 1) {
                response
            } else {
                retryResponse ?: response
            }
            return ChatCompletionOutcome(success = true, content = content)
        }

        override suspend fun transcribeImage(
            baseUrl: String,
            apiKey: String,
            model: String,
            imageBytes: ByteArray,
            mimeType: String,
            systemPrompt: String,
            instruction: String,
            maxTokens: Int
        ): ChatCompletionResult = ChatCompletionResult(
            success = false,
            message = "测试替身不执行图片识别"
        )
    }

    private class FakeSettingsRepository(
        initial: Settings = Settings.defaults()
    ) : SettingsRepository {
        private val flow = MutableStateFlow(initial)
        override val settings: Flow<Settings> = flow

        override suspend fun read(): Settings = flow.value

        override suspend fun update(settings: Settings) {
            flow.value = settings
        }

        override fun apiKey(): String = ""

        override suspend fun setLastReadMessageId(id: String?) {
            flow.value = flow.value.copy(lastReadMessageId = id)
        }
    }

    private object FakeProviderRepository : ProviderProfileRepository {
        override fun observeAll(): Flow<List<ProviderProfile>> = flowOf(emptyList())
        override suspend fun getById(id: String): ProviderProfile? = null
        override suspend fun getCurrent(): ProviderProfile? = null
        override suspend fun save(existingId: String?, draft: ProviderProfileDraft) = Unit
        override suspend fun delete(id: String) = Unit
        override suspend fun setCurrent(id: String) = Unit
        override suspend fun testConnection(id: String): ModelConnectionResult =
            ModelConnectionResult(success = true, message = "ok")

        override suspend fun currentChatCredentials(): ChatCredentials = ChatCredentials.Ready(
            baseUrl = "https://example.com/v1",
            model = "test-model",
            apiKey = "test-key"
        )
    }
}