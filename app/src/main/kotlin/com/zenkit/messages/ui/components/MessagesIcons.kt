package com.zenkit.messages.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class MessagesIconKind {
    Back,
    Plus,
    Search,
    Close,
    Send,
    Delete,
    Copy,
    Refresh,
    Message,
    Check,
    Settings,
    Bell,
    Shield,
    Phone,
    Users,
    ChevronRight,
    Clock,
    Archive,
    Select,
    Star,
}

/** 与 ZenKit 其他应用一致的线性图标，全部用 Canvas 绘制，不依赖图标库。 */
@Composable
fun MessagesIcon(
    kind: MessagesIconKind,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color,
    strokeWidth: Dp = 2.dp,
) {
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Canvas(
        modifier = modifier
            .size(24.dp)
            .then(semanticsModifier),
    ) {
        val scale = size.minDimension / 24f
        val stroke = strokeWidth.toPx()
        fun pt(x: Float, y: Float) = Offset(x * scale, y * scale)
        val lineStyle = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (kind) {
            MessagesIconKind.Back -> {
                val path = Path().apply {
                    moveTo(14.5f * scale, 5f * scale)
                    lineTo(7.5f * scale, 12f * scale)
                    lineTo(14.5f * scale, 19f * scale)
                }
                drawPath(path, color = tint, style = lineStyle)
            }

            MessagesIconKind.Plus -> {
                drawLine(tint, pt(12f, 5f), pt(12f, 19f), stroke, StrokeCap.Round)
                drawLine(tint, pt(5f, 12f), pt(19f, 12f), stroke, StrokeCap.Round)
            }

            MessagesIconKind.Search -> {
                drawCircle(tint, radius = 6f * scale, center = pt(10.5f, 10.5f), style = lineStyle)
                drawLine(tint, pt(15.1f, 15.1f), pt(19.3f, 19.3f), stroke, StrokeCap.Round)
            }

            MessagesIconKind.Close -> {
                drawLine(tint, pt(6f, 6f), pt(18f, 18f), stroke, StrokeCap.Round)
                drawLine(tint, pt(18f, 6f), pt(6f, 18f), stroke, StrokeCap.Round)
            }

            MessagesIconKind.Send -> {
                val plane = Path().apply {
                    moveTo(3.6f * scale, 11.2f * scale)
                    lineTo(20.2f * scale, 4.2f * scale)
                    lineTo(14.2f * scale, 20.2f * scale)
                    lineTo(11.4f * scale, 13.2f * scale)
                    close()
                }
                drawPath(plane, color = tint, style = lineStyle)
                drawLine(tint, pt(11.4f, 13.2f), pt(20.2f, 4.2f), stroke, StrokeCap.Round)
            }

            MessagesIconKind.Delete -> {
                drawLine(tint, pt(5f, 7f), pt(19f, 7f), stroke, StrokeCap.Round)
                val handle = Path().apply {
                    moveTo(9.5f * scale, 7f * scale)
                    lineTo(9.5f * scale, 5.4f * scale)
                    cubicTo(9.5f * scale, 4.6f * scale, 10.1f * scale, 4f * scale, 10.9f * scale, 4f * scale)
                    lineTo(13.1f * scale, 4f * scale)
                    cubicTo(13.9f * scale, 4f * scale, 14.5f * scale, 4.6f * scale, 14.5f * scale, 5.4f * scale)
                    lineTo(14.5f * scale, 7f * scale)
                }
                drawPath(handle, color = tint, style = lineStyle)
                val bin = Path().apply {
                    moveTo(6.5f * scale, 7f * scale)
                    lineTo(7.4f * scale, 18.6f * scale)
                    cubicTo(7.45f * scale, 19.4f * scale, 8.1f * scale, 20f * scale, 8.9f * scale, 20f * scale)
                    lineTo(15.1f * scale, 20f * scale)
                    cubicTo(15.9f * scale, 20f * scale, 16.55f * scale, 19.4f * scale, 16.6f * scale, 18.6f * scale)
                    lineTo(17.5f * scale, 7f * scale)
                }
                drawPath(bin, color = tint, style = lineStyle)
                drawLine(tint, pt(10f, 10.5f), pt(10f, 16.2f), stroke, StrokeCap.Round)
                drawLine(tint, pt(14f, 10.5f), pt(14f, 16.2f), stroke, StrokeCap.Round)
            }

            MessagesIconKind.Copy -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(8.4f, 8.4f),
                    size = Size(11f * scale, 11.6f * scale),
                    cornerRadius = CornerRadius(2.4f * scale, 2.4f * scale),
                    style = lineStyle,
                )
                val back = Path().apply {
                    moveTo(5.6f * scale, 15.6f * scale)
                    lineTo(5.6f * scale, 6.6f * scale)
                    cubicTo(5.6f * scale, 5.2f * scale, 6.6f * scale, 4.2f * scale, 8f * scale, 4.2f * scale)
                    lineTo(15.2f * scale, 4.2f * scale)
                }
                drawPath(back, color = tint, style = lineStyle)
            }

            MessagesIconKind.Refresh -> {
                drawArc(
                    color = tint,
                    startAngle = -60f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = pt(4.4f, 4.4f),
                    size = Size(15.2f * scale, 15.2f * scale),
                    style = lineStyle,
                )
                val arrow = Path().apply {
                    moveTo(15.2f * scale, 3.6f * scale)
                    lineTo(19.4f * scale, 4.4f * scale)
                    lineTo(18.4f * scale, 8.4f * scale)
                }
                drawPath(arrow, color = tint, style = lineStyle)
            }

            MessagesIconKind.Message -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3.5f, 4.5f),
                    size = Size(17f * scale, 12.5f * scale),
                    cornerRadius = CornerRadius(3.2f * scale, 3.2f * scale),
                )
                val tail = Path().apply {
                    moveTo(7f * scale, 16f * scale)
                    lineTo(7f * scale, 20.2f * scale)
                    lineTo(11.4f * scale, 16f * scale)
                    close()
                }
                drawPath(tail, color = tint)
            }

            MessagesIconKind.Check -> {
                val path = Path().apply {
                    moveTo(5f * scale, 12.5f * scale)
                    lineTo(10f * scale, 17.5f * scale)
                    lineTo(19f * scale, 7.5f * scale)
                }
                drawPath(path, color = tint, style = lineStyle)
            }

            MessagesIconKind.Settings -> {
                drawCircle(tint, radius = 2.9f * scale, center = pt(12f, 12f), style = lineStyle)
                drawCircle(tint, radius = 6.2f * scale, center = pt(12f, 12f), style = lineStyle)
                for (i in 0 until 8) {
                    val angle = Math.toRadians((i * 45).toDouble())
                    val cos = kotlin.math.cos(angle).toFloat()
                    val sin = kotlin.math.sin(angle).toFloat()
                    drawLine(
                        tint,
                        pt(12f + 6.2f * cos, 12f + 6.2f * sin),
                        pt(12f + 8.8f * cos, 12f + 8.8f * sin),
                        stroke,
                        StrokeCap.Round,
                    )
                }
            }

            MessagesIconKind.Bell -> {
                val bell = Path().apply {
                    moveTo(6f * scale, 16.5f * scale)
                    lineTo(6f * scale, 11.5f * scale)
                    cubicTo(6f * scale, 7.8f * scale, 8.6f * scale, 5.5f * scale, 12f * scale, 5.5f * scale)
                    cubicTo(15.4f * scale, 5.5f * scale, 18f * scale, 7.8f * scale, 18f * scale, 11.5f * scale)
                    lineTo(18f * scale, 16.5f * scale)
                    lineTo(19.5f * scale, 18f * scale)
                    lineTo(4.5f * scale, 18f * scale)
                    close()
                }
                drawPath(bell, color = tint, style = lineStyle)
                drawLine(tint, pt(10f, 20.3f), pt(14f, 20.3f), stroke, StrokeCap.Round)
                drawLine(tint, pt(12f, 3.2f), pt(12f, 5.5f), stroke, StrokeCap.Round)
            }

            MessagesIconKind.Shield -> {
                val shield = Path().apply {
                    moveTo(12f * scale, 3.5f * scale)
                    lineTo(19f * scale, 6.2f * scale)
                    lineTo(19f * scale, 11.8f * scale)
                    cubicTo(19f * scale, 16.2f * scale, 15.8f * scale, 19.3f * scale, 12f * scale, 20.5f * scale)
                    cubicTo(8.2f * scale, 19.3f * scale, 5f * scale, 16.2f * scale, 5f * scale, 11.8f * scale)
                    lineTo(5f * scale, 6.2f * scale)
                    close()
                }
                drawPath(shield, color = tint, style = lineStyle)
                val check = Path().apply {
                    moveTo(8.8f * scale, 12f * scale)
                    lineTo(11f * scale, 14.2f * scale)
                    lineTo(15.2f * scale, 9.8f * scale)
                }
                drawPath(check, color = tint, style = lineStyle)
            }

            MessagesIconKind.Phone -> {
                val handset = Path().apply {
                    moveTo(6.4f * scale, 4f * scale)
                    lineTo(9.2f * scale, 4f * scale)
                    lineTo(10.6f * scale, 8.2f * scale)
                    lineTo(8.6f * scale, 9.8f * scale)
                    cubicTo(9.7f * scale, 12.4f * scale, 11.6f * scale, 14.3f * scale, 14.2f * scale, 15.4f * scale)
                    lineTo(15.8f * scale, 13.4f * scale)
                    lineTo(20f * scale, 14.8f * scale)
                    lineTo(20f * scale, 17.6f * scale)
                    cubicTo(20f * scale, 19.1f * scale, 18.8f * scale, 20.3f * scale, 17.3f * scale, 20.2f * scale)
                    cubicTo(10.4f * scale, 19.7f * scale, 4.3f * scale, 13.6f * scale, 3.8f * scale, 6.7f * scale)
                    cubicTo(3.7f * scale, 5.2f * scale, 4.9f * scale, 4f * scale, 6.4f * scale, 4f * scale)
                    close()
                }
                drawPath(handset, color = tint, style = lineStyle)
            }

            MessagesIconKind.Users -> {
                drawCircle(tint, radius = 3.1f * scale, center = pt(9f, 8.6f), style = lineStyle)
                val body = Path().apply {
                    moveTo(3.4f * scale, 19.4f * scale)
                    cubicTo(3.4f * scale, 15.9f * scale, 5.9f * scale, 13.6f * scale, 9f * scale, 13.6f * scale)
                    cubicTo(12.1f * scale, 13.6f * scale, 14.6f * scale, 15.9f * scale, 14.6f * scale, 19.4f * scale)
                }
                drawPath(body, color = tint, style = lineStyle)
                drawCircle(tint, radius = 2.4f * scale, center = pt(16.4f, 9.4f), style = lineStyle)
                val other = Path().apply {
                    moveTo(16.6f * scale, 13.8f * scale)
                    cubicTo(19.2f * scale, 14f * scale, 20.8f * scale, 16f * scale, 20.8f * scale, 18.6f * scale)
                }
                drawPath(other, color = tint, style = lineStyle)
            }

            MessagesIconKind.ChevronRight -> {
                val path = Path().apply {
                    moveTo(9.5f * scale, 5.5f * scale)
                    lineTo(16f * scale, 12f * scale)
                    lineTo(9.5f * scale, 18.5f * scale)
                }
                drawPath(path, color = tint, style = lineStyle)
            }

            MessagesIconKind.Clock -> {
                drawCircle(tint, radius = 8f * scale, center = pt(12f, 12f), style = lineStyle)
                drawLine(tint, pt(12f, 12f), pt(12f, 7.2f), stroke, StrokeCap.Round)
                drawLine(tint, pt(12f, 12f), pt(15.6f, 13.8f), stroke, StrokeCap.Round)
            }

            MessagesIconKind.Archive -> {
                drawLine(tint, pt(4f, 7f), pt(20f, 7f), stroke, StrokeCap.Round)
                drawLine(tint, pt(5.5f, 7f), pt(5.5f, 19f), stroke, StrokeCap.Round)
                drawLine(tint, pt(18.5f, 7f), pt(18.5f, 19f), stroke, StrokeCap.Round)
                drawLine(tint, pt(5.5f, 19f), pt(18.5f, 19f), stroke, StrokeCap.Round)
                drawLine(tint, pt(9.5f, 12f), pt(14.5f, 12f), stroke, StrokeCap.Round)
            }

            MessagesIconKind.Select -> {
                drawCircle(tint, radius = 8f * scale, center = pt(12f, 12f), style = lineStyle)
                val path = Path().apply {
                    moveTo(8.6f * scale, 12.2f * scale)
                    lineTo(11.2f * scale, 14.8f * scale)
                    lineTo(15.6f * scale, 9.6f * scale)
                }
                drawPath(path, color = tint, style = lineStyle)
            }

            MessagesIconKind.Star -> {
                val path = Path().apply {
                    moveTo(12f * scale, 4f * scale)
                    lineTo(14.5f * scale, 9.2f * scale)
                    lineTo(20f * scale, 10f * scale)
                    lineTo(16f * scale, 14f * scale)
                    lineTo(17f * scale, 20f * scale)
                    lineTo(12f * scale, 17.2f * scale)
                    lineTo(7f * scale, 20f * scale)
                    lineTo(8f * scale, 14f * scale)
                    lineTo(4f * scale, 10f * scale)
                    lineTo(9.5f * scale, 9.2f * scale)
                    close()
                }
                drawPath(path, color = tint, style = lineStyle)
            }
        }
    }
}
