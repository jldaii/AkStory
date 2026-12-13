package com.jldaii.akstory.data

import com.jldaii.akstory.core.database.DemoRow
import com.jldaii.akstory.core.model.DemoId
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.http.GET

/**
 * 本地资源与远端使用同一协议，收藏只在本地保存。
 * @property id 对应应用已实现的演示编号。
 * @property titleEn 英文短标题。
 * @property titleZh 简体中文短标题。
 * @property descriptionEn 英文演示说明。
 * @property descriptionZh 简体中文演示说明。
 * @property coverUrl 可选的 HTTPS 封面，缺省时使用内置插画。
 */
@Serializable
internal data class CatalogItem(
    val id: String,
    val titleEn: String,
    val titleZh: String,
    val descriptionEn: String,
    val descriptionZh: String,
    val coverUrl: String? = null,
)

/** 服务端只提供已有演示的文案和封面。 */
internal interface CatalogApi {
    /** 读取覆盖项，允许服务端只维护部分演示。 */
    @GET("catalog.json")
    suspend fun load(): List<CatalogItem>
}

/** 校验整个批次后再合并，未知编号、重复项或无效地址均使该批次失效。 */
internal fun List<CatalogItem>.withOverrides(overrides: List<CatalogItem>?): List<DemoRow> {
    require(map { it.id }.toSet() == DemoId.entries.map { it.name }.toSet() && size == DemoId.entries.size)
    val changes = overrides.orEmpty().associateBy { it.id }
    if (overrides != null) {
        require(overrides.isNotEmpty() && changes.size == overrides.size)
        require(changes.keys.all { id -> any { it.id == id } })
    }
    return mapIndexed { index, original ->
        val item = changes[original.id] ?: original
        with(item) {
            require(listOf(titleEn, titleZh).all { it.isNotBlank() && it.length <= 80 })
            require(listOf(descriptionEn, descriptionZh).all { it.isNotBlank() && it.length <= 1000 })
            require(coverUrl == null || coverUrl.toHttpUrlOrNull()?.isHttps == true)
            DemoRow(id, index, titleEn, titleZh, descriptionEn, descriptionZh, coverUrl)
        }
    }
}
