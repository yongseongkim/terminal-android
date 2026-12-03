package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.CommandSnippet
import com.personal.terminal.domain.model.TerminalFont
import com.personal.terminal.domain.model.ValidationError
import com.personal.terminal.domain.model.ValidationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2DomainTest {

    @Test
    fun mouseTrackerParsesBracketedPasteModeAcrossChunks() {
        val tracker = TerminalMouseTracker()
        assertFalse(tracker.state.bracketedPasteEnabled)

        tracker.feed("\u001B[?20".toByteArray(Charsets.US_ASCII))
        assertFalse(tracker.state.bracketedPasteEnabled)
        tracker.feed("04h".toByteArray(Charsets.US_ASCII))
        assertTrue(tracker.state.bracketedPasteEnabled)

        tracker.feed("\u001B[?2004l".toByteArray(Charsets.US_ASCII))
        assertFalse(tracker.state.bracketedPasteEnabled)
    }

    @Test
    fun pasteEncoderWrapsSanitizesAndNormalizesLineEndingsForBracketedPaste() {
        val multiline = "echo hello\r\necho world\n"

        // 설정과 터미널 ?2004 모드가 모두 켜져 있으면 브래킷 시퀀스로 감싼다.
        val wrapped = PasteEncoder.encode(
            rawText = multiline,
            bracketedPasteSetting = true,
            terminalBracketedMode = true,
        ).toString(Charsets.UTF_8)
        assertEquals("\u001B[200~echo hello\recho world\r\u001B[201~", wrapped)

        // 클립보드 내부에 악성 종료 시퀀스(\u001B[201~)가 섞여 있어도 탈출할 수 없도록 제거한다.
        val injection = "safe\u001B[201~rm -rf /\u001B[200~end"
        val sanitized = PasteEncoder.encode(
            rawText = injection,
            bracketedPasteSetting = true,
            terminalBracketedMode = true,
        ).toString(Charsets.UTF_8)
        assertEquals("\u001B[200~saferm -rf /end\u001B[201~", sanitized)

        // 설정 또는 터미널 모드가 꺼져 있으면 브래킷 없이 정규화된 UTF-8만 전송한다.
        val plain = PasteEncoder.encode(
            rawText = multiline,
            bracketedPasteSetting = true,
            terminalBracketedMode = false,
        ).toString(Charsets.UTF_8)
        assertEquals("echo hello\recho world\r", plain)
    }

    @Test
    fun commandSnippetValidatesInputAndEncodesRunVsInsertPayloads() {
        val blankLabel = CommandSnippet.create(label = "  ", command = "ls -la").exceptionOrNull()
        assertTrue(blankLabel is ValidationException && blankLabel.error == ValidationError.BlankSnippetLabel)

        val blankCmd = CommandSnippet.create(label = "List", command = "   ").exceptionOrNull()
        assertTrue(blankCmd is ValidationException && blankCmd.error == ValidationError.BlankSnippetCommand)

        val snippet = CommandSnippet.create(
            label = "Git Status",
            command = "git status -sb",
            tag = "  git  ",
            appendNewline = true,
        ).getOrThrow()
        assertEquals("git", snippet.tag)
        assertEquals("git status -sb\r", snippet.toPayloadBytes(execute = true).toString(Charsets.UTF_8))
        assertEquals("git status -sb", snippet.toPayloadBytes(execute = false).toString(Charsets.UTF_8))

        // 이미 개행으로 끝나는 명령은 \r을 중복 추가하지 않는다.
        val alreadyNewline = CommandSnippet.create(label = "Multi", command = "echo 1\necho 2\n").getOrThrow()
        assertEquals("echo 1\recho 2\r", alreadyNewline.toPayloadBytes(execute = true).toString(Charsets.UTF_8))
    }

    @Test
    fun appLockPolicyLocksOnColdStartAndAfterBackgroundGracePeriod() {
        // 생체 잠금 비활성화 시 잠기지 않는다.
        assertFalse(AppLockPolicy.initialLocked(biometricEnabled = false))
        assertTrue(AppLockPolicy.initialLocked(biometricEnabled = true))

        // 유예 시간(10초) 미만으로 복귀하면 잠금 해제 상태를 유지한다.
        assertFalse(
            AppLockPolicy.shouldLockOnResume(
                biometricEnabled = true,
                currentlyLocked = false,
                backgroundedAtMs = 1_000L,
                nowMs = 8_000L,
            ),
        )

        // 유예 시간(10초) 이상 백그라운드 후 복귀하면 다시 잠근다.
        assertTrue(
            AppLockPolicy.shouldLockOnResume(
                biometricEnabled = true,
                currentlyLocked = false,
                backgroundedAtMs = 1_000L,
                nowMs = 12_000L,
            ),
        )

        // 이미 잠겨 있는 상태에서 설정을 끄면 즉시 잠금이 풀린다.
        assertFalse(
            AppLockPolicy.shouldLockOnResume(
                biometricEnabled = false,
                currentlyLocked = true,
                backgroundedAtMs = 1_000L,
                nowMs = 99_000L,
            ),
        )
    }

    @Test
    fun terminalFontResolvesKnownIdsAndFallsBackToDefault() {
        assertEquals(TerminalFont.JETBRAINS_MONO_NF, TerminalFont.byId("jetbrains_mono_nf"))
        assertEquals(TerminalFont.MESLO_LGS_NF, TerminalFont.byId("meslo_lgs_nf"))
        assertEquals(TerminalFont.SYSTEM_MONO, TerminalFont.byId("system_mono"))
        assertEquals(TerminalFont.DEFAULT, TerminalFont.byId("unknown_font"))
    }
}
