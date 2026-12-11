package com.vm2st.giflex.core

/** Быстрый перевод время <-> кадр. Префиксные суммы задержек, поиск двоичный. */
class GifTimeline(val info: GifInfo) {
    private val starts = LongArray(info.frameCount + 1)

    init {
        var acc = 0L
        for (i in 0 until info.frameCount) {
            starts[i] = acc
            acc += info.frames[i].delayMs
        }
        starts[info.frameCount] = acc
    }

    val durationMs: Long get() = starts[info.frameCount]

    fun timeOfFrame(frame: Int): Long {
        if (starts.isEmpty()) return 0
        return starts[frame.coerceIn(0, info.frameCount - 1)]
    }

    fun delayOfFrame(frame: Int): Int = info.frames[frame.coerceIn(0, info.frameCount - 1)].delayMs

    /** Кадр, который отображается в момент [timeMs]. */
    fun frameAtTime(timeMs: Long): Int {
        if (info.frameCount <= 1) return 0
        val t = timeMs.coerceIn(0, (durationMs - 1).coerceAtLeast(0))
        var lo = 0
        var hi = info.frameCount - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (starts[mid] <= t) lo = mid else hi = mid - 1
        }
        return lo
    }
}
