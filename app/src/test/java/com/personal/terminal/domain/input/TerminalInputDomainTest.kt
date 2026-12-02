package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.HardwareKeyboardBarMode
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.SpecialKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalInputDomainTest {

    @Test
    fun encoderBuildsTwoChunkTmuxMacrosUsingActivePrefix() {
        val ctrlX = KeyChord.Ctrl("X")
        val chunks = TmuxInputEncoder.encodeTmuxMacro(ctrlX, KeyChord.Literal("l"))
        assertEquals(2, chunks.size)
        assertArrayEquals(byteArrayOf(0x18), chunks[0])
        assertArrayEquals("l".toByteArray(), chunks[1])

        val jumpChunks = TmuxInputEncoder.encodeWindowJump(KeyChord.Ctrl("B"), 3)
        assertEquals(2, jumpChunks.size)
        assertArrayEquals(byteArrayOf(0x02), jumpChunks[0])
        assertArrayEquals("3".toByteArray(), jumpChunks[1])
    }

    @Test
    fun encoderHandlesAllExtraKeyActionVariantsWithoutRawStrings() {
        val prefixBtn = ExtraKeyButton("p", "^B", ExtraKeyAction.TmuxPrefix, 0)
        assertArrayEquals(
            byteArrayOf(0x18),
            TmuxInputEncoder.encodeButton(prefixBtn, KeyChord.Ctrl("X")).single(),
        )

        val pickerBtn = ExtraKeyButton("j", "#", ExtraKeyAction.WindowJumpPicker, 1)
        assertTrue(TmuxInputEncoder.encodeButton(pickerBtn, KeyChord.Ctrl("B")).isEmpty())

        val ctrlBtn = ExtraKeyButton("c", "Ctrl", ExtraKeyAction.ModifierCtrl, 2)
        val altBtn = ExtraKeyButton("a", "Alt", ExtraKeyAction.ModifierAlt, 3)
        assertTrue(TmuxInputEncoder.encodeButton(ctrlBtn, KeyChord.Ctrl("B")).isEmpty())
        assertTrue(TmuxInputEncoder.encodeButton(altBtn, KeyChord.Ctrl("B")).isEmpty())

        val literalBtn = ExtraKeyButton("l", "gs", ExtraKeyAction.LiteralText("git status\\n"), 4)
        assertArrayEquals(
            "git status\r".toByteArray(),
            TmuxInputEncoder.encodeButton(literalBtn, KeyChord.Ctrl("B")).single(),
        )
    }

    @Test
    fun defaultExtraKeysUnifyEssentialChordsArrowsAndTmuxMacrosInSingleContiguousList() {
        val defaults = TmuxInputEncoder.defaultExtraKeys()
        assertEquals(defaults.indices.toList(), defaults.map { it.orderIndex })
        assertEquals(defaults.size, defaults.map { it.id }.toSet().size)

        val actions = defaults.map { it.action }
        assertTrue(ExtraKeyAction.ModifierCtrl in actions)
        assertTrue(ExtraKeyAction.ModifierAlt in actions)
        assertTrue(ExtraKeyAction.TmuxPrefix in actions)
        assertTrue(ExtraKeyAction.Chord(KeyChord.Ctrl("W")) in actions)
        assertTrue(ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.LEFT)) in actions)
        assertTrue(ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.RIGHT)) in actions)
        assertTrue(ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.UP)) in actions)
        assertTrue(ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.DOWN)) in actions)
    }

    @Test
    fun uiReducerPreventsSimultaneousOverlays() {
        var state = TerminalUiState()
        assertEquals(ExtraBarOverlay.None, state.overlay)

        state = TerminalUiReducer.reduce(state, TerminalUiEvent.ToggleWindowJumpStrip)
        assertEquals(ExtraBarOverlay.WindowJumpStrip, state.overlay)

        // 복사 모드 진입 시 기존 0~9 오버레이를 대체한다.
        state = TerminalUiReducer.reduce(state, TerminalUiEvent.EnterCopyMode)
        assertEquals(ExtraBarOverlay.CopyModeControls, state.overlay)

        state = TerminalUiReducer.reduce(state, TerminalUiEvent.ToggleWindowJumpStrip)
        assertEquals(ExtraBarOverlay.WindowJumpStrip, state.overlay)

        // 0~9 오버레이가 열린 상태에서 다시 토글하면 닫힌다.
        state = TerminalUiReducer.reduce(state, TerminalUiEvent.ToggleWindowJumpStrip)
        assertEquals(ExtraBarOverlay.None, state.overlay)
    }

    @Test
    fun uiReducerTransitionsModifierStatesForOneShotAndLockedModes() {
        var state = TerminalUiState()

        state = TerminalUiReducer.reduce(state, TerminalUiEvent.TapCtrl)
        assertEquals(ModifierState.ARMED, state.ctrlState)
        assertTrue(state.ctrlState.isActive)

        // 1회 고정(ARMED)은 키 입력 후 자동 해제된다.
        state = TerminalUiReducer.reduce(state, TerminalUiEvent.ConsumeTransientModifiers)
        assertEquals(ModifierState.OFF, state.ctrlState)

        // 두 번 탭 잠금(LOCKED)은 키 입력 후에도 유지된다.
        state = TerminalUiReducer.reduce(state, TerminalUiEvent.DoubleTapAlt)
        assertEquals(ModifierState.LOCKED, state.altState)
        state = TerminalUiReducer.reduce(state, TerminalUiEvent.ConsumeTransientModifiers)
        assertEquals(ModifierState.LOCKED, state.altState)

        // 잠금 상태에서 한 번 더 탭하면 해제된다.
        state = TerminalUiReducer.reduce(state, TerminalUiEvent.TapAlt)
        assertEquals(ModifierState.OFF, state.altState)
    }

    @Test
    fun uiStateComputesHardwareKeyboardBarVisibility() {
        val state = TerminalUiState()

        assertFalse(state.shouldShowExtraBar(hasHardwareKeyboard = true, HardwareKeyboardBarMode.AUTO_HIDE))
        assertTrue(state.shouldShowExtraBar(hasHardwareKeyboard = true, HardwareKeyboardBarMode.ALWAYS_SHOW))
        assertTrue(state.shouldShowExtraBar(hasHardwareKeyboard = false, HardwareKeyboardBarMode.AUTO_HIDE))
        assertFalse(state.shouldShowSoftKeyboard(hasHardwareKeyboard = true))

        val forced = TerminalUiReducer.reduce(state, TerminalUiEvent.ToggleExtraBarOverride)
        assertTrue(forced.shouldShowExtraBar(hasHardwareKeyboard = true, HardwareKeyboardBarMode.AUTO_HIDE))
    }

    @Test
    fun swipeClassifierAcceptsSameDirectionHorizontalSwipeAndRejectsPinchOrVerticalDrag() {
        val threshold = 72f

        assertEquals(
            SwipeDirection.LEFT,
            TwoFingerSwipeClassifier.classify(dx1 = -90f, dy1 = 5f, dx2 = -80f, dy2 = -4f, thresholdPx = threshold),
        )
        assertEquals(
            SwipeDirection.RIGHT,
            TwoFingerSwipeClassifier.classify(dx1 = 85f, dy1 = 10f, dx2 = 95f, dy2 = -8f, thresholdPx = threshold),
        )
        // 반대 방향 핀치 줌은 스와이프로 판정하지 않는다.
        assertNull(
            TwoFingerSwipeClassifier.classify(dx1 = -100f, dy1 = 0f, dx2 = 100f, dy2 = 0f, thresholdPx = threshold),
        )
        // 임계값 이하 이동은 무시한다.
        assertNull(
            TwoFingerSwipeClassifier.classify(dx1 = -70f, dy1 = 0f, dx2 = -70f, dy2 = 0f, thresholdPx = threshold),
        )
        // 수직 성분이 크면(수평 <= 수직 * 1.8) 스크롤로 보고 무시한다.
        assertNull(
            TwoFingerSwipeClassifier.classify(dx1 = 100f, dy1 = 70f, dx2 = 100f, dy2 = 70f, thresholdPx = threshold),
        )
    }
}
