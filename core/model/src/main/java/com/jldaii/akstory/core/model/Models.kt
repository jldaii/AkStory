package com.jldaii.akstory.core.model

/** 与安装包目录、远程覆盖项、收藏主键以及可恢复路由保持一致的演示编号。 */
enum class DemoId { FLIP, ZOOM, POINT, PROVINCE, GRID, LABEL, GAUGE, PIE, BLEND, SLIDE }

/**
 * 一条业务数据同时携带两种语言的显示文本。
 * @property en 英文文本，未支持的语言使用此值。
 * @property zh 中文文本，适用于中文系统及应用语言。
 */
data class LocalizedText(
    val en: String,
    val zh: String,
) {
    /** 按 ISO 语言代码选择文本，区域或文字系统由系统资源配置处理。 */
    fun resolve(language: String) = if (language == "zh") zh else en
}

/**
 * 实验室展示的单项演示。
 * @property id 用户收藏和导航使用的固定标识。
 * @property title 用于卡片和详情页的双语标题。
 * @property description 解释交互方式或绘制原理的说明。
 * @property coverUrl 可选远程封面，缺失时使用内置矢量图。
 * @property saved 当前用户是否已收藏。
 */
data class Demo(
    val id: DemoId,
    val title: LocalizedText,
    val description: LocalizedText,
    val coverUrl: String?,
    val saved: Boolean,
)

/** 主题偏好，依次为跟随系统、正常和暗黑。 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 目录更新结果，区分内置加载、联网成功、网络不可用和内容无效。 */
enum class SyncOutcome { LOCAL, UPDATED, OFFLINE, INVALID }

/**
 * 实验室更新历史中的单次记录。
 * @property id 数据库生成的稳定键。
 * @property timeMillis 操作结束的 Unix 毫秒时间。
 * @property outcome 用于生成对应语言说明的结果码。
 */
data class SyncEvent(
    val id: Long,
    val timeMillis: Long,
    val outcome: SyncOutcome,
)

/**
 * 同一数据库快照中的统计值。
 * @property total 实验室中的演示总数。
 * @property saved 其中已收藏的演示数量。
 */
data class LibraryStats(
    val total: Int,
    val saved: Int,
)
