package com.jldaii.akstory.core.database

import androidx.paging.PagingSource
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogDaoTest {
    /** 验证更新保留收藏、中英文标题可搜索以及特殊符号按字面匹配。 */
    @Test
    fun refreshPreservesLocalSavesAndSearchIsBilingual() = runTest {
        val db = Room.inMemoryDatabaseBuilder<CatalogDatabase>(
            ApplicationProvider.getApplicationContext<android.content.Context>()
        ).build()
        try {
            val dao = db.catalog()
            val row = DemoRow("POINT", 1, "Moving point", "移动圆点", "Diagonal", "沿线移动", null)
            dao.replaceCatalog(listOf(row), UpdateRow(1, "LOCAL"))
            dao.toggleSaved(row.id)
            dao.replaceCatalog(listOf(row.copy(titleEn = "Point")), UpdateRow(2, "UPDATED"))
            assertEquals(Counts(1, 1), dao.counts().first())
            assertEquals(listOf("UPDATED", "LOCAL"), dao.events().first().map { it.outcome })
            for (term in listOf("pOint", "圆点", "diAGONal", "沿线", "%")) {
                val page = dao.pages(term, true).load(PagingSource.LoadParams.Refresh(null, 3, false))
                assertTrue(page is PagingSource.LoadResult.Page)
                assertEquals(if (term == "%") 0 else 1, (page as PagingSource.LoadResult.Page).data.size)
            }
        } finally {
            db.close()
        }
    }
}
