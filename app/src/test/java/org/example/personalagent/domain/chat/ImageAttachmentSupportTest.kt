package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.AttachmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageAttachmentSupportTest {
    @Test
    fun `explicit image model wins`() {
        assertEquals(
            "custom-vision",
            ImageAttachmentSupport.resolveImageModel("custom-vision", "zhipu")
        )
    }

    @Test
    fun `preset default used when explicit blank`() {
        assertEquals(
            "glm-4v-flash",
            ImageAttachmentSupport.resolveImageModel("  ", "zhipu")
        )
    }

    @Test
    fun `provider without image model returns null`() {
        assertNull(ImageAttachmentSupport.resolveImageModel(null, "deepseek"))
        assertNull(ImageAttachmentSupport.resolveImageModel("", "custom"))
    }

    @Test
    fun `current content keeps user text and digest`() {
        assertEquals(
            "帮我记下\n【图片内容】11月25日 10点 牙医",
            ImageAttachmentSupport.buildCurrentUserContent("帮我记下", "11月25日 10点 牙医")
        )
    }

    @Test
    fun `pure image content adds default instruction`() {
        val content = ImageAttachmentSupport.buildCurrentUserContent("", "图中文字：明天10点开会")
        assertTrue(content.contains("【图片内容】"))
        assertTrue(content.contains("用户没有输入文字"))
    }

    @Test
    fun `history content uses digest`() {
        assertEquals(
            "帮我记下\n【图片内容】牙医",
            ImageAttachmentSupport.buildHistoryUserContent("帮我记下", "牙医", AttachmentKind.IMAGE)
        )
    }

    @Test
    fun `history content degrades without digest`() {
        assertEquals(
            "[图片]",
            ImageAttachmentSupport.buildHistoryUserContent(null, null, AttachmentKind.IMAGE)
        )
        assertEquals(
            "[表格]",
            ImageAttachmentSupport.buildHistoryUserContent(null, null, AttachmentKind.TABLE)
        )
    }

    @Test
    fun `plain text history stays untouched`() {
        assertEquals(
            "你好",
            ImageAttachmentSupport.buildHistoryUserContent("你好", null, null)
        )
    }
}