package com.personal.terminal.domain.model

enum class HardwareKeyboardBarMode(val label: String) {
    AUTO_HIDE("Auto-Hide"),
    ALWAYS_SHOW("Always Show"),
}

enum class TwoFingerSwipeAction(val label: String) {
    TMUX_WINDOWS("Switch tmux Windows"),
    SSH_TABS("Switch SSH Tabs"),
    DISABLED("Disabled"),
}

enum class TerminalFont(
    val id: String,
    val displayName: String,
    val assetPath: String?,
) {
    JETBRAINS_MONO_NF("jetbrains_mono_nf", "JetBrainsMono NF", "fonts/JetBrainsMonoNerdFontMono-Regular.ttf"),
    MESLO_LGS_NF("meslo_lgs_nf", "MesloLGS NF", "fonts/MesloLGSNerdFontMono-Regular.ttf"),
    SYSTEM_MONO("system_mono", "System Mono", null);

    companion object {
        val DEFAULT: TerminalFont = JETBRAINS_MONO_NF

        fun byId(id: String?): TerminalFont = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

data class TerminalSettings(
    val globalTmuxPrefix: KeyChord = KeyChord.DEFAULT_TMUX_PREFIX,
    val themeId: String = DEFAULT_THEME_ID,
    val fontId: String = TerminalFont.DEFAULT.id,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val keepAliveIntervalSec: Int = DEFAULT_KEEP_ALIVE_SEC,
    val twoFingerSwipeAction: TwoFingerSwipeAction = TwoFingerSwipeAction.TMUX_WINDOWS,
    val hardwareKeyboardBarMode: HardwareKeyboardBarMode = HardwareKeyboardBarMode.AUTO_HIDE,
    val touchCursorEnabled: Boolean = true,
    val bracketedPasteEnabled: Boolean = true,
    val autoReconnectOnNetworkChange: Boolean = true,
    val biometricLockEnabled: Boolean = false,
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
