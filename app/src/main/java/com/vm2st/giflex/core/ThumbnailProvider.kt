package com.vm2st.giflex.core

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/**
 * Миниатюры для таймлайна и полосы кадров. Собственный рендерер на 160 px
 * с большим числом чекпоинтов: маленькие снимки дешёвые, поэтому перемотка
 * по ленте почти мгновенная.
 */
class ThumbnailProvider(file: File, info: GifInfo) : Closeable {
    private val renderer = GifRenderer(
        info = info,
        source = GifSource(file),
        maxDimension = 160,
        checkpointBudgetBytes = 8L * 1024 * 1024,
    )
    private val mutex = Mutex()
    private val cache = object : LinkedHashMap<Int, Bitmap>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>?): Boolean =
            size > 240
    }

    suspend fun get(frame: Int): Bitmap? = mutex.withLock {
        cache[frame]?.let { return@withLock it }
        val bmp = withContext(Dispatchers.Default) { renderer.renderFrameCopy(frame) }
        if (bmp != null) cache[frame] = bmp
        bmp
    }

    override fun close() {
        renderer.close()
    }
}
