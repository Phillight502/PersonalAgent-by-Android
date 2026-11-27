package org.example.personalagent.domain.provider

data class ProviderPreset(
    val key: String,
    val label: String,
    val baseUrl: String,
    val textModels: List<String>,
    val imageModels: List<String>
)

object ProviderPresets {
    val deepSeek = ProviderPreset(
        key = "deepseek",
        label = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        textModels = listOf("deepseek-chat", "deepseek-reasoner"),
        imageModels = emptyList()
    )
    val zhiPu = ProviderPreset(
        key = "zhipu",
        label = "智谱 GLM",
        baseUrl = "https://open.bigmodel.cn/api/paas/v4",
        textModels = listOf("glm-4-flash", "glm-4-plus"),
        imageModels = listOf("glm-4v-flash")
    )
    val custom = ProviderPreset(
        key = "custom",
        label = "自定义",
        baseUrl = "",
        textModels = emptyList(),
        imageModels = emptyList()
    )

    val all: List<ProviderPreset> = listOf(deepSeek, zhiPu, custom)

    fun byKey(key: String?): ProviderPreset = all.firstOrNull { it.key == key } ?: custom
}