package com.personal.terminal.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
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
import com.personal.terminal.domain.model.BarMode
import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.HardwareKeyboardBarMode
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.KnownHostRecord
import com.personal.terminal.domain.model.TerminalSettings
import com.personal.terminal.domain.model.TwoFingerSwipeAction
import com.personal.terminal.ui.theme.TerminalThemes
import kotlin.math.roundToInt

private enum class CustomActionKind {
    TMUX_MACRO,
    CHORD,
    LITERAL,
}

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
    onSetStartInTmuxBar: (Boolean) -> Unit,
    onSetHapticFeedback: (Boolean) -> Unit,
    onToggleExtraKey: (ExtraKeyButton, Boolean) -> Unit,
    onAddCustomExtraKey: (ExtraKeyButton) -> Unit,
    onDeleteExtraKey: (String) -> Unit,
    onResetExtraKeys: () -> Unit,
    onDeleteKnownHost: (String) -> Unit,
) {
    var customPrefixText by remember(settings.globalTmuxPrefix) {
        mutableStateOf(settings.globalTmuxPrefix.toSpec())
    }
    var prefixError by remember { mutableStateOf<String?>(null) }
    var showAddKeyDialog by remember { mutableStateOf(false) }

    val activeTheme = remember(settings.themeId) { TerminalThemes.byId(settings.themeId) }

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
                        title = "Start Terminal in tmux Bar",
                        subtitle = "Show window-switching bar by default instead of Standard keys",
                        checked = settings.startInTmuxBar,
                        onCheckedChange = onSetStartInTmuxBar,
                    )
                    SettingToggleRow(
                        title = "Haptic Key Feedback",
                        subtitle = "Subtle vibration when tapping extra keys & tmux macros",
                        checked = settings.hapticFeedback,
                        onCheckedChange = onSetHapticFeedback,
                    )
                }
            }

            // 2. 제스처 및 외장 키보드
            item {
                SectionCard(title = "Gestures & Bluetooth/USB Keyboard") {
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

            // 3. 테마 및 글꼴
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

            // 4. 사용자 지정 단축키
            item {
                SectionCard(
                    title = "Custom Shortcuts & Bars",
                    headerAction = {
                        Row {
                            IconButton(onClick = { showAddKeyDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = "Add Shortcut")
                            }
                            IconButton(onClick = onResetExtraKeys) {
                                Icon(Icons.Default.RestartAlt, contentDescription = "Reset Defaults")
                            }
                        }
                    },
                ) {
                    Text(
                        text = "Toggle buttons on/off or add custom chords (e.g., Ctrl+x, <Prefix> r).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    extraKeys.forEach { key ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${key.displayLabel(settings.globalTmuxPrefix)}  [${key.barMode.name}]",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                )
                                Text(
                                    text = describeAction(key.action),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = key.enabled,
                                onCheckedChange = { onToggleExtraKey(key, it) },
                            )
                            if (key.id.startsWith("custom_")) {
                                IconButton(onClick = { onDeleteExtraKey(key.id) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete Custom Key",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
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

    if (showAddKeyDialog) {
        AddCustomKeyDialog(
            nextOrderIndex = (extraKeys.maxOfOrNull { it.orderIndex } ?: 0) + 1,
            onDismiss = { showAddKeyDialog = false },
            onAdd = {
                onAddCustomExtraKey(it)
                showAddKeyDialog = false
            },
        )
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
private fun AddCustomKeyDialog(
    nextOrderIndex: Int,
    onDismiss: () -> Unit,
    onAdd: (ExtraKeyButton) -> Unit,
) {
    var barMode by remember { mutableStateOf(BarMode.TMUX) }
    var actionKind by remember { mutableStateOf(CustomActionKind.TMUX_MACRO) }
    var label by remember { mutableStateOf("") }
    var payload by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = barMode == BarMode.TMUX,
                        onClick = { barMode = BarMode.TMUX },
                        label = { Text("tmux Bar") },
                    )
                    FilterChip(
                        selected = barMode == BarMode.STANDARD,
                        onClick = { barMode = BarMode.STANDARD },
                        label = { Text("Standard Bar") },
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = actionKind == CustomActionKind.TMUX_MACRO,
                        onClick = { actionKind = CustomActionKind.TMUX_MACRO; error = null },
                        label = { Text("<Prefix>+Key") },
                    )
                    FilterChip(
                        selected = actionKind == CustomActionKind.CHORD,
                        onClick = { actionKind = CustomActionKind.CHORD; error = null },
                        label = { Text("Chord (Ctrl/Alt)") },
                    )
                    FilterChip(
                        selected = actionKind == CustomActionKind.LITERAL,
                        onClick = { actionKind = CustomActionKind.LITERAL; error = null },
                        label = { Text("Text/Cmd") },
                    )
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it; error = null },
                    label = { Text("Button Label (e.g., Reload, ^X)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = payload,
                    onValueChange = { payload = it; error = null },
                    label = {
                        Text(
                            when (actionKind) {
                                CustomActionKind.TMUX_MACRO -> "Key after Prefix (e.g., r, |, -)"
                                CustomActionKind.CHORD -> "Chord (e.g., CTRL+X, ALT+N)"
                                CustomActionKind.LITERAL -> "Literal Text (use \\n for Enter)"
                            },
                        )
                    },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = label.isNotBlank() && payload.isNotBlank(),
                onClick = {
                    val action = when (actionKind) {
                        CustomActionKind.TMUX_MACRO -> {
                            val chord = KeyChord.parse(payload).getOrElse {
                                error = "Enter a valid key after prefix."
                                return@Button
                            }
                            ExtraKeyAction.TmuxMacro(chord)
                        }
                        CustomActionKind.CHORD -> {
                            val chord = KeyChord.parse(payload).getOrElse {
                                error = "Enter a valid chord (e.g., CTRL+X)."
                                return@Button
                            }
                            ExtraKeyAction.Chord(chord)
                        }
                        CustomActionKind.LITERAL -> ExtraKeyAction.LiteralText(payload)
                    }
                    onAdd(
                        ExtraKeyButton(
                            id = "custom_${System.currentTimeMillis()}",
                            barMode = barMode,
                            label = label.trim(),
                            action = action,
                            orderIndex = nextOrderIndex,
                            enabled = true,
                        ),
                    )
                },
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
