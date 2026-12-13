package com.jldaii.akstory.feature.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jldaii.akstory.core.designsystem.Glyph
import com.jldaii.akstory.core.designsystem.Symbol

/** 按降水类型排列预览按钮，晴夜与白天共用第一个选项。 */
private val scenes = listOf(Sky.SUN, Sky.PARTLY, Sky.CLOUD, Sky.FOG, Sky.DRIZZLE,
    Sky.RAIN, Sky.SHOWER, Sky.SNOW, Sky.STORM)

/** 临时替代城市分页栏，使用左右滑动选择演示天气。关闭后立即还原真实数据对应的天空。 */
@Composable
internal fun RowScope.WeatherPreview(scene: WeatherScene, change: (WeatherScene?) -> Unit) {
    val current = if (scene.sky == Sky.NIGHT) Sky.SUN else scene.sky
    val list = rememberLazyListState((scenes.indexOf(current) - 1).coerceAtLeast(0))
    IconButton(onClick = { change(scene.nextLight()) }, modifier = Modifier.testTag("preview_day")) {
        Glyph(if (scene.phase == LightPhase.DUSK || !scene.day) Symbol.MOON else Symbol.SUN,
            stringResource(R.string.weather_change_light), Color.White)
    }
    LazyRow(Modifier.weight(1f).testTag("preview_options"), state = list,
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        items(scenes, key = { it.name }) { item ->
            val sky = if (item == Sky.SUN && !scene.day) Sky.NIGHT else item
            val active = current == item
            Box(Modifier.height(48.dp).widthIn(min = 48.dp)
                .testTag("preview_${item.name}").semantics { selected = active }
                .clickable { change(previewScene(sky, scene.phase)) }, contentAlignment = Alignment.Center) {
                Text(stringResource(sky.label), color = Color.White, fontSize = 14.sp,
                    modifier = Modifier.clip(CircleShape)
                        .background(if (active) Color(0x44FFFFFF) else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
    }
    IconButton(onClick = { change(null) }, modifier = Modifier.testTag("preview_close")) {
        Glyph(Symbol.CLEAR, stringResource(R.string.weather_close), Color.White)
    }
}

/** 明确区分临时光照和真实的城市天气，避免将预览误读成预报。 */
@Composable
internal fun WeatherScene.previewTitle(): String {
    val period = when (phase) {
        LightPhase.DAWN -> R.string.weather_dawn
        LightPhase.DAY -> R.string.weather_day
        LightPhase.DUSK -> R.string.weather_dusk
        LightPhase.NIGHT -> R.string.weather_night_time
    }
    return stringResource(R.string.weather_preview_title, stringResource(period), stringResource(sky.label))
}
