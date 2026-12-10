package de.jaahu.mail.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Farben der vier Design-Varianten aus dem Entwurf. */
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
)

val Themes: List<JColors> = listOf(
    JColors(
        key = "hell", title = "Hell", dark = false,
        surface = Color(0xFFE8E9F1), card = Color(0xFFFFFFFF), cardAlt = Color(0xFFF3F3F8),
        text = Color(0xFF1C1D22), muted = Color(0xFF5C5E6C), line = Color(0xFFE4E5EC),
        accent = Color(0xFFD32F2F), accentText = Color(0xFFC62828), soft = Color(0xFFE6E7EF), sel = Color(0xFF3B6FE0),
    ),
    JColors(
        key = "dunkel", title = "Dunkel", dark = true,
        surface = Color(0xFF15161A), card = Color(0xFF212228), cardAlt = Color(0xFF2A2B32),
        text = Color(0xFFECEDF0), muted = Color(0xFFA2A4AD), line = Color(0xFF2E2F36),
        accent = Color(0xFFD32F2F), accentText = Color(0xFFFF7B7B), soft = Color(0xFF2E2F37), sel = Color(0xFFD32F2F),
    ),
    JColors(
        key = "warm", title = "Warm", dark = false,
        surface = Color(0xFFEDE4D8), card = Color(0xFFFFFBF5), cardAlt = Color(0xFFF5EDE2),
        text = Color(0xFF2A2420), muted = Color(0xFF6B5F55), line = Color(0xFFE8DECF),
        accent = Color(0xFFB4532A), accentText = Color(0xFFA2481F), soft = Color(0xFFEFE6DA), sel = Color(0xFFB4532A),
    ),
    JColors(
        key = "nacht", title = "Nachtblau", dark = true,
        surface = Color(0xFF18202E), card = Color(0xFF222C3D), cardAlt = Color(0xFF2A3549),
        text = Color(0xFFE8EDF5), muted = Color(0xFFA4AFC3), line = Color(0xFF313C52),
        accent = Color(0xFF3B6BD6), accentText = Color(0xFF93B4FF), soft = Color(0xFF2D3850), sel = Color(0xFF3B6BD6),
    ),
)

fun themeFor(key: String): JColors = Themes.firstOrNull { it.key == key } ?: Themes.first()

val LocalJ = staticCompositionLocalOf { Themes.first() }

@Composable
fun JaaHuTheme(key: String, content: @Composable () -> Unit) {
    val c = themeFor(key)
    val scheme = if (c.dark) {
        darkColorScheme(
            primary = c.accent, onPrimary = Color.White, secondary = c.accent, onSecondary = Color.White,
            background = c.surface, onBackground = c.text, surface = c.card, onSurface = c.text,
            surfaceVariant = c.cardAlt, onSurfaceVariant = c.muted, outline = c.line, outlineVariant = c.line,
            surfaceContainer = c.card, surfaceContainerHigh = c.card, surfaceContainerHighest = c.cardAlt,
            surfaceContainerLow = c.card, error = c.accentText,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = Color.White, secondary = c.accent, onSecondary = Color.White,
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
