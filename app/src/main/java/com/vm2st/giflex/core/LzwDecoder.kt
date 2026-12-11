package com.vm2st.giflex.core

/**
 * Декодер LZW для GIF. Работает с уже «склеенными» данными саб-блоков
 * (см. [GifByteReader.readSubBlocks]) и возвращает индексы палитры
 * в порядке строк сверху вниз (интерлейс уже развёрнут).
 */
object LzwDecoder {

    private val passes = arrayOf(0 to 8, 4 to 8, 2 to 4, 1 to 2)

    fun decode(
        data: ByteArray,
        minCodeSize: Int,
        width: Int,
        height: Int,
        interlaced: Boolean,
    ): ByteArray {
        val min = minCodeSize.coerceIn(2, 8)
        val clear = 1 shl min
        val end = clear + 1
        val total = width * height
        if (total <= 0) return ByteArray(0)

        val prefix = IntArray(4096)
        val suffix = IntArray(4096)
        val stack = ByteArray(4097)
        for (i in 0 until clear) {
            prefix[i] = -1
            suffix[i] = i
        }

        val raw = ByteArray(total)
        var outPos = 0
        var codeSize = min + 1
        var next = end + 1
        var bitBuf = 0
        var bitCnt = 0
        var dataPos = 0
        var prev = -1
        var first = 0

        fun nextCode(): Int {
            while (bitCnt < codeSize) {
                if (dataPos >= data.size) return -1
                bitBuf = bitBuf or ((data[dataPos].toInt() and 0xFF) shl bitCnt)
                bitCnt += 8
                dataPos++
            }
            val c = bitBuf and ((1 shl codeSize) - 1)
            bitBuf = bitBuf ushr codeSize
            bitCnt -= codeSize
            return c
        }

        while (outPos < total) {
            val code = nextCode()
            if (code < 0 || code == end) break
            if (code == clear) {
                codeSize = min + 1
                next = end + 1
                prev = -1
                continue
            }
            if (prev == -1) {
                if (code >= clear) break
                raw[outPos++] = code.toByte()
                prev = code
                first = code
                continue
            }
            var cur: Int
            var top = 0
            if (code >= next) {
                // Случай KwKwK: код ещё не добавлен в таблицу.
                if (code != next) break
                stack[top++] = first.toByte()
                cur = prev
            } else {
                cur = code
            }
            while (cur >= clear) {
                stack[top++] = suffix[cur].toByte()
                cur = prefix[cur]
                if (top >= stack.size - 1) break
            }
            first = cur
            stack[top++] = first.toByte()
            while (top > 0 && outPos < total) {
                raw[outPos++] = stack[--top]
            }
            if (next < 4096) {
                prefix[next] = prev
                suffix[next] = first
                next++
                if (next == (1 shl codeSize) && codeSize < 12) codeSize++
            }
            prev = code
        }

        if (!interlaced) return raw

        // Интерлейс: строки в файле идут проходами 0,8,16... / 4,12... / 2,6... / 1,3,5...
        val out = ByteArray(total)
        var src = 0
        for ((startY, step) in passes) {
            var y = startY
            while (y < height && src + width <= total) {
                System.arraycopy(raw, src, out, y * width, width)
                src += width
                y += step
            }
        }
        return out
    }
}
