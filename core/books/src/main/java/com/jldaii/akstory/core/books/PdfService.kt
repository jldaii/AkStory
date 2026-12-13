package com.jldaii.akstory.core.books

import android.app.Service
import android.content.*
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.graphics.pdf.PdfRenderer
import android.os.IBinder
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/** PDF 仅在独立的低权限进程打开，使用只读文件描述符，不接收路径。 */
class PdfService : Service() {
    /** 每次请求独享一个渲染器，完成后立刻释放页、渲染器与描述符。 */
    private val binder = object : IPdfBook.Stub() {
        /** 读取页数，密码保护由系统渲染器报告。 */
        override fun count(source: ParcelFileDescriptor): Int =
            source.use { PdfRenderer(it).use { pdf -> pdf.pageCount } }

        /** 提取内嵌文字层，避免将整本 PDF 通过 Binder 传递。 */
        override fun text(source: ParcelFileDescriptor, index: Int): String =
            source.use { PdfRenderer(it).use { pdf ->
                pdf.openPage(index).use { page ->
                    if (Build.VERSION.SDK_INT >= 35) page.textContents.joinToString("\n") { it.text }.take(180000)
                    else ""
                }
            } }

        /** 同时限制长边与像素总数，按页面原始坐标映射匹配高亮。 */
        override fun render(source: ParcelFileDescriptor, index: Int, width: Int, query: String): Bitmap =
            source.use { PdfRenderer(it).use { pdf ->
                pdf.openPage(index).use { page ->
                    val scale = min(width.coerceIn(300, 1800).toDouble() / page.width, 2600.0 / page.height)
                    val bitmap = Bitmap.createBitmap((page.width * scale).roundToInt().coerceAtLeast(1),
                        (page.height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    if (Build.VERSION.SDK_INT >= 35 && query.isNotBlank()) {
                        val canvas = Canvas(bitmap)
                        canvas.scale(bitmap.width.toFloat() / page.width, bitmap.height.toFloat() / page.height)
                        val paint = Paint().apply { color = 0x66FFB400 }
                        page.searchText(query).forEach { match -> match.bounds.forEach { canvas.drawRect(it, paint) } }
                    }
                    bitmap
                }
            } }
    }

    /** 只允许应用内显式绑定。 */
    override fun onBind(intent: Intent): IBinder = binder
}

/** 复用连续翻页和检索的连接，空闲后释放隔离进程。 */
class PdfClient(context: Context) {
    /** 使用应用级上下文，避免屏幕旋转后泄露 Activity。 */
    private val app = context.applicationContext

    /** 一次连接只对应一个代理，进程退出后重新绑定。 */
    private class Link : ServiceConnection {
        /** 主线程收到连接回调后唤醒工作线程。 */
        val pending = CompletableDeferred<IPdfBook>()

        /** 接收代理，不在主线程读取文件。 */
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            pending.complete(IPdfBook.Stub.asInterface(service))
        }

        /** 服务提前退出时结束等待。 */
        override fun onServiceDisconnected(name: ComponentName) {
            pending.completeExceptionally(java.io.IOException())
        }
    }

    /** 限制单个渲染进程的并发内存。 */
    private val lock = Mutex()
    /** 应用级后台任务只负责延时断开连接。 */
    private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** 当前连接，受 lock 保护。 */
    private var link: Link? = null
    /** 下一个翻页请求会取消之前的释放任务。 */
    private var idle: Job? = null

    /** 使代理与系统绑定同时失效。 */
    private fun disconnect() {
        link?.let { app.unbindService(it) }
        link = null
    }

    /** 每个调用仅暴露一个短生命周期的只读描述符。 */
    private suspend fun <T> call(file: File, action: (IPdfBook, ParcelFileDescriptor) -> T): T =
        withContext(Dispatchers.IO) { lock.withLock {
            idle?.cancel()
            val connection = link ?: Link().also {
                check(app.bindService(Intent(app, PdfService::class.java), it, Context.BIND_AUTO_CREATE))
                link = it
            }
            try {
                val service = withTimeoutOrNull(12_000) { connection.pending.await() } ?: error("PDF service unavailable")
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { action(service, it) }
            } catch (failure: Exception) {
                disconnect()
                throw failure
            } finally {
                idle = cleanup.launch {
                    delay(15_000)
                    lock.withLock { ensureActive(); disconnect() }
                }
            }
        } }

    /** 导入时检查页数，避免空文档进入书架。 */
    suspend fun count(file: File) = call(file) { service, fd -> service.count(fd) }

    /** 读取单页文字层，供本地检索。 */
    suspend fun text(file: File, index: Int): String = call(file) { service, fd -> service.text(fd, index) }

    /** 压缩页面后交给纯 Kotlin 仓库接口，不把平台位图保留在 ViewModel 内。 */
    suspend fun page(file: File, index: Int, width: Int, query: String) = call(file) { service, fd ->
        val bitmap = service.render(fd, index, width, query)
        try {
            val output = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 94, output))
            output.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }
}
