package com.jldaii.akstory.core.database

import android.content.Context
import androidx.room3.*
import androidx.room3.migration.Migration
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * 空文件夹也能单独存在，同名目录再次导入时复用原分组。
 * @property name 显示名称，索引忽略英文字母大小写。
 * @property id 自增编号，删除后不复用。
 */
@Entity(tableName = "book_folders", indices = [Index(value = ["name"], unique = true)])
data class BookFolderRow(
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

/**
 * 书架中每个文件只登记一次，正文与插图单独存储。
 * @property id 原始内容的 SHA-256。
 * @property title 书名。
 * @property author 作者。
 * @property format 格式名称。
 * @property parts 分段数或总页数。
 * @property cover 本地封面的相对路径。
 * @property recent 最近一次打开或导入的毫秒时间戳。
 * @property anchor 首个可见内容块的序号。
 * @property pixels 滚动像素数或取负的页首字符偏移。
 * @property percent 阅读百分比。
 * @property folderId 逻辑文件夹的外键，删除文件夹时置空，保留图书和书签。
 */
@Entity(tableName = "books", indices = [Index("folderId")], foreignKeys = [
    ForeignKey(entity = BookFolderRow::class, parentColumns = ["id"], childColumns = ["folderId"],
        onDelete = ForeignKey.SET_NULL)
])
data class BookRow(
    @PrimaryKey val id: String, val title: String, val author: String, val format: String,
    val parts: Int, val cover: String?, val recent: Long, val anchor: Int = 0,
    val pixels: Int = 0, val percent: Int = 0, val folderId: Long? = null,
)

/**
 * 图书移除时由数据库一并清理其书签。
 * @property book 图书指纹。
 * @property anchor 内容编号。
 * @property pixels 滚动像素数或取负的页首字符偏移。
 * @property percent 添加时的阅读百分比。
 * @property excerpt 正文摘要。
 */
@Entity(tableName = "marks", primaryKeys = ["book", "anchor", "pixels"], foreignKeys = [
    ForeignKey(entity = BookRow::class, parentColumns = ["id"], childColumns = ["book"],
        onDelete = ForeignKey.CASCADE)
])
data class MarkRow(val book: String, val anchor: Int, val pixels: Int, val percent: Int, val excerpt: String)

/** 书架与书签写入只更新各自拥有的列。 */
@Dao
interface BookDao {
    /** 最近阅读的图书排在最前面。 */
    @Query("SELECT * FROM books ORDER BY recent DESC, title")
    fun shelf(): Flow<List<BookRow>>

    /** 观察全部文件夹，空文件夹不会因最后一本书移出而消失。 */
    @Query("SELECT * FROM book_folders ORDER BY name, id")
    fun folders(): Flow<List<BookFolderRow>>

    /** 同名目录在重复导入时沿用原编号。 */
    @Query("SELECT id FROM book_folders WHERE name = :name")
    suspend fun folderId(name: String): Long?

    /** 名称冲突时拒绝写入，避免覆盖同名分组。 */
    @Insert
    suspend fun addFolder(folder: BookFolderRow): Long

    /** 修改名称，无需重写文件路径或图书编号。 */
    @Query("UPDATE book_folders SET name=:name WHERE id=:id")
    suspend fun renameFolder(id: Long, name: String)

    /** 由外键将原文件夹里的图书移回根目录。 */
    @Query("DELETE FROM book_folders WHERE id=:id")
    suspend fun dissolveFolder(id: Long)

    /** 只更新归类，避免覆盖同期写入的阅读进度。 */
    @Query("UPDATE books SET folderId=:folderId WHERE id IN (:ids)")
    suspend fun assign(ids: List<String>, folderId: Long?)

    /** 大书架分批绑定参数，所有批次在同一事务中完成。 */
    @Transaction
    suspend fun moveBooks(ids: List<String>, folderId: Long?) {
        ids.chunked(500).forEach { assign(it, folderId) }
    }

    /** 新建和归类作为一次操作提交，新建失败时图书留在原位。 */
    @Transaction
    suspend fun createFolder(name: String, ids: List<String>): Long {
        val id = addFolder(BookFolderRow(name))
        moveBooks(ids, id)
        return id
    }

    /** 第一份有效的新书入库时才按目录名建组，空目录和全部失败的导入不会遗留空文件夹。 */
    @Transaction
    suspend fun insertInFolder(row: BookRow, name: String): Long {
        val id = folderId(name) ?: addFolder(BookFolderRow(name))
        insert(row.copy(folderId = id))
        return id
    }

    /** 通过内容指纹检查重复导入和恢复位置。 */
    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun find(id: String): BookRow?

    /** 只在文件准备完成后登记。 */
    @Insert
    suspend fun insert(row: BookRow)

    /** 记录阅读进度并更新最近访问顺序。 */
    @Query("UPDATE books SET anchor=:anchor, pixels=:pixels, percent=:percent, recent=:now WHERE id=:id")
    suspend fun move(id: String, anchor: Int, pixels: Int, percent: Int, now: Long)

    /** 移除图书与关联书签。 */
    @Query("DELETE FROM books WHERE id=:id")
    suspend fun remove(id: String)

    /** 书签按位置排序。 */
    @Query("SELECT * FROM marks WHERE book=:id ORDER BY anchor, ABS(pixels)")
    fun marks(id: String): Flow<List<MarkRow>>

    /** 更新当前书签，避免在同一页重复添加。 */
    @Upsert
    suspend fun save(row: MarkRow)

    /** 精确删除对应图书的指定书签。 */
    @Query("DELETE FROM marks WHERE book=:id AND anchor=:anchor AND pixels=:pixels")
    suspend fun unmark(id: String, anchor: Int, pixels: Int)
}

/** 本地书籍与索引共用不参与系统备份的目录，避免恢复后只剩失效的书目。 */
@Database(entities = [BookRow::class, MarkRow::class, BookFolderRow::class], version = 3, exportSchema = true)
abstract class BookDatabase : RoomDatabase() {
    /** 本地书籍持久化入口。 */
    abstract fun books(): BookDao

    companion object {
        /** 兼容只支持滚动的书架，保留旧书签并允许同一长段在不同页分别添加书签。 */
        private val pageBookmarks = Migration(1, 2) { db ->
            db.execSQL("""
                CREATE TABLE marks_paged (
                    book TEXT NOT NULL, anchor INTEGER NOT NULL, pixels INTEGER NOT NULL,
                    percent INTEGER NOT NULL, excerpt TEXT NOT NULL,
                    PRIMARY KEY(book, anchor, pixels),
                    FOREIGN KEY(book) REFERENCES books(id) ON DELETE CASCADE
                )
            """.trimIndent())
            db.execSQL("INSERT INTO marks_paged SELECT book, anchor, pixels, percent, excerpt FROM marks")
            db.execSQL("DROP TABLE marks")
            db.execSQL("ALTER TABLE marks_paged RENAME TO marks")
        }

        /** 原有图书的归类默认为空，直接增加可空外键，保留所有进度和多页书签。 */
        private val bookFolders = Migration(2, 3) { db ->
            db.execSQL("CREATE TABLE book_folders (name TEXT COLLATE NOCASE NOT NULL, id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)")
            db.execSQL("CREATE UNIQUE INDEX index_book_folders_name ON book_folders(name)")
            db.execSQL("ALTER TABLE books ADD COLUMN folderId INTEGER REFERENCES book_folders(id) ON DELETE SET NULL")
            db.execSQL("CREATE INDEX index_books_folderId ON books(folderId)")
        }

        /** 独立于天气与文章缓存，避免已有用户升级时迁移无关业务。 */
        fun open(context: Context): BookDatabase = Room.databaseBuilder<BookDatabase>(
            context.applicationContext, File(context.noBackupFilesDir, "reader.db").absolutePath,
        ).addMigrations(pageBookmarks, bookFolders).build()
    }
}
