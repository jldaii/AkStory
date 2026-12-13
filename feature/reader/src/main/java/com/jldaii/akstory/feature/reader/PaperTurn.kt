package com.jldaii.akstory.feature.reader

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.jldaii.akstory.core.model.*
import kotlinx.coroutines.launch
import kotlin.math.*

/** 一次拖动最多确认一页，往回拖或位移不足时复位。速度单位为屏宽每秒。 */
internal fun completeTurn(distance: Float, speed: Float): Boolean =
    speed > -.65f && (distance >= .28f || (distance > .045f && speed > .72f))

/**
 * 已选择的下层页面。
 * @property target 相邻页起点。
 * @property direction 向前翻为 1，回到上一页为 -1。
 */
private data class Turn(val target: Cursor, val direction: Int)

/**
 * 纸张绕与手势方向垂直的圆柱弯曲。以折痕为局部坐标原点，正面保持原位，
 * 背面镜像，弯曲带按圆弧投影分片绘制。屏幕内只使用当前页和相邻页的显示列表。
 */
private fun DrawScope.curl(layer: GraphicsLayer, paper: Color, fraction: Float, direction: Int, touchY: Float) {
    val w = size.width
    val h = size.height
    val p = fraction.coerceIn(0f, 1f)
    if (p <= 0f) { drawLayer(layer); return }
    if (p >= 1f) return
    val diagonal = hypot(w, h) + 2f
    val rad = min(w * p * .45f, min(34.dp.toPx(), w * .074f) * sin(PI * p).toFloat().coerceAtLeast(0f).let { sqrt(it) })
    val arc = PI.toFloat() * rad
    val angle = ((touchY - .5f) * .62f * (1 - p)).coerceIn(-.33f, .33f)
    val nx = cos(angle) * direction
    val ny = sin(angle)
    val degrees = atan2(ny, nx) * 180f / PI.toFloat()
    val reach = w * p + arc / 2
    val origin = Offset((if (direction == 1) w else 0f) - nx * reach, (if (ny > 0) h else 0f) - ny * reach)
    val darkness = min(1f, min(p, 1f - p) * 8)
    withTransform({
        translate(origin.x, origin.y)
        rotate(degrees, Offset.Zero)
    }) {
        /** 当前图层先投影到折痕坐标系再取样，纸背保留少量透印文字。 */
        fun DrawScope.sheet(scaleX: Float, displacement: Float, tint: Float) {
            withTransform({
                translate(displacement, 0f)
                scale(scaleX, 1f, Offset.Zero)
                rotate(-degrees, Offset.Zero)
                translate(-origin.x, -origin.y)
            }) {
                drawLayer(layer)
                if (tint > 0f) drawRect(paper.copy(alpha = tint))
            }
        }
        // 未离开桌面的部分。
        clipRect(-diagonal, -diagonal, .6f, diagonal) { sheet(1f, 0f, 0f) }
        // 卷起处对下一页投下的软阴影。
        val shadow = max(1f, rad * 1.85f)
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(.29f * darkness), Color.Transparent),
            rad - .5f, rad + shadow), Offset(rad - .5f, -diagonal), Size(shadow + .5f, diagonal * 2))
        // 纸背外沿在正面留下窄阴影，阴影范围随纸角同步运动。
        withTransform({
            translate(arc, 0f)
            scale(-1f, 1f, Offset.Zero)
            rotate(-degrees, Offset.Zero)
            translate(-origin.x, -origin.y)
        }) {
            val edge = max(1f, rad * .7f)
            val x = if (direction == 1) w else -edge
            val colors = listOf(Color.Black.copy(.17f * darkness), Color.Transparent)
            drawRect(Brush.horizontalGradient(if (direction == 1) colors else colors.reversed(), x, x + edge),
                Offset(x, 0f), Size(edge, h))
        }
        // 已经翻过圆柱的平直背面。
        clipRect(-diagonal, -diagonal, .5f, diagonal) { sheet(-1f, arc, .90f) }
        // 同等弧长在视野中的宽度逐渐收窄，折弯处不是单纯的平移或缩放。
        if (rad > .6f) {
            val strips = 10
            val step = PI.toFloat() / (2 * strips)
            for (i in 0 until strips) {
                val x0 = rad * sin(i * step)
                val x1 = rad * sin((i + 1) * step)
                val slope = -(x1 - x0) / (rad * step)
                val displacement = x0 - slope * (arc - rad * i * step)
                clipRect(x0 - .5f, -diagonal, x1 + .5f, diagonal) { sheet(slope, displacement, .86f) }
            }
            val light = Brush.horizontalGradient(
                0f to Color.Transparent, .42f to Color.White.copy(.23f * darkness),
                .79f to Color.Black.copy(.07f * darkness), 1f to Color.Black.copy(.33f * darkness),
                startX = -rad * .6f, endX = rad,
            )
            drawRect(light, Offset(-rad * .6f, -diagonal), Size(rad * 1.6f, diagonal * 2))
        }
    }
}

/** 用 Compose 图层保留正文和插画，动画期间只修改投影和阴影。 */
@Composable
private fun Modifier.turning(style: ReaderStyle, turn: Turn?, progress: () -> Float, finger: () -> Float): Modifier {
    val layer = rememberGraphicsLayer()
    return drawWithContent {
        if (turn == null) drawContent() else if (style.mode == PageMode.SLIDE) {
            translate(left = -turn.direction * progress() * size.width) { this@drawWithContent.drawContent() }
        } else {
            val content = this
            layer.record { content.drawContent() }
            curl(layer, style.paper.base, progress(), turn.direction, finger())
        }
    }
}

/** 页面排版只由可用空间和样式决定，工具栏在上层淡入，不会挤掉最后一行。 */
@Composable
internal fun PageBook(
    state: ReaderState, model: ReaderViewModel, cursor: Cursor, style: ReaderStyle, font: FontFamily,
    hit: Hit?, change: (Cursor) -> Unit, menu: () -> Unit, atEnd: (Boolean) -> Unit,
) {
    val measurer = rememberTextMeasurer(cacheSize = 60)
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val book = checkNotNull(state.book)
    val margin = if (book.fixed) 3.dp else style.margin.dp
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val padding = PaddingValues(
        start = insets.calculateStartPadding(LocalLayoutDirection.current) + margin,
        end = insets.calculateEndPadding(LocalLayoutDirection.current) + margin,
        top = insets.calculateTopPadding() + 48.dp, bottom = insets.calculateBottomPadding() + 36.dp,
    )
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().testTag("book_content")) {
        val width = constraints.maxWidth - with(density) {
            padding.calculateLeftPadding(layoutDirection).roundToPx() + padding.calculateRightPadding(layoutDirection).roundToPx()
        }
        val height = constraints.maxHeight - with(density) {
            padding.calculateTopPadding().roundToPx() + padding.calculateBottomPadding().roundToPx()
        }
        val engine = remember(width, height, style, font, measurer, hit) {
            PageLayout(state.parts, style, font, measurer, width, height, with(density) { 13.dp.toPx() }, hit)
        }
        val current = remember(cursor, engine) { engine.page(cursor) }
        LaunchedEffect(current.first, current.next) { atEnd(current.next == null) }
        key(engine, cursor) {
            var turn by remember { mutableStateOf<Turn?>(null) }
            var fraction by remember { mutableFloatStateOf(0f) }
            var finger by remember { mutableFloatStateOf(.8f) }
            var animating by remember { mutableStateOf(false) }
            var zoom by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val latestMenu by rememberUpdatedState(menu)
            val latestChange by rememberUpdatedState(change)
            /** 只在有相邻页时启动翻动，书首书尾不循环。 */
            fun select(forward: Boolean): Turn? {
                val to = if (forward) current.next else engine.before(current.first)
                return to?.let { Turn(it, if (forward) 1 else -1) }
            }
            /** 松手时短距离回弹或完成翻页，仅在动画完成后写入位置。 */
            fun settle(finish: Boolean) {
                val action = turn ?: return
                if (animating) return
                animating = true
                scope.launch {
                    animate(fraction, if (finish) 1f else 0f,
                        animationSpec = tween(if (!finish) 180 else if (fraction == 0f) 385 else 265,
                            easing = FastOutSlowInEasing)) { value, _ -> fraction = value }
                    if (finish) latestChange(action.target)
                    turn = null
                    fraction = 0f
                    animating = false
                }
            }
            /** 点击两侧与辅助功能使用相同的单页动画。 */
            fun flip(forward: Boolean, y: Float): Boolean {
                if (turn != null || animating) return false
                finger = y
                turn = select(forward) ?: return false
                settle(true)
                return true
            }
            val prev = stringResource(R.string.prev_page)
            val next = stringResource(R.string.next_page)
            val center = stringResource(R.string.menu)
            val picture = current.lines.isEmpty()
            val gestures = Modifier.fillMaxSize().semantics {
                onClick(center) { latestMenu(); true }
                customActions = listOf(CustomAccessibilityAction(prev) { flip(false, .82f) },
                    CustomAccessibilityAction(next) { flip(true, .82f) })
            }.pointerInput(Unit) {
                detectTapGestures(onDoubleTap = if (picture) ({ _: Offset -> zoom = true }) else null) { location ->
                    if (location.y >= size.height - padding.calculateBottomPadding().toPx()) return@detectTapGestures
                    when {
                        location.x < size.width * .30f -> flip(false, location.y / size.height)
                        location.x > size.width * .70f -> flip(true, location.y / size.height)
                        else -> latestMenu()
                    }
                }
            }.pointerInput(Unit) {
                var distance = 0f
                var enabled = false
                val velocity = VelocityTracker()
                detectHorizontalDragGestures(onDragStart = {
                    enabled = turn == null && !animating && it.y < size.height - padding.calculateBottomPadding().toPx()
                    distance = 0f
                    velocity.resetTracking()
                }, onDragCancel = { if (enabled) settle(false) }, onDragEnd = {
                    if (enabled) {
                        val speed = -velocity.calculateVelocity().x * (turn?.direction ?: 1) / size.width
                        settle(completeTurn(fraction * 2, speed))
                    }
                }) { event, dx ->
                    if (!enabled) return@detectHorizontalDragGestures
                    event.consume()
                    velocity.addPosition(event.uptimeMillis, event.position)
                    distance += dx
                    if (turn == null) turn = select(distance < 0f)
                    val sign = turn?.direction ?: return@detectHorizontalDragGestures
                    finger = (event.position.y / size.height).coerceIn(0f, 1f)
                    fraction = (-sign * distance / (2 * size.width)).coerceIn(0f, .55f)
                }
            }
            Box(gestures) {
                val action = turn
                if (action != null) {
                    val leaf = remember(action) { engine.page(action.target) }
                    val under = if (style.mode == PageMode.SLIDE) Modifier.graphicsLayer {
                        translationX = action.direction * (1 - fraction) * size.width
                    } else Modifier
                    PageSurface(leaf, style, padding, state.parts, model, hit, under)
                }
                PageSurface(current, style, padding, state.parts, model, hit,
                    Modifier.turning(style, action, { fraction }, { finger }), zoom) { zoom = false }
            }
        }
    }
}

/** 一张完整纸面，图片与文本参与同一套翻页动画。 */
@Composable
private fun PageSurface(
    leaf: Leaf, style: ReaderStyle, padding: PaddingValues, parts: List<BookPart>, model: ReaderViewModel,
    hit: Hit?, modifier: Modifier, zoom: Boolean = false, close: () -> Unit = {},
) {
    Box(modifier.fillMaxSize()) {
        Paper(style.paper, style.photoFile, Modifier.matchParentSize())
        Box(Modifier.fillMaxSize().padding(padding)) {
            val index = leaf.first.index
            if (leaf.lines.isEmpty()) {
                PageImage(parts[index], index, model, paged = true, zoom = zoom,
                    query = hit?.takeIf { it.index == index }?.term.orEmpty(), closeZoom = close)
            } else {
                val content = remember(leaf) { leaf.lines.joinToString("\n") { it.visible } }
                Canvas(Modifier.fillMaxSize().testTag("leaf_" + index).semantics { contentDescription = content }) {
                    leaf.lines.forEach { it.draw(this) }
                }
            }
        }
    }
}
