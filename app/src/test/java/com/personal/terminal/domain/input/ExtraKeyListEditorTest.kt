package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.KeyChord
import org.junit.Assert.assertEquals
import org.junit.Test

class ExtraKeyListEditorTest {

    private val sampleKeys = listOf(
        ExtraKeyButton("k0", "^B", ExtraKeyAction.TmuxPrefix, 0),
        ExtraKeyButton("k1", "^W", ExtraKeyAction.Chord(KeyChord.Ctrl("W")), 1),
        ExtraKeyButton("k2", "←", ExtraKeyAction.Chord(KeyChord.parse("LEFT").getOrThrow()), 2),
        ExtraKeyButton("k3", "Win ▶", ExtraKeyAction.TmuxMacro(KeyChord.Literal("n")), 3),
    )

    @Test
    fun moveUpSwapsWithPreviousShortcutAndNormalizesOrderIndices() {
        val updated = ExtraKeyListEditor.moveUp(sampleKeys, "k2")

        assertEquals(listOf("k0", "k2", "k1", "k3"), updated.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), updated.map { it.orderIndex })
    }

    @Test
    fun moveUpAtFirstIndexAndMoveDownAtLastIndexAreNoOps() {
        assertEquals(
            listOf("k0", "k1", "k2", "k3"),
            ExtraKeyListEditor.moveUp(sampleKeys, "k0").map { it.id },
        )
        assertEquals(
            listOf("k0", "k1", "k2", "k3"),
            ExtraKeyListEditor.moveDown(sampleKeys, "k3").map { it.id },
        )
    }

    @Test
    fun moveDownSwapsWithNextShortcutAcrossAnyActionKind() {
        val updated = ExtraKeyListEditor.moveDown(sampleKeys, "k1")

        assertEquals(listOf("k0", "k2", "k1", "k3"), updated.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), updated.map { it.orderIndex })
    }

    @Test
    fun upsertEditsExistingButtonInPlaceAndAppendsNewButtonAtEnd() {
        val edited = sampleKeys[1].copy(
            label = "Prev",
            action = ExtraKeyAction.TmuxMacro(KeyChord.Literal("p")),
        )
        val inPlace = ExtraKeyListEditor.upsert(sampleKeys, edited)
        assertEquals(listOf("k0", "k1", "k2", "k3"), inPlace.map { it.id })
        assertEquals("Prev", inPlace[1].label)
        assertEquals(listOf(0, 1, 2, 3), inPlace.map { it.orderIndex })

        val added = ExtraKeyButton("custom_1", "gs", ExtraKeyAction.LiteralText("git status\\n"), Int.MAX_VALUE)
        val appended = ExtraKeyListEditor.upsert(sampleKeys, added)
        assertEquals(listOf("k0", "k1", "k2", "k3", "custom_1"), appended.map { it.id })
        assertEquals(listOf(0, 1, 2, 3, 4), appended.map { it.orderIndex })
    }

    @Test
    fun removeDeletesTargetAndReindexesRemainingItems() {
        val updated = ExtraKeyListEditor.remove(sampleKeys, "k1")

        assertEquals(listOf("k0", "k2", "k3"), updated.map { it.id })
        assertEquals(listOf(0, 1, 2), updated.map { it.orderIndex })
    }

    @Test
    fun moveReordersItemAcrossMultiplePositionsAndIgnoresOutOfBounds() {
        val forward = ExtraKeyListEditor.move(sampleKeys, fromIndex = 0, toIndex = 3)
        assertEquals(listOf("k1", "k2", "k3", "k0"), forward.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), forward.map { it.orderIndex })

        val backward = ExtraKeyListEditor.move(sampleKeys, fromIndex = 3, toIndex = 1)
        assertEquals(listOf("k0", "k3", "k1", "k2"), backward.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), backward.map { it.orderIndex })

        assertEquals(sampleKeys, ExtraKeyListEditor.move(sampleKeys, fromIndex = -1, toIndex = 2))
        assertEquals(sampleKeys, ExtraKeyListEditor.move(sampleKeys, fromIndex = 1, toIndex = 99))
    }
}
