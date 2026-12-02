package com.personal.terminal.adapter.terminal

import android.os.Looper
import androidx.compose.ui.graphics.toArgb
import com.personal.terminal.domain.model.TerminalSize
import com.personal.terminal.domain.port.TerminalSink
import com.personal.terminal.ui.theme.TerminalThemes
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory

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
    ).also { emu ->
        emu.applyColorScheme(
            ansiColors = initialTheme.ansi16,
            defaultForeground = initialTheme.foreground.toArgb(),
            defaultBackground = initialTheme.background.toArgb(),
        )
    }

    override val currentSize: TerminalSize
        get() = emulator.dimensions.let { TerminalSize(it.columns, it.rows) }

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
}
