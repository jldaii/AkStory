package com.jldaii.akstory.core.books

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile

/** Palm 数据库字段采用大端字节序。 */
private fun ByteArray.number(offset: Int, bytes: Int = 4): Int {
    require(offset >= 0 && offset <= size - bytes)
    var value = 0
    repeat(bytes) { value = (value shl 8) or (this[offset + it].toInt() and 255) }
    return value
}

/** 解码一条独立的 PalmDOC 记录，包括允许重叠的向前复制。 */
internal fun palmDoc(input: ByteArray): ByteArray {
    val out = ByteArray(65536)
    var cursor = 0
    var size = 0
    while (cursor < input.size) {
        val code = input[cursor++].toInt() and 255
        limit(size + 10 <= out.size)
        when (code) {
            in 1..8 -> repeat(code) { out[size++] = input[cursor++] }
            in 128..191 -> {
                val pair = ((code and 63) shl 8) or (input[cursor++].toInt() and 255)
                val distance = pair ushr 3
                require(distance in 1..size)
                repeat((pair and 7) + 3) {
                    out[size] = out[size - distance]
                    size++
                }
            }
            in 192..255 -> {
                out[size++] = 32
                out[size++] = (code xor 128).toByte()
            }
            else -> out[size++] = code.toByte()
        }
    }
    return out.copyOf(size)
}

/** 去掉每一条记录尾部的索引数据和跨记录的 UTF-8 重叠字节。 */
private fun ByteArray.trimRecord(flags: Int): ByteArray {
    var end = size
    repeat(Integer.bitCount(flags ushr 1)) {
        var length = 0
        for (n in 0..3) {
            val current = this[end - 1 - n].toInt() and 255
            length = length or ((current and 127) shl (7 * n))
            if (current >= 128) break
        }
        require(length in 1..end)
        end -= length
    }
    if (flags and 1 != 0) end -= (this[end - 1].toInt() and 3) + 1
    require(end >= 0)
    return copyOf(end)
}

/** 读取未加密的原始或 PalmDOC 压缩 MOBI 正文，双格式文档优先取旧版线性阅读流。 */
internal fun BookWriter.kindle(source: File) {
    RandomAccessFile(source, "r").use { file ->
        file.seek(60)
        val magic = ByteArray(8).also { file.readFully(it) }
        if (String(magic, Charsets.US_ASCII) != "BOOKMOBI") throw DecodeError(Failure.FORMAT)
        file.seek(76)
        val total = file.readUnsignedShort()
        val offsets = LongArray(total + 1) { i ->
            if (i == total) file.length() else {
                val start = file.readInt().toLong() and 0xffffffffL
                file.skipBytes(4)
                start
            }
        }
        /** 每次只加载所需记录，并检查偏移与实际文件长度。 */
        fun record(i: Int): ByteArray {
            require(i in 0 until total && offsets[i + 1] <= file.length())
            val length = offsets[i + 1] - offsets[i]
            limit(length in 0..(16L shl 20))
            file.seek(offsets[i])
            return ByteArray(length.toInt()).also { file.readFully(it) }
        }
        val header = record(0)
        if (header.number(12, 2) != 0) throw DecodeError(Failure.PROTECTED)
        val method = header.number(0, 2)
        if (method !in 1..2) throw DecodeError(Failure.FORMAT)
        val count = header.number(8, 2)
        require(count in 1 until total && header.number(16) == 0x4d4f4249)
        val flags = if (header.size >= 244 && header.number(20) >= 228) header.number(242, 2) else 0
        val name = header.number(84)
        val size = header.number(88)
        val encoding = if (header.number(28) == 1252) charset("windows-1252") else Charsets.UTF_8
        if (size in 1..4096 && name in 0..header.size - size) title = String(header, name, size, encoding).trim()
        val startImage = if (header.size >= 112) header.number(108) else -1
        val output = ByteArrayOutputStream()
        for (i in 1..count) {
            val bytes = record(i).trimRecord(flags)
            output.write(if (method == 1) bytes else palmDoc(bytes))
            limit(output.size() <= 12 * 1024 * 1024)
        }
        // KF8 的 FDST 指定正文流的结束位置，后续 CSS 等资源不能混入文本。
        val fdst = if (header.number(36) == 8 && header.size >= 196) header.number(192) else -1
        val length = if (fdst in count + 1 until total) {
            val table = record(fdst)
            if (table.size >= 20 && table.number(0) == 0x46445354) table.number(16) else output.size()
        } else output.size()
        require(length in 1..output.size())
        val text = String(output.toByteArray(), 0, length, encoding)
        html(text) { element ->
            val rec = element.attr("recindex").toIntOrNull()
            if (rec != null && startImage > 0 && rec > 0 && rec <= total - startImage) {
                image("record$rec") { record(startImage + rec - 1).inputStream() }
            }
        }
    }
}
