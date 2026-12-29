package com.zenkit.messages.ui.screen

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.ui.PermissionUiState
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.components.Reveal
import com.zenkit.messages.ui.components.pressScale
import com.zenkit.messages.ui.components.rememberMessagesHaptics
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes

@Composable
fun PermissionCheckingScreen() {
    val palette = LocalMessagesPalette.current
    val transition = rememberInfiniteTransition(label = "checkingPulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(136.dp),
                contentAlignment = Alignment.Center,
            ) {
                PulseRing(progress = pulse, color = palette.accent)
                PulseRing(progress = (pulse + 0.5f) % 1f, color = palette.accent)
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    MessagesIcon(
                        kind = MessagesIconKind.Message,
                        contentDescription = null,
                        modifier = Modifier.size(38.dp),
                        tint = palette.onAccentSoft,
                        strokeWidth = 1.8.dp,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("正在检查权限…", style = MaterialTheme.typography.bodyMedium, color = palette.muted)
        }
    }
}

@Composable
private fun PulseRing(progress: Float, color: Color) {
    Box(
        modifier = Modifier
            .size(84.dp)
            .graphicsLayer {
                val scale = 1f + progress * 0.62f
                scaleX = scale
                scaleY = scale
                alpha = (1f - progress) * 0.38f
            }
            .border(1.5.dp, color, CircleShape),
    )
}

@Composable
fun PermissionScreen(
    mode: PermissionUiState,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val denied = mode == PermissionUiState.DENIED
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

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
            Reveal(shown = shown) {
                val heroGradient = Brush.linearGradient(
                    colors = listOf(
                        palette.accentSoft,
                        lerp(palette.accentSoft, palette.accent, 0.22f),
                    ),
                )
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .shadow(
                            elevation = 16.dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = palette.accent.copy(alpha = 0.25f),
                            spotColor = palette.accent.copy(alpha = 0.35f),
                        )
                        .clip(CircleShape)
                        .background(heroGradient)
                        .border(1.dp, palette.accent.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    MessagesIcon(
                        kind = MessagesIconKind.Message,
                        contentDescription = null,
                        modifier = Modifier.size(46.dp),
                        tint = palette.onAccentSoft,
                        strokeWidth = 1.8.dp,
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
            Reveal(shown = shown, delayMs = 60, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (denied) "需要短信权限" else "欢迎使用短信",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(10.dp))
            Reveal(shown = shown, delayMs = 100, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (denied) {
                        "你之前拒绝了短信权限，暂时无法查看和发送短信。可以点击下方按钮重新授权，或前往系统设置开启「短信」权限。"
                    } else {
                        "短信是一款纯本地的短信工具，需要你允许读取和发送短信后，才能查看系统短信会话并发送短信。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(22.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MessagesShapes.Card)
                    .background(palette.surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Reveal(shown = shown, delayMs = 140, modifier = Modifier.fillMaxWidth()) {
                    PermissionPoint("读取短信（必需）", "显示系统短信会话、对话记录与未读状态")
                }
                Spacer(Modifier.height(12.dp))
                Reveal(shown = shown, delayMs = 180, modifier = Modifier.fillMaxWidth()) {
                    PermissionPoint("发送短信（必需）", "新建会话并发送短信，超长内容自动分条")
                }
                Spacer(Modifier.height(12.dp))
                Reveal(shown = shown, delayMs = 220, modifier = Modifier.fillMaxWidth()) {
                    PermissionPoint("读取联系人（可选）", "允许后会话直接显示联系人姓名")
                }
                Spacer(Modifier.height(12.dp))
                Reveal(shown = shown, delayMs = 260, modifier = Modifier.fillMaxWidth()) {
                    PermissionPoint("接收短信（可选）", "允许后新短信到达时前台页面自动刷新")
                }
                Spacer(Modifier.height(12.dp))
                Reveal(shown = shown, delayMs = 300, modifier = Modifier.fillMaxWidth()) {
                    PermissionPoint("完全离线", "不申请网络权限，不上传任何数据")
                }
            }

            Spacer(Modifier.height(24.dp))
            Reveal(shown = shown, delayMs = 340, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PermissionButton(
                        text = if (denied) "重新授权" else "允许访问短信",
                        primary = true,
                        icon = MessagesIconKind.Check,
                        onClick = onAllow,
                    )
                    if (denied) {
                        Spacer(Modifier.height(10.dp))
                        PermissionButton(
                            text = "前往系统设置",
                            primary = false,
                            icon = MessagesIconKind.Refresh,
                            onClick = onOpenSettings,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Reveal(shown = shown, delayMs = 380, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "权限仅用于本机读写系统短信，可随时在系统设置中关闭；拒绝可选权限不影响基本使用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PermissionPoint(title: String, description: String) {
    val palette = LocalMessagesPalette.current
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            MessagesIcon(
                kind = MessagesIconKind.Check,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = palette.onAccentSoft,
                strokeWidth = 2.2.dp,
            )
        }
        Spacer(Modifier.width(11.dp))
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
    icon: MessagesIconKind,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val interaction = remember { MutableInteractionSource() }
    val contentColor = if (primary) palette.onAccent else palette.text
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.96f)
            .height(54.dp)
            .then(
                if (primary) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = MessagesShapes.Pill,
                        clip = false,
                        ambientColor = palette.accent.copy(alpha = 0.35f),
                        spotColor = palette.accent.copy(alpha = 0.45f),
                    )
                } else {
                    Modifier
                },
            )
            .clip(MessagesShapes.Pill)
            .background(if (primary) palette.accent else palette.surface)
            .then(if (primary) Modifier else Modifier.border(1.dp, palette.hairline, MessagesShapes.Pill))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) {
                haptics.tick()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MessagesIcon(
                kind = icon,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = contentColor,
                strokeWidth = 2.2.dp,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = contentColor,
            )
        }
    }
}
