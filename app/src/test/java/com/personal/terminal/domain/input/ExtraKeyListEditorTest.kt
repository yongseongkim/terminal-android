package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.BarMode
import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.KeyChord
import org.junit.Assert.assertEquals
import org.junit.Test

class ExtraKeyListEditorTest {

    private val sampleKeys = listOf(
        ExtraKeyButton("t0", BarMode.TMUX, "^B", ExtraKeyAction.TmuxPrefix, 0),
        ExtraKeyButton("t1", BarMode.TMUX, "Win ◀", ExtraKeyAction.TmuxMacro(KeyChord.Literal("p")), 1),
        ExtraKeyButton("t2", BarMode.TMUX, "Win ▶", ExtraKeyAction.TmuxMacro(KeyChord.Literal("n")), 2),
        ExtraKeyButton("s0", BarMode.STANDARD, "Esc", ExtraKeyAction.Chord(KeyChord.parse("ESC").getOrThrow()), 0),
        ExtraKeyButton("s1", BarMode.STANDARD, "Tab", ExtraKeyAction.Chord(KeyChord.parse("TAB").getOrThrow()), 1),
    )

    @Test
    fun moveUpSwapsWithinSameBarModeAndNormalizesOrderIndices() {
        val updated = ExtraKeyListEditor.moveUp(sampleKeys, "t2")
        val tmuxIds = updated.filter { it.barMode == BarMode.TMUX }.sortedBy { it.orderIndex }.map { it.id }
        val stdIds = updated.filter { it.barMode == BarMode.STANDARD }.sortedBy { it.orderIndex }.map { it.id }

        assertEquals(listOf("t0", "t2", "t1"), tmuxIds)
        assertEquals(listOf(0, 1, 2), updated.filter { it.barMode == BarMode.TMUX }.map { it.orderIndex })
        assertEquals(listOf("s0", "s1"), stdIds)
    }

    @Test
    fun moveUpAtFirstIndexAndMoveDownAtLastIndexAreNoOps() {
        assertEquals(
            listOf("t0", "t1", "t2"),
            ExtraKeyListEditor.moveUp(sampleKeys, "t0").filter { it.barMode == BarMode.TMUX }.map { it.id },
        )
        assertEquals(
            listOf("t0", "t1", "t2"),
            ExtraKeyListEditor.moveDown(sampleKeys, "t2").filter { it.barMode == BarMode.TMUX }.map { it.id },
        )
    }

    @Test
    fun moveDownSwapsWithNextItemInSameBarMode() {
        val updated = ExtraKeyListEditor.moveDown(sampleKeys, "s0")
        val stdIds = updated.filter { it.barMode == BarMode.STANDARD }.sortedBy { it.orderIndex }.map { it.id }
        assertEquals(listOf("s1", "s0"), stdIds)
        assertEquals(listOf(0, 1), updated.filter { it.barMode == BarMode.STANDARD }.map { it.orderIndex })
    }

    @Test
    fun upsertEditsExistingButtonInPlaceOrMovesAcrossBarModesCleanly() {
        val edited = sampleKeys[1].copy(
            label = "Prev",
            action = ExtraKeyAction.TmuxMacro(KeyChord.Literal("k")),
        )
        val inPlace = ExtraKeyListEditor.upsert(sampleKeys, edited)
        val tmuxInPlace = inPlace.filter { it.barMode == BarMode.TMUX }.sortedBy { it.orderIndex }
        assertEquals(listOf("t0", "t1", "t2"), tmuxInPlace.map { it.id })
        assertEquals("Prev", tmuxInPlace[1].label)

        // 다른 바(TMUX -> STANDARD)로 옮기면 양쪽 바의 orderIndex가 0부터 다시 정규화된다.
        val movedBar = edited.copy(barMode = BarMode.STANDARD)
        val crossBar = ExtraKeyListEditor.upsert(sampleKeys, movedBar)
        val tmuxAfter = crossBar.filter { it.barMode == BarMode.TMUX }.sortedBy { it.orderIndex }
        val stdAfter = crossBar.filter { it.barMode == BarMode.STANDARD }.sortedBy { it.orderIndex }
        assertEquals(listOf("t0", "t2"), tmuxAfter.map { it.id })
        assertEquals(listOf(0, 1), tmuxAfter.map { it.orderIndex })
        assertEquals(listOf("s0", "s1", "t1"), stdAfter.map { it.id })
        assertEquals(listOf(0, 1, 2), stdAfter.map { it.orderIndex })
    }

    @Test
    fun removeDeletesTargetAndReindexesRemainingItems() {
        val updated = ExtraKeyListEditor.remove(sampleKeys, "t1")
        val tmux = updated.filter { it.barMode == BarMode.TMUX }.sortedBy { it.orderIndex }
        assertEquals(listOf("t0", "t2"), tmux.map { it.id })
        assertEquals(listOf(0, 1), tmux.map { it.orderIndex })
    }
}
