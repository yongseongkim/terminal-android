package com.personal.terminal.domain.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelTest {

    @Test
    fun portRejectsOutOfRangeValuesWithTypedError() {
        assertEquals(Port(1), Port.of(1).getOrThrow())
        assertEquals(Port(22), Port.of(22).getOrThrow())
        assertEquals(Port(65535), Port.of(65535).getOrThrow())

        val zeroErr = Port.of(0).exceptionOrNull()
        val highErr = Port.of(65536).exceptionOrNull()
        assertTrue(zeroErr is ValidationException && zeroErr.error == ValidationError.InvalidPort(0))
        assertTrue(highErr is ValidationException && highErr.error == ValidationError.InvalidPort(65536))
    }

    @Test
    fun quickConnectTargetParsesDefaultAndExplicitPortAndRejectsMalformedInput() {
        val defaultPort = QuickConnectTarget.parse("  alice@192.168.1.10  ").getOrThrow()
        assertEquals("alice", defaultPort.username.value)
        assertEquals("192.168.1.10", defaultPort.address.value)
        assertEquals(Port.DEFAULT, defaultPort.port)

        val customPort = QuickConnectTarget.parse("bob@dev.example.com:2222").getOrThrow()
        assertEquals("bob", customPort.username.value)
        assertEquals("dev.example.com", customPort.address.value)
        assertEquals(Port(2222), customPort.port)

        val noAt = QuickConnectTarget.parse("invalid-target").exceptionOrNull()
        assertTrue(noAt is ValidationException && noAt.error is ValidationError.InvalidQuickConnect)

        val badPort = QuickConnectTarget.parse("bob@host:99999").exceptionOrNull()
        assertTrue(badPort is ValidationException && badPort.error == ValidationError.InvalidPort(99999))
    }

    @Test
    fun tmuxSessionNameNormalizesUnsafeShellCharactersAndDefaultsWhenBlank() {
        assertEquals("main", TmuxSessionName.fromRaw("   ").value)
        assertEquals("work__rm_-rf__", TmuxSessionName.fromRaw("work; rm -rf /").value)
        assertEquals("dev.api-01_a", TmuxSessionName.fromRaw("dev.api-01_a").value)
    }

    @Test
    fun tmuxStartupProducesExpectedShellCommandsAndRejectsBlankCustomCommand() {
        assertNull(TmuxStartup.None.toShellCommand())
        assertEquals(
            "tmux new-session -A -s dev",
            TmuxStartup.AutoAttach(TmuxSessionName.fromRaw("dev")).toShellCommand(),
        )
        assertEquals(
            "htop",
            TmuxStartup.custom("  htop  ").getOrThrow().toShellCommand(),
        )

        val blankErr = TmuxStartup.custom("   ").exceptionOrNull()
        assertTrue(blankErr is ValidationException && blankErr.error == ValidationError.BlankStartupCommand)
    }

    @Test
    fun keyChordParsesEncodesAndFormatsDeterministically() {
        val ctrlB = KeyChord.parse("ctrl+b").getOrThrow()
        assertEquals("CTRL+B", ctrlB.toSpec())
        assertEquals("^B", ctrlB.shortLabel())
        assertArrayEquals(byteArrayOf(0x02), ctrlB.toBytes())

        val ctrlX = KeyChord.parse("CTRL+X").getOrThrow()
        assertEquals("CTRL+X", ctrlX.toSpec())
        assertEquals("^X", ctrlX.shortLabel())
        assertArrayEquals(byteArrayOf(0x18), ctrlX.toBytes())

        val ctrlSpace = KeyChord.parse("CTRL+SPACE").getOrThrow()
        assertEquals("^SPC", ctrlSpace.shortLabel())
        assertArrayEquals(byteArrayOf(0x00), ctrlSpace.toBytes())

        val altN = KeyChord.parse("ALT+n").getOrThrow()
        assertEquals("M-n", altN.shortLabel())
        assertArrayEquals(byteArrayOf(0x1B, 'n'.code.toByte()), altN.toBytes())

        val esc = KeyChord.parse("ESC").getOrThrow()
        assertArrayEquals(byteArrayOf(0x1B), esc.toBytes())

        val up = KeyChord.parse("UP").getOrThrow()
        assertArrayEquals("\u001B[A".toByteArray(), up.toBytes())

        val blankErr = KeyChord.parse("   ").exceptionOrNull()
        assertTrue(blankErr is ValidationException && blankErr.error is ValidationError.InvalidKeyChord)
    }

    @Test
    fun terminalSizeClampsMinimumPtyDimensions() {
        val tiny = TerminalSize(columns = 5, rows = 4).clampedForPty()
        assertEquals(TerminalSize(columns = 20, rows = 10), tiny)

        val normal = TerminalSize(columns = 90, rows = 32).clampedForPty()
        assertEquals(TerminalSize(columns = 90, rows = 32), normal)
    }
}
