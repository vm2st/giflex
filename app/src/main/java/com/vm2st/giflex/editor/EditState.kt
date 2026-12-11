package com.vm2st.giflex.editor

/** Кадр в редактируемой последовательности: ссылка на исходный кадр + его задержка. */
data class EditFrame(val source: Int, val delayMs: Int)

data class EditSnapshot(
    val frames: List<EditFrame>,
    val playhead: Int,
    val selStart: Int,
    val selEnd: Int,
)

/**
 * Состояние монтажа: порядок кадров, выделение, буфер обмена и стек отмены.
 * Все операции чистые — возвращают новое состояние, ничего не мутируя.
 */
data class EditState(
    val frames: List<EditFrame>,
    val playhead: Int = 0,
    val selStart: Int = 0,
    val selEnd: Int = 0,
    val clipboard: List<EditFrame> = emptyList(),
    val undo: List<EditSnapshot> = emptyList(),
    val dirty: Boolean = false,
) {
    val count: Int get() = frames.size
    val selLo: Int get() = minOf(selStart, selEnd).coerceIn(0, (count - 1).coerceAtLeast(0))
    val selHi: Int get() = maxOf(selStart, selEnd).coerceIn(0, (count - 1).coerceAtLeast(0))
    val selSize: Int get() = if (count == 0) 0 else selHi - selLo + 1
    val totalMs: Long get() = frames.sumOf { it.delayMs.toLong() }

    fun sourceAt(index: Int): Int = frames[index.coerceIn(0, count - 1)].source

    private fun snapshot() = EditSnapshot(frames, playhead, selStart, selEnd)

    private fun withHistory(next: EditState): EditState {
        // На длинных анимациях (десятки тысяч кадров) 40 полных снимков
        // списка стоили бы десятки мегабайт, поэтому историю сокращаем.
        val limit = if (frames.size > 10_000) 12 else 40
        val history = (undo + snapshot()).takeLast(limit)
        return next.copy(undo = history, dirty = true)
    }

    fun undoLast(): EditState {
        if (undo.isEmpty()) return this
        val last = undo.last()
        return copy(
            frames = last.frames,
            playhead = last.playhead.coerceIn(0, (last.frames.size - 1).coerceAtLeast(0)),
            selStart = last.selStart,
            selEnd = last.selEnd,
            undo = undo.dropLast(1),
            dirty = undo.size > 1,
        )
    }

    fun select(lo: Int, hi: Int): EditState {
        if (count == 0) return this
        return copy(
            selStart = lo.coerceIn(0, count - 1),
            selEnd = hi.coerceIn(0, count - 1),
        )
    }

    fun setPlayhead(index: Int): EditState =
        copy(playhead = index.coerceIn(0, (count - 1).coerceAtLeast(0)))

    fun deleteSelection(): EditState {
        if (count == 0) return this
        val lo = selLo
        val hi = selHi
        val list = frames.toMutableList()
        list.subList(lo, hi + 1).clear()
        if (list.isEmpty()) {
            return withHistory(
                copy(
                    frames = emptyList(),
                    playhead = 0,
                    selStart = 0,
                    selEnd = 0,
                )
            )
        }
        val newPlayhead = lo.coerceIn(0, list.size - 1)
        return withHistory(
            copy(
                frames = list,
                playhead = newPlayhead,
                selStart = newPlayhead,
                selEnd = newPlayhead,
            )
        )
    }

    fun copySelection(): EditState {
        if (count == 0) return this
        return copy(clipboard = frames.subList(selLo, selHi + 1).toList())
    }

    fun cutSelection(): EditState {
        if (count == 0) return this
        val copied = copySelection().clipboard
        val deleted = deleteSelection()
        return deleted.copy(clipboard = copied)
    }

    fun paste(): EditState {
        if (clipboard.isEmpty()) return this
        val list = frames.toMutableList()
        val at = playhead.coerceIn(0, list.size)
        list.addAll(at, clipboard)
        return withHistory(
            copy(
                frames = list,
                selStart = at,
                selEnd = at + clipboard.size - 1,
                playhead = at,
            )
        )
    }

    fun duplicateSelection(): EditState {
        if (count == 0) return this
        val lo = selLo
        val hi = selHi
        val list = frames.toMutableList()
        val copies = frames.subList(lo, hi + 1).toList()
        list.addAll(hi + 1, copies)
        return withHistory(
            copy(
                frames = list,
                selStart = hi + 1,
                selEnd = hi + copies.size,
                playhead = hi + 1,
            )
        )
    }

    fun moveLeft(): EditState {
        val lo = selLo
        if (lo <= 0 || count <= 1) return this
        val hi = selHi
        val list = frames.toMutableList()
        val moved = list.removeAt(lo - 1)
        list.add(hi, moved)
        return withHistory(
            copy(
                frames = list,
                selStart = lo - 1,
                selEnd = hi - 1,
                playhead = (playhead - 1).coerceAtLeast(0),
            )
        )
    }

    fun moveRight(): EditState {
        val hi = selHi
        if (hi >= count - 1 || count <= 1) return this
        val lo = selLo
        val list = frames.toMutableList()
        val moved = list.removeAt(hi + 1)
        list.add(lo, moved)
        return withHistory(
            copy(
                frames = list,
                selStart = lo + 1,
                selEnd = hi + 1,
                playhead = (playhead + 1).coerceAtMost(count - 1),
            )
        )
    }

    /** Перенести выделение так, чтобы оно начиналось с индекса [target] в итоговом списке. */
    fun moveSelectionTo(target: Int): EditState {
        if (count <= 1) return this
        val lo = selLo
        val hi = selHi
        val size = hi - lo + 1
        val list = frames.toMutableList()
        val block = list.subList(lo, hi + 1).toList()
        val maxTarget = count - size
        val t = target.coerceIn(0, maxTarget)
        if (t == lo) return this
        list.subList(lo, hi + 1).clear()
        list.addAll(t, block)
        return withHistory(
            copy(
                frames = list,
                selStart = t,
                selEnd = t + size - 1,
                playhead = t,
            )
        )
    }

    /** Оставить в анимации только выделенные кадры (обрезка). */
    fun keepSelection(): EditState {
        if (count == 0) return this
        val kept = frames.subList(selLo, selHi + 1).toList()
        return withHistory(
            copy(
                frames = kept,
                playhead = 0,
                selStart = 0,
                selEnd = kept.size - 1,
            )
        )
    }

    /** Удалить всё до выделения и всё после него. */
    fun trimToSelection(): EditState = keepSelection()

    companion object {
        fun fromDelays(delays: List<Int>, playhead: Int = 0): EditState {
            val frames = delays.mapIndexed { index, delay -> EditFrame(index, delay) }
            val ph = playhead.coerceIn(0, (frames.size - 1).coerceAtLeast(0))
            return EditState(
                frames = frames,
                playhead = ph,
                selStart = ph,
                selEnd = ph,
            )
        }
    }
}
