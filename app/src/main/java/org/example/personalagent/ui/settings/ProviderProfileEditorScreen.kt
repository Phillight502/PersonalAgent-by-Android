package org.example.personalagent.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.example.personalagent.domain.provider.ProviderPresets
import org.example.personalagent.domain.provider.ProviderProfileDraft
import org.example.personalagent.domain.provider.ProviderProfileRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderProfileEditorScreen(
    existingId: String?,
    repository: ProviderProfileRepository,
    onDone: () -> Unit,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(existingId != null) }
    var loadedId by rememberSaveable { mutableStateOf("") }
    var hasKey by rememberSaveable { mutableStateOf(false) }
    var presetKey by rememberSaveable { mutableStateOf(ProviderPresets.custom.key) }
    var name by rememberSaveable { mutableStateOf("") }
    var baseUrl by rememberSaveable { mutableStateOf("") }
    var apiKey by rememberSaveable { mutableStateOf("") }
    var textModel by rememberSaveable { mutableStateOf("") }
    var imageModel by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(existingId) {
        if (existingId != null && loadedId != existingId) {
            val profile = repository.getById(existingId)
            if (profile == null) {
                error = "模型档案不存在"
            } else {
                presetKey = profile.presetKey ?: ProviderPresets.custom.key
                name = profile.name
                baseUrl = profile.baseUrl
                textModel = profile.textModel
                imageModel = profile.imageModel.orEmpty()
                hasKey = profile.hasApiKey
            }
            loadedId = existingId
        }
        loading = false
    }

    val preset = ProviderPresets.byKey(presetKey)

    fun applyPreset(key: String) {
        presetKey = key
        val selected = ProviderPresets.byKey(key)
        if (selected.key != ProviderPresets.custom.key) {
            if (name.isBlank()) name = selected.label
            baseUrl = selected.baseUrl
            textModel = selected.textModels.firstOrNull().orEmpty()
            imageModel = selected.imageModels.firstOrNull().orEmpty()
        }
    }

    fun save() {
        error = null
        if (saving) return
        scope.launch {
            saving = true
            try {
                repository.save(
                    existingId = existingId,
                    draft = ProviderProfileDraft(
                        name = name,
                        presetKey = presetKey,
                        baseUrl = baseUrl,
                        apiKey = apiKey,
                        textModel = textModel,
                        imageModel = imageModel.takeIf { it.isNotBlank() }
                    )
                )
                onDone()
            } catch (e: IllegalArgumentException) {
                error = e.message ?: "保存失败"
            } catch (e: Exception) {
                error = "保存失败：${e.message ?: "未知错误"}"
            } finally {
                saving = false
            }
        }
    }

    Scaffold(
        containerColor = Color.White,
        topBar = {
            TopAppBar(
                title = { Text(if (existingId == null) "新增模型服务" else "编辑模型服务") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Filled.Close, contentDescription = "取消")
                    }
                }
            )
        }
    ) { padding ->
        if (loading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProviderPresets.all.forEach { item ->
                        FilterChip(
                            selected = presetKey == item.key,
                            onClick = { applyPreset(item.key) },
                            label = { Text(item.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL（https://；可填版本根如 /v1、/v4，或完整 /chat/completions）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = {
                        Text(if (hasKey) "API Key（已配置，留空保持不变）" else "API Key")
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = textModel,
                    onValueChange = { textModel = it },
                    label = { Text("文本模型") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (preset.textModels.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        preset.textModels.forEach { model ->
                            FilterChip(
                                selected = textModel == model,
                                onClick = { textModel = model },
                                label = { Text(model) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = imageModel,
                    onValueChange = { imageModel = it },
                    label = { Text("图片理解模型（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (preset.imageModels.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        preset.imageModels.forEach { model ->
                            FilterChip(
                                selected = imageModel == model,
                                onClick = { imageModel = model },
                                label = { Text(model) }
                            )
                        }
                    }
                }
                Text(
                    text = "用于图片理解；留空时使用预设默认型号。当前服务没有可用图片型号时无法发送图片。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                        Text("取消")
                    }
                    Button(
                        onClick = { save() },
                        enabled = !saving,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (saving) "保存中" else "保存")
                    }
                }
            }
        }
    }
}