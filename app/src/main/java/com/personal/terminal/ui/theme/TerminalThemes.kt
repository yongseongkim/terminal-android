package com.personal.terminal.ui.theme

import androidx.compose.ui.graphics.Color

data class TerminalColorScheme(
    val id: String,
    val name: String,
    val background: Color,
    val foreground: Color,
    val cursor: Color,
    val surface: Color,
    val accent: Color,
    val ansi16: IntArray, // 16색 ARGB 팔레트(기본 0..7, 밝은 색 8..15)
)

object TerminalThemes {

    val catppuccinMocha = TerminalColorScheme(
        id = "catppuccin_mocha",
        name = "Catppuccin Mocha",
        background = Color(0xFF1E1E2E),
        foreground = Color(0xFFCDD6F4),
        cursor = Color(0xFFF5E0DC),
        surface = Color(0xFF181825),
        accent = Color(0xFF89B4FA),
        ansi16 = intArrayOf(
            0xFF45475A.toInt(), 0xFFF38BA8.toInt(), 0xFFA6E3A1.toInt(), 0xFFF9E2AF.toInt(),
            0xFF89B4FA.toInt(), 0xFFF5C2E7.toInt(), 0xFF94E2D5.toInt(), 0xFFBAC2DE.toInt(),
            0xFF585B70.toInt(), 0xFFF38BA8.toInt(), 0xFFA6E3A1.toInt(), 0xFFF9E2AF.toInt(),
            0xFF89B4FA.toInt(), 0xFFF5C2E7.toInt(), 0xFF94E2D5.toInt(), 0xFFA6ADC8.toInt(),
        ),
    )

    val tokyoNight = TerminalColorScheme(
        id = "tokyo_night",
        name = "Tokyo Night",
        background = Color(0xFF1A1B26),
        foreground = Color(0xFFC0CAF5),
        cursor = Color(0xFFC0CAF5),
        surface = Color(0xFF16161E),
        accent = Color(0xFF7AA2F7),
        ansi16 = intArrayOf(
            0xFF15161E.toInt(), 0xFFF7768E.toInt(), 0xFF9ECE6A.toInt(), 0xFFE0AF68.toInt(),
            0xFF7AA2F7.toInt(), 0xFFBB9AF7.toInt(), 0xFF7DCFFF.toInt(), 0xFFA9B1D6.toInt(),
            0xFF414868.toInt(), 0xFFF7768E.toInt(), 0xFF9ECE6A.toInt(), 0xFFE0AF68.toInt(),
            0xFF7AA2F7.toInt(), 0xFFBB9AF7.toInt(), 0xFF7DCFFF.toInt(), 0xFFC0CAF5.toInt(),
        ),
    )

    val dracula = TerminalColorScheme(
        id = "dracula",
        name = "Dracula",
        background = Color(0xFF282A36),
        foreground = Color(0xFFF8F8F2),
        cursor = Color(0xFFF8F8F2),
        surface = Color(0xFF21222C),
        accent = Color(0xFFBD93F9),
        ansi16 = intArrayOf(
            0xFF21222C.toInt(), 0xFFFF5555.toInt(), 0xFF50FA7B.toInt(), 0xFFF1FA8C.toInt(),
            0xFFBD93F9.toInt(), 0xFFFF79C6.toInt(), 0xFF8BE9FD.toInt(), 0xFFF8F8F2.toInt(),
            0xFF6272A4.toInt(), 0xFFFF6E6E.toInt(), 0xFF69FF94.toInt(), 0xFFFFFFA5.toInt(),
            0xFFD6ACFF.toInt(), 0xFFFF92DF.toInt(), 0xFFA4FFFF.toInt(), 0xFFFFFFFF.toInt(),
        ),
    )

    val gruvboxDark = TerminalColorScheme(
        id = "gruvbox_dark",
        name = "Gruvbox Dark",
        background = Color(0xFF282828),
        foreground = Color(0xFFEBDBB2),
        cursor = Color(0xFFEBDBB2),
        surface = Color(0xFF1D2021),
        accent = Color(0xFFFE8019),
        ansi16 = intArrayOf(
            0xFF282828.toInt(), 0xFFCC241D.toInt(), 0xFF98971A.toInt(), 0xFFD79921.toInt(),
            0xFF458588.toInt(), 0xFFB16286.toInt(), 0xFF689D6A.toInt(), 0xFFA89984.toInt(),
            0xFF928374.toInt(), 0xFFFB4934.toInt(), 0xFFB8BB26.toInt(), 0xFFFABD2F.toInt(),
            0xFF83A598.toInt(), 0xFFD3869B.toInt(), 0xFF8EC07C.toInt(), 0xFFEBDBB2.toInt(),
        ),
    )

    val oneDark = TerminalColorScheme(
        id = "one_dark",
        name = "One Dark",
        background = Color(0xFF282C34),
        foreground = Color(0xFFABB2BF),
        cursor = Color(0xFF528BFF),
        surface = Color(0xFF21252B),
        accent = Color(0xFF61AFEF),
        ansi16 = intArrayOf(
            0xFF282C34.toInt(), 0xFFE06C75.toInt(), 0xFF98C379.toInt(), 0xFFE5C07B.toInt(),
            0xFF61AFEF.toInt(), 0xFFC678DD.toInt(), 0xFF56B6C2.toInt(), 0xFFABB2BF.toInt(),
            0xFF5C6370.toInt(), 0xFFE06C75.toInt(), 0xFF98C379.toInt(), 0xFFE5C07B.toInt(),
            0xFF61AFEF.toInt(), 0xFFC678DD.toInt(), 0xFF56B6C2.toInt(), 0xFFFFFFFF.toInt(),
        ),
    )

    val pureOled = TerminalColorScheme(
        id = "pure_oled",
        name = "OLED Black",
        background = Color(0xFF000000),
        foreground = Color(0xFFE6EDF3),
        cursor = Color(0xFF58A6FF),
        surface = Color(0xFF0D1117),
        accent = Color(0xFF58A6FF),
        ansi16 = intArrayOf(
            0xFF484F58.toInt(), 0xFFFF7B72.toInt(), 0xFF3FB950.toInt(), 0xFFD29922.toInt(),
            0xFF58A6FF.toInt(), 0xFFBC8CFF.toInt(), 0xFF39C5CF.toInt(), 0xFFB1BAC4.toInt(),
            0xFF6E7681.toInt(), 0xFFFFA198.toInt(), 0xFF56D364.toInt(), 0xFFE3B341.toInt(),
            0xFF79C0FF.toInt(), 0xFFD2A8FF.toInt(), 0xFF56D4DD.toInt(), 0xFFF0F6FC.toInt(),
        ),
    )

    val all: List<TerminalColorScheme> = listOf(
        catppuccinMocha,
        tokyoNight,
        dracula,
        gruvboxDark,
        oneDark,
        pureOled,
    )

    fun byId(id: String?): TerminalColorScheme =
        all.firstOrNull { it.id == id } ?: catppuccinMocha
}
