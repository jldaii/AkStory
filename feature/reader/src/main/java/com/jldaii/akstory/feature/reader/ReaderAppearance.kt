package com.jldaii.akstory.feature.reader

import android.graphics.Typeface
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.roundToInt

/** 底色始终覆盖屏幕，加载相册图片时也能保持文字对比度。 */
internal val BookPaper.base: Color get() = when (this) {
    BookPaper.WHITE -> Color.White
    BookPaper.CREAM -> Color(0xFFF8F1DF)
    BookPaper.MINT -> Color(0xFFE2F0E5)
    BookPaper.DARK -> Color(0xFF171A21)
    BookPaper.HILLS -> Color(0xFFECF2E9)
    BookPaper.COAST -> Color(0xFFFBEFE2)
    BookPaper.STARS -> Color(0xFF19263F)
    BookPaper.PHOTO -> Color(0xFFF2EFE8)
}

/** 默认墨色跟随纸张明暗，用户选择自定义颜色时保留该选择。 */
internal val ReaderStyle.foreground: Color get() = ink?.let { Color(it) } ?: when (paper) {
    BookPaper.STARS, BookPaper.DARK -> Color(0xFFE6E2D9)
    BookPaper.CREAM, BookPaper.COAST -> Color(0xFF42372D)
    BookPaper.HILLS, BookPaper.MINT -> Color(0xFF233D36)
    else -> Color(0xFF22242C)
}

/** 每种背景在缩略图下显示当前语言的名称。 */
private val BookPaper.label: Int get() = when (this) {
    BookPaper.WHITE -> R.string.white
    BookPaper.CREAM -> R.string.cream
    BookPaper.MINT -> R.string.mint
    BookPaper.DARK -> R.string.dark
    BookPaper.HILLS -> R.string.hills
    BookPaper.COAST -> R.string.coast
    BookPaper.STARS -> R.string.stars
    BookPaper.PHOTO -> R.string.photo
}

/** 纸张缩略图和正文使用完全相同的素材，正文增加柔和遮罩避免图片遮挡文字。 */
@Composable
internal fun Paper(paper: BookPaper, photo: String?, modifier: Modifier, preview: Boolean = false) {
    Box(modifier.background(paper.base)) {
        val art = when (paper) {
            BookPaper.HILLS -> R.drawable.paper_hills
            BookPaper.COAST -> R.drawable.paper_coast
            BookPaper.STARS -> R.drawable.paper_stars
            else -> null
        }
        if (art != null) {
            Image(painterResource(art), null, Modifier.matchParentSize(),
                contentScale = ContentScale.FillBounds, alpha = if (preview) 1f else .58f)
        } else if (paper == BookPaper.PHOTO && photo != null) {
            AsyncImage(File(photo), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                alpha = if (preview) 1f else .25f)
        }
    }
}

/** 自定义字体只在实际选用后异步加载，切换字号不重复读取字体文件。 */
@Composable
internal fun readingFont(style: ReaderStyle): FontFamily {
    val custom by produceState<FontFamily?>(null, style.font, style.fontFile) {
        val file = style.fontFile
        value = if (style.font == BookFont.CUSTOM && file != null) withContext(Dispatchers.IO) {
            runCatching { FontFamily(Typeface.createFromFile(file)) }.getOrNull()
        } else null
    }
    return when (style.font) {
        BookFont.SYSTEM -> FontFamily.Default
        BookFont.MONO -> FontFamily.Monospace
        BookFont.SERIF -> FontFamily.Serif
        BookFont.CUSTOM -> custom ?: FontFamily.Default
    }
}

/** 滑动调整时在当前帧预览，松手后只提交一次持久化变更。 */
@Composable
private fun Adjust(label: Int, tag: String, value: Int, range: IntRange, suffix: String,
    change: (Int) -> Unit, commit: () -> Unit) {
    val name = stringResource(label)
    val span = range.last - range.first
    val slider = rememberSliderState()
    LaunchedEffect(value) {
        if ((slider.value * span).roundToInt() + range.first != value)
            slider.value = (value - range.first).toFloat() / span
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, Modifier.widthIn(min = 58.dp), style = MaterialTheme.typography.bodyMedium)
        Slider(slider, onValueChange = { slider.value = it; change(range.first + (it * span).roundToInt()) },
            modifier = Modifier.weight(1f).testTag(tag).semantics { contentDescription = name },
            onValueChangeFinished = commit)
        Text(value.toString() + suffix, style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 38.dp))
    }
}

/** 预配深浅两组墨色，便于切换深色背景后仍能手动选用浅色文字。 */
private val inks = listOf(0xFF191A20, 0xFF604530, 0xFF2D584D, 0xFF374E78, 0xFF864550,
    0xFFF8E0B2, 0xFFC3E3CF, 0xFFE1DEFF, 0xFFFFFFFF).map { it.toInt() }

/** 背景和字体使用独立选择器，取消选择不会覆盖当前设置。 */
@Composable
internal fun AppearancePanel(
    style: ReaderStyle, fixed: Boolean, preview: (ReaderStyle?) -> Unit, apply: (ReaderStyle) -> Unit,
    asset: (String, Boolean) -> Unit,
) {
    val fontPicker = pickDocument(arrayOf("*/*")) { asset(it, true) }
    val photoPicker = pickDocument(arrayOf("image/*")) { asset(it, false) }
    val latest by rememberUpdatedState(style)
    var pending by remember { mutableStateOf<ReaderStyle?>(null) }
    /** 对连续拖动使用局部暂存，重组前也能拿到最后一次位置。 */
    fun edit(value: ReaderStyle) {
        pending = value
        preview(value)
    }
    /** 结束预览并提交完整的排版。 */
    fun commit(value: ReaderStyle) {
        pending = null
        preview(null)
        apply(value)
    }
    /** 滑块松手后读取最新状态。 */
    fun finish() = commit(pending ?: latest)
    Column(Modifier.fillMaxWidth().fillMaxHeight(.64f).verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp).padding(bottom = 32.dp).testTag("appearance_panel")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.paper), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton({ commit(ReaderStyle(fontFile = style.fontFile, photoFile = style.photoFile)) },
                Modifier.testTag("reset_layout")) { Text(stringResource(R.string.reset)) }
        }
        LazyRow(Modifier.fillMaxWidth().testTag("papers"), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            items(BookPaper.entries) { paper ->
                val selected = style.paper == paper
                Column(Modifier.clip(RoundedCornerShape(12.dp)).selectable(selected, role = Role.RadioButton) {
                    if (paper == BookPaper.PHOTO && style.photoFile == null) photoPicker()
                    else commit(style.copy(paper = paper, ink = null))
                }.testTag("paper_" + paper.name), horizontalAlignment = Alignment.CenterHorizontally) {
                    val shape = RoundedCornerShape(13.dp)
                    Paper(paper, style.photoFile, Modifier.size(58.dp, 70.dp)
                        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant, shape).padding(3.dp).clip(RoundedCornerShape(10.dp)), true)
                    Text(stringResource(paper.label), Modifier.padding(top = 5.dp), style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
            item {
                OutlinedButton(onClick = photoPicker, modifier = Modifier.padding(top = 12.dp)) {
                    Text(stringResource(R.string.choose_photo))
                }
            }
        }
        if (fixed) {
            Text(stringResource(R.string.fixed_note), Modifier.padding(top = 20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        } else {
            Spacer(Modifier.height(14.dp))
            Adjust(R.string.font_size, "text_size", style.size, 12..36, "", { edit(style.copy(size = it)) }, ::finish)
            Adjust(R.string.spacing, "line_spacing", style.spacing, 120..220, "%", { edit(style.copy(spacing = it)) }, ::finish)
            Adjust(R.string.margin, "side_margin", style.margin, 8..48, "", { edit(style.copy(margin = it)) }, ::finish)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.font), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(fontPicker, Modifier.testTag("import_font")) { Text(stringResource(R.string.font_import)) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BookFont.entries.filter { it != BookFont.CUSTOM || style.fontFile != null }.forEach { font ->
                    val name = when (font) {
                        BookFont.SYSTEM -> R.string.system
                        BookFont.MONO -> R.string.mono
                        BookFont.SERIF -> R.string.serif
                        BookFont.CUSTOM -> R.string.custom_font
                    }
                    FilterChip(style.font == font, { commit(style.copy(font = font)) },
                        label = { Text(stringResource(name)) }, modifier = Modifier.testTag("font_" + font.name))
                }
            }
            Text(stringResource(R.string.ink), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FilterChip(style.ink == null, { commit(style.copy(ink = null)) }, label = { Text(stringResource(R.string.auto)) })
                inks.forEachIndexed { i, color ->
                    val description = stringResource(R.string.color_desc, i + 1)
                    val selected = style.ink == color
                    Box(Modifier.size(46.dp).clip(CircleShape).selectable(selected, role = Role.RadioButton) {
                        commit(style.copy(ink = color))
                    }.semantics { contentDescription = description }.testTag("ink_" + i).padding(5.dp)
                        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .padding(4.dp).background(Color(color), CircleShape))
                }
            }
        }
    }
}
