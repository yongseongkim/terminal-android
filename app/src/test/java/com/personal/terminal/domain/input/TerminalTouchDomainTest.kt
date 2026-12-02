package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.TerminalCell
import com.personal.terminal.domain.model.TerminalSize
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalTouchDomainTest {

    @Test
    fun mouseTrackerParsesCombinedAndChunkSplitDecPrivateModes() {
        val tracker = TerminalMouseTracker()
        assertEquals(TerminalMouseState(), tracker.state)

        // 여러 DEC private mode가 한 시퀀스에 묶여 오고 청크 경계에 걸쳐 쪼개져도 정확히 추적한다.
        val part1 = "hello\u001B[?1049;10".toByteArray(Charsets.US_ASCII)
        val part2 = "00;1006hworld".toByteArray(Charsets.US_ASCII)
        tracker.feed(part1)
        assertFalse(tracker.state.mouseTrackingEnabled)
        tracker.feed(part2)

        assertTrue(tracker.state.alternateScreen)
        assertTrue(tracker.state.mouseTrackingEnabled)
        assertTrue(tracker.state.sgrEncoding)

        // 1002 활성화 후 1000만 꺼도 버튼 드래그 모드가 살아 있으므로 mouseTrackingEnabled를 유지한다.
        tracker.feed("\u001B[?1002h\u001B[?1000l".toByteArray(Charsets.US_ASCII))
        assertTrue(tracker.state.mouseTrackingEnabled)

        tracker.feed("\u001B[?1002;1006;1049l".toByteArray(Charsets.US_ASCII))
        assertFalse(tracker.state.mouseTrackingEnabled)
        assertFalse(tracker.state.sgrEncoding)
        assertFalse(tracker.state.alternateScreen)
    }

    @Test
    fun mouseTrackerResetsAllFlagsOnReconnect() {
        val tracker = TerminalMouseTracker()
        tracker.feed("\u001B[?1000;1006;1049h".toByteArray(Charsets.US_ASCII))
        assertTrue(tracker.state.mouseTrackingEnabled)

        tracker.reset()
        assertEquals(TerminalMouseState(), tracker.state)
    }

    @Test
    fun pixelToCellMapsCoordinatesWithinTerminalBounds() {
        val size = TerminalSize(columns = 80, rows = 24)
        assertEquals(
            TerminalCell(col = 0, row = 0),
            TerminalTouchRouter.pixelToCell(0f, 0f, widthPx = 800, heightPx = 480, terminalSize = size),
        )
        assertEquals(
            TerminalCell(col = 40, row = 12),
            TerminalTouchRouter.pixelToCell(405f, 245f, widthPx = 800, heightPx = 480, terminalSize = size),
        )
        assertEquals(
            TerminalCell(col = 79, row = 23),
            TerminalTouchRouter.pixelToCell(999f, 999f, widthPx = 800, heightPx = 480, terminalSize = size),
        )
        assertNull(
            TerminalTouchRouter.pixelToCell(10f, 10f, widthPx = 0, heightPx = 480, terminalSize = size),
        )
    }

    @Test
    fun encodeTapSendsSgrAndX10MouseClicksWhenMouseTrackingIsEnabled() {
        val sgrState = TerminalMouseState(
            mouseTrackingEnabled = true,
            sgrEncoding = true,
            alternateScreen = true,
        )
        val sgrChunks = TerminalTouchRouter.encodeTap(
            tapped = TerminalCell(col = 9, row = 4),
            cursor = TerminalCell(col = 0, row = 0),
            mouseState = sgrState,
        )
        assertEquals(2, sgrChunks.size)
        assertEquals("\u001B[<0;10;5M", sgrChunks[0].toString(Charsets.US_ASCII))
        assertEquals("\u001B[<0;10;5m", sgrChunks[1].toString(Charsets.US_ASCII))

        val x10State = TerminalMouseState(
            mouseTrackingEnabled = true,
            sgrEncoding = false,
            alternateScreen = true,
        )
        val x10Chunks = TerminalTouchRouter.encodeTap(
            tapped = TerminalCell(col = 9, row = 4),
            cursor = null,
            mouseState = x10State,
        )
        assertEquals(2, x10Chunks.size)
        assertArrayEquals(
            byteArrayOf(0x1B, '['.code.toByte(), 'M'.code.toByte(), 32, 42, 37),
            x10Chunks[0],
        )
        assertArrayEquals(
            byteArrayOf(0x1B, '['.code.toByte(), 'M'.code.toByte(), 35, 42, 37),
            x10Chunks[1],
        )
    }

    @Test
    fun encodeTapMovesCursorHorizontallyOnSameRowAndIgnoresOtherRowsWhenMouseIsOff() {
        val offState = TerminalMouseState()

        val moveLeft = TerminalTouchRouter.encodeTap(
            tapped = TerminalCell(col = 10, row = 5),
            cursor = TerminalCell(col = 14, row = 5),
            mouseState = offState,
        )
        assertEquals(1, moveLeft.size)
        assertEquals("\u001B[D\u001B[D\u001B[D\u001B[D", moveLeft.single().toString(Charsets.US_ASCII))

        val moveRight = TerminalTouchRouter.encodeTap(
            tapped = TerminalCell(col = 17, row = 5),
            cursor = TerminalCell(col = 14, row = 5),
            mouseState = offState,
        )
        assertEquals(1, moveRight.size)
        assertEquals("\u001B[C\u001B[C\u001B[C", moveRight.single().toString(Charsets.US_ASCII))

        // 다른 줄을 탭해 키보드만 띄울 때는 방향키를 보내지 않는다.
        assertTrue(
            TerminalTouchRouter.encodeTap(
                tapped = TerminalCell(col = 10, row = 2),
                cursor = TerminalCell(col = 14, row = 5),
                mouseState = offState,
            ).isEmpty(),
        )

        // 같은 셀이거나 커서 위치를 모를 때도 아무것도 보내지 않는다.
        assertTrue(
            TerminalTouchRouter.encodeTap(
                tapped = TerminalCell(col = 14, row = 5),
                cursor = TerminalCell(col = 14, row = 5),
                mouseState = offState,
            ).isEmpty(),
        )
        assertTrue(
            TerminalTouchRouter.encodeTap(
                tapped = TerminalCell(col = 10, row = 5),
                cursor = null,
                mouseState = offState,
            ).isEmpty(),
        )
    }

    @Test
    fun encodeMouseWheelEmitsOnlyWhenAlternateScreenMouseTrackingIsActive() {
        val cell = TerminalCell(col = 19, row = 11)
        val activeSgr = TerminalMouseState(
            mouseTrackingEnabled = true,
            sgrEncoding = true,
            alternateScreen = true,
        )
        assertEquals(
            "\u001B[<64;20;12M",
            TerminalTouchRouter.encodeMouseWheel(cell, scrollUp = true, mouseState = activeSgr)
                ?.toString(Charsets.US_ASCII),
        )
        assertEquals(
            "\u001B[<65;20;12M",
            TerminalTouchRouter.encodeMouseWheel(cell, scrollUp = false, mouseState = activeSgr)
                ?.toString(Charsets.US_ASCII),
        )

        // 일반 셸 스크롤백 화면이거나 마우스 모드가 꺼져 있으면 휠 이벤트를 보내지 않는다.
        assertNull(
            TerminalTouchRouter.encodeMouseWheel(
                cell,
                scrollUp = true,
                mouseState = activeSgr.copy(alternateScreen = false),
            ),
        )
        assertNull(
            TerminalTouchRouter.encodeMouseWheel(
                cell,
                scrollUp = true,
                mouseState = TerminalMouseState(),
            ),
        )
    }
}
