package com.zenkit.messages.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.domain.format.ConversationDisplay

/** 会话头像底色：按标题稳定取色，同一会话颜色保持一致。 */
private val AVATAR_COLORS = listOf(
    Color(0xFFE8833A),
    Color(0xFF4F8EF7),
    Color(0xFF34A853),
    Color(0xFF9B59B6),
    Color(0xFFE05B6B),
    Color(0xFF12A5A5),
    Color(0xFFD98C1F),
    Color(0xFF5C6BC0),
    Color(0xFFC2185B),
    Color(0xFF00897B),
)

private fun avatarColor(key: String): Color {
    var hash = 0
    for (ch in key) hash = 31 * hash + ch.code
    val index = ((hash % AVATAR_COLORS.size) + AVATAR_COLORS.size) % AVATAR_COLORS.size
    return AVATAR_COLORS[index]
}

@Composable
fun ConversationAvatar(
    title: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val initials = ConversationDisplay.initials(title)
    val color = if (title.isBlank()) AVATAR_COLORS[0] else avatarColor(title)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = (size.value * if (initials.length > 1) 0.30f else 0.38f).sp,
            maxLines = 1,
        )
    }
}
