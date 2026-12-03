package com.personal.terminal.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import com.personal.terminal.domain.model.TerminalFont
import java.util.concurrent.ConcurrentHashMap

/**
 * assets/fonts/에 번들된 Nerd Font TTF를 Typeface와 Compose FontFamily로 캐싱해 제공한다.
 */
object TerminalFontLoader {

    private val typefaceCache = ConcurrentHashMap<String, Typeface>()
    private val fontFamilyCache = ConcurrentHashMap<String, FontFamily>()

    fun typeface(context: Context, fontId: String?): Typeface {
        val font = TerminalFont.byId(fontId)
        val path = font.assetPath ?: return Typeface.MONOSPACE
        return typefaceCache.getOrPut(font.id) {
            runCatching { Typeface.createFromAsset(context.applicationContext.assets, path) }
                .getOrDefault(Typeface.MONOSPACE)
        }
    }

    fun fontFamily(context: Context, fontId: String?): FontFamily {
        val font = TerminalFont.byId(fontId)
        if (font.assetPath == null) return FontFamily.Monospace
        return fontFamilyCache.getOrPut(font.id) {
            FontFamily(typeface(context, font.id))
        }
    }
}
