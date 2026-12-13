package com.jldaii.akstory.feature.dashboard

import android.content.res.ColorStateList
import android.graphics.PointF
import android.widget.ImageView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.custom.animator.PointFEvaluator
import com.custom.views.*
import androidx.compose.ui.viewinterop.AndroidViewBinding
import androidx.core.widget.doAfterTextChanged
import com.jldaii.akstory.feature.dashboard.databinding.DemoLabelBinding
import com.jldaii.akstory.core.architecture.StateViewModel
import com.jldaii.akstory.core.designsystem.*
import com.jldaii.akstory.core.model.Demo
import com.jldaii.akstory.core.model.DemoId
import com.jldaii.akstory.domain.CatalogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import javax.inject.Inject

/** @property repository 详情与图鉴共用的收藏和演示说明。 */
@HiltViewModel
class DemoViewModel @Inject constructor(
    private val repository: CatalogRepository,
) : StateViewModel<Demo?, DemoId>() {
    /** 目的地传入的稳定编号，不持有 Activity 或 View。 */
    private val selected = MutableStateFlow<DemoId?>(null)

    /** 查询当前演示，收藏变化后自动更新标题栏。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    override val uiState = selected.filterNotNull().flatMapLatest(repository::observe).asState(null)

    /** 绑定新目的地，取消上一条记录的订阅。 */
    override fun onAction(action: DemoId) { selected.value = action }

    /** 只对已加载的演示执行原子收藏操作。 */
    fun toggle() {
        val id = uiState.value?.id ?: return
        write { repository.toggleSaved(id) }
    }
}

/** 单项演示详情，使用 AndroidView 承载原有自绘组件。 */
@Composable
fun DemoRoute(id: DemoId, back: () -> Unit, model: DemoViewModel = hiltViewModel()) {
    LaunchedEffect(id) { model.onAction(id) }
    val item by model.uiState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(item?.title?.localized() ?: stringResource(R.string.lab_details), back) {
            item?.let { SaveButton(it.saved, model::toggle) }
        }
        item?.let {
            Text(it.description.localized(), Modifier.padding(horizontal = 22.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Preview(id)
    }
    WriteError(model.writeFailed, model::dismissFailure)
}

/** 将翻页、位移和圆点放在同一时间轴交互中，方便切换和逐帧查看。 */
@Composable
fun MotionRoute(back: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf(DemoId.FLIP) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle(stringResource(R.string.lab_title), back)
        Text(stringResource(R.string.lab_intro), Modifier.padding(horizontal = 22.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(DemoId.FLIP to R.string.lab_fold, DemoId.SLIDE to R.string.lab_move,
                DemoId.POINT to R.string.lab_point).forEach { (id, label) ->
                FilterChip(selected == id, { selected = id }, { Text(stringResource(label)) })
            }
        }
        key(selected) { Preview(selected) }
    }
}

/** 动画离开页面即取消；拖动时暂停播放，避免动画与手势同时修改进度。 */
@Composable
private fun Preview(id: DemoId) {
    val animated = id in listOf(DemoId.FLIP, DemoId.POINT, DemoId.SLIDE, DemoId.PROVINCE)
    val slider = rememberSliderState()
    var playing by rememberSaveable(id) { mutableStateOf(animated) }
    LaunchedEffect(playing, id) {
        if (!playing) return@LaunchedEffect
        val duration = if (id == DemoId.PROVINCE) 12_000 else 3_000
        animate(slider.value, 1f, animationSpec = tween((duration * (1 - slider.value)).toInt(), easing = LinearEasing)) {
            value, _ -> slider.value = value
        }
        playing = false
    }
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Box(Modifier.fillMaxWidth().height(328.dp).clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface).testTag("preview_$id"), contentAlignment = Alignment.Center) {
            Drawing(id, slider.value)
        }
        if (animated) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lab_timeline), Modifier.weight(1f))
                FilledTonalButton(onClick = {
                    if (!playing) slider.value = 0f
                    playing = !playing
                }) { Text(stringResource(if (playing) R.string.lab_pause else R.string.lab_play)) }
            }
            Slider(slider, onValueChange = { playing = false; slider.value = it })
        }
    }
}

/** 将原始位移关键帧按分段线性插值映射到可用宽度。 */
internal fun slideFraction(t: Float): Float = when {
    t <= .2f -> t * 2
    t <= .8f -> .4f + (t - .2f) / 3
    else -> .6f + (t - .8f) * 2
}

/** 创建一次原生 View，进度改变时只更新对应属性。每个演示使用独立的构图尺寸。 */
@Composable
private fun Drawing(id: DemoId, t: Float) {
    val frame = Modifier.fillMaxSize()
    val ink = MaterialTheme.colorScheme.onSurface.toArgb()
    when (id) {
        DemoId.FLIP -> AndroidView({ CameraPageTurningAnmView(it, null) }, frame) {
            it.bottomFlip = 30 + 30 * (3 * t).coerceIn(0f, 1f)
            it.flipRotation = 270 * (3 * t - 1).coerceIn(0f, 1f)
            it.topFlip = -60 * (3 * t - 2).coerceIn(0f, 1f)
        }
        DemoId.ZOOM -> AndroidView({ ScalableImageView(it, null) }, frame)
        DemoId.POINT -> {
            val evaluator = remember { PointFEvaluator() }
            BoxWithConstraints(frame) {
                val start = PointF(constraints.maxWidth * .15f, constraints.maxHeight * .15f)
                val end = PointF(constraints.maxWidth * .85f, constraints.maxHeight * .85f)
                AndroidView({ PointFView(it, null) }, frame) {
                    it.drawingColor = ink
                    it.point = evaluator.evaluate(t, start, end)
                }
            }
        }
        DemoId.PROVINCE -> AndroidView({ ProvinceView(it, null) }, frame) {
            it.drawingColor = ink
            it.seek(t)
        }
        DemoId.GRID -> AndroidView({ DrawableView(it, null) }, frame)
        DemoId.GAUGE -> AndroidView({ DashboardView(it, null) }, frame) { it.drawingColor = ink }
        DemoId.PIE -> AndroidView({ PieView(it, null) }, frame)
        DemoId.BLEND -> AndroidView({ XfermodeView(it, null) }, frame)
        DemoId.LABEL -> FloatingLabel()
        DemoId.SLIDE -> BoxWithConstraints(frame, contentAlignment = Alignment.CenterStart) {
            val offset = (maxWidth - 116.dp) * slideFraction(t)
            AndroidView({ context ->
                ImageView(context).apply { setImageResource(com.custom.views.R.drawable.avatar_rengwuxian) }
            }, Modifier.offset(x = offset).size(116.dp))
        }
    }
}

/** Compose 保存输入内容，XML 创建输入框；监听器仅在创建时注册，主题变化只刷新颜色。 */
@Composable
private fun FloatingLabel() {
    var value by rememberSaveable { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    AndroidViewBinding(
        factory = { inflater, parent, attach ->
            DemoLabelBinding.inflate(inflater, parent, attach).apply {
                root.setText(value)
                root.doAfterTextChanged { value = it?.toString().orEmpty() }
            }
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
    ) {
        root.setTextColor(colors.onSurface.toArgb())
        root.setHintTextColor(colors.onSurfaceVariant.toArgb())
        root.backgroundTintList = ColorStateList.valueOf(colors.primary.toArgb())
        root.highlightColor = colors.primary.copy(alpha = .28f).toArgb()
        root.paintLabel.color = colors.primary.toArgb()
        root.invalidate()
    }
}
