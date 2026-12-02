package com.personal.terminal.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.terminal.domain.input.ExtraKeyListEditor
import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.HardwareKeyboardBarMode
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.KnownHostRecord
import com.personal.terminal.domain.model.TerminalSettings
import com.personal.terminal.domain.model.TwoFingerSwipeAction
import com.personal.terminal.ui.theme.TerminalThemes
import kotlin.math.roundToInt

private enum class EditorActionKind {
    CHORD,
    TMUX_MACRO,
    LITERAL,
    PREFIX_ONLY,
    WINDOW_JUMP,
}

private data class ShortcutPreset(
    val label: String,
    val kind: EditorActionKind,
    val payload: String,
)

private val QUICK_SHORTCUT_PRESETS = listOf(
    ShortcutPreset("^B", EditorActionKind.PREFIX_ONLY, ""),
    ShortcutPreset("^W", EditorActionKind.CHORD, "CTRL+W"),
    ShortcutPreset("^C", EditorActionKind.CHORD, "CTRL+C"),
    ShortcutPreset("^D", EditorActionKind.CHORD, "CTRL+D"),
    ShortcutPreset("^L", EditorActionKind.CHORD, "CTRL+L"),
    ShortcutPreset("^R", EditorActionKind.CHORD, "CTRL+R"),
    ShortcutPreset("^Z", EditorActionKind.CHORD, "CTRL+Z"),
    ShortcutPreset("Esc", EditorActionKind.CHORD, "ESC"),
    ShortcutPreset("Tab", EditorActionKind.CHORD, "TAB"),
    ShortcutPreset("←", EditorActionKind.CHORD, "LEFT"),
    ShortcutPreset("↓", EditorActionKind.CHORD, "DOWN"),
    ShortcutPreset("↑", EditorActionKind.CHORD, "UP"),
    ShortcutPreset("→", EditorActionKind.CHORD, "RIGHT"),
    ShortcutPreset("Home", EditorActionKind.CHORD, "HOME"),
    ShortcutPreset("End", EditorActionKind.CHORD, "END"),
    ShortcutPreset("PgUp", EditorActionKind.CHORD, "PGUP"),
    ShortcutPreset("PgDn", EditorActionKind.CHORD, "PGDN"),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: TerminalSettings,
    extraKeys: List<ExtraKeyButton>,
    knownHosts: List<KnownHostRecord>,
    onSetTmuxPrefix: (KeyChord) -> Unit,
    onSetTheme: (String) -> Unit,
    onSetFontSize: (Float) -> Unit,
    onSetSwipeAction: (TwoFingerSwipeAction) -> Unit,
    onSetHardwareBarMode: (HardwareKeyboardBarMode) -> Unit,
    onSetTouchCursorEnabled: (Boolean) -> Unit,
    onSetHapticFeedback: (Boolean) -> Unit,
    onReplaceExtraKeys: (List<ExtraKeyButton>) -> Unit,
    onResetExtraKeys: () -> Unit,
    onDeleteKnownHost: (String) -> Unit,
) {
    var customPrefixText by remember(settings.globalTmuxPrefix) {
        mutableStateOf(settings.globalTmuxPrefix.toSpec())
    }
    var prefixError by remember { mutableStateOf<String?>(null) }
    var showShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ExtraKeyButton?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val activeTheme = remember(settings.themeId) { TerminalThemes.byId(settings.themeId) }
    val orderedKeys = remember(extraKeys) { extraKeys.sortedBy { it.orderIndex } }
    val enabledCount = remember(orderedKeys) { orderedKeys.count { it.enabled } }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Settings", fontWeight = FontWeight.SemiBold) })
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. tmux 프리픽스 및 기본 동작
            item {
                SectionCard(title = "tmux Prefix & Ergonomics") {
                    Text(
                        text = "Global Prefix (active: ${settings.globalTmuxPrefix.shortLabel()})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyChord.PRESET_PREFIXES.forEach { (chord, label) ->
                            FilterChip(
                                selected = settings.globalTmuxPrefix == chord,
                                onClick = {
                                    customPrefixText = chord.toSpec()
                                    prefixError = null
                                    onSetTmuxPrefix(chord)
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = customPrefixText,
                            onValueChange = {
                                customPrefixText = it.uppercase()
                                prefixError = null
                            },
                            label = { Text("Custom Prefix (e.g., CTRL+X)") },
                            isError = prefixError != null,
                            supportingText = prefixError?.let { { Text(it) } },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            enabled = customPrefixText.isNotBlank(),
                            onClick = {
                                KeyChord.parse(customPrefixText)
                                    .onSuccess { chord ->
                                        prefixError = null
                                        onSetTmuxPrefix(chord)
                                    }
                                    .onFailure { prefixError = "Invalid chord" }
                            },
                        ) {
                            Text("Apply")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingToggleRow(
                        title = "Haptic Key Feedback",
                        subtitle = "Subtle vibration when tapping shortcut keys",
                        checked = settings.hapticFeedback,
                        onCheckedChange = onSetHapticFeedback,
                    )
                }
            }

            // 2. 사용자 지정 키보드 단축키 바
            item {
                SectionCard(
                    title = "Keyboard Shortcuts ($enabledCount/${orderedKeys.size})",
                    headerAction = {
                        Row {
                            IconButton(
                                onClick = {
                                    editingShortcut = null
                                    showShortcutDialog = true
                                },
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add Shortcut")
                            }
                            IconButton(onClick = { showResetConfirm = true }) {
                                Icon(Icons.Default.RestartAlt, contentDescription = "Reset Defaults")
                            }
                        }
                    },
                ) {
                    Text(
                        text = "Customize the bar above your keyboard. Reorder with ↑/↓, tap ✎ to edit, or + to add keys.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    KeyboardBarPreview(
                        buttons = orderedKeys,
                        activePrefix = settings.globalTmuxPrefix,
                    )

                    if (orderedKeys.isEmpty()) {
                        Text(
                            text = "No shortcuts yet. Tap + to add one or ↺ to restore defaults.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        orderedKeys.forEachIndexed { index, key ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1E1E2E))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    IconButton(
                                        enabled = index > 0,
                                        onClick = {
                                            onReplaceExtraKeys(ExtraKeyListEditor.moveUp(extraKeys, key.id))
                                        },
                                        modifier = Modifier.size(26.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.ArrowUpward,
                                            contentDescription = "Move Up",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    IconButton(
                                        enabled = index < orderedKeys.lastIndex,
                                        onClick = {
                                            onReplaceExtraKeys(ExtraKeyListEditor.moveDown(extraKeys, key.id))
                                        },
                                        modifier = Modifier.size(26.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.ArrowDownward,
                                            contentDescription = "Move Down",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }

                                Spacer(Modifier.width(6.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = key.displayLabel(settings.globalTmuxPrefix),
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = if (key.enabled) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        },
                                    )
                                    Text(
                                        text = describeAction(key.action),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        editingShortcut = key
                                        showShortcutDialog = true
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "Edit Shortcut",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                Switch(
                                    checked = key.enabled,
                                    onCheckedChange = { enabled ->
                                        onReplaceExtraKeys(
                                            ExtraKeyListEditor.upsert(extraKeys, key.copy(enabled = enabled)),
                                        )
                                    },
                                )

                                IconButton(
                                    onClick = {
                                        onReplaceExtraKeys(ExtraKeyListEditor.remove(extraKeys, key.id))
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete Shortcut",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. 제스처 및 외장 키보드
            item {
                SectionCard(title = "Gestures & Bluetooth/USB Keyboard") {
                    SettingToggleRow(
                        title = "Tap to Move Cursor & Mouse",
                        subtitle = "Tap on the active line to move cursor, or click/scroll in mouse-enabled tmux & vim",
                        checked = settings.touchCursorEnabled,
                        onCheckedChange = onSetTouchCursorEnabled,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Two-Finger Horizontal Swipe",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TwoFingerSwipeAction.entries.forEach { action ->
                            FilterChip(
                                selected = settings.twoFingerSwipeAction == action,
                                onClick = { onSetSwipeAction(action) },
                                label = { Text(action.label) },
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Extra-Keys Bar with Hardware Keyboard",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HardwareKeyboardBarMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.hardwareKeyboardBarMode == mode,
                                onClick = { onSetHardwareBarMode(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                }
            }

            // 4. 테마 및 글꼴
            item {
                SectionCard(title = "Appearance & Font") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(activeTheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "user@dev:~$ tmux ls",
                            color = activeTheme.foreground,
                            fontFamily = FontFamily.Monospace,
                            fontSize = settings.fontSizeSp.sp,
                        )
                        Text(
                            text = "[0] 0:build* 1:api 2:logs",
                            color = Color(activeTheme.ansi16[2]),
                            fontFamily = FontFamily.Monospace,
                            fontSize = settings.fontSizeSp.sp,
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TerminalThemes.all.forEach { theme ->
                            val selected = theme.id == settings.themeId
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color(0xFF24273A))
                                    .border(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else Color(0xFF313244),
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable { onSetTheme(theme.id) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(theme.background)
                                        .border(1.dp, theme.accent, CircleShape),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(theme.name, fontSize = 12.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Font Size", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${settings.fontSizeSp.roundToInt()} sp",
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = settings.fontSizeSp,
                        onValueChange = onSetFontSize,
                        valueRange = 9f..24f,
                    )
                }
            }

            // 5. Known Hosts
            item {
                Text(
                    text = "KNOWN HOSTS (${knownHosts.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp,
                )
            }
            if (knownHosts.isEmpty()) {
                item {
                    Text(
                        text = "No trusted host keys yet. Fingerprints are saved on first SSH connect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(knownHosts, key = { it.hostPortKey }) { kh ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = kh.hostPortKey,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "${kh.keyAlgorithm} • ${kh.fingerprintSha256}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onDeleteKnownHost(kh.hostPortKey) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Revoke Host Key",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showShortcutDialog) {
        ShortcutEditorDialog(
            initial = editingShortcut,
            onDismiss = { showShortcutDialog = false },
            onSave = { button ->
                onReplaceExtraKeys(ExtraKeyListEditor.upsert(extraKeys, button))
                showShortcutDialog = false
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Shortcuts?") },
            text = { Text("Restore the keyboard shortcut bar to its default buttons and order?") },
            confirmButton = {
                Button(onClick = {
                    onResetExtraKeys()
                    showResetConfirm = false
                }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun KeyboardBarPreview(
    buttons: List<ExtraKeyButton>,
    activePrefix: KeyChord,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF11111B))
            .border(1.dp, Color(0xFF313244), RoundedCornerShape(10.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "LIVE PREVIEW ABOVE KEYBOARD",
            fontSize = 9.sp,
            letterSpacing = 0.8.sp,
            color = Color(0xFFA6ADC8),
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewChip("Ctrl")
            PreviewChip("Alt")
            buttons.filter { it.enabled }.forEach { button ->
                val isAccent = button.action == ExtraKeyAction.TmuxPrefix
                PreviewChip(
                    label = button.displayLabel(activePrefix),
                    bg = if (isAccent) Color(0xFF2A3656) else Color(0xFF24273A),
                    fg = if (isAccent) Color(0xFF89B4FA) else Color(0xFFCDD6F4),
                )
            }
            PreviewChip("✎", bg = Color(0xFF1E1E2E), fg = Color(0xFFA6ADC8))
        }
    }
}

@Composable
private fun PreviewChip(
    label: String,
    bg: Color = Color(0xFF24273A),
    fg: Color = Color(0xFFCDD6F4),
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, Color(0xFF313244)),
        modifier = Modifier
            .height(28.dp)
            .widthIn(min = 32.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Text(
                text = label,
                color = fg,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

private fun describeAction(action: ExtraKeyAction): String = when (action) {
    ExtraKeyAction.TmuxPrefix -> "Active tmux Prefix"
    ExtraKeyAction.WindowJumpPicker -> "Window 0–9 Quick Jump"
    is ExtraKeyAction.TmuxMacro -> "<Prefix> + ${action.key.toSpec()}"
    is ExtraKeyAction.Chord -> "Chord: ${action.chord.toSpec()}"
    is ExtraKeyAction.LiteralText -> "Text: ${action.text}"
}

@Composable
private fun SectionCard(
    title: String,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                headerAction?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutEditorDialog(
    initial: ExtraKeyButton?,
    onDismiss: () -> Unit,
    onSave: (ExtraKeyButton) -> Unit,
) {
    var actionKind by remember(initial) {
        mutableStateOf(
            when (initial?.action) {
                is ExtraKeyAction.Chord -> EditorActionKind.CHORD
                is ExtraKeyAction.TmuxMacro -> EditorActionKind.TMUX_MACRO
                is ExtraKeyAction.LiteralText -> EditorActionKind.LITERAL
                ExtraKeyAction.TmuxPrefix -> EditorActionKind.PREFIX_ONLY
                ExtraKeyAction.WindowJumpPicker -> EditorActionKind.WINDOW_JUMP
                null -> EditorActionKind.CHORD
            },
        )
    }
    var label by remember(initial) { mutableStateOf(initial?.label ?: "") }
    var payload by remember(initial) {
        mutableStateOf(
            when (val a = initial?.action) {
                is ExtraKeyAction.TmuxMacro -> a.key.toSpec()
                is ExtraKeyAction.Chord -> a.chord.toSpec()
                is ExtraKeyAction.LiteralText -> a.text
                else -> ""
            },
        )
    }
    var error by remember { mutableStateOf<String?>(null) }

    val needsPayload = actionKind != EditorActionKind.PREFIX_ONLY && actionKind != EditorActionKind.WINDOW_JUMP

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Shortcut" else "Edit Shortcut") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Quick Presets",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QUICK_SHORTCUT_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = actionKind == preset.kind &&
                                label == preset.label &&
                                payload == preset.payload,
                            onClick = {
                                actionKind = preset.kind
                                label = preset.label
                                payload = preset.payload
                                error = null
                            },
                            label = { Text(preset.label, fontFamily = FontFamily.Monospace) },
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = actionKind == EditorActionKind.CHORD,
                        onClick = { actionKind = EditorActionKind.CHORD; error = null },
                        label = { Text("Key / Ctrl / Alt") },
                    )
                    FilterChip(
                        selected = actionKind == EditorActionKind.TMUX_MACRO,
                        onClick = { actionKind = EditorActionKind.TMUX_MACRO; error = null },
                        label = { Text("<Prefix>+Key") },
                    )
                    FilterChip(
                        selected = actionKind == EditorActionKind.LITERAL,
                        onClick = { actionKind = EditorActionKind.LITERAL; error = null },
                        label = { Text("Text/Cmd") },
                    )
                    FilterChip(
                        selected = actionKind == EditorActionKind.PREFIX_ONLY,
                        onClick = {
                            actionKind = EditorActionKind.PREFIX_ONLY
                            if (label.isBlank()) label = "^B"
                            error = null
                        },
                        label = { Text("Prefix Only") },
                    )
                    FilterChip(
                        selected = actionKind == EditorActionKind.WINDOW_JUMP,
                        onClick = {
                            actionKind = EditorActionKind.WINDOW_JUMP
                            if (label.isBlank()) label = "#"
                            error = null
                        },
                        label = { Text("0–9 Picker") },
                    )
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it; error = null },
                    label = { Text("Button Label (e.g., ^W, ←, Reload)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (needsPayload) {
                    OutlinedTextField(
                        value = payload,
                        onValueChange = { payload = it; error = null },
                        label = {
                            Text(
                                when (actionKind) {
                                    EditorActionKind.TMUX_MACRO -> "Key after Prefix (e.g., r, |, -)"
                                    EditorActionKind.CHORD -> "Key or Chord (e.g., CTRL+W, LEFT, ESC)"
                                    else -> "Literal Text (use \\n for Enter)"
                                },
                            )
                        },
                        isError = error != null,
                        supportingText = error?.let { { Text(it) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = label.isNotBlank() && (!needsPayload || payload.isNotBlank()),
                onClick = {
                    val action = when (actionKind) {
                        EditorActionKind.TMUX_MACRO -> {
                            val chord = KeyChord.parse(payload).getOrElse {
                                error = "Enter a valid key after prefix."
                                return@Button
                            }
                            ExtraKeyAction.TmuxMacro(chord)
                        }
                        EditorActionKind.CHORD -> {
                            val chord = KeyChord.parse(payload).getOrElse {
                                error = "Enter a valid key or chord (e.g., CTRL+W, LEFT)."
                                return@Button
                            }
                            ExtraKeyAction.Chord(chord)
                        }
                        EditorActionKind.LITERAL -> ExtraKeyAction.LiteralText(payload)
                        EditorActionKind.PREFIX_ONLY -> ExtraKeyAction.TmuxPrefix
                        EditorActionKind.WINDOW_JUMP -> ExtraKeyAction.WindowJumpPicker
                    }
                    onSave(
                        ExtraKeyButton(
                            id = initial?.id ?: "custom_${System.currentTimeMillis()}",
                            label = label.trim(),
                            action = action,
                            orderIndex = initial?.orderIndex ?: Int.MAX_VALUE,
                            enabled = initial?.enabled ?: true,
                        ),
                    )
                },
            ) {
                Text(if (initial == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
