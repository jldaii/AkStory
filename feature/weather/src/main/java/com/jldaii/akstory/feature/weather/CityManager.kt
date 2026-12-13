package com.jldaii.akstory.feature.weather

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.*

/** 城市管理、检索与单位设置，编辑时仍以城市编号作为唯一键。 */
@Composable
internal fun CityManager(
    state: WeatherState, search: SearchState, adding: Boolean, action: (WeatherAction) -> Unit, close: () -> Unit,
) {
    var edit by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(adding) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val language = LocalConfiguration.current.locales[0].language
    val focus = LocalFocusManager.current
    val units = stringResource(R.string.weather_units)
    val clear: () -> Unit = {
        action(WeatherAction.Search("", language))
        searching = false
        focus.clearFocus()
    }
    BackHandler(edit || searching) {
        if (edit) edit = false else clear()
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF10131D)).safeDrawingPadding().imePadding()
        .padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.weather_manage), Modifier.weight(1f), fontSize = 32.sp, fontWeight = FontWeight.Bold)
            if (!searching) {
                TextButton(onClick = { action(WeatherAction.Units) }, modifier = Modifier.testTag("units").semantics { contentDescription = units }) {
                    Text(if (state.fahrenheit) "°F" else "°C", color = Color.White, fontSize = 18.sp)
                }
                TextButton(onClick = { edit = !edit }, modifier = Modifier.testTag("edit_cities")) {
                    Text(stringResource(if (edit) R.string.weather_done else R.string.weather_edit), color = Color(0xFF88CEFF))
                }
            }
            if (!edit) {
                IconButton(onClick = { clear(); close() }, modifier = Modifier.testTag("close_cities")) {
                    Glyph(Symbol.CLEAR, stringResource(R.string.weather_close), Color.White)
                }
            }
        }
        if (!edit) {
            TextField(
                value = search.query, singleLine = true,
                onValueChange = { searching = true; action(WeatherAction.Search(it, language)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("city_search"),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                leadingIcon = { Glyph(Symbol.SEARCH, tint = Color.LightGray) },
                placeholder = { Text(stringResource(R.string.weather_search_hint), color = Color.LightGray) },
                trailingIcon = {
                    if (searching) IconButton(onClick = clear) {
                        Glyph(Symbol.CLEAR, stringResource(R.string.weather_cancel), Color.White)
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    cursorColor = Color.White, unfocusedContainerColor = Color(0xFF292D3B),
                    focusedContainerColor = Color(0xFF292D3B), focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
        if (searching) {
            Places(search) { city ->
                clear()
                action(WeatherAction.Add(city))
                close()
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().testTag("city_cards"), contentPadding = PaddingValues(top = 10.dp, bottom = 10.dp + LocalDockInset.current),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(state.locations, key = { _, location -> location.id }) { index, location ->
                    Column {
                        CityCard(location, state.fahrenheit, location.id in state.loading, edit) {
                            action(WeatherAction.Select(location.id))
                            close()
                        }
                        if (edit) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically) {
                                if (state.locations.size == 1) Text(stringResource(R.string.weather_autosave),
                                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                IconButton(onClick = { action(WeatherAction.Move(location.id, -1)) }, enabled = index > 0,
                                    modifier = Modifier.testTag("up_$index")) {
                                    Glyph(Symbol.UP, stringResource(R.string.weather_up),
                                        if (index > 0) Color.White else Color.Gray)
                                }
                                IconButton(onClick = { action(WeatherAction.Move(location.id, 1)) },
                                    enabled = index < state.locations.lastIndex, modifier = Modifier.testTag("down_$index")) {
                                    Glyph(Symbol.DOWN, stringResource(R.string.weather_down),
                                        if (index < state.locations.lastIndex) Color.White else Color.Gray)
                                }
                                if (state.locations.size > 1) {
                                    IconButton(onClick = { deleting = location.id }, modifier = Modifier.testTag("delete_$index")) {
                                        Glyph(Symbol.BIN, stringResource(R.string.weather_remove, location.city.name.localized()),
                                            Color(0xFFFF908E))
                                    }
                                }
                            }
                        }
                    }
                }
                item { Attribution() }
                if (!edit) item {
                    TextButton(onClick = { searching = true }, modifier = Modifier.fillMaxWidth().testTag("new_city")) {
                        Glyph(Symbol.ADD, tint = Color(0xFF88CEFF))
                        Text(stringResource(R.string.weather_add), color = Color(0xFF88CEFF))
                    }
                }
            }
        }
    }
    state.locations.firstOrNull { it.id == deleting }?.let { city ->
        AlertDialog(onDismissRequest = { deleting = null },
            text = { Text(stringResource(R.string.weather_remove_confirm, city.city.name.localized())) },
            confirmButton = {
                TextButton(onClick = { action(WeatherAction.Remove(city.id)); deleting = null },
                    modifier = Modifier.testTag("confirm_remove")) {
                    Text(stringResource(R.string.weather_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.weather_cancel)) }
            },
        )
    }
}

/** 区分常用地点、输入不足、检索中、空结果和网络失败。 */
@Composable
private fun Places(search: SearchState, select: (City) -> Unit) {
    when {
        search.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
        search.failed -> Text(stringResource(R.string.weather_places_error))
        search.query.isBlank() -> Text(stringResource(R.string.weather_popular), color = Color(0xFF88CEFF))
        search.query.trim().length < 2 -> Text(stringResource(R.string.weather_short))
        search.cities.isEmpty() -> Text(stringResource(R.string.weather_none))
    }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = LocalDockInset.current + 10.dp)) {
        items(search.cities) { city ->
            Row(Modifier.fillMaxWidth().testTag("city_${city.name.en}").clickable { select(city) }
                .padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(city.name.localized(), style = MaterialTheme.typography.titleMedium)
                    if (city.region.isNotBlank()) Text(city.region, style = MaterialTheme.typography.bodySmall)
                }
                Glyph(Symbol.ADD, stringResource(R.string.weather_add), Color(0xFF88CEFF))
            }
        }
    }
}

/** 城市卡片以该城市的实况决定背景，显示独立的温度、天气和当地更新时间。 */
@Composable
private fun CityCard(item: WeatherLocation, fahrenheit: Boolean, loading: Boolean, edit: Boolean, select: () -> Unit) {
    val data = item.forecast
    val day = data?.daylight ?: true
    val sky = data?.let { sky(it.code, day) } ?: Sky.UNKNOWN
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(enabled = !edit, onClick = select)
        .testTag("saved_${item.city.name.en}")) {
        Atmosphere(WeatherScene(sky, day), Modifier.matchParentSize())
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.city.name.localized(), fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (item.selected) Glyph(Symbol.DONE)
                    }
                    if (data != null) Text(stringResource(R.string.weather_time, data.asOf.takeLast(5)), fontSize = 13.sp)
                }
                Text(data?.temperature?.degrees(fahrenheit) ?: "—", fontSize = 48.sp, fontWeight = FontWeight.Light)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(when {
                    data != null -> sky.label
                    loading -> R.string.weather_progress
                    else -> R.string.weather_empty
                }), Modifier.weight(1f))
                if (data != null) Text(stringResource(R.string.weather_high_low,
                    data.days.first().high.degrees(fahrenheit), data.days.first().low.degrees(fahrenheit)), fontSize = 14.sp)
            }
        }
    }
}
