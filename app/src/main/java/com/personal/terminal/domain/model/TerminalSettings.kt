package com.personal.terminal.domain.model

enum class HardwareKeyboardBarMode(val label: String) {
    AUTO_HIDE("Auto-Hide"),
    COMPACT_TMUX("Compact Tmux Strip"),
    ALWAYS_SHOW("Always Show"),
}

enum class TwoFingerSwipeAction(val label: String) {
    TMUX_WINDOWS("Switch tmux Windows"),
    SSH_TABS("Switch SSH Tabs"),
    DISABLED("Disabled"),
}

data class TerminalSettings(
    val globalTmuxPrefix: KeyChord = KeyChord.DEFAULT_TMUX_PREFIX,
    val themeId: String = DEFAULT_THEME_ID,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val keepAliveIntervalSec: Int = DEFAULT_KEEP_ALIVE_SEC,
    val twoFingerSwipeAction: TwoFingerSwipeAction = TwoFingerSwipeAction.TMUX_WINDOWS,
    val hardwareKeyboardBarMode: HardwareKeyboardBarMode = HardwareKeyboardBarMode.AUTO_HIDE,
    val startInTmuxBar: Boolean = true,
    val hapticFeedback: Boolean = true,
    val tmuxMacroDelayMs: Int = DEFAULT_TMUX_MACRO_DELAY_MS,
) {
    companion object {
        const val DEFAULT_THEME_ID = "catppuccin_mocha"
        const val MIN_FONT_SIZE_SP = 8f
        const val MAX_FONT_SIZE_SP = 28f
        const val DEFAULT_FONT_SIZE_SP = 13f
        const val DEFAULT_KEEP_ALIVE_SEC = 30
        const val DEFAULT_TMUX_MACRO_DELAY_MS = 15
    }
}
