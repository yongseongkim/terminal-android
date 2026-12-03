package com.personal.terminal.ui.settings

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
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
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.fragment.app.FragmentActivity
import com.personal.terminal.adapter.crypto.BiometricAuthHelper
import com.personal.terminal.domain.input.ExtraKeyListEditor
import com.personal.terminal.domain.model.CommandSnippet
import com.personal.terminal.domain.model.ExtraKeyAction
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.HardwareKeyboardBarMode
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.KnownHostRecord
import com.personal.terminal.domain.model.TerminalFont
import com.personal.terminal.domain.model.TerminalSettings
import com.personal.terminal.domain.model.TwoFingerSwipeAction
import com.personal.terminal.ui.terminal.SnippetEditorDialog
import com.personal.terminal.ui.theme.TerminalFontLoader
import com.personal.terminal.ui.theme.TerminalThemes
import kotlin.math.roundToInt

private enum class EditorActionKind {
    MODIFIER_CTRL,
    MODIFIER_ALT,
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
    ShortcutPreset("Ctrl", EditorActionKind.MODIFIER_CTRL, ""),
    ShortcutPreset("Alt", EditorActionKind.MODIFIER_ALT, ""),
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
    snippets: List<CommandSnippet>,
    knownHosts: List<KnownHostRecord>,
    onSetTmuxPrefix: (KeyChord) -> Unit,
    onSetTheme: (String) -> Unit,
    onSetFontId: (String) -> Unit,
    onSetFontSize: (Float) -> Unit,
    onSetSwipeAction: (TwoFingerSwipeAction) -> Unit,
    onSetHardwareBarMode: (HardwareKeyboardBarMode) -> Unit,
    onSetTouchCursorEnabled: (Boolean) -> Unit,
    onSetBracketedPaste: (Boolean) -> Unit,
    onSetAutoReconnect: (Boolean) -> Unit,
    onSetBiometricLock: (Boolean) -> Unit,
    onSetHapticFeedback: (Boolean) -> Unit,
    onReplaceExtraKeys: (List<ExtraKeyButton>) -> Unit,
    onResetExtraKeys: () -> Unit,
    onSaveSnippet: (CommandSnippet) -> Unit,
    onDeleteSnippet: (CommandSnippet) -> Unit,
    onDeleteKnownHost: (String) -> Unit,
) {
    var customPrefixText by remember(settings.globalTmuxPrefix) {
        mutableStateOf(settings.globalTmuxPrefix.toSpec())
    }
    var prefixError by remember { mutableStateOf<String?>(null) }
    var showShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ExtraKeyButton?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showSnippetDialog by remember { mutableStateOf(false) }
    var editingSnippet by remember { mutableStateOf<CommandSnippet?>(null) }
    var biometricStatusMessage by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val activeTheme = remember(settings.themeId) { TerminalThemes.byId(settings.themeId) }
    val previewFontFamily = remember(settings.fontId) {
        TerminalFontLoader.fontFamily(context, settings.fontId)
    }
    val canUseBiometrics = remember(context) { BiometricAuthHelper.canAuthenticate(context) }
    val view = LocalView.current
    val density = LocalDensity.current
    val rowSpacingPx = with(density) { 10.dp.toPx() }
    val fallbackRowHeightPx = with(density) { 54.dp.toPx() }

    var localOrderedKeys by remember { mutableStateOf(extraKeys.sortedBy { it.orderIndex }) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeights = remember { mutableStateMapOf<String, Int>() }

    LaunchedEffect(extraKeys, draggingId) {
        if (draggingId == null) {
            localOrderedKeys = extraKeys.sortedBy { it.orderIndex }
        }
    }

    val enabledCount = remember(localOrderedKeys) { localOrderedKeys.count { it.enabled } }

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
                    title = "Keyboard Shortcuts ($enabledCount/${localOrderedKeys.size})",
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
                        text = "Drag ≡ to reorder, toggle switches to show/hide (including Ctrl & Alt), tap ✎ to edit, or + to add.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    KeyboardBarPreview(
                        buttons = localOrderedKeys,
                        activePrefix = settings.globalTmuxPrefix,
                    )

                    if (localOrderedKeys.isEmpty()) {
                        Text(
                            text = "No shortcuts yet. Tap + to add one or ↺ to restore defaults.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        localOrderedKeys.forEach { shortcut ->
                            key(shortcut.id) {
                                val isDragging = draggingId == shortcut.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .graphicsLayer {
                                            translationY = if (isDragging) dragOffsetY else 0f
                                            shadowElevation = if (isDragging) 16f else 0f
                                            scaleX = if (isDragging) 1.02f else 1f
                                            scaleY = if (isDragging) 1.02f else 1f
                                        }
                                        .onSizeChanged { rowHeights[shortcut.id] = it.height }
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isDragging) Color(0xFF282C42) else Color(0xFF1E1E2E))
                                        .border(
                                            width = if (isDragging) 1.dp else 0.dp,
                                            color = if (isDragging) Color(0xFF89B4FA) else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(width = 36.dp, height = 40.dp)
                                            .pointerInput(shortcut.id) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        draggingId = shortcut.id
                                                        dragOffsetY = 0f
                                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                    },
                                                    onDragEnd = {
                                                        val committed = localOrderedKeys
                                                        draggingId = null
                                                        dragOffsetY = 0f
                                                        onReplaceExtraKeys(committed)
                                                    },
                                                    onDragCancel = {
                                                        draggingId = null
                                                        dragOffsetY = 0f
                                                        localOrderedKeys = extraKeys.sortedBy { it.orderIndex }
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetY += dragAmount.y
                                                        var idx = localOrderedKeys.indexOfFirst { it.id == shortcut.id }
                                                        if (idx < 0) return@detectDragGestures

                                                        while (idx < localOrderedKeys.lastIndex) {
                                                            val nextId = localOrderedKeys[idx + 1].id
                                                            val stepPx = (rowHeights[nextId]?.toFloat() ?: fallbackRowHeightPx) + rowSpacingPx
                                                            if (dragOffsetY > stepPx * 0.55f) {
                                                                localOrderedKeys = ExtraKeyListEditor.move(localOrderedKeys, idx, idx + 1)
                                                                dragOffsetY -= stepPx
                                                                idx++
                                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                            } else {
                                                                break
                                                            }
                                                        }

                                                        while (idx > 0) {
                                                            val prevId = localOrderedKeys[idx - 1].id
                                                            val stepPx = (rowHeights[prevId]?.toFloat() ?: fallbackRowHeightPx) + rowSpacingPx
                                                            if (dragOffsetY < -stepPx * 0.55f) {
                                                                localOrderedKeys = ExtraKeyListEditor.move(localOrderedKeys, idx, idx - 1)
                                                                dragOffsetY += stepPx
                                                                idx--
                                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                            } else {
                                                                break
                                                            }
                                                        }
                                                    },
                                                )
                                            },
                                    ) {
                                        Icon(
                                            Icons.Default.DragHandle,
                                            contentDescription = "Drag to Reorder",
                                            tint = if (isDragging) Color(0xFF89B4FA) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }

                                    Spacer(Modifier.width(4.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = shortcut.displayLabel(settings.globalTmuxPrefix),
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            color = if (shortcut.enabled) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            },
                                        )
                                        Text(
                                            text = describeAction(shortcut.action),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            editingShortcut = shortcut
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
                                        checked = shortcut.enabled,
                                        onCheckedChange = { enabled ->
                                            val updated = ExtraKeyListEditor.upsert(
                                                localOrderedKeys,
                                                shortcut.copy(enabled = enabled),
                                            )
                                            localOrderedKeys = updated
                                            onReplaceExtraKeys(updated)
                                        },
                                    )

                                    IconButton(
                                        onClick = {
                                            val updated = ExtraKeyListEditor.remove(localOrderedKeys, shortcut.id)
                                            localOrderedKeys = updated
                                            onReplaceExtraKeys(updated)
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
            }

            // 3. 연결·보안 및 입력
            item {
                SectionCard(title = "Connection, Paste & Security") {
                    SettingToggleRow(
                        title = "Auto-Reconnect on Network Switch",
                        subtitle = "Automatically recover dropped SSH sessions across Wi-Fi ↔ 5G changes",
                        checked = settings.autoReconnectOnNetworkChange,
                        onCheckedChange = onSetAutoReconnect,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingToggleRow(
                        title = "Bracketed Paste (?2004)",
                        subtitle = "Wrap multi-line paste in vim/zsh to keep indentation safe and prevent auto-run",
                        checked = settings.bracketedPasteEnabled,
                        onCheckedChange = onSetBracketedPaste,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingToggleRow(
                        title = "Biometric App Lock",
                        subtitle = if (canUseBiometrics) {
                            "Lock app with fingerprint, face, or device PIN after leaving for 10s"
                        } else {
                            "Enroll fingerprint or screen lock in Android Settings to enable"
                        },
                        checked = settings.biometricLockEnabled,
                        onCheckedChange = { enable ->
                            biometricStatusMessage = null
                            if (!enable) {
                                onSetBiometricLock(false)
                            } else if (!canUseBiometrics) {
                                biometricStatusMessage = "No biometric or device screen lock enrolled on this device."
                            } else {
                                val activity = context as? FragmentActivity
                                if (activity == null) {
                                    biometricStatusMessage = "Biometric prompt unavailable in this context."
                                } else {
                                    BiometricAuthHelper.authenticate(
                                        activity = activity,
                                        title = "Enable Biometric Lock",
                                        subtitle = "Verify your identity to protect keys and SSH sessions",
                                        onSuccess = { onSetBiometricLock(true) },
                                        onFailure = { msg -> biometricStatusMessage = msg },
                                    )
                                }
                            }
                        },
                    )
                    biometricStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            // 4. 명령 스니펫
            item {
                SectionCard(
                    title = "Command Snippets (${snippets.size})",
                    headerAction = {
                        IconButton(
                            onClick = {
                                editingSnippet = null
                                showSnippetDialog = true
                            },
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Snippet")
                        }
                    },
                ) {
                    Text(
                        text = "Save frequent commands and run or insert them in 1 tap from the terminal toolbar (</>).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (snippets.isEmpty()) {
                        Text(
                            text = "No snippets saved yet. Tap + to create one.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        snippets.forEach { snippet ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1E1E2E))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = buildString {
                                            append(snippet.label)
                                            snippet.tag?.let { append("  [$it]") }
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = snippet.command,
                                        fontFamily = previewFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingSnippet = snippet
                                        showSnippetDialog = true
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "Edit Snippet",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteSnippet(snippet) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete Snippet",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. 제스처 및 외장 키보드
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
                            text = "\uF120  user@dev:~$ tmux ls",
                            color = activeTheme.foreground,
                            fontFamily = previewFontFamily,
                            fontSize = settings.fontSizeSp.sp,
                        )
                        Text(
                            text = "\uE725 main  [0] 0:build* 1:api 2:logs",
                            color = Color(activeTheme.ansi16[2]),
                            fontFamily = previewFontFamily,
                            fontSize = settings.fontSizeSp.sp,
                        )
                    }

                    Text(
                        text = "Terminal Font (Nerd Font Icons)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TerminalFont.entries.forEach { font ->
                            FilterChip(
                                selected = settings.fontId == font.id,
                                onClick = { onSetFontId(font.id) },
                                label = { Text(font.displayName) },
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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
                    val fontSizeSliderState = rememberSliderState(
                        value = settings.fontSizeSp,
                        trackRange = 9f..24f,
                    )
                    LaunchedEffect(settings.fontSizeSp) {
                        if (fontSizeSliderState.value != settings.fontSizeSp) {
                            fontSizeSliderState.value = settings.fontSizeSp
                        }
                    }
                    Slider(
                        state = fontSizeSliderState,
                        onValueChange = { newSize ->
                            fontSizeSliderState.value = newSize
                            onSetFontSize(newSize)
                        },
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

    if (showSnippetDialog) {
        SnippetEditorDialog(
            initial = editingSnippet,
            onDismiss = { showSnippetDialog = false },
            onSave = { snippet ->
                onSaveSnippet(snippet)
                showSnippetDialog = false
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
            buttons.filter { it.enabled }.forEach { button ->
                val isModifier = button.action == ExtraKeyAction.ModifierCtrl ||
                    button.action == ExtraKeyAction.ModifierAlt
                val isAccent = button.action == ExtraKeyAction.TmuxPrefix
                PreviewChip(
                    label = button.displayLabel(activePrefix),
                    bg = when {
                        isModifier -> Color(0xFF213626)
                        isAccent -> Color(0xFF2A3656)
                        else -> Color(0xFF24273A)
                    },
                    fg = when {
                        isModifier -> Color(0xFFA6E3A1)
                        isAccent -> Color(0xFF89B4FA)
                        else -> Color(0xFFCDD6F4)
                    },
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
    ExtraKeyAction.ModifierCtrl -> "Ctrl modifier (tap = 1×, 2× = lock)"
    ExtraKeyAction.ModifierAlt -> "Alt modifier (tap = 1×, 2× = lock)"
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
                ExtraKeyAction.ModifierCtrl -> EditorActionKind.MODIFIER_CTRL
                ExtraKeyAction.ModifierAlt -> EditorActionKind.MODIFIER_ALT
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

    val needsPayload = actionKind != EditorActionKind.MODIFIER_CTRL &&
        actionKind != EditorActionKind.MODIFIER_ALT &&
        actionKind != EditorActionKind.PREFIX_ONLY &&
        actionKind != EditorActionKind.WINDOW_JUMP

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
                        selected = actionKind == EditorActionKind.MODIFIER_CTRL,
                        onClick = {
                            actionKind = EditorActionKind.MODIFIER_CTRL
                            if (label.isBlank()) label = "Ctrl"
                            error = null
                        },
                        label = { Text("Ctrl Mod") },
                    )
                    FilterChip(
                        selected = actionKind == EditorActionKind.MODIFIER_ALT,
                        onClick = {
                            actionKind = EditorActionKind.MODIFIER_ALT
                            if (label.isBlank()) label = "Alt"
                            error = null
                        },
                        label = { Text("Alt Mod") },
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
                        EditorActionKind.MODIFIER_CTRL -> ExtraKeyAction.ModifierCtrl
                        EditorActionKind.MODIFIER_ALT -> ExtraKeyAction.ModifierAlt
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
