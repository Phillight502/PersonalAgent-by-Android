package org.example.personalagent.ui.settings

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.example.personalagent.platform.settings.AutoStartGuide
import org.example.personalagent.platform.settings.SystemSettingsLauncher
import org.example.personalagent.ui.theme.Coral
import org.example.personalagent.ui.theme.DeleteRed
import org.example.personalagent.ui.theme.Ink
import org.example.personalagent.ui.theme.Muted
import org.example.personalagent.ui.theme.OutlineWarm
import org.example.personalagent.ui.theme.WarmBrown

private val SettingsCardShape = RoundedCornerShape(16.dp)

enum class SettingsStatusTone {
    OK,
    WARNING,
    NEUTRAL
}

data class SettingsSystemStatus(
    val notificationsEnabled: Boolean,
    val batteryWhitelisted: Boolean,
    val exactAlarmsAllowed: Boolean,
    val autoStartGuide: AutoStartGuide?
)

@Composable
fun rememberSettingsSystemStatus(): SettingsSystemStatus {
    val context = LocalContext.current
    var status by remember { mutableStateOf(readSystemStatus(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = readSystemStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return status
}

private fun readSystemStatus(context: Context): SettingsSystemStatus =
    SettingsSystemStatus(
        notificationsEnabled = SystemSettingsLauncher.areNotificationsEnabled(context),
        batteryWhitelisted = SystemSettingsLauncher.isIgnoringBatteryOptimizations(context),
        exactAlarmsAllowed = SystemSettingsLauncher.canScheduleExactAlarms(context),
        autoStartGuide = SystemSettingsLauncher.autoStartGuide()
    )

@Composable
fun SettingsGroupTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = WarmBrown,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp)
    )
}

@Composable
fun WarmOutlinedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = SettingsCardShape
    val colors = CardDefaults.cardColors(containerColor = Color.White)
    val border = BorderStroke(1.dp, OutlineWarm)
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = colors,
            border = border,
            elevation = elevation
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = colors,
            border = border,
            elevation = elevation
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    statusText: String? = null,
    statusColor: Color = Coral,
    subtitleColor: Color = Muted
) {
    WarmOutlinedCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor
                )
            }
            if (statusText != null) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
            Text(
                text = "›",
                style = MaterialTheme.typography.titleLarge,
                color = Muted
            )
        }
    }
}

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    WarmOutlinedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
fun SettingsGuideCard(
    title: String,
    description: String,
    statusLabel: String,
    tone: SettingsStatusTone,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    WarmOutlinedCard {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = when (tone) {
                        SettingsStatusTone.OK -> Coral
                        SettingsStatusTone.WARNING -> DeleteRed
                        SettingsStatusTone.NEUTRAL -> WarmBrown
                    }
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            if (actionLabel != null && onAction != null) {
                OutlinedButton(
                    onClick = onAction,
                    border = BorderStroke(1.dp, Coral)
                ) {
                    Text(actionLabel, color = Coral)
                }
            }
        }
    }
}

@Composable
fun SubPageHeader(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        TextButton(
            onClick = onBack,
            contentPadding = PaddingValues(horizontal = 0.dp)
        ) {
            Text("← 返回", color = Coral)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Ink
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
        }
    }
}

@Composable
fun SettingsPageNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = Muted,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

@Composable
fun PlaceholderRow(
    title: String,
    description: String
) {
    WarmOutlinedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }
            Text(
                text = "即将推出",
                style = MaterialTheme.typography.labelSmall,
                color = WarmBrown
            )
        }
    }
}