package org.example.personalagent.domain.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.MemoryCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IntentActionParserTest {
    @Test
    fun parsesMultipleActions() {
        val raw = """
            {"reply":"请确认","actions":[
              {"type":"create_entry","category":"SCHEDULE","title":"开会","dateText":"明天","startTimeText":"下午三点"},
              {"type":"create_memory","category":"CONTACT","title":"小王","content":"电话 138"}
            ]}
        """.trimIndent()
        val parsed = IntentActionParser.parse(raw)
        assertFalse(parsed.parseFailed)
        assertEquals(2, parsed.envelope.actions.size)
        val create = parsed.envelope.actions[0] as ChatAction.CreateEntry
        assertEquals(EntryCategory.SCHEDULE, create.category)
        assertEquals("明天", create.dateText)
        assertEquals("下午三点", create.startTimeText)
        val memory = parsed.envelope.actions[1] as ChatAction.CreateMemory
        assertEquals(MemoryCategory.CONTACT, memory.category)
        assertEquals("小王", memory.title)
    }

    @Test
    fun parsesMarkdownFence() {
        val raw = "```json\n{\"reply\":\"好的\",\"actions\":[]}\n```"
        val parsed = IntentActionParser.parse(raw)
        assertFalse(parsed.parseFailed)
        assertEquals("好的", parsed.envelope.reply)
        assertTrue(parsed.envelope.actions.isEmpty())
    }

    @Test
    fun parsesClearFieldsAndReminder() {
        val raw = """
            {"reply":"改一下","actions":[
              {"type":"update_entry","targetTitle":"周会","startTimeText":"下午四点",
               "clearFields":["location"],"reminder":"off"}
            ]}
        """.trimIndent()
        val parsed = IntentActionParser.parse(raw)
        assertFalse(parsed.parseFailed)
        val update = parsed.envelope.actions.single() as ChatAction.UpdateEntry
        assertEquals(setOf("location"), update.clearFields)
        assertEquals(ReminderSpec.Off, update.reminder)
        assertEquals("下午四点", update.startTimeText)
    }

    @Test
    fun parsesCandidateSelection() {
        val raw = """{"reply":"好的","actions":[{"type":"select_candidate","index":2}]}"""
        val parsed = IntentActionParser.parse(raw)
        val selection = parsed.envelope.actions.single() as ChatAction.SelectCandidate
        assertEquals(2, selection.index)
    }

    @Test
    fun malformedJsonFallsBackToReplyText() {
        val parsed = IntentActionParser.parse("抱歉，我无法完成这个请求。")
        assertTrue(parsed.parseFailed)
        assertTrue(parsed.envelope.reply.contains("无法完成"))
        assertTrue(parsed.envelope.actions.isEmpty())
    }
}