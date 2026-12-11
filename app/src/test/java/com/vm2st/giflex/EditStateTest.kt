package com.vm2st.giflex

import com.vm2st.giflex.editor.EditState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Чистые операции монтажа: обрезка, удаление, копирование, вставка, перенос, undo. */
class EditStateTest {

    private fun state(n: Int): EditState = EditState.fromDelays(List(n) { 100 })

    private fun sources(state: EditState): List<Int> = state.frames.map { it.source }

    @Test
    fun keepSelection_trimsEverythingElse() {
        val edited = state(5).select(1, 3).keepSelection()
        assertEquals(listOf(1, 2, 3), sources(edited))
        assertEquals(0, edited.selLo)
        assertEquals(2, edited.selHi)
        assertTrue(edited.dirty)
        assertEquals(1, edited.undo.size)
    }

    @Test
    fun deleteSelection_removesRangeAndKeepsNeighbours() {
        val edited = state(5).select(1, 3).deleteSelection()
        assertEquals(listOf(0, 4), sources(edited))
        assertEquals(1, edited.playhead)
        assertEquals(1, edited.selLo)
        assertEquals(1, edited.selHi)
    }

    @Test
    fun copyThenPaste_insertsAtPlayhead() {
        val copied = state(5).select(0, 1).copySelection()
        assertEquals(listOf(0, 1), copied.clipboard.map { it.source })

        val pasted = copied.setPlayhead(3).paste()
        assertEquals(listOf(0, 1, 2, 0, 1, 3, 4), sources(pasted))
        assertEquals(3, pasted.selLo)
        assertEquals(4, pasted.selHi)
        assertTrue(pasted.dirty)
    }

    @Test
    fun cut_removesAndKeepsClipboard() {
        val edited = state(5).select(1, 2).cutSelection()
        assertEquals(listOf(0, 3, 4), sources(edited))
        assertEquals(listOf(1, 2), edited.clipboard.map { it.source })
    }

    @Test
    fun moveLeftAndRight_shiftSelectionByOneFrame() {
        val left = state(5).select(1, 2).moveLeft()
        assertEquals(listOf(1, 2, 0, 3, 4), sources(left))
        assertEquals(0, left.selLo)
        assertEquals(1, left.selHi)

        val right = state(5).select(0, 1).moveRight()
        assertEquals(listOf(2, 0, 1, 3, 4), sources(right))
        assertEquals(1, right.selLo)
        assertEquals(2, right.selHi)
    }

    @Test
    fun moveLeftAtStart_isNoOp() {
        val original = state(5).select(0, 1)
        assertTrue(original.moveLeft() === original)
    }

    @Test
    fun moveSelectionTo_placesBlockAtRequestedPosition() {
        val toEnd = state(5).select(1, 2).moveSelectionTo(3)
        assertEquals(listOf(0, 3, 4, 1, 2), sources(toEnd))
        assertEquals(3, toEnd.selLo)
        assertEquals(4, toEnd.selHi)
        assertEquals(3, toEnd.playhead)

        val toStart = state(5).select(2, 3).moveSelectionTo(0)
        assertEquals(listOf(2, 3, 0, 1, 4), sources(toStart))
        assertEquals(0, toStart.selLo)
        assertEquals(1, toStart.selHi)
    }

    @Test
    fun moveSelectionTo_clampsTooFarRight() {
        val moved = state(5).select(1, 2).moveSelectionTo(99)
        assertEquals(listOf(0, 3, 4, 1, 2), sources(moved))
        assertEquals(3, moved.selLo)
        assertEquals(4, moved.selHi)
    }

    @Test
    fun moveSelectionToSamePosition_isNoOp() {
        val original = state(5).select(1, 2)
        assertTrue(original.moveSelectionTo(1) === original)
    }

    @Test
    fun undo_restoresPreviousStateAndDirtyFlag() {
        val original = state(5)
        val trimmed = original.select(1, 3).keepSelection()
        val undone = trimmed.undoLast()
        assertEquals(sources(original), sources(undone))
        assertFalse(undone.dirty)
        assertEquals(0, undone.undo.size)
    }

    @Test
    fun deleteAll_frames_keepsUndoWorking() {
        val edited = state(4).select(0, 3).deleteSelection()
        assertEquals(0, edited.count)
        assertTrue(edited.dirty)

        val undone = edited.undoLast()
        assertEquals(listOf(0, 1, 2, 3), sources(undone))
        assertFalse(undone.dirty)
    }

    @Test
    fun delaysFollowFrames() {
        val delays = listOf(50, 60, 70, 80)
        val state = EditState.fromDelays(delays, playhead = 2)
        assertEquals(260L, state.totalMs)
        assertEquals(2, state.playhead)
        assertEquals(2, state.selLo)
        assertEquals(2, state.selHi)
        assertEquals(delays, state.frames.map { it.delayMs })
    }
}
