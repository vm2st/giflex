package com.vm2st.giflex.core

import java.io.File

/**
 * Один кадр GIF. Хранится только описание — сжатые данные и локальная палитра
 * читаются из файла по требованию, поэтому даже гигабайтный GIF не грузится в память.
 */
class GifFrame(
    val index: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val interlaced: Boolean,
    val delayCs: Int,
    val disposal: Int,
    val transparentIndex: Int,
    val localTableOffset: Long,
    val localTableSize: Int,
    val lzwMinCodeSize: Int,
    val dataOffset: Long,
    val dataSize: Int,
) {
    /** Задержка как её показывают браузеры: 0 → 100 мс, слишком короткие кадры не «схлопываются». */
    val delayMs: Int
        get() {
            if (delayCs <= 0) return 100
            val ms = delayCs * 10
            return if (ms < 20) 20 else ms
        }
}

class GifInfo(
    val width: Int,
    val height: Int,
    val frames: List<GifFrame>,
    val loopCount: Int,
    val globalTable: IntArray?,
    val fileSize: Long,
) {
    val frameCount: Int get() = frames.size
    val durationMs: Long get() {
        var sum = 0L
        for (f in frames) sum += f.delayMs
        return sum
    }
}

internal object GifConstants {
    val EMPTY_PALETTE = IntArray(0)
}

/** Быстрый последовательный ридер с произвольным доступом, без загрузки файла в RAM. */
internal class GifByteReader(private val file: File) : java.io.Closeable {
    private val raf = java.io.RandomAccessFile(file, "r")
    private val buf = ByteArray(1 shl 16)
    private var bufStart = 0L
    private var bufLen = 0
    var position: Long = 0L
        private set
    val length: Long get() = raf.length()

    private fun ensure(): Boolean {
        if (position < bufStart || position >= bufStart + bufLen) {
            raf.seek(position)
            bufLen = raf.read(buf)
            bufStart = position
            if (bufLen <= 0) return false
        }
        return true
    }

    fun readU8(): Int {
        if (!ensure()) throw java.io.EOFException("Unexpected end of GIF")
        val v = buf[(position - bufStart).toInt()].toInt() and 0xFF
        position++
        return v
    }

    fun readU16(): Int = readU8() or (readU8() shl 8)

    fun readBytes(count: Int): ByteArray {
        val out = ByteArray(count)
        var off = 0
        while (off < count) {
            if (!ensure()) throw java.io.EOFException("Unexpected end of GIF")
            val available = (bufStart + bufLen - position).toInt()
            val take = minOf(available, count - off)
            System.arraycopy(buf, (position - bufStart).toInt(), out, off, take)
            position += take
            off += take
        }
        return out
    }

    fun skip(count: Long) {
        position += count
    }

    fun seek(p: Long) {
        position = p
    }

    fun readTable(offset: Long, entries: Int): IntArray {
        seek(offset)
        val bytes = readBytes(entries * 3)
        val table = IntArray(entries)
        var i = 0
        var p = 0
        while (i < entries) {
            val r = bytes[p].toInt() and 0xFF
            val g = bytes[p + 1].toInt() and 0xFF
            val b = bytes[p + 2].toInt() and 0xFF
            table[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            i++
            p += 3
        }
        return table
    }

    fun readSubBlocks(offset: Long, expectedSize: Int): ByteArray {
        seek(offset)
        val out = ByteArray(expectedSize)
        var written = 0
        while (true) {
            val n = readU8()
            if (n == 0) break
            if (written + n > out.size) {
                // Повреждённый файл: читаем то, что помещается.
                val take = out.size - written
                if (take > 0) {
                    val chunk = readBytes(n)
                    System.arraycopy(chunk, 0, out, written, minOf(take, chunk.size))
                    written += minOf(take, chunk.size)
                }
                continue
            }
            val chunk = readBytes(n)
            System.arraycopy(chunk, 0, out, written, n)
            written += n
        }
        return if (written == out.size) out else out.copyOf(written)
    }

    override fun close() = raf.close()
}

/** Доступ к сжатым данным и палитрам конкретного GIF. Один источник — один поток. */
class GifSource(private val file: File) : java.io.Closeable {
    private val tableCache = object : LinkedHashMap<Long, IntArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, IntArray>?): Boolean = size > 64
    }
    private var reader: GifByteReader? = null

    private fun reader(): GifByteReader {
        var r = reader
        if (r == null) {
            r = GifByteReader(file)
            reader = r
        }
        return r
    }

    @Synchronized
    fun readTable(offset: Long, entries: Int): IntArray {
        if (entries <= 0) return GifConstants.EMPTY_PALETTE
        tableCache[offset]?.let { return it }
        val table = reader().readTable(offset, entries)
        tableCache[offset] = table
        return table
    }

    @Synchronized
    fun readFrameData(frame: GifFrame): ByteArray {
        if (frame.dataSize <= 0) return ByteArray(0)
        return reader().readSubBlocks(frame.dataOffset, frame.dataSize)
    }

    @Synchronized
    fun readGlobalTable(offset: Long, entries: Int): IntArray = readTable(offset, entries)

    fun fileSize(): Long = file.length()

    @Synchronized
    override fun close() {
        reader?.close()
        reader = null
        tableCache.clear()
    }
}
