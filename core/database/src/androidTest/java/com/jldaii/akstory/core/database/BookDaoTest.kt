package com.jldaii.akstory.core.database

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** 在独立内存数据库中验证书架、位置与书签之间的关联。 */
@RunWith(AndroidJUnit4::class)
class BookDaoTest {
    /** 同一长段的多页书签不互相覆盖，删除书籍仅清除该书书签。 */
    @Test fun positionsAndBookmarksBelongToOneBook() = runTest {
        val db = Room.inMemoryDatabaseBuilder<BookDatabase>(ApplicationProvider.getApplicationContext<Context>()).build()
        try {
            val dao = db.books()
            val first = BookRow("first", "One", "", "TXT", 10, null, 1)
            dao.insert(first)
            dao.insert(first.copy(id = "second", title = "Two", recent = 2))
            val mark = MarkRow("first", 2, -15, 20, "abc")
            dao.save(mark)
            dao.save(mark.copy(pixels = -124))
            dao.save(mark.copy(book = "second"))
            dao.move("first", 2, -124, 23, 3)
            assertEquals(23, dao.shelf().first().first().percent)
            assertEquals(listOf(-15, -124), dao.marks("first").first().map { it.pixels })
            dao.unmark("first", 2, -15)
            assertEquals(-124, dao.marks("first").first().single().pixels)
            dao.remove("first")
            assertTrue(dao.marks("first").first().isEmpty())
            assertEquals(1, dao.marks("second").first().size)
        } finally {
            db.close()
        }
    }
}
