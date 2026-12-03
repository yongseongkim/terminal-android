package com.personal.terminal.domain.input

data class TerminalMouseState(
    val mouseTrackingEnabled: Boolean = false,
    val sgrEncoding: Boolean = false,
    val alternateScreen: Boolean = false,
    val bracketedPasteEnabled: Boolean = false,
)

/**
 * SSH 출력 스트림의 DEC private mode(CSI ? ... h/l) 시퀀스를 파싱해
 * 원격 앱(tmux, vim 등)의 마우스 보고, 대체 화면, 브래킷 붙여넣기(?2004) 활성 상태를 추적한다.
 */
class TerminalMouseTracker {

    private enum class ParseState {
        GROUND,
        ESC,
        CSI_START,
        CSI_DEC_PARAMS,
    }

    private var parseState = ParseState.GROUND
    private val paramBuffer = StringBuilder(32)

    private var x10Tracking = false
    private var buttonTracking = false
    private var anyEventTracking = false
    private var sgrEncoding = false
    private var alternateScreen = false
    private var bracketedPaste = false

    @Volatile
    var state: TerminalMouseState = TerminalMouseState()
        private set

    @Synchronized
    fun reset() {
        parseState = ParseState.GROUND
        paramBuffer.setLength(0)
        x10Tracking = false
        buttonTracking = false
        anyEventTracking = false
        sgrEncoding = false
        alternateScreen = false
        bracketedPaste = false
        state = TerminalMouseState()
    }

    @Synchronized
    fun feed(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): TerminalMouseState {
        val end = (offset + length).coerceAtMost(bytes.size)
        for (i in offset until end) {
            val b = bytes[i].toInt() and 0xFF
            when (parseState) {
                ParseState.GROUND -> if (b == ESC) {
                    parseState = ParseState.ESC
                }
                ParseState.ESC -> parseState = when (b) {
                    '['.code -> ParseState.CSI_START
                    ESC -> ParseState.ESC
                    else -> ParseState.GROUND
                }
                ParseState.CSI_START -> when (b) {
                    '?'.code -> {
                        paramBuffer.setLength(0)
                        parseState = ParseState.CSI_DEC_PARAMS
                    }
                    ESC -> parseState = ParseState.ESC
                    else -> parseState = ParseState.GROUND
                }
                ParseState.CSI_DEC_PARAMS -> when {
                    b in '0'.code..'9'.code || b == ';'.code -> {
                        if (paramBuffer.length < MAX_PARAM_LEN) {
                            paramBuffer.append(b.toChar())
                        } else {
                            parseState = ParseState.GROUND
                        }
                    }
                    b == 'h'.code -> {
                        applyModes(enabled = true)
                        parseState = ParseState.GROUND
                    }
                    b == 'l'.code -> {
                        applyModes(enabled = false)
                        parseState = ParseState.GROUND
                    }
                    b == ESC -> parseState = ParseState.ESC
                    else -> parseState = ParseState.GROUND
                }
            }
        }
        return state
    }

    private fun applyModes(enabled: Boolean) {
        if (paramBuffer.isEmpty()) return
        paramBuffer.toString().split(';').forEach { token ->
            when (token.toIntOrNull()) {
                1000 -> x10Tracking = enabled
                1002 -> buttonTracking = enabled
                1003 -> anyEventTracking = enabled
                1006 -> sgrEncoding = enabled
                47, 1047, 1049 -> alternateScreen = enabled
                2004 -> bracketedPaste = enabled
            }
        }
        state = TerminalMouseState(
            mouseTrackingEnabled = x10Tracking || buttonTracking || anyEventTracking,
            sgrEncoding = sgrEncoding,
            alternateScreen = alternateScreen,
            bracketedPasteEnabled = bracketedPaste,
        )
    }

    companion object {
        private const val ESC = 0x1B
        private const val MAX_PARAM_LEN = 64
    }
}
