package com.personal.terminal.domain.model

enum class SpecialKey(val spec: String, val bytes: ByteArray) {
    ESC("ESC", byteArrayOf(0x1B)),
    TAB("TAB", byteArrayOf(0x09)),
    ENTER("ENTER", byteArrayOf(0x0D)),
    BACKSPACE("BACKSPACE", byteArrayOf(0x7F)),
    SPACE("SPACE", byteArrayOf(0x20)),
    UP("UP", "\u001B[A".toByteArray(Charsets.US_ASCII)),
    DOWN("DOWN", "\u001B[B".toByteArray(Charsets.US_ASCII)),
    RIGHT("RIGHT", "\u001B[C".toByteArray(Charsets.US_ASCII)),
    LEFT("LEFT", "\u001B[D".toByteArray(Charsets.US_ASCII)),
    HOME("HOME", "\u001B[H".toByteArray(Charsets.US_ASCII)),
    END("END", "\u001B[F".toByteArray(Charsets.US_ASCII)),
    PGUP("PGUP", "\u001B[5~".toByteArray(Charsets.US_ASCII)),
    PGDN("PGDN", "\u001B[6~".toByteArray(Charsets.US_ASCII)),
}

/**
 * 경계에서 검증을 마친 터미널 단축키 표현이다.
 */
sealed interface KeyChord {
    fun toSpec(): String
    fun shortLabel(): String
    fun toBytes(): ByteArray

    data class Special(val key: SpecialKey) : KeyChord {
        override fun toSpec(): String = key.spec
        override fun shortLabel(): String = key.spec.take(6)
        override fun toBytes(): ByteArray = key.bytes.copyOf()
    }

    data class Ctrl(val keySpec: String) : KeyChord {
        override fun toSpec(): String = "CTRL+$keySpec"

        override fun shortLabel(): String = when {
            keySpec == "SPACE" -> "^SPC"
            keySpec.length == 1 -> "^$keySpec"
            else -> "^${keySpec.take(4)}"
        }

        override fun toBytes(): ByteArray = when (keySpec) {
            "SPACE", "@", "2" -> byteArrayOf(0x00)
            "[", "3", "ESC" -> byteArrayOf(0x1B)
            "\\", "4" -> byteArrayOf(0x1C)
            "]", "5" -> byteArrayOf(0x1D)
            "^", "6" -> byteArrayOf(0x1E)
            "_", "7", "/" -> byteArrayOf(0x1F)
            "?", "8" -> byteArrayOf(0x7F)
            "UP" -> "\u001B[1;5A".toByteArray(Charsets.US_ASCII)
            "DOWN" -> "\u001B[1;5B".toByteArray(Charsets.US_ASCII)
            "RIGHT" -> "\u001B[1;5C".toByteArray(Charsets.US_ASCII)
            "LEFT" -> "\u001B[1;5D".toByteArray(Charsets.US_ASCII)
            else -> {
                val ch = keySpec.first()
                if (ch in 'A'..'Z') {
                    byteArrayOf((ch.code - 'A'.code + 1).toByte())
                } else {
                    byteArrayOf((ch.code and 0x1F).toByte())
                }
            }
        }
    }

    /**
     * Alt 조합은 터미널 규약상 ESC(0x1B) 뒤에 대상 키 바이트를 붙여 보낸다.
     */
    data class Alt(val target: KeyChord) : KeyChord {
        override fun toSpec(): String = "ALT+${target.toSpec()}"

        override fun shortLabel(): String =
            if (target is Literal && target.text.length == 1) {
                "M-${target.text.lowercase()}"
            } else {
                "M-${target.shortLabel()}"
            }

        override fun toBytes(): ByteArray = byteArrayOf(0x1B) + target.toBytes()
    }

    data class Literal(val text: String) : KeyChord {
        override fun toSpec(): String = text
        override fun shortLabel(): String = text.take(6)
        override fun toBytes(): ByteArray = text.toByteArray(Charsets.UTF_8)
    }

    companion object {
        val DEFAULT_TMUX_PREFIX: KeyChord = Ctrl("B")

        val PRESET_PREFIXES: List<Pair<KeyChord, String>> = listOf(
            Ctrl("B") to "Ctrl+b (default)",
            Ctrl("A") to "Ctrl+a (screen style)",
            Ctrl("X") to "Ctrl+x",
            Ctrl("SPACE") to "Ctrl+Space",
        )

        fun parse(raw: String): Result<KeyChord> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return Result.failure(ValidationException(ValidationError.InvalidKeyChord(raw)))
            }
            val upper = trimmed.uppercase()

            parseSpecial(upper)?.let { return Result.success(Special(it)) }

            if (upper.startsWith("CTRL+")) {
                val rest = upper.removePrefix("CTRL+").trim()
                if (rest.isEmpty()) {
                    return Result.failure(ValidationException(ValidationError.InvalidKeyChord(raw)))
                }
                return Result.success(Ctrl(rest))
            }

            if (upper.startsWith("ALT+")) {
                val rest = trimmed.substring(4)
                if (rest.isEmpty()) {
                    return Result.failure(ValidationException(ValidationError.InvalidKeyChord(raw)))
                }
                val inner = if (rest.length == 1) {
                    Literal(rest)
                } else {
                    parse(rest).getOrElse { return Result.failure(it) }
                }
                return Result.success(Alt(inner))
            }

            return Result.success(Literal(trimmed))
        }

        fun parseOrDefault(raw: String?, fallback: KeyChord = DEFAULT_TMUX_PREFIX): KeyChord =
            raw?.let { parse(it).getOrNull() } ?: fallback

        private fun parseSpecial(upper: String): SpecialKey? = when (upper) {
            "ESC", "ESCAPE" -> SpecialKey.ESC
            "TAB" -> SpecialKey.TAB
            "ENTER", "RETURN" -> SpecialKey.ENTER
            "BACKSPACE", "BS" -> SpecialKey.BACKSPACE
            "SPACE" -> SpecialKey.SPACE
            "UP" -> SpecialKey.UP
            "DOWN" -> SpecialKey.DOWN
            "RIGHT" -> SpecialKey.RIGHT
            "LEFT" -> SpecialKey.LEFT
            "HOME" -> SpecialKey.HOME
            "END" -> SpecialKey.END
            "PGUP", "PAGEUP" -> SpecialKey.PGUP
            "PGDN", "PAGEDOWN" -> SpecialKey.PGDN
            else -> null
        }
    }
}

/**
 * 잘못된 버튼 조합을 만들 수 없도록 확장 키 동작을 sealed 타입으로 고정한다.
 */
sealed interface ExtraKeyAction {
    data object ModifierCtrl : ExtraKeyAction
    data object ModifierAlt : ExtraKeyAction
    data object TmuxPrefix : ExtraKeyAction
    data class TmuxMacro(val key: KeyChord) : ExtraKeyAction
    data object WindowJumpPicker : ExtraKeyAction
    data class Chord(val chord: KeyChord) : ExtraKeyAction
    data class LiteralText(val text: String) : ExtraKeyAction
}

data class ExtraKeyButton(
    val id: String,
    val label: String,
    val action: ExtraKeyAction,
    val orderIndex: Int,
    val enabled: Boolean = true,
) {
    fun displayLabel(activeTmuxPrefix: KeyChord): String = when (action) {
        ExtraKeyAction.TmuxPrefix -> activeTmuxPrefix.shortLabel()
        else -> label
    }
}
