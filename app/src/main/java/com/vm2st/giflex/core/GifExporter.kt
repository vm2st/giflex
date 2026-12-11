package com.vm2st.giflex.core

import java.io.File
import java.io.OutputStream

/**
 * Экспорт отредактированной последовательности кадров в новый GIF.
 * Рендерит кадры в уменьшенном (по требованию) размере и кодирует потоком,
 * поэтому не хранит всю анимацию в памяти.
 */
object GifExporter {

    fun export(
        file: File,
        info: GifInfo,
        sourceFrames: List<Int>,
        delaysMs: List<Int>,
        maxDimension: Int,
        loopCount: Int,
        output: OutputStream,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean,
    ): Boolean {
        if (sourceFrames.isEmpty()) return false
        val source = GifSource(file)
        val renderer = try {
            GifRenderer(
                info = info,
                source = source,
                maxDimension = maxDimension,
                checkpointBudgetBytes = 24L * 1024 * 1024,
            )
        } catch (t: Throwable) {
            source.close()
            throw t
        }

        try {
            val encoder = GifEncoder(output, renderer.width, renderer.height, loopCount)
            encoder.writeHeader()
            val buffer = IntArray(renderer.width * renderer.height)
            val total = sourceFrames.size

            for (i in sourceFrames.indices) {
                if (isCancelled()) return false
                val src = sourceFrames[i].coerceIn(0, info.frameCount - 1)
                val base = i.toFloat() / total
                val span = 1f / total
                renderer.renderTo(src) { done, steps ->
                    onProgress((base + span * (done.toFloat() / steps.coerceAtLeast(1))).coerceIn(0f, 1f))
                }
                renderer.copyPixelsInto(buffer)
                encoder.writeFrame(buffer, delaysMs.getOrElse(i) { 100 })
                onProgress(((i + 1).toFloat() / total).coerceIn(0f, 1f))
            }
            encoder.finish()
            return true
        } finally {
            renderer.close()
        }
    }
}
