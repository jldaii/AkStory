package com.jldaii.akstory.core.database

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** 验证阅读与天气缓存的事务行为，测试退出后释放内存数据库。 */
@RunWith(AndroidJUnit4::class)
class ContentDaoTest {
    /** 刷新首页时历史收藏仍可查看，再次出现时同步新标题并保留标记。 */
    @Test
    fun savedArticlesStayLocalAcrossRefreshes() = runTest {
        val db = Room.inMemoryDatabaseBuilder<CatalogDatabase>(
            ApplicationProvider.getApplicationContext<Context>()
        ).build()
        try {
            val dao = db.content()
            val item = ArticleRow(1, "A", "B", "C", "https://example.org", 100, 0)
            dao.merge(listOf(item), true)
            dao.toggleArticle(1)
            dao.merge(listOf(item.copy(id = 2)), true)
            assertEquals(listOf(2L), dao.articles(false).first().map { it.id })
            assertEquals(listOf(1L), dao.articles(true).first().map { it.id })
            dao.merge(listOf(item.copy(title = "D", position = 20)), false)
            assertEquals("D", dao.articles(true).first().single().title)
            assertEquals(listOf(2L, 1L), dao.articles(false).first().map { it.id })
        } finally {
            db.close()
        }
    }

    /** 验证多城市去重、独立缓存、排序、删除和最后一项保护。 */
    @Test
    fun citiesAreIndependentAndLastCityIsProtected() = runTest {
        val db = Room.inMemoryDatabaseBuilder<CatalogDatabase>(
            ApplicationProvider.getApplicationContext<Context>()
        ).build()
        try {
            val dao = db.content()
            val first = WeatherRow("A", "甲", 1.0, 2.0, "one", 1)
            val second = WeatherRow("B", "乙", 3.0, 4.0, "two", 2)
            dao.seedCity(first)
            dao.addCity(second)
            dao.addCity(second)
            val (a, b) = dao.cities()
            assertEquals(listOf("one", "two"), dao.cities().map { it.payload })
            assertEquals(b.id, dao.cities().single { it.selected }.id)
            dao.moveCity(b.id, -1)
            dao.updateWeather(a.id, "changed", 3)
            assertEquals(listOf("two", "changed"), dao.cities().map { it.payload })
            dao.removeCity(b.id)
            dao.updateWeather(b.id, "stale", 4)
            dao.removeCity(a.id)
            assertEquals(a.id, dao.cities().single { it.selected }.id)
            assertEquals(1, dao.cities().size)
        } finally {
            db.close()
        }
    }
}
