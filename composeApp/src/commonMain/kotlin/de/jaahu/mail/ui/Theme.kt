package de.jaahu.mail.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Farben der Design-Varianten. */
data class JColors(
    val key: String,
    val title: String,
    val dark: Boolean,
    val surface: Color,
    val card: Color,
    val cardAlt: Color,
    val text: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val accentText: Color,
    val soft: Color,
    val sel: Color,
    /** Schrift/Symbole auf Akzentfarbe (Türkis braucht dunkle Schrift) */
    val onAccent: Color = Color.White,
)

val Themes: List<JColors> = listOf(
    // Blau mit türkisen Akzenten – passend zum App-Icon
    JColors(
        key = "blau", title = "Blau", dark = true,
        surface = Color(0xFF071542), card = Color(0xFF0F2363), cardAlt = Color(0xFF16307A),
        text = Color(0xFFEEF4FF), muted = Color(0xFFA6B6DE), line = Color(0xFF1E3A85),
        accent = Color(0xFF1DE9D6), accentText = Color(0xFF4DF2E2), soft = Color(0xFF173079), sel = Color(0xFF1DE9D6),
        onAccent = Color(0xFF04184A),
    ),
    JColors(
        key = "hell", title = "Hell", dark = false,
        surface = Color(0xFFE6ECF8), card = Color(0xFFFFFFFF), cardAlt = Color(0xFFF1F5FC),
        text = Color(0xFF0D1A3A), muted = Color(0xFF56627F), line = Color(0xFFDCE3F2),
        accent = Color(0xFF14C9B8), accentText = Color(0xFF00796F), soft = Color(0xFFE1E8F5), sel = Color(0xFF14C9B8),
        onAccent = Color(0xFF04184A),
    ),
    JColors(
        key = "dunkel", title = "Dunkel", dark = true,
        surface = Color(0xFF15161A), card = Color(0xFF212228), cardAlt = Color(0xFF2A2B32),
        text = Color(0xFFECEDF0), muted = Color(0xFFA2A4AD), line = Color(0xFF2E2F36),
        accent = Color(0xFF1DE9D6), accentText = Color(0xFF4DF2E2), soft = Color(0xFF2E2F37), sel = Color(0xFF1DE9D6),
        onAccent = Color(0xFF04184A),
    ),
)

fun themeFor(key: String): JColors = Themes.firstOrNull { it.key == key } ?: Themes.first()

val LocalJ = staticCompositionLocalOf { Themes.first() }

@Composable
fun JaaHuTheme(key: String, content: @Composable () -> Unit) {
    val c = themeFor(key)
    val scheme = if (c.dark) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.onAccent, secondary = c.accent, onSecondary = c.onAccent,
            background = c.surface, onBackground = c.text, surface = c.card, onSurface = c.text,
            surfaceVariant = c.cardAlt, onSurfaceVariant = c.muted, outline = c.line, outlineVariant = c.line,
            surfaceContainer = c.card, surfaceContainerHigh = c.card, surfaceContainerHighest = c.cardAlt,
            surfaceContainerLow = c.card, error = c.accentText,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.onAccent, secondary = c.accent, onSecondary = c.onAccent,
            background = c.surface, onBackground = c.text, surface = c.card, onSurface = c.text,
            surfaceVariant = c.cardAlt, onSurfaceVariant = c.muted, outline = c.line, outlineVariant = c.line,
            surfaceContainer = c.card, surfaceContainerHigh = c.card, surfaceContainerHighest = c.cardAlt,
            surfaceContainerLow = c.card, error = c.accentText,
        )
    }
    CompositionLocalProvider(LocalJ provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
