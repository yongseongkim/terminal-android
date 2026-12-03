package com.personal.terminal.domain.input

/**
 * Android 소프트 키보드(특히 삼성 키보드 한글·예측 조합)의 조합 버퍼와 커밋 흐름을 관리한다.
 * setComposingText 이후 finishComposingText, commitText, Space/Enter 키 이벤트가
 * 어떤 순서로 오더라도 조합 중인 글자를 누락하거나 중복 전송하지 않도록 보장한다.
 */
class ImeCompositionEngine {

    var composingText: String = ""
        private set

    /**
     * IME가 조합 텍스트를 갱신할 때 호출한다.
     * Ctrl/Alt 수정자가 켜진 상태에서 단일 문자가 들어오면 버퍼링하지 않고 즉시 반환한다.
     */
    fun setComposingText(text: CharSequence?, modifierActive: Boolean = false): String {
        val next = text?.toString().orEmpty()
        if (modifierActive && next.length == 1) {
            composingText = ""
            return next
        }
        composingText = next
        return ""
    }

    /**
     * IME가 확정 텍스트를 커밋할 때 호출한다.
     * Android IME 규약상 commitText는 현재 조합 텍스트를 대체하므로 조합 버퍼를 비우고 text만 내보낸다.
     */
    fun commitText(text: CharSequence?): String {
        composingText = ""
        return text?.toString().orEmpty()
    }

    /**
     * IME가 finishComposingText()를 호출했을 때 조합 중이던 텍스트를 반환하고 버퍼를 비운다.
     */
    fun finishComposing(): String {
        if (composingText.isEmpty()) return ""
        val flushed = composingText
        composingText = ""
        return flushed
    }

    /**
     * Space·Enter·단축키 전송 직전에 남아 있는 조합 텍스트를 먼저 비워 내보낸다.
     */
    fun flushBeforeKey(): String = finishComposing()

    /**
     * deleteSurroundingText(before, after) 요청 시 조합 버퍼를 먼저 줄이고,
     * 버퍼 길이를 넘는 만큼만 원격 터미널 백스페이스(0x7F) 횟수로 반환한다.
     */
    fun deleteBefore(beforeLength: Int): Int {
        if (beforeLength <= 0) return 0
        if (composingText.isEmpty()) return beforeLength

        return if (beforeLength < composingText.length) {
            composingText = composingText.dropLast(beforeLength)
            0
        } else {
            val remaining = beforeLength - composingText.length
            composingText = ""
            remaining
        }
    }

    /**
     * KEYCODE_DEL 키 이벤트 시 조합 버퍼가 비어 있으면 원격 백스페이스를 보내도록 true를,
     * 버퍼에 글자가 있으면 마지막 1글자만 지우고 false를 반환한다.
     */
    fun onBackspaceKeyShouldSendRemote(): Boolean {
        if (composingText.isEmpty()) return true
        composingText = composingText.dropLast(1)
        return false
    }

    fun clear() {
        composingText = ""
    }
}
