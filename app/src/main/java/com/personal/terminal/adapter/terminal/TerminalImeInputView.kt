package com.personal.terminal.adapter.terminal

import android.content.Context
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Selection
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.personal.terminal.domain.input.ImeCompositionEngine

/**
 * termlib 0.0.9 내장 ImeInputView가 setComposingText/finishComposingText를 구현하지 않아
 * 삼성 키보드 한글·예측 조합 중 스페이스 입력 시 글자가 누락되는 문제를 해결하는 전용 IME 뷰다.
 */
class TerminalImeInputView(context: Context) : View(context) {

    private val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    private val engine = ImeCompositionEngine()
    private var activeEditable: Editable? = null

    var onSendBytes: (ByteArray) -> Unit = {}
    var onComposingChanged: (String) -> Unit = {}
    var isCtrlActive: () -> Boolean = { false }
    var isAltActive: () -> Boolean = { false }
    var clearTransientModifiers: () -> Unit = {}

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or
            EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_ACTION_NONE
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS

        val connection = TerminalComposingInputConnection()
        activeEditable = connection.editable
        return connection
    }

    fun isImeVisible(): Boolean {
        val insets = ViewCompat.getRootWindowInsets(this) ?: return false
        return insets.isVisible(WindowInsetsCompat.Type.ime())
    }

    fun showIme() {
        requestFocus()
        post {
            requestFocus()
            imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                windowInsetsController?.show(WindowInsets.Type.ime())
            }
        }
    }

    fun hideIme() {
        flushComposing(restartIme = false)
        imm.hideSoftInputFromWindow(windowToken, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowInsetsController?.hide(WindowInsets.Type.ime())
        }
    }

    fun toggleIme() {
        if (isImeVisible()) {
            hideIme()
        } else {
            showIme()
        }
    }

    /**
     * 단축키 바 버튼(Tab, 방향키 등)이나 Enter 실행 직전에 조합 중인 글자를 먼저 전송한다.
     */
    fun flushComposing(restartIme: Boolean = true) {
        val flushed = engine.flushBeforeKey()
        activeEditable?.clear()
        onComposingChanged("")
        if (flushed.isNotEmpty()) {
            emitCommittedText(flushed)
            if (restartIme) {
                imm.restartInput(this)
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        imm.hideSoftInputFromWindow(windowToken, 0)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP) {
            return isHandledKeyCode(event.keyCode) || super.dispatchKeyEvent(event)
        }
        if (event.action != KeyEvent.ACTION_DOWN) {
            return super.dispatchKeyEvent(event)
        }

        when (event.keyCode) {
            KeyEvent.KEYCODE_DEL -> {
                if (engine.onBackspaceKeyShouldSendRemote()) {
                    onSendBytes(byteArrayOf(0x7F))
                } else {
                    syncEditableWithEngine()
                }
                return true
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                flushComposing(restartIme = true)
                onSendBytes(byteArrayOf(0x0D))
                return true
            }
            KeyEvent.KEYCODE_SPACE -> {
                flushComposing(restartIme = false)
                emitCommittedText(" ", eventCtrl = event.isCtrlPressed, eventAlt = event.isAltPressed)
                return true
            }
            KeyEvent.KEYCODE_TAB -> {
                flushComposing(restartIme = true)
                onSendBytes(byteArrayOf(0x09))
                return true
            }
            KeyEvent.KEYCODE_ESCAPE -> {
                flushComposing(restartIme = true)
                onSendBytes(byteArrayOf(0x1B))
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                flushComposing(restartIme = true)
                onSendBytes("\u001B[A".toByteArray(Charsets.US_ASCII))
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                flushComposing(restartIme = true)
                onSendBytes("\u001B[B".toByteArray(Charsets.US_ASCII))
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                flushComposing(restartIme = true)
                onSendBytes("\u001B[C".toByteArray(Charsets.US_ASCII))
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                flushComposing(restartIme = true)
                onSendBytes("\u001B[D".toByteArray(Charsets.US_ASCII))
                return true
            }
            KeyEvent.KEYCODE_MOVE_HOME -> {
                flushComposing(restartIme = true)
                onSendBytes("\u001B[H".toByteArray(Charsets.US_ASCII))
                return true
            }
            KeyEvent.KEYCODE_MOVE_END -> {
                flushComposing(restartIme = true)
                onSendBytes("\u001B[F".toByteArray(Charsets.US_ASCII))
                return true
            }
            KeyEvent.KEYCODE_PAGE_UP -> {
                flushComposing(restartIme = true)
                onSendBytes("\u001B[5~".toByteArray(Charsets.US_ASCII))
                return true
            }
            KeyEvent.KEYCODE_PAGE_DOWN -> {
                flushComposing(restartIme = true)
                onSendBytes("\u001B[6~".toByteArray(Charsets.US_ASCII))
                return true
            }
            KeyEvent.KEYCODE_FORWARD_DEL -> {
                flushComposing(restartIme = true)
                onSendBytes("\u001B[3~".toByteArray(Charsets.US_ASCII))
                return true
            }
        }

        val unicode = event.unicodeChar
        if (unicode != 0 && (unicode and KeyEvent.META_CTRL_MASK) == 0) {
            flushComposing(restartIme = false)
            emitCommittedText(
                text = String(Character.toChars(unicode)),
                eventCtrl = event.isCtrlPressed,
                eventAlt = event.isAltPressed,
            )
            return true
        }

        return super.dispatchKeyEvent(event)
    }

    private fun isHandledKeyCode(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DEL,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_SPACE,
        KeyEvent.KEYCODE_TAB,
        KeyEvent.KEYCODE_ESCAPE,
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_MOVE_HOME,
        KeyEvent.KEYCODE_MOVE_END,
        KeyEvent.KEYCODE_PAGE_UP,
        KeyEvent.KEYCODE_PAGE_DOWN,
        KeyEvent.KEYCODE_FORWARD_DEL,
        -> true
        else -> false
    }

    private fun syncEditableWithEngine() {
        val editable = activeEditable ?: return
        val current = engine.composingText
        if (current.isEmpty()) {
            editable.clear()
        } else {
            editable.replace(0, editable.length, current)
            BaseInputConnection.setComposingSpans(editable)
            Selection.setSelection(editable, editable.length)
        }
        onComposingChanged(current)
    }

    private fun emitCommittedText(
        text: String,
        eventCtrl: Boolean = false,
        eventAlt: Boolean = false,
    ) {
        if (text.isEmpty()) return
        val ctrl = eventCtrl || isCtrlActive()
        val alt = eventAlt || isAltActive()

        if (!ctrl && !alt) {
            onSendBytes(text.toByteArray(Charsets.UTF_8))
            return
        }

        val encoded = if (text.length == 1) {
            encodeModifiedChar(text[0], ctrl = ctrl, alt = alt)
        } else {
            val raw = text.toByteArray(Charsets.UTF_8)
            if (alt) byteArrayOf(0x1B) + raw else raw
        }
        onSendBytes(encoded)
        clearTransientModifiers()
    }

    private fun encodeModifiedChar(ch: Char, ctrl: Boolean, alt: Boolean): ByteArray {
        val base = if (ctrl) {
            when (ch) {
                ' ', '@' -> byteArrayOf(0x00)
                in 'a'..'z' -> byteArrayOf((ch.code - 'a'.code + 1).toByte())
                in 'A'..'Z' -> byteArrayOf((ch.code - 'A'.code + 1).toByte())
                '[' -> byteArrayOf(0x1B)
                '\\' -> byteArrayOf(0x1C)
                ']' -> byteArrayOf(0x1D)
                '^' -> byteArrayOf(0x1E)
                '_', '/' -> byteArrayOf(0x1F)
                '?' -> byteArrayOf(0x7F)
                else -> ch.toString().toByteArray(Charsets.UTF_8)
            }
        } else {
            ch.toString().toByteArray(Charsets.UTF_8)
        }
        return if (alt) byteArrayOf(0x1B) + base else base
    }

    private inner class TerminalComposingInputConnection : BaseInputConnection(this@TerminalImeInputView, true) {

        override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
            val modifierActive = isCtrlActive() || isAltActive()
            val immediate = engine.setComposingText(text, modifierActive = modifierActive)
            if (immediate.isNotEmpty()) {
                editable?.clear()
                onComposingChanged("")
                emitCommittedText(immediate)
                imm.restartInput(this@TerminalImeInputView)
                return true
            }
            super.setComposingText(text, newCursorPosition)
            onComposingChanged(engine.composingText)
            return true
        }

        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            val committed = engine.commitText(text)
            editable?.clear()
            onComposingChanged("")
            if (committed.isNotEmpty()) {
                emitCommittedText(committed)
            }
            return true
        }

        override fun finishComposingText(): Boolean {
            super.finishComposingText()
            val flushed = engine.finishComposing()
            editable?.clear()
            onComposingChanged("")
            if (flushed.isNotEmpty()) {
                emitCommittedText(flushed)
            }
            return true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            handleDeleteBefore(beforeLength, afterLength)
            return true
        }

        override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean {
            handleDeleteBefore(beforeLength, afterLength)
            return true
        }

        override fun sendKeyEvent(event: KeyEvent): Boolean =
            this@TerminalImeInputView.dispatchKeyEvent(event)

        private fun handleDeleteBefore(beforeLength: Int, afterLength: Int) {
            if (beforeLength == 0 && afterLength == 0) {
                if (engine.onBackspaceKeyShouldSendRemote()) {
                    onSendBytes(byteArrayOf(0x7F))
                } else {
                    syncEditableWithEngine()
                }
                return
            }
            val remoteBackspaces = engine.deleteBefore(beforeLength)
            syncEditableWithEngine()
            if (remoteBackspaces > 0) {
                onSendBytes(ByteArray(remoteBackspaces) { 0x7F })
            }
        }
    }
}
