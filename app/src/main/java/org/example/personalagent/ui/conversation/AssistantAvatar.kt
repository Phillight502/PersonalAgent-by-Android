package org.example.personalagent.ui.conversation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import org.example.personalagent.R
import org.example.personalagent.domain.provider.ProviderPresets

internal fun assistantAvatarRes(presetKey: String?, textModel: String): Int? {
    val model = textModel.trim().lowercase()
    return when {
        model.contains("deepseek") || presetKey == ProviderPresets.deepSeek.key ->
            R.drawable.ai_avatar_deepseek
        model.contains("glm") || presetKey == ProviderPresets.zhiPu.key ->
            R.drawable.ai_avatar_glm
        else -> null
    }
}

@Composable
internal fun AssistantAvatar(
    avatarRes: Int?,
    size: Dp,
    modifier: Modifier = Modifier,
    fallback: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (avatarRes != null) {
            Image(
                painter = painterResource(avatarRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            fallback()
        }
    }
}