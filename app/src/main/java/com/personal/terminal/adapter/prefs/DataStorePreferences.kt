package com.personal.terminal.adapter.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.personal.terminal.domain.model.HardwareKeyboardBarMode
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.TerminalFont
import com.personal.terminal.domain.model.TerminalSettings
import com.personal.terminal.domain.model.TwoFingerSwipeAction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "terminal_settings")

class DataStorePreferences(private val context: Context) {

    private object Keys {
        val GLOBAL_TMUX_PREFIX = stringPreferencesKey("global_tmux_prefix")
        val THEME_ID = stringPreferencesKey("theme_id")
        val FONT_ID = stringPreferencesKey("font_id")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val KEEP_ALIVE_SEC = intPreferencesKey("keep_alive_sec")
        val TWO_FINGER_SWIPE = stringPreferencesKey("two_finger_swipe")
        val HW_KB_BAR_MODE = stringPreferencesKey("hw_kb_bar_mode")
        val TOUCH_CURSOR_ENABLED = booleanPreferencesKey("touch_cursor_enabled")
        val BRACKETED_PASTE = booleanPreferencesKey("bracketed_paste_enabled")
        val AUTO_RECONNECT_NETWORK = booleanPreferencesKey("auto_reconnect_network")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val TMUX_MACRO_DELAY_MS = intPreferencesKey("tmux_macro_delay_ms")
    }

    val settingsFlow: Flow<TerminalSettings> = context.dataStore.data.map { prefs ->
        TerminalSettings(
            globalTmuxPrefix = KeyChord.parseOrDefault(prefs[Keys.GLOBAL_TMUX_PREFIX]),
            themeId = prefs[Keys.THEME_ID] ?: TerminalSettings.DEFAULT_THEME_ID,
            fontId = TerminalFont.byId(prefs[Keys.FONT_ID]).id,
            fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: TerminalSettings.DEFAULT_FONT_SIZE_SP)
                .coerceIn(TerminalSettings.MIN_FONT_SIZE_SP, TerminalSettings.MAX_FONT_SIZE_SP),
            keepAliveIntervalSec = (prefs[Keys.KEEP_ALIVE_SEC] ?: TerminalSettings.DEFAULT_KEEP_ALIVE_SEC)
                .coerceIn(0, 300),
            twoFingerSwipeAction = prefs[Keys.TWO_FINGER_SWIPE]?.let {
                runCatching { TwoFingerSwipeAction.valueOf(it) }.getOrNull()
            } ?: TwoFingerSwipeAction.TMUX_WINDOWS,
            hardwareKeyboardBarMode = when (val raw = prefs[Keys.HW_KB_BAR_MODE]) {
                "COMPACT_TMUX" -> HardwareKeyboardBarMode.ALWAYS_SHOW
                null -> HardwareKeyboardBarMode.AUTO_HIDE
                else -> runCatching { HardwareKeyboardBarMode.valueOf(raw) }
                    .getOrDefault(HardwareKeyboardBarMode.AUTO_HIDE)
            },
            touchCursorEnabled = prefs[Keys.TOUCH_CURSOR_ENABLED] ?: true,
            bracketedPasteEnabled = prefs[Keys.BRACKETED_PASTE] ?: true,
            autoReconnectOnNetworkChange = prefs[Keys.AUTO_RECONNECT_NETWORK] ?: true,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            tmuxMacroDelayMs = (prefs[Keys.TMUX_MACRO_DELAY_MS] ?: TerminalSettings.DEFAULT_TMUX_MACRO_DELAY_MS)
                .coerceIn(0, 150),
        )
    }

    suspend fun setGlobalTmuxPrefix(prefix: KeyChord) {
        context.dataStore.edit { it[Keys.GLOBAL_TMUX_PREFIX] = prefix.toSpec() }
    }

    suspend fun setThemeId(themeId: String) {
        context.dataStore.edit { it[Keys.THEME_ID] = themeId }
    }

    suspend fun setFontId(fontId: String) {
        context.dataStore.edit { it[Keys.FONT_ID] = TerminalFont.byId(fontId).id }
    }

    suspend fun setFontSizeSp(size: Float) {
        context.dataStore.edit {
            it[Keys.FONT_SIZE_SP] = size.coerceIn(
                TerminalSettings.MIN_FONT_SIZE_SP,
                TerminalSettings.MAX_FONT_SIZE_SP,
            )
        }
    }

    suspend fun setTwoFingerSwipeAction(action: TwoFingerSwipeAction) {
        context.dataStore.edit { it[Keys.TWO_FINGER_SWIPE] = action.name }
    }

    suspend fun setHardwareKeyboardBarMode(mode: HardwareKeyboardBarMode) {
        context.dataStore.edit { it[Keys.HW_KB_BAR_MODE] = mode.name }
    }

    suspend fun setTouchCursorEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.TOUCH_CURSOR_ENABLED] = enabled }
    }

    suspend fun setBracketedPasteEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BRACKETED_PASTE] = enabled }
    }

    suspend fun setAutoReconnectOnNetworkChange(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_RECONNECT_NETWORK] = enabled }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }
}
