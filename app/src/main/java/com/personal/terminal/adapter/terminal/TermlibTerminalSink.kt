package com.personal.terminal.adapter.terminal

import android.os.Looper
import androidx.compose.ui.graphics.toArgb
import com.personal.terminal.domain.model.TerminalCell
import com.personal.terminal.domain.model.TerminalSize
import com.personal.terminal.domain.port.TerminalSink
import com.personal.terminal.ui.theme.TerminalThemes
import kotlinx.coroutines.flow.StateFlow
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory
import java.lang.reflect.Method

/**
 * org.connectbot:termlib의 TerminalEmulator를 도메인 TerminalSink 포트에 연결하는 어댑터다.
 */
class TermlibTerminalSink(initialThemeId: String) : TerminalSink {

    @Volatile private var keyboardListener: ((ByteArray) -> Unit)? = null
    @Volatile private var resizeListener: ((TerminalSize) -> Unit)? = null

    private val initialTheme = TerminalThemes.byId(initialThemeId)

    val emulator: TerminalEmulator = TerminalEmulatorFactory.create(
        looper = Looper.getMainLooper(),
        initialRows = TerminalSize.DEFAULT.rows,
        initialCols = TerminalSize.DEFAULT.columns,
        defaultForeground = initialTheme.foreground,
        defaultBackground = initialTheme.background,
        onKeyboardInput = { bytes -> keyboardListener?.invoke(bytes) },
        onResize = { dims -> resizeListener?.invoke(TerminalSize(dims.columns, dims.rows)) },
        autoDetectUrls = true,
    ).also { emu ->
        emu.applyColorScheme(
            ansiColors = initialTheme.ansi16,
            defaultForeground = initialTheme.foreground.toArgb(),
            defaultBackground = initialTheme.background.toArgb(),
        )
    }

    // termlib 0.0.9의 공개 TerminalEmulator 인터페이스에는 커서 getter가 없으므로
    // 생성 시 한 번만 스냅샷 StateFlow와 커서 접근자를 캐싱해 일반 셸 탭 커서 이동에 사용한다.
    @Suppress("UNCHECKED_CAST")
    private val snapshotFlow: StateFlow<Any>? = runCatching {
        emulator.javaClass.methods
            .firstOrNull { it.name.startsWith("getSnapshot") && it.parameterCount == 0 }
            ?.invoke(emulator) as? StateFlow<Any>
    }.getOrNull()

    private val cursorGetters: Pair<Method, Method>? = runCatching {
        val sample = snapshotFlow?.value ?: return@runCatching null
        val cls = sample.javaClass
        cls.getMethod("getCursorCol") to cls.getMethod("getCursorRow")
    }.getOrNull()

    override val currentSize: TerminalSize
        get() = emulator.dimensions.let { TerminalSize(it.columns, it.rows) }

    override val cursorPosition: TerminalCell?
        get() = runCatching {
            val snapshot = snapshotFlow?.value ?: return null
            val (colGetter, rowGetter) = cursorGetters ?: return null
            val col = colGetter.invoke(snapshot) as? Int ?: return null
            val row = rowGetter.invoke(snapshot) as? Int ?: return null
            TerminalCell(col = col, row = row)
        }.getOrNull()

    override fun writeOutput(bytes: ByteArray, offset: Int, length: Int) {
        emulator.writeInput(bytes, offset, length)
    }

    override fun setOnKeyboardInput(listener: (ByteArray) -> Unit) {
        keyboardListener = listener
    }

    override fun setOnResize(listener: (TerminalSize) -> Unit) {
        resizeListener = listener
    }

    override fun applyTheme(themeId: String) {
        val theme = TerminalThemes.byId(themeId)
        emulator.applyColorScheme(
            ansiColors = theme.ansi16,
            defaultForeground = theme.foreground.toArgb(),
            defaultBackground = theme.background.toArgb(),
        )
    }

    override fun close() {
        runCatching { emulator.close() }
    }
}
