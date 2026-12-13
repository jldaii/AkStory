package com.jldaii.akstory.core.database

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** 在独立测试数据库中验证书架、位置与书签之间的关联。 */
@RunWith(AndroidJUnit4::class)
class BookDaoTest {
    /** 按已发布的第 2 版结构准备旧书和同段的两枚书签，走应用实际使用的数据库升级入口。 */
    @Test fun existingShelfUpgradesWithoutLosingProgress() = runTest {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(app.cacheDir, "upgrade-" + UUID.randomUUID())
        check(directory.mkdir())
        val context = object : ContextWrapper(app) {
            /** 隔离测试文件，即使在已有书架的设备运行也不会访问真实书架。 */
            override fun getNoBackupFilesDir(): File = directory
        }
        try {
            SQLiteDatabase.openOrCreateDatabase(File(directory, "reader.db"), null).use { previous ->
                previous.execSQL("""
                    CREATE TABLE books (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL,
                        format TEXT NOT NULL, parts INTEGER NOT NULL, cover TEXT, recent INTEGER NOT NULL,
                        anchor INTEGER NOT NULL, pixels INTEGER NOT NULL, percent INTEGER NOT NULL)
                """.trimIndent())
                previous.execSQL("""
                    CREATE TABLE marks (book TEXT NOT NULL, anchor INTEGER NOT NULL, pixels INTEGER NOT NULL,
                        percent INTEGER NOT NULL, excerpt TEXT NOT NULL, PRIMARY KEY(book, anchor, pixels),
                        FOREIGN KEY(book) REFERENCES books(id) ON DELETE CASCADE)
                """.trimIndent())
                previous.execSQL("INSERT INTO books VALUES ('old', 'Title', '', 'TXT', 10, NULL, 50, 3, -17, 31)")
                previous.execSQL("INSERT INTO marks VALUES ('old', 3, 0, 30, 'A'), ('old', 3, -17, 31, 'B')")
                previous.version = 2
            }
            val upgraded = BookDatabase.open(context)
            try {
                val dao = upgraded.books()
                val original = BookRow("old", "Title", "", "TXT", 10, null, 50, 3, -17, 31)
                assertEquals(original, dao.find("old"))
                val id = dao.createFolder("Kept", listOf("old"))
                assertEquals(original.copy(folderId = id), dao.find("old"))
                dao.dissolveFolder(id)
                assertEquals(original, dao.find("old"))
                assertEquals(listOf("A", "B"), dao.marks("old").first().map { it.excerpt })
            } finally {
                upgraded.close()
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    /** 整夹导入会合并同名分组，移动、重命名和解散均不重排书籍或删除书签。 */
    @Test fun organizingBooksPreservesPositionsAndMarks() = runTest {
        val db = Room.inMemoryDatabaseBuilder<BookDatabase>(ApplicationProvider.getApplicationContext<Context>()).build()
        try {
            val dao = db.books()
            val book = BookRow("a", "A", "", "TXT", 100, null, 123, 40, -14, 41)
            val mark = MarkRow("a", 40, -14, 41, "Line")
            val incoming = dao.insertInFolder(book, "Library")
            dao.save(mark)
            assertEquals(incoming, dao.insertInFolder(book.copy(id = "b"), "library"))
            assertEquals(1, dao.folders().first().size)
            val target = dao.createFolder("Favorites", listOf("a"))
            assertEquals(book.copy(folderId = target), dao.find("a"))
            assertEquals(incoming, dao.find("b")?.folderId)
            dao.renameFolder(target, "Favorites 2")
            assertEquals(target, dao.folderId("Favorites 2"))
            dao.moveBooks(listOf("a"), null)
            assertEquals(book, dao.find("a"))
            dao.moveBooks(listOf("a", "b"), target)
            assertTrue(dao.shelf().first().all { it.folderId == target })
            dao.dissolveFolder(target)
            assertTrue(dao.shelf().first().all { it.folderId == null })
            assertEquals(book, dao.find("a"))
            assertEquals(mark, dao.marks("a").first().single())
            assertEquals("Library", dao.folders().first().single().name)
        } finally {
            db.close()
        }
    }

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
