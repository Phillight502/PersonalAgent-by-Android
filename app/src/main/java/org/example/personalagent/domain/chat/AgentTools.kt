package org.example.personalagent.domain.chat

import org.json.JSONArray
import org.json.JSONObject

object AgentTools {
    const val CREATE_ENTRY = "create_entry"
    const val UPDATE_ENTRY = "update_entry"
    const val CANCEL_ENTRY = "cancel_entry"
    const val DELETE_ENTRY = "delete_entry"
    const val COMPLETE_ENTRY = "complete_entry"
    const val QUERY_ENTRIES = "query_entries"
    const val FIND_FREE_SLOTS = "find_free_slots"
    const val REVIEW_DAY_PLAN = "review_day_plan"
    const val SAVE_MEMORY = "save_memory"
    const val QUERY_MEMORY = "query_memory"
    const val UPDATE_MEMORY = "update_memory"
    const val DELETE_MEMORY = "delete_memory"
    const val SUBMIT_REPLY = "submit_reply"

    fun json(): JSONArray = JSONArray().apply {
        put(tool(CREATE_ENTRY, CREATE_ENTRY_DESC, createEntryProps(), listOf("type", "title")))
        put(tool(UPDATE_ENTRY, UPDATE_ENTRY_DESC, updateEntryProps()))
        put(tool(CANCEL_ENTRY, "用户说不办了/取消时调用；事项归档、可恢复。定位优先 id。", props(
            "id" to s("id", "目标事项 id，优先使用工具结果返回的 id"),
            "title_keyword" to s("title_keyword", "标题关键词；没有 id 时使用")
        )))
        put(tool(DELETE_ENTRY, "只有用户明确要求删除/永久删掉时调用；永久不可恢复，系统会强制用户确认。", props(
            "id" to s("id", "目标事项 id"),
            "title_keyword" to s("title_keyword", "标题关键词")
        )))
        put(tool(COMPLETE_ENTRY, "用户说某件事做完了/完成了时调用，把事项标记为已完成。", props(
            "id" to s("id", "目标事项 id"),
            "title_keyword" to s("title_keyword", "标题关键词")
        )))
        put(tool(QUERY_ENTRIES, "查询已有事项。用户问安排/有没有空/某条还在不在时调用；回答必须基于查询结果，不要编造。", props(
            "range" to sEnum("range", "查询范围", "today", "tomorrow", "week", "all"),
            "date" to s("date", "指定日期原文，覆盖 range"),
            "category" to sEnum("category", "限定类别", "SCHEDULE", "TODO", "PLAN", "WISH"),
            "keyword" to s("keyword", "标题关键词")
        )))
        put(tool(FIND_FREE_SLOTS, "计算某天指定窗口内的空闲时段。用户问有没有空/你安排/帮我挑时间时调用；说了一小时/半小时就传 duration_minutes。排期前先查长期记忆里的作息偏好再定 earliest/latest。", props(
            "date" to s("date", "日期原文，默认今天"),
            "duration_minutes" to i("duration_minutes", "期望时长分钟数，默认 60"),
            "earliest" to s("earliest", "窗口开始时刻，默认 09:00"),
            "latest" to s("latest", "窗口结束时刻，默认 18:00")
        )))
        put(tool(REVIEW_DAY_PLAN, "评审某天安排是否合理。用户要求检查日程时调用；同一轮对话最多一次。结果里带可执行改期的问题立即并发调用 update_entry 提交确认，系统会弹卡片让用户逐条审核。", props(
            "date" to s("date", "评审日期原文，默认今天")
        ), listOf("date")))
        put(tool(SAVE_MEMORY, "写入长期记忆。用户陈述长期有效的偏好、关系、纪念日或习惯时调用，无需用户确认；一次性事务不要写入。", props(
            "category" to sEnum("category", "记忆类别", "PROFILE", "CONTACT", "ANNIVERSARY", "NOTE"),
            "title" to s("title", "短标题"),
            "content" to s("content", "记忆正文"),
            "anniversary_date" to s("anniversary_date", "纪念日完整日期原文，仅纪念日类别使用"),
            "anniversary_month_day" to s("anniversary_month_day", "纪念日月-日，格式 MM-DD，仅纪念日类别使用")
        ), listOf("category", "content")))
        put(tool(QUERY_MEMORY, "检索长期记忆。需要用户背景/偏好/作息时调用。", props(
            "keyword" to s("keyword", "关键词，不传返回全部"),
            "category" to sEnum("category", "限定类别", "PROFILE", "CONTACT", "ANNIVERSARY", "NOTE")
        )))
        put(tool(UPDATE_MEMORY, "更正已有记忆。用户说记错了/改成时调用，必须更正原条目，不得新建重复记忆。", props(
            "id" to s("id", "目标记忆 id"),
            "title_keyword" to s("title_keyword", "标题或内容关键词"),
            "category" to sEnum("category", "新类别", "PROFILE", "CONTACT", "ANNIVERSARY", "NOTE"),
            "title" to s("title", "新短标题"),
            "content" to s("content", "新记忆正文"),
            "anniversary_date" to s("anniversary_date", "新纪念日完整日期原文"),
            "anniversary_month_day" to s("anniversary_month_day", "新纪念日月-日，格式 MM-DD")
        )))
        put(tool(DELETE_MEMORY, "用户说忘掉/忘记/别再记得时调用。定位优先 id。", props(
            "id" to s("id", "目标记忆 id"),
            "title_keyword" to s("title_keyword", "标题或内容关键词"),
            "category" to sEnum("category", "限定类别", "PROFILE", "CONTACT", "ANNIVERSARY", "NOTE")
        )))
        put(tool(SUBMIT_REPLY, "提交最终回复并结束本轮，每轮必须以此收尾；必须单独调用，不得与其他工具在同一响应中并发。claim 只有在本轮工具结果里确实出现成功执行时才填 EXECUTED；仅提出确认卡片、被用户拒绝、或纯聊天时必须填 NOT_EXECUTED。text 是给用户的自然口语，禁止出现 id、JSON、字段名、Markdown 符号。", props(
            "claim" to sEnum("claim", "本轮是否发生了真实写入", "EXECUTED", "NOT_EXECUTED"),
            "text" to s("text", "最终回复正文")
        ), listOf("claim", "text")))
    }

    private const val CREATE_ENTRY_DESC =
        "新建一条日程/待办/计划/心愿。用户表达要做的事、安排、提醒、愿望、截止时间时调用；一句话含多个事项时必须并发多个 create_entry。时间只填用户原话（如 明天/2026-11-27/早上八点），由系统换算。用户说提醒但没说提前多久时 remind_minutes 填 0（准点提醒）；完全没提提醒不要传。"

    private const val UPDATE_ENTRY_DESC =
        "修改已有事项。只传需要修改的字段，未传字段保持不变；要清空 date/time/end_time/location/attendees/note 时把该字段传 null。定位优先用工具结果里的 id，没有 id 才用 title_keyword。"

    private fun createEntryProps(): JSONObject = props(
        "type" to sEnum("type", "事项类型", "SCHEDULE", "TODO", "PLAN", "WISH"),
        "title" to s("title", "标题，使用用户原话"),
        "date" to s("date", "日期原文，如 今天/明天/11月27日/2026-11-27；不确定就留空"),
        "time" to s("time", "开始时刻原文，如 早上八点/8:00；不确定或全天就留空"),
        "end_time" to s("end_time", "结束时刻原文，仅用户说了时长或结束时间时填"),
        "is_all_day" to b("is_all_day", "是否全天，只有用户明确说全天才为 true"),
        "location" to s("location", "地点"),
        "attendees" to s("attendees", "参与人物，顿号分隔"),
        "note" to s("note", "备注"),
        "scope" to sEnum("scope", "事务范围", "WORK", "PERSONAL"),
        "priority" to sEnum("priority", "优先级", "HIGH", "NORMAL", "LOW"),
        "recurrence" to sEnum("recurrence", "重复规则", "NONE", "DAILY", "WEEKLY", "MONTHLY", "YEARLY"),
        "remind_minutes" to i("remind_minutes", "提前提醒分钟数，0 表示准点提醒")
    )

    private fun updateEntryProps(): JSONObject = props(
        "id" to s("id", "目标事项 id，优先使用工具结果返回的 id"),
        "title_keyword" to s("title_keyword", "标题关键词；没有 id 时使用"),
        "category" to sEnum("category", "新类别", "SCHEDULE", "TODO", "PLAN", "WISH"),
        "title" to s("title", "新标题"),
        "date" to s("date", "新日期原文；传 null 清空"),
        "time" to s("time", "新开始时刻原文；传 null 清空"),
        "end_time" to s("end_time", "新结束时刻原文；传 null 清空"),
        "is_all_day" to b("is_all_day", "是否全天"),
        "location" to s("location", "地点；传 null 清空"),
        "attendees" to s("attendees", "参与人物；传 null 清空"),
        "note" to s("note", "备注；传 null 清空"),
        "scope" to sEnum("scope", "事务范围", "WORK", "PERSONAL"),
        "priority" to sEnum("priority", "优先级", "HIGH", "NORMAL", "LOW"),
        "recurrence" to sEnum("recurrence", "重复规则", "NONE", "DAILY", "WEEKLY", "MONTHLY", "YEARLY"),
        "remind_minutes" to i("remind_minutes", "提前提醒分钟数；传 null 关闭提醒")
    )

    private fun tool(
        name: String,
        description: String,
        properties: JSONObject,
        required: List<String> = emptyList()
    ): JSONObject {
        val schema = JSONObject()
            .put("type", "object")
            .put("properties", properties)
            .put("additionalProperties", false)
        if (required.isNotEmpty()) {
            schema.put("required", JSONArray().apply { required.forEach { put(it) } })
        }
        return JSONObject()
            .put("type", "function")
            .put(
                "function",
                JSONObject()
                    .put("name", name)
                    .put("description", description)
                    .put("parameters", schema)
            )
    }

    private fun props(vararg pairs: Pair<String, JSONObject>): JSONObject {
        val obj = JSONObject()
        pairs.forEach { (key, value) -> obj.put(key, value) }
        return obj
    }

    private fun s(name: String, description: String): JSONObject =
        JSONObject().put("type", "string").put("description", description)

    private fun sEnum(name: String, description: String, vararg values: String): JSONObject =
        JSONObject()
            .put("type", "string")
            .put("description", description)
            .put("enum", JSONArray().apply { values.forEach { put(it) } })

    private fun i(name: String, description: String): JSONObject =
        JSONObject().put("type", "integer").put("description", description)

    private fun b(name: String, description: String): JSONObject =
        JSONObject().put("type", "boolean").put("description", description)
}