package com.jldaii.akstory.data

import android.text.Html
import com.jldaii.akstory.core.database.ArticleRow
import com.jldaii.akstory.core.database.ContentDao
import com.jldaii.akstory.core.model.Article
import com.jldaii.akstory.domain.ArticleRepository
import com.jldaii.akstory.domain.ArticleCursor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.http.GET
import retrofit2.http.Path

/** 玩 Android 无需登录的首页文章接口。 */
internal interface ArticlesApi {
    /** 根据从零开始的页码获取公开列表。 */
    @GET("article/list/{page}/json")
    suspend fun articles(@Path("page") page: Int): ArticleResponse
}

/**
 * 玩 Android 业务响应。
 * @property errorCode 业务成功为零。
 * @property data 请求出错时可能为空。
 */
@Serializable
internal data class ArticleResponse(
    val errorCode: Int,
    val data: ArticlePage? = null,
)

/**
 * 一页文章及后续加载标志。
 * @property over 是否已经到达最后一页。
 * @property datas 按平台推荐顺序排列的文章。
 */
@Serializable
internal data class ArticlePage(
    val over: Boolean,
    val datas: List<ArticleItem>,
)

/**
 * 仅反序列化列表使用的原文字段。
 * @property id 服务端唯一编号。
 * @property title 含少量 HTML 实体的原始标题。
 * @property link 平台提供的文章地址。
 * @property publishTime 发布时间戳，毫秒。
 * @property author 原作者名称。
 * @property shareUser 作者为空时展示的分享者。
 * @property chapterName 文章所属栏目。
 */
@Serializable
internal data class ArticleItem(
    val id: Long,
    val title: String,
    val link: String,
    val publishTime: Long,
    val author: String? = null,
    val shareUser: String? = null,
    val chapterName: String? = null,
)

/**
 * 只从公开接口读取数据，收藏不回传到第三方。
 * @property dao 本地阅读列表。
 * @property api 玩 Android 首页服务。
 */
internal class ArticleStore(private val dao: ContentDao, private val api: ArticlesApi) : ArticleRepository {
    /** 将持久化行映射为不含存储细节的文章。 */
    override fun observe(savedOnly: Boolean) = dao.articles(savedOnly).map { rows ->
        rows.map { Article(it.id, it.title, it.author, it.section, it.url, it.publishedAt, it.saved) }
    }

    /** 在后台清理 HTML 并过滤非 HTTP 地址，空响应不清除本地内容。 */
    override suspend fun fetch(page: Int): ArticleCursor? = withContext(Dispatchers.IO) {
        val response = api.articles(page)
        check(response.errorCode == 0)
        val data = checkNotNull(response.data)
        val rows = data.datas.mapIndexedNotNull { index, item ->
            val url = item.link.toHttpUrlOrNull() ?: return@mapIndexedNotNull null
            val title = Html.fromHtml(item.title, Html.FROM_HTML_MODE_COMPACT).toString().trim()
            if (title.isEmpty()) return@mapIndexedNotNull null
            ArticleRow(item.id, title, item.author?.takeIf { it.isNotBlank() } ?: item.shareUser.orEmpty(),
                item.chapterName.orEmpty(), url.toString(), item.publishTime, page * 1000 + index)
        }
        if (rows.isEmpty() && page > 0 && data.over) return@withContext null
        dao.merge(rows, firstPage = page == 0)
        if (data.over) null else ArticleCursor(page + 1, rows.last().id)
    }

    /** 本地切换阅读收藏，无需网络。 */
    override suspend fun toggleSaved(id: Long) = dao.toggleArticle(id)
}
