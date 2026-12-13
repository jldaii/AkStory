package com.jldaii.akstory.core.model

/**
 * 书架单项，位置使用导入时确定的内容块编号，调整版式后仍能找到同一段。
 * @property id 文件内容的 SHA-256 指纹。
 * @property title 书内标题，缺失时回退到文件名。
 * @property author 作者信息，可为空。
 * @property format 导入时识别的格式。
 * @property count 总段落块数，固定版面则为总页数。
 * @property index 当前段落或页码，从零开始。
 * @property offset 滚动模式为已滚过的像素，分页模式以负数记录段内字符位置。
 * @property cover 本地封面路径，没有内嵌图片时为空。
 * @property progress 书架上显示的阅读百分比。
 * @property folderId 所在书架文件夹，未归类时为空。
 */
data class Book(
    val id: String, val title: String, val author: String, val format: String, val count: Int,
    val index: Int, val offset: Int, val cover: String?, val progress: Int, val folderId: Long? = null,
) {
    /** PDF 和漫画保持原图排版。 */
    val fixed: Boolean get() = format == "PDF" || format == "CBZ"
}

/**
 * 书架内的逻辑文件夹，独立于系统文件位置。
 * @property id 持久化编号，重命名时保持不变。
 * @property name 书架上的显示名称。
 */
data class BookFolder(val id: Long, val name: String)

/**
 * 单次目录导入的进度和最终结果，只有成功入库的图书计入新增数量。
 * @property name 所选目录的显示名称。
 * @property folderId 实际写入的书架文件夹，未新增图书时可为空。
 * @property added 新增的图书数。
 * @property duplicates 已有副本的文件数，保留原来的归类。
 * @property skipped 格式不支持的文件数。
 * @property failed 无法读取的目录或无法导入的图书数。
 * @property failures 前几个失败项的显示名称，便于用户排查文件。
 */
data class FolderImport(
    val name: String, val folderId: Long? = null, val added: Int = 0, val duplicates: Int = 0,
    val skipped: Int = 0, val failed: Int = 0, val failures: List<String> = emptyList(),
)

/** 导入后只保留受支持的结构，不执行书内脚本或外部链接。 */
enum class PartKind { TEXT, HEADING, IMAGE, PDF, CONTINUATION }

/**
 * 连续阅读单元。
 * @property kind 正文、章节标题、私有图片或 PDF 页面。
 * @property value 正文、标题或本地图片地址，PDF 页使用空串。
 */
data class BookPart(val kind: PartKind, val value: String)

/**
 * 阅读位置快照。
 * @property index 锚定的内容编号。
 * @property offset 非负值为已滚过的像素，负值的绝对值为页首字符偏移。
 * @property percent 进度百分比，最后一屏记为 100。
 */
data class BookPosition(val index: Int, val offset: Int, val percent: Int)

/**
 * 书签保留短摘录和内容位置。
 * @property position 添加书签时的阅读位置。
 * @property excerpt 附近文字，图片页留空并由界面显示页码。
 */
data class Bookmark(val position: BookPosition, val excerpt: String)

/** 字体选项按名称持久化。 */
enum class BookFont { SYSTEM, SERIF, MONO, CUSTOM }

/** 内置纸张、插画及用户导入的背景。 */
enum class BookPaper { WHITE, CREAM, MINT, DARK, HILLS, COAST, STARS, PHOTO }

/** 仿真卷页、左右平移和连续滚动共用同一套书签。 */
enum class PageMode { CURL, SLIDE, SCROLL }

/**
 * 全部书籍共用的阅读偏好。
 * @property font 内置或用户字体。
 * @property size 正文字号，单位 sp。
 * @property spacing 行高相对字号的百分比。
 * @property margin 左右留白，单位 dp。
 * @property paper 当前纸张。
 * @property ink 自选 ARGB 前景色，为空时采用纸张配色。
 * @property fontFile 用户字体的私有副本路径。
 * @property photoFile 自选背景图的私有副本路径。
 * @property mode 选用的翻页交互，默认启用仿真卷页。
 */
data class ReaderStyle(
    val font: BookFont = BookFont.SYSTEM,
    val size: Int = 19,
    val spacing: Int = 165,
    val margin: Int = 22,
    val paper: BookPaper = BookPaper.CREAM,
    val ink: Int? = null,
    val fontFile: String? = null,
    val photoFile: String? = null,
    val mode: PageMode = PageMode.CURL,
)
