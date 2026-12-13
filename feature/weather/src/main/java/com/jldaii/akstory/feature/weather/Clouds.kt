package com.jldaii.akstory.feature.weather

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

/** 插值两端的斜率为零，相邻噪声格之间不会出现折线。 */
private fun smooth(t: Float) = t * t * (3 - 2 * t)

/** 横向可平铺的值噪声；两个方向独立插值，避免看出重复的圆形云团。 */
private fun noise(x: Float, y: Float, period: Int, salt: Int): Float {
    val ix = floor(x).toInt()
    val iy = floor(y).toInt()
    val ax = smooth(x - ix)
    val ay = smooth(y - iy)
    val a = (ix and (period - 1)) + salt + iy * 163
    val b = ((ix + 1) and (period - 1)) + salt + iy * 163
    val top = sample(a) * (1f - ax) + sample(b) * ax
    val bottom = sample(a + 163) * (1f - ax) + sample(b + 163) * ax
    return top * (1f - ay) + bottom * ay
}

/** 多个尺度的噪声叠出体积起伏，越细的纹理贡献越小。 */
private fun turbulence(x: Float, y: Float): Float {
    var strength = .48f
    var value = 0f
    var period = 4
    repeat(7) { i ->
        value += noise(x * period, y * period, period, 427 * i) * strength
        strength *= .54f
        period *= 2
    }
    return value
}

/** 只生成一次无色云层，明暗由厚度和迎光坡面决定，边界透明度随高度衰减。 */
private val cloudImage by lazy {
    val w = 512
    val h = 208
    val pixels = IntArray(w * h)
    for (j in 0 until h) {
        val v = j.toFloat() / h
        for (i in 0 until w) {
            val u = i.toFloat() / w
            val warp = noise(u * 8, v * 4, 8, 337) - .5f
            val d = turbulence(u + .032f * warp, v * .61f + .064f * warp)
            val edge = abs(v - .52f + warp * .23f)
            val opacity = smooth(((d - .23f - edge * edge * 2.3f) * 4.6f).coerceIn(0f, 1f))
            val shade = ((d - .49f) * 645f + 95 + v * 85).toInt().coerceIn(0, 255)
            pixels[j * w + i] = ((opacity * 255).toInt() shl 24) or (shade * 0x010101)
        }
    }
    Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** 首屏先绘制天空，纹理在后台生成，所有城市和静态缩略图共享同一份。 */
@Composable
internal fun rememberClouds(): ImageBitmap? {
    val result by produceState<ImageBitmap?>(null) {
        value = withContext(Dispatchers.Default) { cloudImage }
    }
    return result
}

/** 将云图的灰度映射到场景中的背光色和亮边色，复用同一张纹理。 */
internal fun cloudTint(dark: Color, light: Color) = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    light.red - dark.red, 0f, 0f, 0f, dark.red * 255f,
    0f, light.green - dark.green, 0f, 0f, dark.green * 255f,
    0f, 0f, light.blue - dark.blue, 0f, dark.blue * 255f,
    0f, 0f, 0f, 1f, 0f,
)))

/** 在浮点坐标上平移无缝云带，远近层通过尺寸和速度差产生视差。 */
internal fun DrawScope.cloudBand(
    texture: ImageBitmap, tint: ColorFilter, center: Float, height: Float,
    width: Float, offset: Float, alpha: Float,
) {
    val tile = IntSize(max(1, width.roundToInt()), max(1, height.roundToInt()))
    val x = (offset - floor(offset) - 1) * tile.width
    translate(x, center - height * .5f) {
        drawImage(texture, dstSize = tile, colorFilter = tint, alpha = alpha)
        translate(left = tile.width.toFloat()) {
            drawImage(texture, dstSize = tile, colorFilter = tint, alpha = alpha)
        }
    }
}
