package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.BarMode
import com.personal.terminal.domain.model.HardwareKeyboardBarMode

enum class ModifierState {
    OFF,
    ARMED, // 1회 적용 후 다음 키 입력 시 해제한다.
    LOCKED; // 두 번 탭해 고정하며 다시 탭할 때까지 유지한다.

    val isActive: Boolean get() = this != OFF

    fun onTap(): ModifierState = if (this == OFF) ARMED else OFF

    fun onDoubleTap(): ModifierState = if (this == LOCKED) OFF else LOCKED

    fun clearTransient(): ModifierState = if (this == ARMED) OFF else this
}

/**
 * 확장 키 바 위쪽 보조 영역은 한 번에 하나만 열릴 수 있도록 sealed 타입으로 모델링한다.
 */
sealed interface ExtraBarOverlay {
    data object None : ExtraBarOverlay
    data object WindowJumpStrip : ExtraBarOverlay
    data object CopyModeControls : ExtraBarOverlay
}

data class TerminalUiState(
    val barMode: BarMode,
    val overlay: ExtraBarOverlay = ExtraBarOverlay.None,
    val focusMode: Boolean = false,
    val forceShowExtraBar: Boolean = false,
    val forceShowSoftKeyboard: Boolean = false,
    val ctrlState: ModifierState = ModifierState.OFF,
    val altState: ModifierState = ModifierState.OFF,
) {
    fun shouldShowExtraBar(
        hasHardwareKeyboard: Boolean,
        hardwareBarMode: HardwareKeyboardBarMode,
    ): Boolean = when {
        forceShowExtraBar -> true
        !hasHardwareKeyboard -> true
        hardwareBarMode == HardwareKeyboardBarMode.ALWAYS_SHOW -> true
        hardwareBarMode == HardwareKeyboardBarMode.COMPACT_TMUX -> true
        else -> false
    }

    fun effectiveBarMode(
        hasHardwareKeyboard: Boolean,
        hardwareBarMode: HardwareKeyboardBarMode,
    ): BarMode = if (
        hasHardwareKeyboard &&
        hardwareBarMode == HardwareKeyboardBarMode.COMPACT_TMUX &&
        !forceShowExtraBar
    ) {
        BarMode.TMUX
    } else {
        barMode
    }

    fun shouldShowSoftKeyboard(hasHardwareKeyboard: Boolean): Boolean =
        !hasHardwareKeyboard || forceShowSoftKeyboard

    companion object {
        fun initial(startInTmuxBar: Boolean): TerminalUiState = TerminalUiState(
            barMode = if (startInTmuxBar) BarMode.TMUX else BarMode.STANDARD,
        )
    }
}

sealed interface TerminalUiEvent {
    data class SwitchBarMode(val mode: BarMode) : TerminalUiEvent
    data object ToggleWindowJumpStrip : TerminalUiEvent
    data object EnterCopyMode : TerminalUiEvent
    data object DismissOverlay : TerminalUiEvent
    data class SetFocusMode(val enabled: Boolean) : TerminalUiEvent
    data object ToggleExtraBarOverride : TerminalUiEvent
    data object ToggleSoftKeyboardOverride : TerminalUiEvent
    data object TapCtrl : TerminalUiEvent
    data object DoubleTapCtrl : TerminalUiEvent
    data object TapAlt : TerminalUiEvent
    data object DoubleTapAlt : TerminalUiEvent
    data object ConsumeTransientModifiers : TerminalUiEvent
}

/**
 * 터미널 화면의 입력·오버레이·포커스 상태 전이를 단일 지점에서 처리한다.
 */
object TerminalUiReducer {
    fun reduce(state: TerminalUiState, event: TerminalUiEvent): TerminalUiState = when (event) {
        is TerminalUiEvent.SwitchBarMode -> state.copy(
            barMode = event.mode,
            overlay = if (event.mode == BarMode.STANDARD && state.overlay == ExtraBarOverlay.WindowJumpStrip) {
                ExtraBarOverlay.None
            } else {
                state.overlay
            },
        )
        TerminalUiEvent.ToggleWindowJumpStrip -> if (state.barMode != BarMode.TMUX) {
            state
        } else {
            state.copy(
                overlay = if (state.overlay == ExtraBarOverlay.WindowJumpStrip) {
                    ExtraBarOverlay.None
                } else {
                    ExtraBarOverlay.WindowJumpStrip
                },
            )
        }
        TerminalUiEvent.EnterCopyMode -> state.copy(overlay = ExtraBarOverlay.CopyModeControls)
        TerminalUiEvent.DismissOverlay -> state.copy(overlay = ExtraBarOverlay.None)
        is TerminalUiEvent.SetFocusMode -> state.copy(focusMode = event.enabled)
        TerminalUiEvent.ToggleExtraBarOverride -> state.copy(forceShowExtraBar = !state.forceShowExtraBar)
        TerminalUiEvent.ToggleSoftKeyboardOverride -> state.copy(forceShowSoftKeyboard = !state.forceShowSoftKeyboard)
        TerminalUiEvent.TapCtrl -> state.copy(ctrlState = state.ctrlState.onTap())
        TerminalUiEvent.DoubleTapCtrl -> state.copy(ctrlState = state.ctrlState.onDoubleTap())
        TerminalUiEvent.TapAlt -> state.copy(altState = state.altState.onTap())
        TerminalUiEvent.DoubleTapAlt -> state.copy(altState = state.altState.onDoubleTap())
        TerminalUiEvent.ConsumeTransientModifiers -> state.copy(
            ctrlState = state.ctrlState.clearTransient(),
            altState = state.altState.clearTransient(),
        )
    }
}
