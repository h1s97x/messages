package com.zenkit.messages.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.ui.PermissionUiState
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes

@Composable
fun PermissionCheckingScreen() {
    val palette = LocalMessagesPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = palette.accent, strokeWidth = 3.dp)
    }
}

@Composable
fun PermissionScreen(
    mode: PermissionUiState,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val denied = mode == PermissionUiState.DENIED

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                MessagesIcon(
                    kind = MessagesIconKind.Message,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = palette.onAccentSoft,
                    strokeWidth = 1.8.dp,
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = if (denied) "需要短信权限" else "欢迎使用短信",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (denied) {
                    "你之前拒绝了短信权限，暂时无法查看和发送短信。可以点击下方按钮重新授权，或前往系统设置开启「短信」权限。"
                } else {
                    "短信是一款纯本地的短信工具，需要你允许读取和发送短信后，才能查看系统短信会话并发送短信。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(22.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MessagesShapes.Card)
                    .background(palette.surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                PermissionPoint("读取短信（必需）", "显示系统短信会话、对话记录与未读状态")
                Spacer(Modifier.height(12.dp))
                PermissionPoint("发送短信（必需）", "新建会话并发送短信，超长内容自动分条")
                Spacer(Modifier.height(12.dp))
                PermissionPoint("读取联系人（可选）", "允许后会话直接显示联系人姓名")
                Spacer(Modifier.height(12.dp))
                PermissionPoint("接收短信（可选）", "允许后新短信到达时前台页面自动刷新")
                Spacer(Modifier.height(12.dp))
                PermissionPoint("完全离线", "不申请网络权限，不上传任何数据")
            }

            Spacer(Modifier.height(24.dp))
            PermissionButton(text = if (denied) "重新授权" else "允许访问短信", primary = true, onClick = onAllow)
            if (denied) {
                Spacer(Modifier.height(10.dp))
                PermissionButton(text = "前往系统设置", primary = false, onClick = onOpenSettings)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "权限仅用于本机读写系统短信，可随时在系统设置中关闭；拒绝可选权限不影响基本使用。",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PermissionPoint(title: String, description: String) {
    val palette = LocalMessagesPalette.current
    Row(verticalAlignment = Alignment.Top) {
        MessagesIcon(
            kind = MessagesIconKind.Check,
            contentDescription = null,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
            tint = palette.onAccentSoft,
            strokeWidth = 2.2.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = palette.text,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = palette.muted,
            )
        }
    }
}

@Composable
private fun PermissionButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(MessagesShapes.Pill)
            .background(if (primary) palette.accent else palette.surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = if (primary) palette.onAccent else palette.text,
            )
        }
    }
}
