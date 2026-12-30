package com.zenkit.messages.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.data.ContactPhotoCache
import com.zenkit.messages.domain.format.ConversationDisplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

/**
 * 会话头像：有号码且通讯录中存在头像照片时优先展示照片，否则回退到稳定底色的首字母。
 * [address] 为空（如联系人群组）或未授权 READ_CONTACTS 时自动走首字母。
 */
@Composable
fun ConversationAvatar(
    title: String,
    size: Dp,
    modifier: Modifier = Modifier,
    address: String? = null,
) {
    val context = LocalContext.current
    val revision by ContactPhotoCache.revision.collectAsState()
    val photo by produceState<android.graphics.Bitmap?>(
        initialValue = address?.let { ContactPhotoCache.peek(it) },
        address,
        revision,
    ) {
        val target = address
        if (target.isNullOrBlank()) {
            value = null
            return@produceState
        }
        value = ContactPhotoCache.peek(target) ?: withContext(Dispatchers.IO) {
            ContactPhotoCache.load(context, target, (size.value * 2).toInt().coerceIn(64, 256))
        }
    }
    val initials = ConversationDisplay.initials(title)
    val color = if (title.isBlank()) AVATAR_COLORS[0] else avatarColor(title)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = photo
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initials,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * if (initials.length > 1) 0.30f else 0.38f).sp,
                maxLines = 1,
            )
        }
    }
}
