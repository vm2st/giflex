package com.vm2st.giflex.core

import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.roundToInt

/**
 * Полноценный GIF-энкодер (GIF89a): квантование цвета median-cut,
 * локальная палитра на кадр, прозрачность и LZW-сжатие.
 *
 * Пишет кадры «как есть», поэтому подходит и для экспорта обрезанного GIF:
 * на вход идёт уже скомпонованное полотно (ARGB).
 */
class GifEncoder(
    private val out: OutputStream,
    val width: Int,
    val height: Int,
    private val loopCount: Int = 0,
) {
    private val quantizer = FrameQuantizer()

    fun writeHeader() {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(width)
        writeShort(height)
        out.write(0x70) // нет глобальной палитры, 8 бит на канал
        out.write(0)
        out.write(0)
        // NETSCAPE 2.0 — зацикливание
        out.write(0x21)
        out.write(0xFF)
        out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(3)
        out.write(1)
        writeShort(loopCount)
        out.write(0)
    }

    fun writeFrame(argb: IntArray, delayMs: Int) {
        val q = quantizer.quantize(argb)
        val tableBits = ceil(log2(q.palette.size.toDouble())).toInt().coerceIn(1, 8)
        val tableSize = 1 shl tableBits
        val delayCs = (delayMs / 10.0).roundToInt().coerceIn(2, 65535)
        val disposal = 2 // restore to background — кадры полные, это безопасно

        // Graphic Control Extension
        out.write(0x21)
        out.write(0xF9)
        out.write(4)
        val packed = (disposal shl 2) or (if (q.transparentIndex >= 0) 1 else 0)
        out.write(packed)
        writeShort(delayCs)
        out.write(if (q.transparentIndex >= 0) q.transparentIndex else 0)
        out.write(0)

        // Image Descriptor
        out.write(0x2C)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        out.write(0x80 or (tableBits - 1)) // локальная таблица цветов

        // Локальная палитра
        for (i in 0 until tableSize) {
            val color = if (i < q.palette.size) q.palette[i] else 0
            out.write((color shr 16) and 0xFF)
            out.write((color shr 8) and 0xFF)
            out.write(color and 0xFF)
        }

        val minCodeSize = tableBits.coerceAtLeast(2)
        out.write(minCodeSize)
        LzwEncoder(out, minCodeSize).encode(q.indices)
    }

    fun finish() {
        out.write(0x3B)
        out.flush()
    }

    private fun writeShort(value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }
}

class QuantizedFrame(
    val indices: ByteArray,
    val palette: IntArray,
    val transparentIndex: Int,
)

/**
 * Median-cut квантователь. Хранит гистограмму в сетке 5-бит на канал
 * и переиспользует буферы между кадрами, чтобы не мусорить в GC.
 */
class FrameQuantizer {
    private val buckets = 1 shl 15
    private val counts = IntArray(buckets)
    private val sumR = LongArray(buckets)
    private val sumG = LongArray(buckets)
    private val sumB = LongArray(buckets)
    private val used = IntArray(buckets)
    private val lookup = ByteArray(buckets)
    private val cx = IntArray(buckets)
    private val cy = IntArray(buckets)
    private val cz = IntArray(buckets)

    fun quantize(argb: IntArray): QuantizedFrame {
        counts.fill(0)
        var usedCount = 0
        var hasTransparent = false

        for (color in argb) {
            val a = (color ushr 24) and 0xFF
            if (a < 128) {
                hasTransparent = true
                continue
            }
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
            if (counts[key] == 0) {
                used[usedCount++] = key
                sumR[key] = 0
                sumG[key] = 0
                sumB[key] = 0
            }
            counts[key]++
            sumR[key] += r.toLong()
            sumG[key] += g.toLong()
            sumB[key] += b.toLong()
        }

        val transparentIndex = if (hasTransparent) 0 else -1
        val maxColors = if (hasTransparent) 255 else 256
        val offset = if (hasTransparent) 1 else 0

        if (usedCount == 0) {
            // Полностью прозрачный кадр.
            lookup.fill(0)
            val indices = ByteArray(argb.size)
            return QuantizedFrame(indices, intArrayOf(0, 0), 0)
        }

        // Центры и веса непустых корзин.
        for (i in 0 until usedCount) {
            val key = used[i]
            val c = counts[key].coerceAtLeast(1)
            cx[i] = (sumR[key] / c).toInt()
            cy[i] = (sumG[key] / c).toInt()
            cz[i] = (sumB[key] / c).toInt()
        }

        val boxes = ArrayList<Box>(maxColors)
        boxes.add(Box(IntArray(usedCount) { it }, 0, usedCount))

        while (boxes.size < maxColors) {
            var bestIndex = -1
            var bestRange = 0
            for (i in boxes.indices) {
                val box = boxes[i]
                if (box.count <= 1) continue
                val range = box.maxRange()
                if (range > bestRange) {
                    bestRange = range
                    bestIndex = i
                }
            }
            if (bestIndex < 0 || bestRange <= 0) break
            val box = boxes[bestIndex]
            val (left, right) = box.split()
            if (right == null) break
            boxes[bestIndex] = left
            boxes.add(right)
        }

        val palette = IntArray(boxes.size + offset)
        if (hasTransparent) palette[0] = 0

        for ((boxIndex, box) in boxes.withIndex()) {
            var weight = 0L
            var r = 0L
            var g = 0L
            var b = 0L
            val bucketsInBox = box.buckets
            for (bi in 0 until box.count) {
                val key = used[bucketsInBox[bi]]
                val c = counts[key].toLong()
                weight += c
                r += sumR[key]
                g += sumG[key]
                b += sumB[key]
            }
            val color = if (weight == 0L) 0 else {
                val rr = (r / weight).toInt().coerceIn(0, 255)
                val gg = (g / weight).toInt().coerceIn(0, 255)
                val bb = (b / weight).toInt().coerceIn(0, 255)
                (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
            palette[boxIndex + offset] = color

            val target = (boxIndex + offset).toByte()
            for (bi in 0 until box.count) {
                lookup[used[bucketsInBox[bi]]] = target
            }
        }

        if (palette.size < 2) {
            // Одноцветный непрозрачный кадр: палитра должна содержать этот цвет,
            // иначе кадр станет чёрным.
            val color = palette.firstOrNull() ?: 0
            return QuantizedFrame(ByteArray(argb.size), intArrayOf(color, color), -1)
        }

        val indices = ByteArray(argb.size)
        for (i in argb.indices) {
            val color = argb[i]
            if (hasTransparent && ((color ushr 24) and 0xFF) < 128) {
                indices[i] = 0
            } else {
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
                indices[i] = lookup[key]
            }
        }

        return QuantizedFrame(indices, palette, transparentIndex)
    }

    private inner class Box(val buckets: IntArray, val from: Int, val count: Int) {
        private var rMin = 255
        private var rMax = 0
        private var gMin = 255
        private var gMax = 0
        private var bMin = 255
        private var bMax = 0

        init {
            for (i in from until from + count) {
                val idx = buckets[i]
                if (cx[idx] < rMin) rMin = cx[idx]
                if (cx[idx] > rMax) rMax = cx[idx]
                if (cy[idx] < gMin) gMin = cy[idx]
                if (cy[idx] > gMax) gMax = cy[idx]
                if (cz[idx] < bMin) bMin = cz[idx]
                if (cz[idx] > bMax) bMax = cz[idx]
            }
        }

        fun maxRange(): Int = maxOf(rMax - rMin, gMax - gMin, bMax - bMin)

        fun split(): Pair<Box, Box?> {
            if (count <= 1) return this to null
            val channel = when {
                rMax - rMin >= gMax - gMin && rMax - rMin >= bMax - bMin -> 0
                gMax - gMin >= bMax - bMin -> 1
                else -> 2
            }
            val positions = buckets.copyOfRange(from, from + count)
            val sortKeys = LongArray(positions.size) { i ->
                val pos = positions[i]
                val value = when (channel) {
                    0 -> cx[pos]
                    1 -> cy[pos]
                    else -> cz[pos]
                }
                (value.toLong() shl 20) or pos.toLong()
            }
            sortKeys.sort()
            val ordered = IntArray(sortKeys.size) { (sortKeys[it] and 0xFFFFF).toInt() }

            val keys = IntArray(ordered.size) { used[ordered[it]] }
            var totalWeight = 0L
            for (key in keys) totalWeight += counts[key].toLong()

            var acc = 0L
            var splitAt = 1
            val half = totalWeight / 2
            for (i in 0 until keys.size - 1) {
                acc += counts[keys[i]].toLong()
                if (acc >= half) {
                    splitAt = i + 1
                    break
                }
            }
            splitAt = splitAt.coerceIn(1, keys.size - 1)

            val leftBuckets = IntArray(splitAt) { ordered[it] }
            val rightBuckets = IntArray(ordered.size - splitAt) { ordered[splitAt + it] }
            return Box(leftBuckets, 0, leftBuckets.size) to
                Box(rightBuckets, 0, rightBuckets.size)
        }
    }
}

/** Потоковый LZW-энкодер GIF (LSB-first, sub-blocks ≤ 255 байт). */
class LzwEncoder(private val out: OutputStream, private val minCodeSize: Int) {
    private val clear = 1 shl minCodeSize
    private val eoi = clear + 1
    private var codeSize = minCodeSize + 1
    private var next = eoi + 1

    private val dict = HashMap<Int, Int>(1 shl 14)
    private var bitBuf = 0
    private var bitCnt = 0
    private val block = ByteArray(255)
    private var blockLen = 0

    fun encode(indices: ByteArray) {
        emit(clear)
        if (indices.isEmpty()) {
            emit(eoi)
            flushAll()
            return
        }
        var cur = indices[0].toInt() and 0xFF
        var i = 1
        while (i < indices.size) {
            val k = indices[i].toInt() and 0xFF
            val key = (cur shl 8) or k
            val found = dict[key]
            if (found != null) {
                cur = found
            } else {
                emit(cur)
                if (next < 4096) {
                    dict[key] = next
                    next++
                    // Декодер добавляет запись на один код позже энкодера, поэтому
                    // разрядность растёт после (1 shl codeSize) + 1, а не сразу.
                    if (next == (1 shl codeSize) + 1 && codeSize < 12) codeSize++
                } else {
                    emit(clear)
                    dict.clear()
                    next = eoi + 1
                    codeSize = minCodeSize + 1
                }
                cur = k
            }
            i++
        }
        emit(cur)
        emit(eoi)
        flushAll()
    }

    private fun emit(code: Int) {
        bitBuf = bitBuf or (code shl bitCnt)
        bitCnt += codeSize
        while (bitCnt >= 8) {
            writeByte(bitBuf and 0xFF)
            bitBuf = bitBuf ushr 8
            bitCnt -= 8
        }
    }

    private fun writeByte(value: Int) {
        block[blockLen++] = value.toByte()
        if (blockLen == 255) flushBlock()
    }

    private fun flushBlock() {
        if (blockLen == 0) return
        out.write(blockLen)
        out.write(block, 0, blockLen)
        blockLen = 0
    }

    private fun flushAll() {
        if (bitCnt > 0) {
            writeByte(bitBuf and 0xFF)
            bitBuf = 0
            bitCnt = 0
        }
        flushBlock()
        out.write(0)
    }
}
