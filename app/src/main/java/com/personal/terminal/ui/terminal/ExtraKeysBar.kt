package com.personal.terminal.ui.terminal

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.terminal.domain.input.ExtraBarOverlay
import com.personal.terminal.domain.input.ModifierState
import com.personal.terminal.domain.input.TerminalUiEvent
import com.personal.terminal.domain.input.TerminalUiState
import com.personal.terminal.domain.input.TmuxInputEncoder
import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.SpecialKey

/**
 * 자체 상태를 보유하지 않고 TerminalUiState와 단일 단축키 목록으로 동작하는 키보드 상단 단축키 바다.
 */
@Composable
fun ExtraKeysBar(
    uiState: TerminalUiState,
    activeTmuxPrefix: KeyChord,
    extraKeys: List<ExtraKeyButton>,
    composingText: String,
    onEvent: (TerminalUiEvent) -> Unit,
    onFlushComposing: () -> Unit,
    onSendChunks: (List<ByteArray>) -> Unit,
    onEditShortcuts: () -> Unit,
    hapticEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current

    fun haptic() {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF181825)),
    ) {
        HorizontalDivider(color = Color(0xFF313244), thickness = 1.dp)

        // 조합이 끝나기 전에도 현재 입력 중인 한글·예측 글자를 화면에서 확인할 수 있게 보여 준다.
        AnimatedVisibility(visible = composingText.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E1E2E))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "IME",
                    color = Color(0xFF89B4FA),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = Color(0xFF2A3656),
                    border = BorderStroke(1.dp, Color(0xFF4C649B)),
                ) {
                    Text(
                        text = composingText,
                        color = Color(0xFFCDD6F4),
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }

        // '#' 버튼을 누르면 0~9 tmux 윈도우 번호로 바로 이동하는 줄을 펼친다.
        AnimatedVisibility(visible = uiState.overlay == ExtraBarOverlay.WindowJumpStrip) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E1E2E))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "WIN",
                    color = Color(0xFF89B4FA),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                (0..9).forEach { idx ->
                    KeyChip(
                        label = idx.toString(),
                        containerColor = Color(0xFF2A3656),
                        contentColor = Color(0xFFD6E4FF),
                        onClick = {
                            haptic()
                            onFlushComposing()
                            onSendChunks(TmuxInputEncoder.encodeWindowJump(activeTmuxPrefix, idx))
                            onEvent(TerminalUiEvent.DismissOverlay)
                        },
                    )
                }
                KeyChip(
                    label = "✕",
                    containerColor = Color(0xFF313244),
                    contentColor = Color(0xFFA6ADC8),
                    onClick = {
                        haptic()
                        onEvent(TerminalUiEvent.DismissOverlay)
                    },
                )
            }
        }

        // tmux 스크롤·복사 모드([) 진입 뒤 PgUp·PgDn과 종료(q)를 바로 누르는 보조 바를 보여 준다.
        AnimatedVisibility(visible = uiState.overlay == ExtraBarOverlay.CopyModeControls) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF24273A))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "tmux copy/scroll mode",
                    color = Color(0xFFF9E2AF),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KeyChip(
                        label = "PgUp",
                        onClick = {
                            haptic()
                            onFlushComposing()
                            onSendChunks(listOf(KeyChord.Special(SpecialKey.PGUP).toBytes()))
                        },
                    )
                    KeyChip(
                        label = "PgDn",
                        onClick = {
                            haptic()
                            onFlushComposing()
                            onSendChunks(listOf(KeyChord.Special(SpecialKey.PGDN).toBytes()))
                        },
                    )
                    KeyChip(
                        label = "Exit (q)",
                        containerColor = Color(0xFF45202B),
                        contentColor = Color(0xFFF38BA8),
                        onClick = {
                            haptic()
                            onFlushComposing()
                            onSendChunks(listOf("q".toByteArray(Charsets.UTF_8)))
                            onEvent(TerminalUiEvent.DismissOverlay)
                        },
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            extraKeys.filter { it.enabled }.forEach { button ->
                when (val action = button.action) {
                    ExtraKeyAction.ModifierCtrl -> ModifierChip(
                        label = if (uiState.ctrlState == ModifierState.LOCKED) {
                            "${button.label.uppercase()}●"
                        } else {
                            button.label
                        },
                        state = uiState.ctrlState,
                        onTap = {
                            haptic()
                            onFlushComposing()
                            onEvent(TerminalUiEvent.TapCtrl)
                        },
                        onDoubleTap = {
                            haptic()
                            onFlushComposing()
                            onEvent(TerminalUiEvent.DoubleTapCtrl)
                        },
                    )
                    ExtraKeyAction.ModifierAlt -> ModifierChip(
                        label = if (uiState.altState == ModifierState.LOCKED) {
                            "${button.label.uppercase()}●"
                        } else {
                            button.label
                        },
                        state = uiState.altState,
                        onTap = {
                            haptic()
                            onFlushComposing()
                            onEvent(TerminalUiEvent.TapAlt)
                        },
                        onDoubleTap = {
                            haptic()
                            onFlushComposing()
                            onEvent(TerminalUiEvent.DoubleTapAlt)
                        },
                    )
                    else -> {
                        val isAccent = action == ExtraKeyAction.TmuxPrefix ||
                            (action == ExtraKeyAction.WindowJumpPicker &&
                                uiState.overlay == ExtraBarOverlay.WindowJumpStrip)

                        KeyChip(
                            label = button.displayLabel(activeTmuxPrefix),
                            containerColor = if (isAccent) Color(0xFF2A3656) else Color(0xFF24273A),
                            contentColor = if (isAccent) Color(0xFF89B4FA) else Color(0xFFCDD6F4),
                            borderColor = if (isAccent) Color(0xFF4C649B) else Color(0xFF313244),
                            onClick = {
                                haptic()
                                onFlushComposing()
                                when (action) {
                                    ExtraKeyAction.WindowJumpPicker ->
                                        onEvent(TerminalUiEvent.ToggleWindowJumpStrip)
                                    else -> {
                                        if (action is ExtraKeyAction.TmuxMacro && action.key == KeyChord.Literal("[")) {
                                            onEvent(TerminalUiEvent.EnterCopyMode)
                                        }
                                        val chunks = TmuxInputEncoder.encodeButton(button, activeTmuxPrefix)
                                        if (chunks.isNotEmpty()) onSendChunks(chunks)
                                    }
                                }
                            },
                        )
                    }
                }
            }

            KeyChip(
                label = "✎",
                containerColor = Color(0xFF1E1E2E),
                contentColor = Color(0xFFA6ADC8),
                borderColor = Color(0xFF313244),
                onClick = {
                    haptic()
                    onFlushComposing()
                    onEditShortcuts()
                },
            )
        }
    }
}

@Composable
private fun KeyChip(
    label: String,
    onClick: () -> Unit,
    containerColor: Color = Color(0xFF24273A),
    contentColor: Color = Color(0xFFCDD6F4),
    borderColor: Color = Color(0xFF313244),
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 38.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 9.dp),
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModifierChip(
    label: String,
    state: ModifierState,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
) {
    val bg = when (state) {
        ModifierState.OFF -> Color(0xFF24273A)
        ModifierState.ARMED -> Color(0xFF2A3656)
        ModifierState.LOCKED -> Color(0xFF213626)
    }
    val fg = when (state) {
        ModifierState.OFF -> Color(0xFFCDD6F4)
        ModifierState.ARMED -> Color(0xFF89B4FA)
        ModifierState.LOCKED -> Color(0xFFA6E3A1)
    }
    val border = when (state) {
        ModifierState.OFF -> Color(0xFF313244)
        ModifierState.ARMED -> Color(0xFF89B4FA)
        ModifierState.LOCKED -> Color(0xFFA6E3A1)
    }
    val shape = RoundedCornerShape(7.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 44.dp)
            .clip(shape)
            .background(bg)
            .combinedClickable(
                onClick = onTap,
                onDoubleClick = onDoubleTap,
            )
            .padding(horizontal = 9.dp),
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (state == ModifierState.OFF) FontWeight.Medium else FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
        Surface(
            color = Color.Transparent,
            shape = shape,
            border = BorderStroke(1.dp, border),
            modifier = Modifier.matchParentSize(),
        ) {}
    }
}
