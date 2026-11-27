package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.AttachmentKind
import org.example.personalagent.domain.provider.ProviderPresets

object ImageAttachmentSupport {
    const val DIGEST_LIMIT = 4000
    const val HISTORY_COMPACT_LIMIT = 600

    val VISION_SYSTEM_PROMPT = """
        你是图片信息转写器。请完整、忠实地转录图片中的文字，并简要描述画面。
        优先级：
        1. 文字与表格优先于画面描述。图片是表格、课表、清单、票据时，必须逐行转录所有可见单元格，不得省略、不得用“等”代替。
        2. 课程表按“星期 / 节次 / 起止时间 / 课程 / 地点 / 教师”的顺序逐行输出；没有的字段写“未标注”，不要编造。
        3. 保留日期、时间、地点、人名、电话号码、金额和行列关系。
        4. 画面描述最多两句，只描述图片主体，不展开联想。
        5. 看不清的内容标注“（看不清）”，不要猜测。
        6. 不要调用工具，不要做决定，不要回答用户的问题；只输出图片内容。
        7. 用简体中文输出完整内容，不要自行截断。
    """.trimIndent()

    fun resolveImageModel(explicitImageModel: String?, presetKey: String?): String? {
        val explicit = explicitImageModel?.trim()?.takeIf { it.isNotEmpty() }
        if (explicit != null) return explicit
        return ProviderPresets.byKey(presetKey)
            .imageModels
            .firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    fun buildVisionInstruction(userText: String): String =
        "用户随图片附带的话：${userText.trim().ifEmpty { "（没有文字）" }}"

    fun buildCurrentUserContent(userText: String, digest: String?): String = buildString {
        val text = userText.trim()
        if (text.isNotEmpty()) append(text)
        if (!digest.isNullOrBlank()) {
            if (isNotEmpty()) append('\n')
            append("【图片内容】")
            append(digest.trim().take(DIGEST_LIMIT))
            if (text.isEmpty()) {
                append("\n（用户没有输入文字。若图片内容包含时间、地点、待办、日程安排，按规则提取并创建；否则用简短中文介绍图片内容。）")
            }
        } else if (text.isEmpty()) {
            append("[图片]")
        }
    }

    fun buildHistoryUserContent(userText: String?, digest: String?, kind: AttachmentKind?): String {
        val text = userText.orEmpty().trim()
        if (kind == null) return text
        val label = when (kind) {
            AttachmentKind.IMAGE -> "图片"
            AttachmentKind.TABLE -> "表格"
        }
        val summary = digest?.trim()?.take(DIGEST_LIMIT)
        return buildString {
            if (text.isNotEmpty()) append(text)
            if (summary != null) {
                if (isNotEmpty()) append('\n')
                append("【${label}内容】").append(summary)
            } else {
                if (isNotEmpty()) append('\n')
                append("[$label]")
            }
        }
    }
}