package com.vm2st.giflex.core

import java.io.File

/**
 * Быстрый индексатор GIF. Не распаковывает LZW и не держит данные в памяти:
 * один проход по структуре файла, на выходе — список кадров с абсолютными смещениями.
 * Гигабайтный файл индексируется за доли секунды.
 */
object GifParser {

    fun parse(file: File, onProgress: (Long) -> Unit = {}): GifInfo {
        GifByteReader(file).use { r ->
            val signature = r.readBytes(6)
            val isGif = signature.size == 6 &&
                signature[0] == 'G'.code.toByte() &&
                signature[1] == 'I'.code.toByte() &&
                signature[2] == 'F'.code.toByte() &&
                signature[3] == '8'.code.toByte() &&
                (signature[4] == '7'.code.toByte() || signature[4] == '9'.code.toByte()) &&
                signature[5] == 'a'.code.toByte()
            require(isGif) { "Это не GIF-файл" }

            val screenWidth = r.readU16()
            val screenHeight = r.readU16()
            require(screenWidth > 0 && screenHeight > 0) { "Некорректный размер GIF" }

            val packed = r.readU8()
            r.readU8() // background color index
            r.readU8() // pixel aspect ratio

            var globalTable: IntArray? = null
            if (packed and 0x80 != 0) {
                val size = 1 shl ((packed and 0x07) + 1)
                val offset = r.position
                globalTable = r.readTable(offset, size)
            }

            val frames = ArrayList<GifFrame>(256)
            var delayCs = 0
            var disposal = 0
            var transparentIndex = -1
            var loopCount = 1
            var lastReport = 0L
            val total = r.length

            loop@ while (true) {
                val block = try {
                    r.readU8()
                } catch (_: java.io.EOFException) {
                    break@loop
                }
                when (block) {
                    0x3B -> break@loop

                    0x21 -> {
                        val label = r.readU8()
                        when (label) {
                            0xF9 -> {
                                val size = r.readU8()
                                if (size >= 4) {
                                    val gcePacked = r.readU8()
                                    delayCs = r.readU16()
                                    val tIndex = r.readU8()
                                    disposal = (gcePacked shr 2) and 0x07
                                    transparentIndex = if (gcePacked and 0x01 != 0) tIndex else -1
                                    repeat(size - 4) { r.readU8() }
                                } else {
                                    repeat(size) { r.readU8() }
                                }
                                skipSubBlocks(r)
                            }

                            0xFF -> {
                                val size = r.readU8()
                                val appId = r.readBytes(size)
                                var n = r.readU8()
                                while (n != 0) {
                                    val data = r.readBytes(n)
                                    if (data.size >= 3 && data[0].toInt() == 1 &&
                                        appId.size >= 11 &&
                                        String(appId, 0, 11, Charsets.US_ASCII) == "NETSCAPE2.0"
                                    ) {
                                        loopCount = (data[1].toInt() and 0xFF) or
                                            ((data[2].toInt() and 0xFF) shl 8)
                                    }
                                    n = r.readU8()
                                }
                            }

                            else -> {
                                // Comment / Plain Text / неизвестные расширения — та же схема sub-block.
                                skipSubBlocks(r)
                            }
                        }
                    }

                    0x2C -> {
                        val left = r.readU16()
                        val top = r.readU16()
                        val width = r.readU16()
                        val height = r.readU16()
                        val imagePacked = r.readU8()
                        val interlaced = imagePacked and 0x40 != 0

                        var lctSize = 0
                        var lctOffset = -1L
                        if (imagePacked and 0x80 != 0) {
                            lctSize = 1 shl ((imagePacked and 0x07) + 1)
                            lctOffset = r.position
                            r.skip(3L * lctSize)
                        }

                        val minCodeSize = r.readU8()
                        val dataOffset = r.position
                        var dataSize = 0
                        while (true) {
                            val n = r.readU8()
                            if (n == 0) break
                            dataSize += n
                            r.skip(n.toLong())
                        }

                        if (width > 0 && height > 0) {
                            frames.add(
                                GifFrame(
                                    index = frames.size,
                                    left = left,
                                    top = top,
                                    width = width,
                                    height = height,
                                    interlaced = interlaced,
                                    delayCs = delayCs,
                                    disposal = disposal,
                                    transparentIndex = transparentIndex,
                                    localTableOffset = lctOffset,
                                    localTableSize = lctSize,
                                    lzwMinCodeSize = minCodeSize,
                                    dataOffset = dataOffset,
                                    dataSize = dataSize,
                                )
                            )
                        }

                        // GCE относится только к следующему изображению.
                        delayCs = 0
                        disposal = 0
                        transparentIndex = -1

                        if (r.position - lastReport > 512 * 1024) {
                            lastReport = r.position
                            onProgress(total.coerceAtLeast(1))
                        }
                    }

                    else -> break@loop
                }
            }

            require(frames.isNotEmpty()) { "В файле не найдено ни одного кадра" }

            return GifInfo(
                width = screenWidth,
                height = screenHeight,
                frames = frames,
                loopCount = loopCount,
                globalTable = globalTable,
                fileSize = file.length(),
            )
        }
    }

    private fun skipSubBlocks(r: GifByteReader) {
        while (true) {
            val n = try {
                r.readU8()
            } catch (_: java.io.EOFException) {
                return
            }
            if (n == 0) return
            r.skip(n.toLong())
        }
    }
}
