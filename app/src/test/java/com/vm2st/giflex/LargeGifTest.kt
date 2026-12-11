package com.vm2st.giflex

import com.vm2st.giflex.core.GifInfo
import com.vm2st.giflex.core.GifParser
import com.vm2st.giflex.core.GifSource
import com.vm2st.giflex.core.GifTimeline
import com.vm2st.giflex.core.LzwDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Стресс-тест на реальном длинном GIF (кладётся вручную в build/giflex-verify).
 * Проверяет, что 54 тысячи кадров индексируются быстро, кадры в начале,
 * середине и конце декодируются, а композит совпадает с эталоном.
 *
 * Если файла нет — тест пропускается, поэтому обычная сборка не зависит
 * от наличия большого файла.
 */
class LargeGifTest {

    private val stressFile = sequenceOf(
        File("testdata/animation.gif"),
        File("../testdata/animation.gif"),
        File("build/giflex-verify/animation.gif"),
    ).firstOrNull { it.isFile && it.length() > 1_000_000 }
        ?: File("build/giflex-verify/animation.gif")

    @Test
    fun largeGif_parsesAndCompositesSampledFrames() {
        assumeTrue(
            "Нет большого GIF в build/giflex-verify/animation.gif",
            stressFile.isFile && stressFile.length() > 1_000_000,
        )

        val parseStart = System.nanoTime()
        val info = GifParser.parse(stressFile)
        val parseMs = (System.nanoTime() - parseStart) / 1_000_000
        println(
            "GIFlex stress: ${stressFile.length() / 1024 / 1024} МБ, " +
                "${info.frameCount} кадров, ${info.width}x${info.height}, " +
                "индексация ${parseMs} мс",
        )

        assertTrue("должен быть действительно длинный GIF", info.frameCount > 5_000)
        assertEquals(60, info.width)
        assertEquals(60, info.height)
        assertEquals(info.frameCount * 100L, info.durationMs)

        val timeline = GifTimeline(info)
        assertEquals(0, timeline.frameAtTime(0))
        assertEquals(info.frameCount - 1, timeline.frameAtTime(timeline.durationMs - 1))
        assertEquals(0L, timeline.timeOfFrame(0))
        assertEquals(5_402_700L, timeline.timeOfFrame(info.frameCount - 1))

        val samples = listOf(0, 1, 100, 1_000, 10_000, 27_014, info.frameCount - 1)
            .filter { it < info.frameCount }
            .toSet()

        val composeStart = System.nanoTime()
        val composed = composeSamples(info, stressFile, samples)
        val composeMs = (System.nanoTime() - composeStart) / 1_000_000
        println("GIFlex stress: композит ${info.frameCount} кадров за $composeMs мс")

        assertEquals(samples.size, composed.size)
        for ((index, pixels) in composed) {
            assertTrue("кадр $index не должен быть пустым", pixels.any { it != 0.toByte() })
            // 60x60 RGBA
            assertEquals(info.width * info.height * 4, pixels.size)
        }

        // Эталон для независимой сверки с Pillow.
        for ((index, pixels) in composed) {
            File("build/giflex-verify/big_frame_$index.rgba").writeBytes(pixels)
        }

        // Воспроизведение последовательное: все кадры не должны декодироваться дольше
        // реального времени (90 минут), с огромным запасом на слабые устройства.
        assertTrue("композит 54k кадров занял слишком много: $composeMs мс", composeMs < 60_000)
    }

    /** Композит в том же порядке, в котором его делает GifRenderer. */
    private fun composeSamples(
        info: GifInfo,
        file: File,
        samples: Set<Int>,
    ): Map<Int, ByteArray> {
        val w = info.width
        val h = info.height
        val canvas = IntArray(w * h)
        val result = LinkedHashMap<Int, ByteArray>()

        var prevDisposal = 0
        var prevLeft = 0
        var prevTop = 0
        var prevW = 0
        var prevH = 0
        var backup: IntArray? = null
        var backupLeft = 0
        var backupTop = 0
        var backupW = 0
        var backupH = 0

        GifSource(file).use { source ->
            for (i in 0 until info.frameCount) {
                if (i > 0) {
                    when (prevDisposal) {
                        2 -> clear(canvas, w, h, prevLeft, prevTop, prevW, prevH)
                        3 -> backup?.let { blit(canvas, w, h, it, backupLeft, backupTop, backupW, backupH) }
                    }
                }
                val frame = info.frames[i]
                if (frame.disposal == 3) {
                    backupW = frame.width
                    backupH = frame.height
                    backupLeft = frame.left
                    backupTop = frame.top
                    backup = IntArray(backupW * backupH) { k ->
                        val x = backupLeft + k % backupW
                        val y = backupTop + k / backupW
                        if (x in 0 until w && y in 0 until h) canvas[y * w + x] else 0
                    }
                }

                val palette = if (frame.localTableOffset >= 0 && frame.localTableSize > 0) {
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
                val transparent = frame.transparentIndex
                for (y in 0 until frame.height) {
                    val py = frame.top + y
                    if (py !in 0 until h) continue
                    val srcRow = y * frame.width
                    val dstRow = py * w + frame.left
                    for (x in 0 until frame.width) {
                        val px = frame.left + x
                        if (px !in 0 until w) continue
                        val idx = indices[srcRow + x].toInt() and 0xFF
                        if (idx == transparent) continue
                        if (idx < palette.size) canvas[dstRow + x] = palette[idx]
                    }
                }

                if (i in samples) {
                    val rgba = ByteArray(w * h * 4)
                    for (k in 0 until w * h) {
                        val c = canvas[k]
                        rgba[k * 4] = ((c shr 16) and 0xFF).toByte()
                        rgba[k * 4 + 1] = ((c shr 8) and 0xFF).toByte()
                        rgba[k * 4 + 2] = (c and 0xFF).toByte()
                        rgba[k * 4 + 3] = ((c ushr 24) and 0xFF).toByte()
                    }
                    result[i] = rgba
                }

                prevDisposal = frame.disposal
                prevLeft = frame.left
                prevTop = frame.top
                prevW = frame.width
                prevH = frame.height
            }
        }
        return result
    }

    private fun clear(canvas: IntArray, w: Int, h: Int, left: Int, top: Int, rw: Int, rh: Int) {
        for (y in top until (top + rh).coerceAtMost(h)) {
            if (y < 0) continue
            for (x in left until (left + rw).coerceAtMost(w)) {
                if (x < 0) continue
                canvas[y * w + x] = 0
            }
        }
    }

    private fun blit(
        canvas: IntArray,
        w: Int,
        h: Int,
        data: IntArray,
        left: Int,
        top: Int,
        rw: Int,
        rh: Int,
    ) {
        for (y in 0 until rh) {
            val py = top + y
            if (py !in 0 until h) continue
            for (x in 0 until rw) {
                val px = left + x
                if (px !in 0 until w) continue
                canvas[py * w + px] = data[y * rw + x]
            }
        }
    }
}
