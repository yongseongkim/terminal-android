package com.personal.terminal.domain.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeCompositionEngineTest {

    @Test
    fun finishComposingThenSpaceFlushesComposingSyllableWithoutDroppingCharacters() {
        val engine = ImeCompositionEngine()

        assertEquals("", engine.setComposingText("ㅇ"))
        assertEquals("ㅇ", engine.composingText)
        assertEquals("", engine.setComposingText("아"))
        assertEquals("", engine.setComposingText("안"))
        assertEquals("안", engine.composingText)

        // 삼성 키보드가 스페이스 직전에 finishComposingText() 다음 commitText(" ")를 호출하는 패턴을 검증한다.
        assertEquals("안", engine.finishComposing())
        assertEquals("", engine.composingText)
        assertEquals(" ", engine.commitText(" "))
    }

    @Test
    fun commitTextReplacesComposingWithoutDuplication() {
        val engine = ImeCompositionEngine()

        engine.setComposingText("녕")
        // commitText("녕 ")은 기존 조합 텍스트("녕")를 대체하므로 중복 전송하지 않고 그대로 내보낸다.
        assertEquals("녕 ", engine.commitText("녕 "))
        assertEquals("", engine.composingText)

        // 조합 텍스트를 빈 문자열로 대체(마지막 자모 지우기)해도 아무것도 전송하지 않는다.
        engine.setComposingText("ㅎ")
        assertEquals("", engine.commitText(""))
        assertEquals("", engine.composingText)
    }

    @Test
    fun keyEventSpaceOrEnterFlushesPendingComposingTextFirst() {
        val engine = ImeCompositionEngine()
        engine.setComposingText("한")

        val onSpace = engine.flushBeforeKey()
        assertEquals("한", onSpace)
        assertEquals("", engine.composingText)

        // 이미 비어 있으면 빈 문자열을 반환한다.
        assertEquals("", engine.flushBeforeKey())
    }

    @Test
    fun deleteSurroundingConsumesComposingFirstAndReturnsRemoteBackspaceCount() {
        val engine = ImeCompositionEngine()

        // 조합 중인 텍스트가 없으면 원격 백스페이스 1회를 요청한다.
        assertEquals(1, engine.deleteBefore(1))

        // 조합 중인 텍스트가 2글자이고 1글자 지우기 요청이면 조합 버퍼만 줄이고 원격 백스페이스는 0회다.
        engine.setComposingText("ab")
        assertEquals(0, engine.deleteBefore(1))
        assertEquals("a", engine.composingText)

        // 남은 조합 1글자보다 큰 2글자 지우기 요청이면 조합을 비우고 초과분 1회만 원격 백스페이스로 넘긴다.
        assertEquals(1, engine.deleteBefore(2))
        assertEquals("", engine.composingText)
    }

    @Test
    fun backspaceKeyConsumesLocalComposingBeforeSendingRemoteBackspace() {
        val engine = ImeCompositionEngine()
        engine.setComposingText("ls")

        assertFalse(engine.onBackspaceKeyShouldSendRemote())
        assertEquals("l", engine.composingText)

        assertFalse(engine.onBackspaceKeyShouldSendRemote())
        assertEquals("", engine.composingText)

        assertTrue(engine.onBackspaceKeyShouldSendRemote())
    }

    @Test
    fun activeModifierCommitsSingleCharImmediatelyInsteadOfBuffering() {
        val engine = ImeCompositionEngine()

        // Ctrl/Alt 수정자가 켜진 상태에서 단일 문자가 setComposingText로 들어오면 즉시 전송한다.
        assertEquals("c", engine.setComposingText("c", modifierActive = true))
        assertEquals("", engine.composingText)
    }
}
