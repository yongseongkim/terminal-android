package com.personal.terminal.domain.input

/**
 * 클립보드 붙여넣기 텍스트를 개행 정규화하고 원격 앱이 ?2004 브래킷 붙여넣기를 켠 경우 안전하게 감싼다.
 */
object PasteEncoder {

    private const val BRACKET_START = "\u001B[200~"
    private const val BRACKET_END = "\u001B[201~"

    fun encode(
        rawText: String,
        bracketedPasteSetting: Boolean,
        terminalBracketedMode: Boolean,
    ): ByteArray {
        if (rawText.isEmpty()) return ByteArray(0)
        val normalized = rawText.replace("\r\n", "\r").replace("\n", "\r")
        if (!bracketedPasteSetting || !terminalBracketedMode) {
            return normalized.toByteArray(Charsets.UTF_8)
        }
        // 클립보드 내부에 종료 시퀀스가 포함되어 브래킷 모드를 탈출하는 주입을 방지한다.
        val sanitized = normalized
            .replace(BRACKET_END, "")
            .replace(BRACKET_START, "")
        return "$BRACKET_START$sanitized$BRACKET_END".toByteArray(Charsets.UTF_8)
    }
}
