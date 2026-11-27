package org.example.personalagent.ui.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.personalagent.ui.theme.CoralGradientEnd
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun ConversationHeader(today: LocalDate, avatarRes: Int?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = ConversationTokens.HorizontalPadding,
                vertical = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AssistantAvatar(
            avatarRes = avatarRes,
            size = ConversationTokens.HeaderLogoSize
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.primary, CoralGradientEnd)
                        )
                    )
            )
            Text(
                text = "✦",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = "日程小助理",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "${today.format(DateTimeFormatter.ofPattern("MM/dd"))} " +
                    "${weekdayShort(today)} · 今天想安排什么？",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}