package com.wizytowki.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrast of the theme colours (#33, UI-11): text at least 4.5:1 (WCAG AA) on every background it
 * is shown on, in both themes.
 */
class ContrastTest {
    private fun ratio(a: Color, b: Color): Double {
        val (light, dark) = listOf(a.luminance() + 0.05, b.luminance() + 0.05).sortedDescending()
        return light / dark
    }

    private fun backgrounds(scheme: ColorScheme) = listOf(
        scheme.surface,
        scheme.background,
        scheme.surfaceContainerLowest,
        scheme.surfaceContainerLow,
        scheme.surfaceContainer,
        scheme.surfaceContainerHigh,
        scheme.surfaceContainerHighest,
    )

    private fun check(name: String, scheme: ColorScheme, extra: WizytowkiColors) {
        val failures = mutableListOf<String>()
        fun need(text: String, fg: Color, bg: Color, min: Double = 4.5) {
            val value = ratio(fg, bg)
            if (value < min) failures += "$name: $text ${"%.2f".format(value)}"
        }
        val texts = mapOf(
            "onSurface" to scheme.onSurface,
            "onSurfaceVariant" to scheme.onSurfaceVariant,
            "error" to scheme.error,
            "link" to extra.link,
            "sectionHeader" to extra.sectionHeader,
            "muted" to extra.muted,
            "warningOutline" to extra.warningOutline,
        )
        texts.forEach { (text, color) -> backgrounds(scheme).forEachIndexed { i, bg -> need("$text on background $i", color, bg) } }
        need("onPrimary", scheme.onPrimary, scheme.primary)
        need("onPrimaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer)
        need("link on primaryContainer", extra.link, scheme.primaryContainer)
        need("onWarningContainer", extra.onWarningContainer, extra.warningContainer)
        need("onWarningContainer on strong", extra.onWarningContainer, extra.warningContainerStrong)
        need("warningOutline on strong", extra.warningOutline, extra.warningContainerStrong)
        need("warningOutline on container", extra.warningOutline, extra.warningContainer)
        need("onErrorContainer", scheme.onErrorContainer, scheme.errorContainer)
        extra.avatars.forEachIndexed { i, (bg, fg) -> need("avatar $i", fg, bg) }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `dark theme text is readable`() = check("dark", DarkColors, DarkExtra)

    @Test
    fun `light theme text is readable`() = check("light", LightColors, LightExtra)
}
