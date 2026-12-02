package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.BarMode
import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.SpecialKey

/**
 * 검증된 도메인 단축키와 확장 키 동작을 SSH 스트림 전송 바이트 청크로 인코딩한다.
 */
object TmuxInputEncoder {

    /**
     * tmux 매크로를 [프리픽스 바이트, 동작 키 바이트] 두 청크로 나눈다.
     * 전송 계층에서 두 청크 사이에 짧은 지연(기본 15ms)을 둘 수 있도록 분리해 반환한다.
     */
    fun encodeTmuxMacro(prefix: KeyChord, key: KeyChord): List<ByteArray> =
        listOf(prefix.toBytes(), key.toBytes()).filter { it.isNotEmpty() }

    fun encodeWindowJump(prefix: KeyChord, windowIndex: Int): List<ByteArray> {
        require(windowIndex in 0..9) { "tmux window index must be 0..9" }
        return encodeTmuxMacro(prefix, KeyChord.Literal(windowIndex.toString()))
    }

    /**
     * 확장 키 동작을 전송 바이트 청크로 변환한다.
     * WindowJumpPicker는 UI 오버레이 전환 전용이므로 빈 목록을 반환한다.
     */
    fun encodeButton(button: ExtraKeyButton, activePrefix: KeyChord): List<ByteArray> =
        when (val action = button.action) {
            ExtraKeyAction.TmuxPrefix -> listOf(activePrefix.toBytes())
            is ExtraKeyAction.TmuxMacro -> encodeTmuxMacro(activePrefix, action.key)
            ExtraKeyAction.WindowJumpPicker -> emptyList()
            is ExtraKeyAction.Chord -> listOf(action.chord.toBytes())
            is ExtraKeyAction.LiteralText -> listOf(
                action.text.replace("\\n", "\r").toByteArray(Charsets.UTF_8),
            )
        }

    /**
     * 윈도우 전환 중심의 기본 tmux 빠른 바와 표준 확장 키 목록을 생성한다.
     */
    fun defaultExtraKeys(): List<ExtraKeyButton> {
        val tmuxKeys = listOf(
            ExtraKeyButton("tmux_prefix", BarMode.TMUX, "^B", ExtraKeyAction.TmuxPrefix, 0),
            ExtraKeyButton("tmux_prev", BarMode.TMUX, "Win ◀", ExtraKeyAction.TmuxMacro(KeyChord.Literal("p")), 1),
            ExtraKeyButton("tmux_next", BarMode.TMUX, "Win ▶", ExtraKeyAction.TmuxMacro(KeyChord.Literal("n")), 2),
            ExtraKeyButton("tmux_last", BarMode.TMUX, "Last ⇄", ExtraKeyAction.TmuxMacro(KeyChord.Literal("l")), 3),
            ExtraKeyButton("tmux_list", BarMode.TMUX, "Wins", ExtraKeyAction.TmuxMacro(KeyChord.Literal("w")), 4),
            ExtraKeyButton("tmux_jump", BarMode.TMUX, "#", ExtraKeyAction.WindowJumpPicker, 5),
            ExtraKeyButton("tmux_new", BarMode.TMUX, "Win +", ExtraKeyAction.TmuxMacro(KeyChord.Literal("c")), 6),
            ExtraKeyButton("tmux_rename", BarMode.TMUX, "Rename", ExtraKeyAction.TmuxMacro(KeyChord.Literal(",")), 7),
            ExtraKeyButton("tmux_scroll", BarMode.TMUX, "Scroll", ExtraKeyAction.TmuxMacro(KeyChord.Literal("[")), 8),
            ExtraKeyButton("tmux_detach", BarMode.TMUX, "Detach", ExtraKeyAction.TmuxMacro(KeyChord.Literal("d")), 9),
            ExtraKeyButton("tmux_zoom", BarMode.TMUX, "Zoom", ExtraKeyAction.TmuxMacro(KeyChord.Literal("z")), 10),
            ExtraKeyButton("tmux_split_v", BarMode.TMUX, "Split |", ExtraKeyAction.TmuxMacro(KeyChord.Literal("%")), 11),
            ExtraKeyButton("tmux_split_h", BarMode.TMUX, "Split —", ExtraKeyAction.TmuxMacro(KeyChord.Literal("\"")), 12),
            ExtraKeyButton("tmux_pane", BarMode.TMUX, "Pane ↻", ExtraKeyAction.TmuxMacro(KeyChord.Literal("o")), 13),
        )

        val standardKeys = listOf(
            ExtraKeyButton("std_esc", BarMode.STANDARD, "Esc", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.ESC)), 0),
            ExtraKeyButton("std_tab", BarMode.STANDARD, "Tab", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.TAB)), 1),
            ExtraKeyButton("std_ctrl_c", BarMode.STANDARD, "^C", ExtraKeyAction.Chord(KeyChord.Ctrl("C")), 2),
            ExtraKeyButton("std_ctrl_d", BarMode.STANDARD, "^D", ExtraKeyAction.Chord(KeyChord.Ctrl("D")), 3),
            ExtraKeyButton("std_ctrl_x", BarMode.STANDARD, "^X", ExtraKeyAction.Chord(KeyChord.Ctrl("X")), 4),
            ExtraKeyButton("std_left", BarMode.STANDARD, "←", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.LEFT)), 5),
            ExtraKeyButton("std_down", BarMode.STANDARD, "↓", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.DOWN)), 6),
            ExtraKeyButton("std_up", BarMode.STANDARD, "↑", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.UP)), 7),
            ExtraKeyButton("std_right", BarMode.STANDARD, "→", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.RIGHT)), 8),
            ExtraKeyButton("std_slash", BarMode.STANDARD, "/", ExtraKeyAction.LiteralText("/"), 9),
            ExtraKeyButton("std_dash", BarMode.STANDARD, "-", ExtraKeyAction.LiteralText("-"), 10),
            ExtraKeyButton("std_pipe", BarMode.STANDARD, "|", ExtraKeyAction.LiteralText("|"), 11),
            ExtraKeyButton("std_tilde", BarMode.STANDARD, "~", ExtraKeyAction.LiteralText("~"), 12),
            ExtraKeyButton("std_home", BarMode.STANDARD, "Home", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.HOME)), 13),
            ExtraKeyButton("std_end", BarMode.STANDARD, "End", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.END)), 14),
            ExtraKeyButton("std_pgup", BarMode.STANDARD, "PgUp", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.PGUP)), 15),
            ExtraKeyButton("std_pgdn", BarMode.STANDARD, "PgDn", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.PGDN)), 16),
        )

        return tmuxKeys + standardKeys
    }
}
