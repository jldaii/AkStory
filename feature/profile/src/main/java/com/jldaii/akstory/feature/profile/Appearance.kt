package com.jldaii.akstory.feature.profile

import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jldaii.akstory.core.model.ThemeMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** 滑轨顺序独立于枚举声明和存储格式，避免调整顺序时影响已有偏好。 */
internal val themeStops = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM)

/** 将连续位置约束到三档范围，并吸附到最近的档位。 */
internal fun themeAt(position: Float): ThemeMode =
    themeStops[position.roundToInt().coerceIn(themeStops.indices)]

/** 自动档使用独立名称，语言设置仍使用“跟随系统”。 */
@StringRes
private fun ThemeMode.label() = when (this) {
    ThemeMode.SYSTEM -> R.string.profile_auto
    ThemeMode.LIGHT -> R.string.profile_light
    ThemeMode.DARK -> R.string.profile_dark
}

/** 仅拖动或使用辅助功能调整主题。拖动预览不写入磁盘，松手后才提交一次。 */
@Composable
internal fun Appearance(selected: ThemeMode, select: (ThemeMode) -> Unit) {
    var span by remember { mutableFloatStateOf(1f) }
    var position by remember { mutableFloatStateOf(themeStops.indexOf(selected).toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val animated by animateFloatAsState(position,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "themeSnap")
    val preview = themeAt(position)
    val title = stringResource(R.string.profile_theme)
    val description = stringResource(preview.label())
    val commit: (Float) -> Unit = { raw ->
        val mode = themeAt(raw)
        position = themeStops.indexOf(mode).toFloat()
        dragging = false
        if (mode != selected) select(mode)
    }
    LaunchedEffect(selected) {
        if (!dragging) position = themeStops.indexOf(selected).toFloat()
    }
    val drag = rememberDraggableState { delta ->
        position = (position + 2f * delta / span).coerceIn(0f, 2f)
    }
    Surface(Modifier.padding(horizontal = 20.dp), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.profile_swipe), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Canvas(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(42.dp))
                .onSizeChanged { span = (it.width - it.height).coerceAtLeast(1).toFloat() }
                .testTag("theme_slider")
                .semantics {
                    contentDescription = title
                    stateDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..2f, 1)
                    setProgress { value -> commit(value); true }
                }
                .onKeyEvent { key ->
                    if (key.type != KeyEventType.KeyDown) false else when (key.key) {
                        Key.DirectionLeft -> { commit(position - 1f); true }
                        Key.DirectionRight -> { commit(position + 1f); true }
                        else -> false
                    }
                }
                .focusable()
                .draggable(state = drag, orientation = Orientation.Horizontal,
                    onDragStarted = { dragging = true },
                    onDragStopped = { commit(position) }),
            ) {
                scene(if (dragging) position else animated)
            }
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
                themeStops.forEach { mode ->
                    Text(stringResource(mode.label()), Modifier.width(84.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = if (mode == preview) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (mode == preview) FontWeight.Bold else FontWeight.Normal,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (preview == ThemeMode.SYSTEM) {
                Text(stringResource(R.string.profile_auto_info), Modifier.align(Alignment.CenterHorizontally),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** 浅色到深色逐渐入夜，深色到自动逐渐出现晨光，天体沿轨道同步移动。 */
private fun DrawScope.scene(position: Float) {
    val w = size.width
    val h = size.height
    val dusk = position.coerceIn(0f, 1f)
    val dawn = (position - 1f).coerceIn(0f, 1f)
    val top = lerp(lerp(Color(0xFF4EACF4), Color(0xFF17194E), dusk), Color(0xFF6362B2), dawn)
    val horizon = lerp(lerp(Color(0xFFBBE9FF), Color(0xFF514D96), dusk), Color(0xFFFFC994), dawn)
    drawRect(Brush.verticalGradient(listOf(top, horizon)))
    repeat(18) { i ->
        val star = Offset((i * 37 % 97 + 2) * w / 100f, (i * 43 % 52 + 9) * h / 100f)
        drawCircle(Color.White.copy(alpha = dusk * (.8f - dawn * .36f)), (i % 3 + 1) * .55.dp.toPx(), star)
    }
    repeat(2) { i ->
        val x = w * (.32f + i * .43f) - h * .23f * position
        val y = h * (.26f + i * .18f)
        val white = Color.White.copy(alpha = .78f * (1f - dusk))
        drawCircle(white, h * .09f, Offset(x, y))
        drawCircle(white, h * .065f, Offset(x + h * .09f, y + h * .025f))
        drawLine(white, Offset(x - h * .12f, y + h * .05f), Offset(x + h * .16f, y + h * .05f),
            h * .08f, StrokeCap.Round)
    }
    repeat(2) { i ->
        val y = (.66f + i * .16f) * h
        val ridge = Path().apply {
            moveTo(0f, y)
            cubicTo(w*.24f, y - h*.30f, w*.39f, y + h*.32f, w*.63f, y)
            cubicTo(w*.8f, y - h*.2f, w*.83f, y + h*.1f, w, y - h*.12f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(ridge, lerp(Color(0xFF2783A8), Color(0xFF161545), dusk).copy(alpha = .35f + i*.28f))
    }
    val center = Offset(h / 2 + (w - h) * position / 2f, h / 2)
    val r = h * .375f
    drawCircle(Color(0x280F164A), r, center + Offset(0f, 2.dp.toPx()))
    drawCircle(Color.White, r, center)
    val edge = center.x + r * (1 - 2 * dusk + dawn)
    clipRect(right = edge) { sunlight(center, r) }
    clipRect(left = edge) { moonlight(center, r) }
    if (dawn > 0f) {
        drawLine(Color.White.copy(alpha = dawn), Offset(edge, center.y - r*.86f),
            Offset(edge, center.y + r*.86f), 1.5.dp.toPx())
    }
}

/** 沿圆周绘制八道光芒，太阳和光线均按滑块半径缩放。 */
private fun DrawScope.sunlight(center: Offset, r: Float) {
    drawCircle(Color(0xFFFFF0C8), r*.89f, center)
    val gold = Color(0xFFFFA41F)
    drawCircle(gold, r*.38f, center)
    repeat(8) { i ->
        val angle = i * PI / 4
        val ray = Offset(cos(angle).toFloat(), sin(angle).toFloat())
        drawLine(gold, center + ray * (r*.53f), center + ray * (r*.68f), r*.095f, StrokeCap.Round)
    }
}

/** 月亮用两个圆形路径的差集绘制，避免遮罩截断外圈。 */
private fun DrawScope.moonlight(center: Offset, r: Float) {
    drawCircle(Color(0xFF343468), r*.89f, center)
    val moon = Path().apply {
        fillType = PathFillType.EvenOdd
        addOval(androidx.compose.ui.geometry.Rect(center, r*.53f))
        addOval(androidx.compose.ui.geometry.Rect(center + Offset(r*.20f, -r*.20f), r*.48f))
    }
    val mask = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r*.53f)) }
    clipPath(mask) { drawPath(moon, Color(0xFFFFE9A2)) }
    drawCircle(Color.White, r*.07f, center + Offset(r*.40f, -r*.34f))
    drawCircle(Color.White, r*.045f, center + Offset(r*.09f, -r*.53f))
}
