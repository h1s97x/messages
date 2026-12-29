package com.zenkit.messages.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 轻量触感反馈：统一走系统 HapticFeedbackConstants，设备关闭触感时自动静默。
 * - [tick]：点按 / 切换
 * - [select]：滚动选择
 * - [longPress]：长按弹出操作面板
 * - [confirm] / [reject]：确认 / 破坏性操作
 */
class MessagesHaptics internal constructor(private val view: View) {

    private fun perform(constant: Int) {
        view.performHapticFeedback(constant)
    }

    fun tick() {
        perform(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun select() {
        perform(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun longPress() {
        perform(HapticFeedbackConstants.LONG_PRESS)
    }

    fun confirm() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        perform(constant)
    }

    fun reject() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        perform(constant)
    }
}

@Composable
fun rememberMessagesHaptics(): MessagesHaptics {
    val view = LocalView.current
    return remember(view) { MessagesHaptics(view) }
}

/** 按压缩放：配合 clickable 的 [interactionSource] 使用，松手回弹。 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 入场动效：淡入并自下而上归位，布局占位保持不变。
 * [shown] 变为 true 后延迟 [delayMs] 播放；已在屏幕外的延迟项不影响布局。
 */
@Composable
fun Reveal(
    shown: Boolean,
    delayMs: Int = 0,
    modifier: Modifier = Modifier,
    slide: Int = 22,
    content: @Composable () -> Unit,
) {
    val alpha = remember { Animatable(0f) }
    val offsetY = remember { Animatable(slide.toFloat()) }
    LaunchedEffect(shown) {
        if (shown) {
            if (delayMs > 0) delay(delayMs.toLong())
            coroutineScope {
                launch { alpha.animateTo(1f, tween(durationMillis = 300, easing = FastOutSlowInEasing)) }
                launch { offsetY.animateTo(0f, tween(durationMillis = 340, easing = FastOutSlowInEasing)) }
            }
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha.value
            translationY = offsetY.value.dp.toPx()
        },
    ) {
        content()
    }
}
