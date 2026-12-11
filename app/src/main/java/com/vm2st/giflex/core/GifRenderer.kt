package com.vm2st.giflex.core

import android.graphics.Bitmap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Прямоугольник кадра в координатах выходного (уменьшенного) полотна. */
class OutRect(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
    val width: Int get() = x1 - x0
    val height: Int get() = y1 - y0
    val area: Int get() = max(0, width) * max(0, height)
    fun isEmpty(): Boolean = width <= 0 || height <= 0
}

/**
 * Рендерер анимации с «чекпоинтами» (снимками полотна). Позволяет:
 *  - проигрывать кадры последовательно без повторного декодирования (чекпоинты + кэш);
 *  - прыгать в любое место, восстанавливаясь от ближайшего чекпоинта и перематывая вперёд;
 *  - держать память ограниченной: полотно рендерится в уменьшенном размере.
 *
 * Экземпляр не потокобезопасен по состоянию, но методы синхронизированы — можно
 * вызывать из фонового потока и из корутин.
 */
class GifRenderer(
    val info: GifInfo,
    private val source: GifSource,
    maxDimension: Int = 720,
    checkpointBudgetBytes: Long = 32L * 1024 * 1024,
) {
    val width: Int
    val height: Int
    private val scale: Float

    init {
        val longest = max(info.width, info.height).coerceAtLeast(1)
        scale = if (maxDimension <= 0) 1f else min(1f, maxDimension.toFloat() / longest)
        width = max(1, (info.width * scale).roundToInt())
        height = max(1, (info.height * scale).roundToInt())
    }

    /** Нужен ли был даунскейл. */
    val isDownscaled: Boolean get() = width != info.width || height != info.height

    private val rects: Array<OutRect> = Array(info.frameCount) { mapFrame(info.frames[it]) }
    private var canvas = IntArray(width * height)
    private var canvasFrame = -1
    private var pendingDisposal = 0
    private var pendingRect: OutRect? = null
    private var pendingBackup: IntArray? = null

    private class Checkpoint(
        val canvas: IntArray,
        val disposal: Int,
        val rect: OutRect?,
        val backup: IntArray?,
    )

    private val pixelBytes = (width.toLong() * height * 4).coerceAtLeast(1)
    private val maxCheckpoints: Int = (checkpointBudgetBytes / pixelBytes).toInt().coerceIn(2, 256)
    val checkpointStep: Int = max(1, ceil(info.frameCount / maxCheckpoints.toDouble()).toInt())

    private val checkpoints = LinkedHashMap<Int, Checkpoint>()
    private val pool = ArrayDeque<Bitmap>()

    /** Полотно после последнего отрендеренного кадра (ARGB). */
    fun pixels(): IntArray = canvas

    fun frameCount(): Int = info.frameCount

    fun frameDelayMs(index: Int): Int = info.frames[index.coerceIn(0, info.frameCount - 1)].delayMs

    fun totalDurationMs(): Long = info.durationMs

    fun timeOfFrame(index: Int): Long {
        var sum = 0L
        val end = index.coerceIn(0, info.frameCount)
        for (i in 0 until end) sum += info.frames[i].delayMs
        return sum
    }

    @Synchronized
    fun renderTo(index: Int, onProgress: ((done: Int, total: Int) -> Unit)? = null): Boolean {
        if (index !in 0 until info.frameCount) return false
        if (canvasFrame == index) {
            onProgress?.invoke(1, 1)
            return true
        }
        if (canvasFrame > index || canvasFrame < 0) {
            restore(index)
        }
        val startFrame = canvasFrame
        val totalSteps = (index - startFrame).coerceAtLeast(1)
        var done = 0
        while (canvasFrame < index) {
            advanceOne()
            done++
            if (done % 8 == 0) onProgress?.invoke(done, totalSteps)
        }
        onProgress?.invoke(totalSteps, totalSteps)
        return true
    }

    /** Отрендерить кадр и вернуть битмап из пула (для воспроизведения). */
    @Synchronized
    fun renderFrame(index: Int, onProgress: ((Int, Int) -> Unit)? = null): Bitmap? {
        if (!renderTo(index, onProgress)) return null
        while (pool.size < 4) {
            pool.addLast(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888))
        }
        val bmp = pool.removeFirst()
        bmp.setPixels(canvas, 0, width, 0, 0, width, height)
        pool.addLast(bmp)
        return bmp
    }

    /** Копия текущего полотна — для кэшей/миниатюр (битмап не переиспользуется). */
    @Synchronized
    fun renderFrameCopy(index: Int, onProgress: ((Int, Int) -> Unit)? = null): Bitmap? {
        if (!renderTo(index, onProgress)) return null
        return Bitmap.createBitmap(canvas, width, height, Bitmap.Config.ARGB_8888)
    }

    /** Скопировать текущее полотно в массив, размеры должны совпадать. */
    @Synchronized
    fun copyPixelsInto(dest: IntArray) {
        System.arraycopy(canvas, 0, dest, 0, min(dest.size, canvas.size))
    }

    @Synchronized
    fun currentFrame(): Int = canvasFrame

    private fun mapFrame(frame: GifFrame): OutRect {
        if (frame.width <= 0 || frame.height <= 0) return OutRect(0, 0, 0, 0)
        val x0 = (frame.left.toLong() * width / info.width).toInt().coerceIn(0, width)
        val y0 = (frame.top.toLong() * height / info.height).toInt().coerceIn(0, height)
        val x1 = ceil((frame.left + frame.width).toLong() * width / info.width.toDouble())
            .toInt().coerceIn(x0, width)
        val y1 = ceil((frame.top + frame.height).toLong() * height / info.height.toDouble())
            .toInt().coerceIn(y0, height)
        return OutRect(x0, y0, x1, y1)
    }

    private fun restore(target: Int) {
        var best: Int? = null
        for (key in checkpoints.keys) {
            if (key <= target && (best == null || key > best)) best = key
        }
        val cp = best?.let { checkpoints[it] }
        if (cp != null) {
            if (canvas.size != cp.canvas.size) canvas = IntArray(cp.canvas.size)
            System.arraycopy(cp.canvas, 0, canvas, 0, canvas.size)
            canvasFrame = best!!
            pendingDisposal = cp.disposal
            pendingRect = cp.rect
            pendingBackup = cp.backup?.copyOf()
        } else {
            canvas.fill(0)
            canvasFrame = -1
            pendingDisposal = 0
            pendingRect = null
            pendingBackup = null
        }
    }

    private fun advanceOne() {
        // Сначала применяем способ удаления предыдущего кадра.
        if (canvasFrame >= 0 && pendingRect != null) {
            when (pendingDisposal) {
                2 -> clearRect(pendingRect!!)
                3 -> pendingBackup?.let { blit(pendingRect!!, it) }
            }
        }
        val next = canvasFrame + 1
        if (next >= info.frameCount) return
        val frame = info.frames[next]
        val rect = rects[next]

        val backup = if (frame.disposal == 3 && !rect.isEmpty()) copyRect(rect) else null
        drawFrame(frame, rect)

        canvasFrame = next
        pendingDisposal = frame.disposal
        pendingRect = rect
        pendingBackup = backup

        if (next == 0 || next % checkpointStep == 0) {
            storeCheckpoint(next)
        }
    }

    private fun storeCheckpoint(frame: Int) {
        if (checkpoints.size >= maxCheckpoints) {
            val it = checkpoints.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
        checkpoints[frame] = Checkpoint(
            canvas = canvas.copyOf(),
            disposal = pendingDisposal,
            rect = pendingRect,
            backup = pendingBackup?.copyOf(),
        )
    }

    private fun drawFrame(frame: GifFrame, rect: OutRect) {
        if (rect.isEmpty()) return
        val palette = if (frame.localTableOffset >= 0 && frame.localTableSize > 0) {
            source.readTable(frame.localTableOffset, frame.localTableSize)
        } else {
            info.globalTable ?: return
        }
        if (palette.isEmpty()) return
        val indices = LzwDecoder.decode(
            data = source.readFrameData(frame),
            minCodeSize = frame.lzwMinCodeSize,
            width = frame.width,
            height = frame.height,
            interlaced = frame.interlaced,
        )
        if (indices.isEmpty()) return

        val transparent = frame.transparentIndex
        val tw = rect.width
        val th = rect.height
        val x0 = rect.x0
        val y0 = rect.y0

        // Быстрый путь: рендер в оригинальном размере — копируем строки.
        if (width == info.width && height == info.height) {
            var ty = 0
            while (ty < th) {
                val sy = (ty * frame.height) / th
                var sx = 0
                val srcRow = sy * frame.width
                val dstRow = (y0 + ty) * width + x0
                if (transparent < 0) {
                    while (sx < tw) {
                        val idx = indices[srcRow + (sx * frame.width) / tw].toInt() and 0xFF
                        canvas[dstRow + sx] = if (idx < palette.size) palette[idx] else 0
                        sx++
                    }
                } else {
                    while (sx < tw) {
                        val idx = indices[srcRow + (sx * frame.width) / tw].toInt() and 0xFF
                        if (idx != transparent && idx < palette.size) {
                            canvas[dstRow + sx] = palette[idx]
                        }
                        sx++
                    }
                }
                ty++
            }
            return
        }

        // Общий путь с даунскейлом.
        val xMap = IntArray(tw) { (it * frame.width) / tw }
        var ty = 0
        while (ty < th) {
            val sy = (ty * frame.height) / th
            val srcRow = sy * frame.width
            val dstRow = (y0 + ty) * width + x0
            var tx = 0
            if (transparent < 0) {
                while (tx < tw) {
                    val idx = indices[srcRow + xMap[tx]].toInt() and 0xFF
                    canvas[dstRow + tx] = if (idx < palette.size) palette[idx] else 0
                    tx++
                }
            } else {
                while (tx < tw) {
                    val idx = indices[srcRow + xMap[tx]].toInt() and 0xFF
                    if (idx != transparent && idx < palette.size) {
                        canvas[dstRow + tx] = palette[idx]
                    }
                    tx++
                }
            }
            ty++
        }
    }

    private fun clearRect(rect: OutRect) {
        if (rect.isEmpty()) return
        for (y in rect.y0 until min(rect.y1, height)) {
            val row = y * width
            for (x in rect.x0 until min(rect.x1, width)) canvas[row + x] = 0
        }
    }

    private fun copyRect(rect: OutRect): IntArray {
        val w = rect.width.coerceAtLeast(0)
        val h = rect.height.coerceAtLeast(0)
        val out = IntArray(w * h)
        if (w == 0 || h == 0) return out
        for (y in 0 until h) {
            val srcRow = (rect.y0 + y) * width + rect.x0
            System.arraycopy(canvas, srcRow, out, y * w, w)
        }
        return out
    }

    private fun blit(rect: OutRect, data: IntArray) {
        val w = rect.width.coerceAtLeast(0)
        val h = rect.height.coerceAtLeast(0)
        if (w == 0 || h == 0) return
        for (y in 0 until h) {
            val dstRow = (rect.y0 + y) * width + rect.x0
            System.arraycopy(data, y * w, canvas, dstRow, w)
        }
    }

    @Synchronized
    fun close() {
        pool.clear()
        checkpoints.clear()
        source.close()
    }
}
