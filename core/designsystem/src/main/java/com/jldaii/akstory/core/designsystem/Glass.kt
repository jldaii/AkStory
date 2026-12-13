package com.jldaii.akstory.core.designsystem

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp

/** 顶层悬浮栏占用的安全距离，各列表用它补齐末尾留白，二级页和天气全屏时为零。 */
val LocalDockInset = staticCompositionLocalOf { 0.dp }

/**
 * 记录位于玻璃后方的内容，前景按钮不会再次被采样。
 * @property layer 由 Compose 随界面生命周期管理的背景显示列表。
 */
@Stable
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer?) {
    /** 背景原点在同一个布局根坐标系中的位置，包含系统栏和分屏偏移。 */
    internal var origin by mutableStateOf(Offset.Zero)
}

/** Android 12 起在 GPU 上复用背景图层，旧设备直接绘制半透明材质。 */
@Composable
fun rememberGlassBackdrop(enabled: Boolean = true): GlassBackdrop {
    val layer = if (enabled && Build.VERSION.SDK_INT >= 31) rememberGraphicsLayer() else null
    return remember(layer) { GlassBackdrop(layer) }
}

/** 记录背景并正常绘制一次，无需截屏、位图回读或额外权限。 */
fun Modifier.glassSource(backdrop: GlassBackdrop): Modifier {
    val layer = backdrop.layer ?: return this
    return onGloballyPositioned { backdrop.origin = it.positionInRoot() }.drawWithContent {
        val source = this
        layer.record { source.drawContent() }
        drawLayer(layer)
    }
}

/** 使用圆角胶囊的有符号距离计算法线，仅折射边缘像素，留出清晰的中央阅读区。 */
@RequiresApi(33)
private fun refract(width: Float, height: Float, blur: RenderEffect): RenderEffect {
    val shader = RuntimeShader(
        """
        uniform shader backdrop;
        uniform float2 extent;
        half4 main(float2 xy) {
            float r = extent.y * 0.5;
            float2 p = xy - extent * 0.5;
            float limitX = max(0.0, extent.x * 0.5 - r);
            float2 q = float2(p.x - clamp(p.x, -limitX, limitX), p.y);
            float d = length(q);
            float2 n = q / max(d, 0.001);
            float edge = smoothstep(0.52, 1.0, d / r);
            float2 sampleAt = xy - n * (edge * r * 0.29);
            half4 base = backdrop.eval(sampleAt);
            half glint = half(edge * edge * (0.055 + 0.12 * max(0.0, -n.y)));
            return half4(base.rgb + glint * base.a, base.a);
        }
        """.trimIndent()
    )
    shader.setFloatUniform("extent", width, height)
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "backdrop"), blur)
}

/** 只处理控件覆盖的矩形，Android 12 使用模糊，Android 13 起再进行弧面折射。 */
@RequiresApi(31)
private fun glassEffect(width: Float, height: Float, radius: Float): RenderEffect {
    val blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
    return if (Build.VERSION.SDK_INT >= 33) refract(width, height, blur) else blur
}

/** 背景片段、透光底色、边缘高光和阴影分开绘制，文字与图标始终保持锐利。 */
@Composable
fun Modifier.glassCapsule(backdrop: GlassBackdrop, dark: Boolean, weather: Boolean = false): Modifier {
    val origin = remember { mutableStateOf(Offset.Zero) }
    val outline = remember(dark) {
        Brush.linearGradient(0f to Color.White.copy(.75f), .25f to Color.White.copy(.11f),
            .59f to Color.White.copy(if (dark) .32f else .72f), .86f to Color.White.copy(.10f),
            1f to Color.White.copy(.61f))
    }
    return onGloballyPositioned { origin.value = it.positionInRoot() }
        .shadow(10.dp, CircleShape, clip = true, ambientColor = Color(0x3807142C), spotColor = Color(0x5508162C))
        .border(.95.dp, outline, CircleShape)
        .drawWithCache {
            val source = backdrop.layer
            val pane = if (Build.VERSION.SDK_INT >= 31 && source != null && !size.isEmpty()) {
                obtainGraphicsLayer().apply {
                    renderEffect = glassEffect(this@drawWithCache.size.width, this@drawWithCache.size.height,
                        (if (weather) 5.dp else 9.dp).toPx()).asComposeRenderEffect()
                }
            } else null
            val tint = when {
                weather -> Color(0xFF163657)
                dark -> Color(0xFF171B2B)
                else -> Color(0xFFF9FAFF)
            }
            val opacity = when {
                pane == null -> if (weather) .79f else .92f
                weather -> .40f
                dark -> .68f
                else -> .72f
            }
            val shine = Brush.verticalGradient(0f to Color.White.copy(.24f), .14f to Color.White.copy(.09f),
                .59f to Color.White.copy(.012f), .95f to Color.White.copy(.092f), 1f to Color.White.copy(.20f))
            onDrawWithContent {
                if (source != null && pane != null) {
                    val delta = backdrop.origin - origin.value
                    pane.record {
                        translate(delta.x, delta.y) { drawLayer(source) }
                    }
                    drawLayer(pane)
                }
                drawRect(tint.copy(alpha = opacity))
                drawRect(shine)
                drawContent()
            }
        }
}
