package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryStatus

object EntryLocator {
    private val targetNoise = Regex("""^(把|将|帮我把|帮我将|请|那个|这个|那条|这条|删除|删掉|取消|修改一下|修改|改一下|改成|改到|设为|设置为)\s*""")
    private val titleNoise = Regex("""[\s""''《》()（）\[\]【】]""")

    fun match(entries: List<Entry>, target: String): List<Entry> {
        val active = entries.filter { it.status == EntryStatus.ACTIVE }
        if (active.isEmpty()) return emptyList()
        if ((target.contains("这个") || target.contains("那个")) && active.size == 1) {
            return active
        }
        val keyword = normalizeTarget(target)
        if (keyword.isBlank()) return emptyList()

        val exact = active.filter { normalizeTitle(it.title) == keyword }
        if (exact.isNotEmpty()) return sortForSelection(exact)

        val contains = active.filter {
            val title = normalizeTitle(it.title)
            title.isNotBlank() && (title.contains(keyword) || keyword.contains(title))
        }
        if (contains.isNotEmpty()) return sortForSelection(contains)

        val grams = keyword.filter { it.isLetterOrDigit() }.map { it.toString() }.toSet()
        if (grams.isEmpty()) return emptyList()
        return sortForSelection(
            active.filter { entry ->
                val title = normalizeTitle(entry.title)
                grams.count { title.contains(it) } >= maxOf(2, grams.size / 2)
            }
        )
    }

    private fun normalizeTarget(raw: String): String =
        raw.trim()
            .replace(targetNoise, "")
            .trim()
            .replace(titleNoise, "")

    private fun normalizeTitle(raw: String): String =
        raw.trim().replace(titleNoise, "")

    private fun sortForSelection(entries: List<Entry>): List<Entry> =
        entries.sortedWith(
            compareBy<Entry> { it.date?.epochDay ?: Long.MAX_VALUE }
                .thenBy { it.startTime?.value ?: Int.MAX_VALUE }
                .thenByDescending { it.updatedAt.epochMillis }
        )
}