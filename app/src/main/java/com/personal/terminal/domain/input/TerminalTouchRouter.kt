package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.TerminalCell
import com.personal.terminal.domain.model.TerminalSize

/**
 * 터미널 탭·휠 입력을 원격 마우스 모드(SGR/X10) 또는 현재 줄 커서 이동 시퀀스로 변환한다.
 */
object TerminalTouchRouter {

    private val ARROW_LEFT = "\u001B[D".toByteArray(Charsets.US_ASCII)
    private val ARROW_RIGHT = "\u001B[C".toByteArray(Charsets.US_ASCII)
    private const val MAX_X10_COORD = 223

    fun pixelToCell(
        xPx: Float,
        yPx: Float,
        widthPx: Int,
        heightPx: Int,
        terminalSize: TerminalSize,
    ): TerminalCell? {
        if (widthPx <= 0 || heightPx <= 0 || terminalSize.columns <= 0 || terminalSize.rows <= 0) {
            return null
        }
        val col = ((xPx / widthPx.toFloat()) * terminalSize.columns)
            .toInt()
            .coerceIn(0, terminalSize.columns - 1)
        val row = ((yPx / heightPx.toFloat()) * terminalSize.rows)
            .toInt()
            .coerceIn(0, terminalSize.rows - 1)
        return TerminalCell(col = col, row = row)
    }

    fun encodeTap(
        tapped: TerminalCell,
        cursor: TerminalCell?,
        mouseState: TerminalMouseState,
    ): List<ByteArray> {
        if (mouseState.mouseTrackingEnabled) {
            return encodeMouseClick(tapped, sgrEncoding = mouseState.sgrEncoding)
        }
        // 마우스 모드가 꺼진 일반 셸에서는 커서와 같은 줄을 탭했을 때만 좌우 방향키로 이동한다.
        if (cursor == null || tapped.row != cursor.row) return emptyList()
        val delta = tapped.col - cursor.col
        if (delta == 0) return emptyList()

        val arrow = if (delta < 0) ARROW_LEFT else ARROW_RIGHT
        return listOf(repeatSequence(arrow, kotlin.math.abs(delta)))
    }

    fun encodeMouseWheel(
        cell: TerminalCell,
        scrollUp: Boolean,
        mouseState: TerminalMouseState,
    ): ByteArray? {
        if (!mouseState.mouseTrackingEnabled || !mouseState.alternateScreen) return null
        val button = if (scrollUp) 64 else 65
        return if (mouseState.sgrEncoding) {
            "\u001B[<$button;${cell.col + 1};${cell.row + 1}M".toByteArray(Charsets.US_ASCII)
        } else {
            val cx = (cell.col + 1).coerceIn(1, MAX_X10_COORD)
            val cy = (cell.row + 1).coerceIn(1, MAX_X10_COORD)
            byteArrayOf(
                0x1B,
                '['.code.toByte(),
                'M'.code.toByte(),
                (32 + button).toByte(),
                (32 + cx).toByte(),
                (32 + cy).toByte(),
            )
        }
    }

    private fun encodeMouseClick(cell: TerminalCell, sgrEncoding: Boolean): List<ByteArray> {
        val cx = cell.col + 1
        val cy = cell.row + 1
        return if (sgrEncoding) {
            listOf(
                "\u001B[<0;$cx;${cy}M".toByteArray(Charsets.US_ASCII),
                "\u001B[<0;$cx;${cy}m".toByteArray(Charsets.US_ASCII),
            )
        } else {
            val clampedX = cx.coerceIn(1, MAX_X10_COORD)
            val clampedY = cy.coerceIn(1, MAX_X10_COORD)
            listOf(
                byteArrayOf(0x1B, '['.code.toByte(), 'M'.code.toByte(), 32, (32 + clampedX).toByte(), (32 + clampedY).toByte()),
                byteArrayOf(0x1B, '['.code.toByte(), 'M'.code.toByte(), 35, (32 + clampedX).toByte(), (32 + clampedY).toByte()),
            )
        }
    }

    private fun repeatSequence(seq: ByteArray, count: Int): ByteArray {
        val result = ByteArray(seq.size * count)
        for (i in 0 until count) {
            System.arraycopy(seq, 0, result, i * seq.size, seq.size)
        }
        return result
    }
}
