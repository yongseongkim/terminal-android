package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.SpecialKey

/**
 * 검증된 도메인 단축키와 단축키 동작을 SSH 스트림 전송 바이트 청크로 인코딩한다.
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
     * 단축키 동작을 SSH 전송 바이트 청크로 변환한다.
     * ModifierCtrl, ModifierAlt, WindowJumpPicker는 UI 상태만 바꾸므로 빈 목록을 반환한다.
     */
    fun encodeButton(button: ExtraKeyButton, activePrefix: KeyChord): List<ByteArray> =
        when (val action = button.action) {
            ExtraKeyAction.ModifierCtrl,
            ExtraKeyAction.ModifierAlt,
            ExtraKeyAction.WindowJumpPicker,
            -> emptyList()
            ExtraKeyAction.TmuxPrefix -> listOf(activePrefix.toBytes())
            is ExtraKeyAction.TmuxMacro -> encodeTmuxMacro(activePrefix, action.key)
            is ExtraKeyAction.Chord -> listOf(action.chord.toBytes())
            is ExtraKeyAction.LiteralText -> listOf(
                action.text.replace("\\n", "\r").toByteArray(Charsets.UTF_8),
            )
        }

    /**
     * 자주 쓰는 편집·방향키와 tmux 단축키를 하나의 통합 목록으로 생성한다.
     */
    fun defaultExtraKeys(): List<ExtraKeyButton> = listOf(
        Triple("key_ctrl", "Ctrl", ExtraKeyAction.ModifierCtrl),
        Triple("key_alt", "Alt", ExtraKeyAction.ModifierAlt),
        Triple("key_esc", "Esc", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.ESC))),
        Triple("key_tab", "Tab", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.TAB))),
        Triple("key_tmux_prefix", "^B", ExtraKeyAction.TmuxPrefix),
        Triple("key_ctrl_w", "^W", ExtraKeyAction.Chord(KeyChord.Ctrl("W"))),
        Triple("key_ctrl_c", "^C", ExtraKeyAction.Chord(KeyChord.Ctrl("C"))),
        Triple("key_left", "←", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.LEFT))),
        Triple("key_down", "↓", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.DOWN))),
        Triple("key_up", "↑", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.UP))),
        Triple("key_right", "→", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.RIGHT))),
        Triple("key_tmux_prev", "Win ◀", ExtraKeyAction.TmuxMacro(KeyChord.Literal("p"))),
        Triple("key_tmux_next", "Win ▶", ExtraKeyAction.TmuxMacro(KeyChord.Literal("n"))),
        Triple("key_tmux_list", "Wins", ExtraKeyAction.TmuxMacro(KeyChord.Literal("w"))),
        Triple("key_tmux_jump", "#", ExtraKeyAction.WindowJumpPicker),
        Triple("key_tmux_new", "Win +", ExtraKeyAction.TmuxMacro(KeyChord.Literal("c"))),
        Triple("key_tmux_scroll", "Scroll", ExtraKeyAction.TmuxMacro(KeyChord.Literal("["))),
        Triple("key_ctrl_d", "^D", ExtraKeyAction.Chord(KeyChord.Ctrl("D"))),
        Triple("key_slash", "/", ExtraKeyAction.LiteralText("/")),
        Triple("key_dash", "-", ExtraKeyAction.LiteralText("-")),
        Triple("key_pipe", "|", ExtraKeyAction.LiteralText("|")),
        Triple("key_tilde", "~", ExtraKeyAction.LiteralText("~")),
        Triple("key_home", "Home", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.HOME))),
        Triple("key_end", "End", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.END))),
        Triple("key_pgup", "PgUp", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.PGUP))),
        Triple("key_pgdn", "PgDn", ExtraKeyAction.Chord(KeyChord.Special(SpecialKey.PGDN))),
        Triple("key_tmux_detach", "Detach", ExtraKeyAction.TmuxMacro(KeyChord.Literal("d"))),
        Triple("key_tmux_zoom", "Zoom", ExtraKeyAction.TmuxMacro(KeyChord.Literal("z"))),
        Triple("key_tmux_split_v", "Split |", ExtraKeyAction.TmuxMacro(KeyChord.Literal("%"))),
        Triple("key_tmux_split_h", "Split —", ExtraKeyAction.TmuxMacro(KeyChord.Literal("\""))),
        Triple("key_tmux_last", "Last ⇄", ExtraKeyAction.TmuxMacro(KeyChord.Literal("l"))),
        Triple("key_tmux_rename", "Rename", ExtraKeyAction.TmuxMacro(KeyChord.Literal(","))),
    ).mapIndexed { index, (id, label, action) ->
        ExtraKeyButton(
            id = id,
            label = label,
            action = action,
            orderIndex = index,
        )
    }
}
