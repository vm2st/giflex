package com.vm2st.giflex

import com.vm2st.giflex.core.GifEncoder
import com.vm2st.giflex.core.GifExporter
import com.vm2st.giflex.core.GifInfo
import com.vm2st.giflex.core.GifParser
import com.vm2st.giflex.core.GifSource
import com.vm2st.giflex.core.GifTimeline
import com.vm2st.giflex.core.LzwDecoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs

/**
 * Проверка GIF-ядра на хосте. Часть фикстур сгенерирована независимым
 * кодировщиком (Pillow), поэтому тест ловит не только «сам с собою», но и
 * совместимость с реальным миром: глобальные палитры, частичные кадры,
 * прозрачность и disposal.
 */
class GifCodecTest {

    @Test
    fun ownAnimation_encodesAndDecodesExactly() {
        val w = 8
        val h = 8
        val red = 0xFFFF0000.toInt()
        val blue = 0xFF0000FF.toInt()
        val green = 0xFF00FF00.toInt()

        val frame1 = IntArray(w * h) { if (it % 2 == 0) red else blue }
        val frame2 = IntArray(w * h) { i -> if (i % 4 == 0) green else 0 }

        val file = writeOwnAnimation("our_animation.gif", w, h, frame1 to 100, frame2 to 120)

        val info = GifParser.parse(file)
        assertEquals(2, info.frameCount)
        assertEquals(w, info.width)
        assertEquals(h, info.height)
        assertEquals(100, info.frames[0].delayMs)
        assertEquals(120, info.frames[1].delayMs)
        assertEquals(0, info.loopCount)
        assertEquals(0, info.frames[1].transparentIndex)

        val composed = compose(info, file)
        assertArrayEquals("кадр 1", frame1, composed[0])
        assertArrayEquals("кадр 2", frame2, composed[1])
    }

    /**
     * Большой кадр из 16 цветов: словарь LZW гарантированно переполняется
     * (4096 записей) и энкодер обязан корректно вставить clear-код и
     * пересобрать таблицу. Проверяем каждый пиксель.
     */
    @Test
    fun solidColorFrame_keepsItsColor() {
        // Регрессия: одноцветный кадр раньше кодировался чёрной палитрой.
        val w = 12
        val h = 10
        val color = 0xFF2E86C1.toInt()
        val pixels = IntArray(w * h) { color }

        val file = writeOwnAnimation("solid.gif", w, h, pixels to 50)
        val info = GifParser.parse(file)
        val composed = compose(info, file)
        assertArrayEquals("сплошной кадр", pixels, composed[0])
    }

    @Test
    fun exporter_appliesEditOrderAndDelays() {
        // Сквозной путь монтажа: кадры вырезаны, переставлены и получили новые задержки.
        val src = resource("pillow_move.gif")
        val info = GifParser.parse(src)
        val original = compose(info, src)

        val order = listOf(2, 0, 4)
        val delays = listOf(40, 50, 60)
        val out = ByteArrayOutputStream()
        val ok = GifExporter.export(
            file = src,
            info = info,
            sourceFrames = order,
            delaysMs = delays,
            maxDimension = 0,
            loopCount = 0,
            output = out,
            onProgress = {},
            isCancelled = { false },
        )
        assertTrue("экспорт должен завершиться", ok)

        val exportedFile = File("build/giflex-verify/export_roundtrip.gif")
        exportedFile.parentFile?.mkdirs()
        exportedFile.writeBytes(out.toByteArray())

        val exported = GifParser.parse(exportedFile)
        assertEquals(3, exported.frameCount)
        assertEquals(20, exported.width)
        assertEquals(14, exported.height)
        assertEquals(delays, exported.frames.map { it.delayMs })

        val composed = compose(exported, exportedFile)
        for (i in order.indices) {
            assertArrayEquals("кадр $i монтажа", original[order[i]], composed[i])
        }
    }

    @Test
    fun ownEncoder_survivesDictionaryReset() {
        val w = 200
        val h = 200
        val palette = IntArray(16) { i ->
            val r = ((i shr 2) and 3) * 72
            val g = ((i shr 1) and 1) * 180 + (i and 1) * 36
            val b = (i and 3) * 72
            0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
        }
        var seed = 1234567
        val pixels = IntArray(w * h) {
            seed = seed * 1103515245 + 12345
            palette[((seed ushr 16) and 0x7FFF) % 16]
        }

        val file = writeOwnAnimation("our_noise.gif", w, h, pixels to 40)
        val info = GifParser.parse(file)
        assertEquals(1, info.frameCount)
        val composed = compose(info, file)
        assertArrayEquals("шумовой кадр", pixels, composed[0])
    }

    @Test
    fun pillowMovingSquare_composesToExpectedFrames() {
        val file = resource("pillow_move.gif")
        val info = GifParser.parse(file)
        assertEquals(5, info.frameCount)
        assertEquals(20, info.width)
        assertEquals(14, info.height)
        assertEquals(listOf(100, 80, 120, 60, 200), info.frames.map { it.delayMs })

        val bg = 0xFF1E3C5A.toInt()
        val square = 0xFFDCB43C.toInt()
        val expected = (0 until 5).map { i ->
            val pixels = IntArray(20 * 14) { bg }
            val x = 1 + i * 3
            for (y in 3..7) {
                for (xx in x..x + 4) pixels[y * 20 + xx] = square
            }
            pixels
        }

        val composed = compose(info, file)
        for (i in expected.indices) {
            assertArrayEquals("кадр $i", expected[i], composed[i])
        }

        assertTrue(
            "Pillow должен был упаковать хотя бы один кадр частичным прямоугольником",
            info.frames.drop(1).any { it.width < info.width || it.height < info.height },
        )
    }

    @Test
    fun pillowTransparency_isRespected() {
        val file = resource("pillow_transparent.gif")
        val info = GifParser.parse(file)
        assertEquals(3, info.frameCount)
        assertEquals(10, info.width)

        val composed = compose(info, file)
        for (pixel in composed[0]) assertEquals(0xFFC82828.toInt(), pixel)
        for (pixel in composed[1]) assertEquals(0, pixel)
        for (pixel in composed[2]) assertEquals(0xFF2828C8.toInt(), pixel)
    }

    @Test
    fun timeline_mapsTimeToFrames() {
        val file = resource("pillow_move.gif")
        val info = GifParser.parse(file)
        val timeline = GifTimeline(info)
        assertEquals(560L, timeline.durationMs)
        assertEquals(0, timeline.frameAtTime(0))
        assertEquals(0, timeline.frameAtTime(99))
        assertEquals(1, timeline.frameAtTime(100))
        assertEquals(2, timeline.frameAtTime(180))
        assertEquals(4, timeline.frameAtTime(559))
    }

    @Test
    fun customInterlacedFixture_decodesRowsInCorrectOrder() {
        val file = resource("custom_interlaced.gif")
        val info = GifParser.parse(file)
        assertEquals(3, info.frameCount)
        assertEquals(24, info.width)
        assertEquals(18, info.height)
        assertTrue("все кадры должны быть interlaced", info.frames.all { it.interlaced })

        val palette = intArrayOf(
            0xFFE62828.toInt(),
            0xFF28C85A.toInt(),
            0xFF325AE6.toInt(),
            0xFFF0D23C.toInt(),
            0xFFB43CC8.toInt(),
            0xFFF08C28.toInt(),
        )
        val composed = compose(info, file)
        for (f in 0 until 3) {
            val expected = IntArray(24 * 18) { i ->
                val y = i / 24
                palette[(y + f) % palette.size]
            }
            assertArrayEquals("interlaced кадр $f", expected, composed[f])
        }
    }

    @Test
    fun customLocalTablePartialFrame_isComposedWithTransparency() {
        val file = resource("custom_lct_partial.gif")
        val info = GifParser.parse(file)
        assertEquals(2, info.frameCount)
        assertEquals(null, info.globalTable)
        val second = info.frames[1]
        assertTrue(second.localTableSize > 0)
        assertEquals(3, second.left)
        assertEquals(2, second.top)
        assertEquals(6, second.width)
        assertEquals(6, second.height)
        assertEquals(0, second.transparentIndex)

        val red = 0xFFC81E3C.toInt()
        val blue = 0xFF1E5ADC.toInt()
        val composed = compose(info, file)
        assertTrue(composed[0].all { it == red })

        val expected = IntArray(12 * 10)
        for (y in 2 until 8) {
            for (x in 3 until 9) expected[y * 12 + x] = blue
        }
        assertArrayEquals("частичный кадр с прозрачностью", expected, composed[1])
    }

    @Test
    fun customManyFrames_surviveParsingAndTimeline() {
        val file = resource("custom_many_frames.gif")
        val info = GifParser.parse(file)
        assertEquals(300, info.frameCount)
        assertEquals(6_000L, info.durationMs)

        val timeline = GifTimeline(info)
        assertEquals(0, timeline.frameAtTime(0))
        assertEquals(0, timeline.frameAtTime(19))
        assertEquals(1, timeline.frameAtTime(20))
        assertEquals(150, timeline.frameAtTime(3_000))
        assertEquals(299, timeline.frameAtTime(5_999))

        val composed = compose(info, file)
        assertEquals(300, composed.size)
        assertTrue(composed[0].all { it == 0xFF0A0A0A.toInt() })
        assertTrue(composed[1].all { it == 0xFFDCDCDC.toInt() })
        assertTrue(composed[299].all { it == 0xFFDCDCDC.toInt() })
    }

    // ------------------------------------------------------------------ helpers

    private fun writeOwnAnimation(
        name: String,
        w: Int,
        h: Int,
        vararg frames: Pair<IntArray, Int>,
    ): File {
        val file = File("build/giflex-verify/$name")
        file.parentFile?.mkdirs()
        file.outputStream().use { out ->
            val encoder = GifEncoder(out, w, h, 0)
            encoder.writeHeader()
            for ((pixels, delay) in frames) encoder.writeFrame(pixels, delay)
            encoder.finish()
        }
        return file
    }

    private fun resource(name: String): File {
        val stream = javaClass.classLoader!!.getResourceAsStream(name)
            ?: error("Нет тестового ресурса $name")
        val file = File("build/giflex-verify/$name")
        file.parentFile?.mkdirs()
        stream.use { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    /**
     * Эталонный композитор GIF (без масштабирования): применяет disposal,
     * прозрачность и частичные прямоугольники. Сравниваем с кадрами,
     * которые ожидаем увидеть на экране.
     */
    private fun compose(info: GifInfo, file: File): List<IntArray> {
        val w = info.width
        val h = info.height
        val canvas = IntArray(w * h)
        val result = ArrayList<IntArray>(info.frameCount)

        var prevDisposal = 0
        var prevLeft = 0
        var prevTop = 0
        var prevW = 0
        var prevH = 0
        var backupData: IntArray? = null
        var backupLeft = 0
        var backupTop = 0
        var backupW = 0
        var backupH = 0

        GifSource(file).use { source ->
            for (index in 0 until info.frameCount) {
                if (index > 0) {
                    when (prevDisposal) {
                        2 -> {
                            for (y in 0 until prevH) {
                                val py = prevTop + y
                                if (py !in 0 until h) continue
                                for (x in 0 until prevW) {
                                    val px = prevLeft + x
                                    if (px in 0 until w) canvas[py * w + px] = 0
                                }
                            }
                        }
                        3 -> {
                            val data = backupData
                            if (data != null) {
                                for (y in 0 until backupH) {
                                    val py = backupTop + y
                                    if (py !in 0 until h) continue
                                    for (x in 0 until backupW) {
                                        val px = backupLeft + x
                                        if (px in 0 until w) canvas[py * w + px] = data[y * backupW + x]
                                    }
                                }
                            }
                        }
                    }
                }

                val frame = info.frames[index]
                if (frame.disposal == 3) {
                    backupW = frame.width
                    backupH = frame.height
                    backupLeft = frame.left
                    backupTop = frame.top
                    backupData = IntArray(backupW * backupH) { i ->
                        val x = backupLeft + (i % backupW)
                        val y = backupTop + (i / backupW)
                        if (x in 0 until w && y in 0 until h) canvas[y * w + x] else 0
                    }
                }

                val palette = if (frame.localTableOffset >= 0) {
                    source.readTable(frame.localTableOffset, frame.localTableSize)
                } else {
                    info.globalTable ?: IntArray(0)
                }
                val indices = LzwDecoder.decode(
                    source.readFrameData(frame),
                    frame.lzwMinCodeSize,
                    frame.width,
                    frame.height,
                    frame.interlaced,
                )
                for (y in 0 until frame.height) {
                    val py = frame.top + y
                    if (py !in 0 until h) continue
                    for (x in 0 until frame.width) {
                        val px = frame.left + x
                        if (px !in 0 until w) continue
                        val ci = indices[y * frame.width + x].toInt() and 0xFF
                        if (ci == frame.transparentIndex) continue
                        if (ci < palette.size) canvas[py * w + px] = palette[ci]
                    }
                }

                result.add(canvas.copyOf())
                prevDisposal = frame.disposal
                prevLeft = frame.left
                prevTop = frame.top
                prevW = frame.width
                prevH = frame.height
            }
        }
        return result
    }

    @Suppress("unused")
    private fun near(a: Int, b: Int, tolerance: Int): Boolean {
        val da = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
        val db = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
        val dc = (a and 0xFF) - (b and 0xFF)
        return abs(da) <= tolerance && abs(db) <= tolerance && abs(dc) <= tolerance
    }
}
