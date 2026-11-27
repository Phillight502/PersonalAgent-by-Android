package org.example.personalagent.ui.conversation

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.example.personalagent.domain.model.Message
import org.example.personalagent.domain.model.MessageRole
import org.example.personalagent.platform.attachment.ImageAttachmentStore
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: Message,
    zone: ZoneId,
    avatarRes: Int?,
    topSpacing: Dp,
    onLongPress: () -> Unit = {}
) {
    val isUser = message.role == MessageRole.USER
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topSpacing),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            AssistantAvatar(
                avatarRes = avatarRes,
                size = ConversationTokens.AvatarSize
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primaryContainer)
                )
                Text(
                    text = "✦",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.width(ConversationTokens.AvatarGap))
        }
        Column(horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
            Surface(
                color = if (isUser) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surface
                },
                contentColor = if (isUser) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                shape = if (isUser) {
                    RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)
                } else {
                    RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
                },
                border = if (isUser) {
                    null
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                },
                shadowElevation = if (isUser) 0.dp else 1.dp,
                modifier = Modifier
                    .widthIn(
                        max = if (isUser) {
                            ConversationTokens.UserMessageMaxWidth
                        } else {
                            ConversationTokens.AssistantMessageMaxWidth
                        }
                    )
                    .combinedClickable(
                        onClick = {},
                        onLongClick = onLongPress
                    )
            ) {
                val imagePath = message.resolvedAttachmentUri
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (imagePath != null) {
                        MessageImage(
                            path = imagePath,
                            contentDescription = message.attachmentName ?: "图片"
                        )
                    }
                    if (!message.text.isNullOrBlank()) {
                        if (imagePath != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Text(
                            text = message.text.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
            Text(
                text = message.createdAt.toLocalDateTime(zone)
                    .format(DateTimeFormatter.ofPattern("HH:mm")),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    top = 3.dp,
                    start = if (isUser) 0.dp else 2.dp
                )
            )
        }
    }
}

@Composable
private fun MessageImage(
    path: String,
    contentDescription: String
) {
    var fullScreen by remember { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) {
            ImageAttachmentStore.decodeThumbnail(path, 720)
        }
    }
    val preview = bitmap
    if (preview == null) {
        Box(
            modifier = Modifier
                .width(220.dp)
                .height(120.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Text("图片不可用", style = MaterialTheme.typography.labelSmall)
        }
        return
    }
    Image(
        bitmap = preview.asImageBitmap(),
        contentDescription = contentDescription,
        modifier = Modifier
            .width(220.dp)
            .height(160.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { fullScreen = true },
        contentScale = ContentScale.Fit
    )
    if (fullScreen) {
        Dialog(
            onDismissRequest = { fullScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { fullScreen = false },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = contentDescription,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

@Composable
internal fun DateDivider(date: LocalDate) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = "${date.format(DateTimeFormatter.ofPattern("MM/dd"))} ${weekdayShort(date)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun MessageSpacer(height: Dp) {
    Spacer(modifier = Modifier.height(height))
}