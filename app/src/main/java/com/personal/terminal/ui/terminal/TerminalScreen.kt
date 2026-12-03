package com.personal.terminal.ui.terminal

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.personal.terminal.adapter.terminal.TerminalImeInputView
import com.personal.terminal.adapter.terminal.TermlibTerminalSink
import com.personal.terminal.domain.input.SwipeDirection
import com.personal.terminal.domain.input.TerminalTouchRouter
import com.personal.terminal.domain.input.TerminalUiEvent
import com.personal.terminal.domain.input.TerminalUiReducer
import com.personal.terminal.domain.input.TerminalUiState
import com.personal.terminal.domain.input.TmuxInputEncoder
import com.personal.terminal.domain.input.TwoFingerSwipeClassifier
import com.personal.terminal.domain.model.CommandSnippet
import com.personal.terminal.domain.model.ExtraKeyButton
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.TerminalSettings
import com.personal.terminal.domain.model.TwoFingerSwipeAction
import com.personal.terminal.domain.ssh.HostKeyDecision
import com.personal.terminal.domain.ssh.HostKeyVerificationRequest
import com.personal.terminal.domain.ssh.PasswordPromptRequest
import com.personal.terminal.domain.ssh.SessionStatus
import com.personal.terminal.domain.ssh.SshSessionController
import com.personal.terminal.ui.theme.TerminalFontLoader
import com.personal.terminal.ui.theme.TerminalThemes
import org.connectbot.terminal.ModifierManager
import org.connectbot.terminal.SelectionController
import org.connectbot.terminal.Terminal
import kotlin.math.abs
import kotlin.math.hypot

@Composable
fun TerminalScreen(
    sessions: List<SshSessionController>,
    activeSessionId: String?,
    settings: TerminalSettings,
    extraKeys: List<ExtraKeyButton>,
    snippets: List<CommandSnippet>,
    onSelectSession: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onCycleSession: (Int) -> Unit,
    onBackToHosts: () -> Unit,
    onOpenShortcutSettings: () -> Unit,
    onSaveSnippet: (CommandSnippet) -> Unit,
    onDeleteSnippet: (CommandSnippet) -> Unit,
) {
    val activeSession = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()
    if (activeSession == null) {
        LaunchedEffect(Unit) { onBackToHosts() }
        return
    }

    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val baseViewConfig = LocalViewConfiguration.current
    val touchSlopPx = baseViewConfig.touchSlop
    // 롱프레스 텍스트 선택이 짧은 터치에 오작동하지 않도록 최소 500ms를 보장한다.
    val terminalViewConfig = remember(baseViewConfig) {
        object : ViewConfiguration by baseViewConfig {
            override val longPressTimeoutMillis: Long = maxOf(baseViewConfig.longPressTimeoutMillis, 500L)
        }
    }

    val hasHardwareKeyboard = configuration.keyboard != Configuration.KEYBOARD_NOKEYS &&
        configuration.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO

    val status by activeSession.status.collectAsState()
    val hostKeyRequest by activeSession.hostKeyRequest.collectAsState()
    val passwordPrompt by activeSession.passwordPrompt.collectAsState()
    val mouseState by activeSession.mouseState.collectAsState()

    val effectiveTheme = remember(activeSession.host.themeId, settings.themeId) {
        TerminalThemes.byId(activeSession.host.themeId ?: settings.themeId)
    }
    val activeTypeface = remember(settings.fontId) {
        TerminalFontLoader.typeface(context, settings.fontId)
    }
    val activeTmuxPrefix = remember(activeSession.host.tmuxPrefixOverride, settings.globalTmuxPrefix) {
        activeSession.host.tmuxPrefixOverride ?: settings.globalTmuxPrefix
    }

    var uiState by remember { mutableStateOf(TerminalUiState()) }
    fun dispatch(event: TerminalUiEvent) {
        uiState = TerminalUiReducer.reduce(uiState, event)
    }

    val focusRequester = remember(activeSession.id) { FocusRequester() }
    var terminalBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var selectionController by remember(activeSession.id) { mutableStateOf<SelectionController?>(null) }
    var lastSingleTouchPos by remember(activeSession.id) { mutableStateOf<Offset?>(null) }
    var composingText by remember(activeSession.id) { mutableStateOf("") }
    var imeInputView by remember { mutableStateOf<TerminalImeInputView?>(null) }
    var showSnippetsSheet by remember { mutableStateOf(false) }

    val wantSoftKeyboard = uiState.shouldShowSoftKeyboard(hasHardwareKeyboard)

    LaunchedEffect(activeSession.id, wantSoftKeyboard, imeInputView) {
        val ime = imeInputView ?: return@LaunchedEffect
        if (wantSoftKeyboard) {
            ime.showIme()
        } else {
            ime.hideIme()
        }
    }

    val latestSession = rememberUpdatedState(activeSession)
    val latestSettings = rememberUpdatedState(settings)
    val latestPrefix = rememberUpdatedState(activeTmuxPrefix)
    val latestMouseState = rememberUpdatedState(mouseState)
    val latestBoxSize = rememberUpdatedState(terminalBoxSize)
    val latestSelectionController = rememberUpdatedState(selectionController)
    val latestOnCycleSession = rememberUpdatedState(onCycleSession)

    val modifierManager = remember {
        object : ModifierManager {
            override fun isCtrlActive(): Boolean = uiState.ctrlState.isActive
            override fun isAltActive(): Boolean = uiState.altState.isActive
            override fun isShiftActive(): Boolean = false
            override fun clearTransients() {
                dispatch(TerminalUiEvent.ConsumeTransientModifiers)
            }
        }
    }

    val showExtraBar = uiState.shouldShowExtraBar(hasHardwareKeyboard, settings.hardwareKeyboardBarMode)
    val swipeThresholdPx = with(density) { 72.dp.toPx() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(effectiveTheme.background)
            .safeDrawingPadding(),
    ) {
        AnimatedVisibility(visible = !uiState.focusMode) {
            SessionTabStrip(
                sessions = sessions,
                activeSessionId = activeSession.id,
                hasHardwareKeyboard = hasHardwareKeyboard,
                onSelect = onSelectSession,
                onClose = onCloseSession,
                onBackToHosts = onBackToHosts,
                onOpenSnippets = { showSnippetsSheet = true },
                onPaste = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                    if (!text.isNullOrEmpty()) {
                        imeInputView?.flushComposing(restartIme = true)
                        activeSession.pasteText(text, settings.bracketedPasteEnabled)
                    }
                },
                onToggleExtraBar = { dispatch(TerminalUiEvent.ToggleExtraBarOverride) },
                onToggleSoftKeyboard = {
                    if (hasHardwareKeyboard) {
                        dispatch(TerminalUiEvent.ToggleSoftKeyboardOverride)
                    } else {
                        imeInputView?.toggleIme()
                    }
                },
                onEnterFocusMode = { dispatch(TerminalUiEvent.SetFocusMode(true)) },
            )
        }

        val disconnected = status as? SessionStatus.Disconnected
        AnimatedVisibility(visible = disconnected != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF3A1D24))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = disconnected?.reason ?: "Disconnected",
                    color = Color(0xFFFFD9E2),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = { activeSession.reconnect() },
                    color = Color(0xFF89B4FA),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = null,
                            tint = Color(0xFF11111B),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Reconnect",
                            color = Color(0xFF11111B),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { terminalBoxSize = it }
                .pointerInput(activeSession.id) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        lastSingleTouchPos = firstDown.position
                        var startX1: Float? = null
                        var startX2: Float? = null
                        var startY1: Float? = null
                        var startY2: Float? = null
                        var twoFingerTriggered = false
                        val singleStartPos = firstDown.position
                        var singleMovedPastSlop = false
                        var wheelDragActive = false
                        var wheelAccumY = 0f
                        var prevSingleY = firstDown.position.y

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                if (singleMovedPastSlop && latestSelectionController.value?.isSelectionActive == true) {
                                    latestSelectionController.value?.clearSelection()
                                }
                                break
                            }

                            if (pressed.size == 1 && !twoFingerTriggered) {
                                val p = pressed[0]
                                val totalDx = p.position.x - singleStartPos.x
                                val totalDy = p.position.y - singleStartPos.y
                                val selecting = latestSelectionController.value?.isSelectionActive == true

                                if (!singleMovedPastSlop && !selecting && hypot(totalDx, totalDy) > touchSlopPx) {
                                    singleMovedPastSlop = true
                                }
                                // 스크롤이 이미 시작된 제스처에서는 termlib 롱프레스 타이머가 늦게 발동해도 텍스트 선택을 즉시 해제한다.
                                if (singleMovedPastSlop && selecting) {
                                    latestSelectionController.value?.clearSelection()
                                }

                                if (!wheelDragActive) {
                                    lastSingleTouchPos = p.position
                                }

                                val curMouse = latestMouseState.value
                                val curSettings = latestSettings.value
                                if (
                                    curSettings.touchCursorEnabled &&
                                    curMouse.mouseTrackingEnabled &&
                                    curMouse.alternateScreen &&
                                    !selecting
                                ) {
                                    var justActivatedWheel = false
                                    if (
                                        !wheelDragActive &&
                                        abs(totalDy) > touchSlopPx &&
                                        abs(totalDy) > abs(totalDx) * 1.4f
                                    ) {
                                        wheelDragActive = true
                                        justActivatedWheel = true
                                        lastSingleTouchPos = null
                                    }
                                    if (wheelDragActive) {
                                        wheelAccumY += p.position.y - prevSingleY
                                        val boxSize = latestBoxSize.value
                                        val termSize = latestSession.value.sink.currentSize
                                        val stepPx = if (boxSize.height > 0 && termSize.rows > 0) {
                                            (boxSize.height.toFloat() / termSize.rows).coerceAtLeast(16f)
                                        } else {
                                            32f
                                        }
                                        while (abs(wheelAccumY) >= stepPx) {
                                            val scrollUp = wheelAccumY > 0f
                                            val cell = TerminalTouchRouter.pixelToCell(
                                                xPx = p.position.x,
                                                yPx = p.position.y,
                                                widthPx = boxSize.width,
                                                heightPx = boxSize.height,
                                                terminalSize = termSize,
                                            )
                                            if (cell != null) {
                                                latestSession.value.handleMouseWheel(
                                                    cell = cell,
                                                    scrollUp = scrollUp,
                                                    touchCursorEnabled = curSettings.touchCursorEnabled,
                                                )
                                            }
                                            wheelAccumY += if (scrollUp) -stepPx else stepPx
                                        }
                                        // 첫 전환 프레임은 termlib가 이동을 감지해 롱프레스 타이머를 취소할 수 있도록 소비하지 않는다.
                                        if (!justActivatedWheel) {
                                            p.consume()
                                        }
                                    }
                                }
                                prevSingleY = p.position.y
                                startX1 = null
                            } else if (pressed.size == 2 && !twoFingerTriggered && !wheelDragActive) {
                                val swipeAction = latestSettings.value.twoFingerSwipeAction
                                if (swipeAction != TwoFingerSwipeAction.DISABLED) {
                                    val p1 = pressed[0].position
                                    val p2 = pressed[1].position
                                    if (startX1 == null) {
                                        startX1 = p1.x
                                        startY1 = p1.y
                                        startX2 = p2.x
                                        startY2 = p2.y
                                    } else {
                                        val direction = TwoFingerSwipeClassifier.classify(
                                            dx1 = p1.x - startX1,
                                            dy1 = p1.y - startY1!!,
                                            dx2 = p2.x - startX2!!,
                                            dy2 = p2.y - startY2!!,
                                            thresholdPx = swipeThresholdPx,
                                        )
                                        if (direction != null) {
                                            twoFingerTriggered = true
                                            pressed.forEach { it.consume() }
                                            when (swipeAction) {
                                                TwoFingerSwipeAction.TMUX_WINDOWS -> {
                                                    val key = if (direction == SwipeDirection.LEFT) "n" else "p"
                                                    latestSession.value.sendChunks(
                                                        TmuxInputEncoder.encodeTmuxMacro(
                                                            latestPrefix.value,
                                                            KeyChord.Literal(key),
                                                        ),
                                                        latestSettings.value.tmuxMacroDelayMs.toLong(),
                                                    )
                                                }
                                                TwoFingerSwipeAction.SSH_TABS -> {
                                                    latestOnCycleSession.value(
                                                        if (direction == SwipeDirection.LEFT) 1 else -1,
                                                    )
                                                }
                                                TwoFingerSwipeAction.DISABLED -> Unit
                                            }
                                        }
                                    }
                                }
                            } else if (pressed.size != 2) {
                                startX1 = null
                            }
                        }
                    }
                },
        ) {
            // termlib 내장 IME 대신 조합 중인 글자를 버퍼에 보관해 누락 없이 전송하는 TerminalImeInputView를 마운트한다.
            AndroidView(
                factory = { ctx ->
                    TerminalImeInputView(ctx).also { imeInputView = it }
                },
                update = { view ->
                    imeInputView = view
                    view.onSendBytes = { bytes -> activeSession.sendBytes(bytes) }
                    view.onComposingChanged = { text -> composingText = text }
                    view.isCtrlActive = { uiState.ctrlState.isActive }
                    view.isAltActive = { uiState.altState.isActive }
                    view.clearTransientModifiers = { dispatch(TerminalUiEvent.ConsumeTransientModifiers) }
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(1.dp),
            )

            val termlibSink = activeSession.sink as? TermlibTerminalSink
            if (termlibSink != null) {
                CompositionLocalProvider(LocalViewConfiguration provides terminalViewConfig) {
                    Terminal(
                        terminalEmulator = termlibSink.emulator,
                        modifier = Modifier.fillMaxSize(),
                        typeface = activeTypeface,
                        initialFontSize = settings.fontSizeSp.sp,
                        minFontSize = TerminalSettings.MIN_FONT_SIZE_SP.sp,
                        maxFontSize = TerminalSettings.MAX_FONT_SIZE_SP.sp,
                        backgroundColor = effectiveTheme.background,
                        foregroundColor = effectiveTheme.foreground,
                        keyboardEnabled = hasHardwareKeyboard,
                        showSoftKeyboard = false,
                        focusRequester = focusRequester,
                        onTerminalTap = {
                            val pos = lastSingleTouchPos
                            if (pos != null) {
                                val cell = TerminalTouchRouter.pixelToCell(
                                    xPx = pos.x,
                                    yPx = pos.y,
                                    widthPx = terminalBoxSize.width,
                                    heightPx = terminalBoxSize.height,
                                    terminalSize = activeSession.sink.currentSize,
                                )
                                if (cell != null) {
                                    imeInputView?.flushComposing(restartIme = true)
                                    activeSession.handleTerminalTap(
                                        tapped = cell,
                                        touchCursorEnabled = settings.touchCursorEnabled,
                                    )
                                }
                            }
                            if (wantSoftKeyboard) {
                                imeInputView?.showIme()
                            }
                        },
                        modifierManager = modifierManager,
                        onSelectionControllerAvailable = { selectionController = it },
                        onHyperlinkClick = { url ->
                            val uri = runCatching { Uri.parse(url) }.getOrNull()
                            val scheme = uri?.scheme?.lowercase()
                            if (uri != null && (scheme == "http" || scheme == "https")) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                }
                            }
                        },
                    )
                }
            }

            if (uiState.focusMode) {
                Surface(
                    onClick = { dispatch(TerminalUiEvent.SetFocusMode(false)) },
                    color = Color(0xAA181825),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.FullscreenExit,
                            contentDescription = "Exit Focus Mode",
                            tint = Color(0xFFCDD6F4),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = showExtraBar) {
            ExtraKeysBar(
                uiState = uiState,
                activeTmuxPrefix = activeTmuxPrefix,
                extraKeys = extraKeys,
                composingText = composingText,
                onEvent = ::dispatch,
                onFlushComposing = { imeInputView?.flushComposing(restartIme = true) },
                onSendChunks = { chunks ->
                    activeSession.sendChunks(chunks, settings.tmuxMacroDelayMs.toLong())
                },
                onEditShortcuts = onOpenShortcutSettings,
                hapticEnabled = settings.hapticFeedback,
            )
        }
    }

    hostKeyRequest?.let { req ->
        HostKeyVerificationDialog(request = req)
    }

    passwordPrompt?.let { req ->
        PasswordPromptDialog(request = req)
    }

    if (showSnippetsSheet) {
        SnippetsBottomSheet(
            snippets = snippets,
            onRunSnippet = { snippet ->
                imeInputView?.flushComposing(restartIme = true)
                activeSession.sendBytes(snippet.toPayloadBytes(execute = snippet.appendNewline))
            },
            onInsertSnippet = { snippet ->
                imeInputView?.flushComposing(restartIme = true)
                activeSession.sendBytes(snippet.toPayloadBytes(execute = false))
            },
            onSaveSnippet = onSaveSnippet,
            onDeleteSnippet = onDeleteSnippet,
            onDismiss = { showSnippetsSheet = false },
        )
    }
}

@Composable
private fun SessionTabStrip(
    sessions: List<SshSessionController>,
    activeSessionId: String,
    hasHardwareKeyboard: Boolean,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onBackToHosts: () -> Unit,
    onOpenSnippets: () -> Unit,
    onPaste: () -> Unit,
    onToggleExtraBar: () -> Unit,
    onToggleSoftKeyboard: () -> Unit,
    onEnterFocusMode: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(Color(0xFF11111B))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBackToHosts, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to Hosts",
                tint = Color(0xFFCDD6F4),
                modifier = Modifier.size(20.dp),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sessions.forEach { session ->
                val isSelected = session.id == activeSessionId
                val st by session.status.collectAsState()
                val dotColor = when (st) {
                    SessionStatus.Connected -> Color(0xFFA6E3A1)
                    SessionStatus.Connecting -> Color(0xFFF9E2AF)
                    is SessionStatus.Disconnected -> Color(0xFFF38BA8)
                }

                Surface(
                    color = if (isSelected) Color(0xFF24273A) else Color(0xFF181825),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .height(30.dp)
                        .clickable { onSelect(session.id) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = session.host.label,
                            color = if (isSelected) Color(0xFFCDD6F4) else Color(0xFFA6ADC8),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(4.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickable { onClose(session.id) },
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close Tab",
                                tint = Color(0xFFA6ADC8),
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }

            IconButton(onClick = onBackToHosts, modifier = Modifier.size(30.dp)) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "New Connection",
                    tint = Color(0xFF89B4FA),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        IconButton(onClick = onOpenSnippets, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Default.Code,
                contentDescription = "Snippets",
                tint = Color(0xFFA6E3A1),
                modifier = Modifier.size(18.dp),
            )
        }

        IconButton(onClick = onPaste, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Default.ContentPaste,
                contentDescription = "Paste Clipboard",
                tint = Color(0xFFF9E2AF),
                modifier = Modifier.size(17.dp),
            )
        }

        if (hasHardwareKeyboard) {
            IconButton(onClick = onToggleExtraBar, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Default.Keyboard,
                    contentDescription = "Toggle Extra Keys Bar",
                    tint = Color(0xFF89B4FA),
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            IconButton(onClick = onToggleSoftKeyboard, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Default.Keyboard,
                    contentDescription = "Toggle Keyboard",
                    tint = Color(0xFFA6ADC8),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        IconButton(onClick = onEnterFocusMode, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Default.Fullscreen,
                contentDescription = "Focus Mode",
                tint = Color(0xFFA6ADC8),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun HostKeyVerificationDialog(request: HostKeyVerificationRequest) {
    AlertDialog(
        onDismissRequest = { request.response.complete(HostKeyDecision.REJECT) },
        icon = if (request.isMismatch) {
            { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
        } else null,
        title = {
            Text(
                text = if (request.isMismatch) "HOST KEY CHANGED!" else "Trust Host Key?",
                color = if (request.isMismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (request.isMismatch) {
                        "WARNING: The host key for ${request.hostPortKey} has changed! This could indicate a man-in-the-middle attack or a server reinstall."
                    } else {
                        "First time connecting to ${request.hostPortKey}. Verify the server's fingerprint before trusting:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                Surface(
                    color = Color(0xFF11111B),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Algorithm: ${request.keyAlgorithm}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF89B4FA),
                        )
                        Text(
                            text = "New: ${request.fingerprintSha256}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFFCDD6F4),
                        )
                        if (request.previousFingerprint != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Old: ${request.previousFingerprint}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = Color(0xFFF38BA8),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = if (request.isMismatch) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
                onClick = { request.response.complete(HostKeyDecision.TRUST) },
            ) {
                Text(if (request.isMismatch) "Replace Trusted Key" else "Trust & Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = { request.response.complete(HostKeyDecision.REJECT) }) {
                Text("Reject")
            }
        },
    )
}

@Composable
private fun PasswordPromptDialog(request: PasswordPromptRequest) {
    val passwordState = remember(request) { TextFieldState() }

    AlertDialog(
        onDismissRequest = { request.response.complete(null) },
        title = { Text(request.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = request.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedSecureTextField(
                    state = passwordState,
                    label = { Text("Password") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { request.response.complete(passwordState.text.toString()) }) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = { request.response.complete(null) }) {
                Text("Cancel")
            }
        },
    )
}
