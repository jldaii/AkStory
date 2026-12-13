package com.jldaii.akstory.feature.reader

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jldaii.akstory.core.common.attempt
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.*
import kotlinx.coroutines.*

/** @property page 图书内的内容序号。 @property width 采样宽度。 @property query PDF 高亮关键词。 */
internal data class ImageKey(val page: Int, val width: Int, val query: String)

/** 按位图字节数淘汰较早页面，让卷页动画结束后可以复用刚渲染的下一页。 */
internal class PageCache : LruCache<ImageKey, ImageBitmap>(
    minOf(32L shl 20, Runtime.getRuntime().maxMemory() / 6).toInt(),
) {
    /** 页面采用 ARGB，每像素占四个字节。 */
    override fun sizeOf(key: ImageKey, value: ImageBitmap) = value.width * value.height * 4
}

/** 每次阅读独享缓存，离开图书时与页面一同释放。 */
internal val LocalPageCache = staticCompositionLocalOf<PageCache> { error("Missing book image cache") }

/** 图片仅按适合屏幕的尺寸解码，避免长图和扫描件造成过多内存占用。 */
private fun sampled(path: String, width: Int): ImageBitmap {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, options)
    require(options.outHeight > 0 && options.outWidth > 0)
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (options.outWidth / options.inSampleSize > width * 1.5f ||
        options.outHeight / options.inSampleSize > 3800 ||
        options.outHeight.toLong() * options.outWidth / options.inSampleSize / options.inSampleSize > 4_500_000) {
        options.inSampleSize *= 2
    }
    return checkNotNull(BitmapFactory.decodeFile(path, options)).asImageBitmap()
}

/** 插图、漫画和 PDF 使用同一套加载、重试和缩放交互。 */
@Composable
internal fun PageImage(part: BookPart, index: Int, model: ReaderViewModel, paged: Boolean = false,
    zoom: Boolean = false, query: String = "", controls: () -> Unit = {}, closeZoom: () -> Unit = {}) {
    var retry by remember { mutableIntStateOf(0) }
    var show by rememberSaveableImage()
    BoxWithConstraints((if (paged) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).testTag("picture_" + index),
        contentAlignment = Alignment.Center) {
        val width = (constraints.maxWidth * 1.4f).toInt().coerceIn(720, 1800)
        val cache = LocalPageCache.current
        val key = ImageKey(index, width, query)
        val cached = remember(key) { cache.get(key)?.let { Result.success(it) } }
        val result by produceState<Result<ImageBitmap>?>(cached, key, retry) {
            value = cached
            if (cached != null) return@produceState
            value = attempt {
                withContext(Dispatchers.IO) {
                    if (part.kind == PartKind.PDF) {
                        val bytes = model.pdf(index, width, query)
                        checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)).asImageBitmap()
                    } else sampled(part.value, width)
                }.also { cache.put(key, it) }
            }
        }
        val bitmap = result?.getOrNull()
        when {
            result == null -> Box(Modifier.fillMaxWidth().aspectRatio(.75f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = LocalContentColor.current)
            }
            bitmap == null -> TextButton({ retry++ }, Modifier.heightIn(min = 92.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) {
                Text(stringResource(R.string.load_image_failed))
            }
            else -> {
                Image(bitmap, stringResource(R.string.page, index + 1),
                    (if (paged) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
                        .aspectRatio(bitmap.width.toFloat() / bitmap.height)
                        .combinedClickable(onClickLabel = stringResource(R.string.menu), onClick = controls,
                            onDoubleClick = { show = true })).testTag("rendered_" + index),
                    contentScale = ContentScale.Fit)
                if (show || zoom) ZoomView(bitmap) { show = false; closeZoom() }
            }
        }
    }
}

/** 图片详情不保存位图，只记录弹窗是否展开。 */
@Composable
private fun rememberSaveableImage() = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

/** 双击在原尺寸和两倍之间切换，双指缩放和平移被限制在可恢复的范围内。 */
@Composable
private fun ZoomView(bitmap: ImageBitmap, close: () -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var shift by remember { mutableStateOf(Offset.Zero) }
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("zoom_view")) {
            Image(bitmap, stringResource(R.string.enlarge), modifier = Modifier.fillMaxSize()
                .pointerInput(bitmap) {
                    detectTapGestures(onDoubleTap = {
                        scale = if (scale > 1f) 1f else 2f
                        shift = Offset.Zero
                    })
                }
                .pointerInput(bitmap) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        val x = size.width * (scale - 1) / 2
                        val y = size.height * (scale - 1) / 2
                        shift = Offset((shift.x + pan.x).coerceIn(-x, x), (shift.y + pan.y).coerceIn(-y, y))
                    }
                }.graphicsLayer {
                    translationX = shift.x
                    translationY = shift.y
                    scaleX = scale
                    scaleY = scale
                })
            FilledTonalIconButton(close, Modifier.align(Alignment.TopEnd).padding(12.dp).testTag("close_zoom")) {
                Glyph(Symbol.CLEAR, stringResource(R.string.close))
            }
        }
    }
}
