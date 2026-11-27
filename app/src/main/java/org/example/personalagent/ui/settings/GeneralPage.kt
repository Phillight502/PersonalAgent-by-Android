package org.example.personalagent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun GeneralPage(
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SubPageHeader(
                title = "通用与数据",
                subtitle = "语音播报、备份与导出。",
                onBack = onBack
            )
        }
        item { SettingsGroupTitle("语音") }
        item {
            PlaceholderRow(
                title = "语音播报",
                description = "回复内容可被朗读，由系统语音引擎承担"
            )
        }
        item { SettingsGroupTitle("数据") }
        item {
            PlaceholderRow(
                title = "备份与导出",
                description = "导出与导入用户数据，密钥不会写入备份"
            )
        }
        item {
            SettingsPageNote("数据仅保存在本机；备份文件仅通过系统分享面板导出，不自动上传。")
        }
    }
}