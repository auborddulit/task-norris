package io.github.auborddulit.tasknorris.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vérifie que les palettes de repli (Android 10 et 11) restent lisibles :
 * contraste d'au moins 4,5:1 (WCAG AA) entre chaque texte et son fond.
 */
class FallbackColorsTest {

    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance() + 0.05f
        val lb = b.luminance() + 0.05f
        return maxOf(la, lb) / minOf(la, lb)
    }

    private fun pairs(s: ColorScheme) = mapOf(
        "onPrimary/primary" to (s.onPrimary to s.primary),
        "onPrimaryContainer/primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
        "onSecondaryContainer/secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
        "onSurface/surface" to (s.onSurface to s.surface),
        "onSurfaceVariant/surface" to (s.onSurfaceVariant to s.surface),
        "onBackground/background" to (s.onBackground to s.background),
        "onError/error" to (s.onError to s.error),
        "inverseOnSurface/inverseSurface" to (s.inverseOnSurface to s.inverseSurface),
    )

    private fun assertReadable(name: String, scheme: ColorScheme) {
        pairs(scheme).forEach { (label, colors) ->
            val ratio = contrast(colors.first, colors.second)
            assertTrue("$name $label : contraste $ratio < 4.5", ratio >= 4.5f)
        }
    }

    @Test
    fun lightFallbackIsReadable() = assertReadable("clair", FallbackLightColors)

    @Test
    fun darkFallbackIsReadable() = assertReadable("sombre", FallbackDarkColors)

    @Test
    fun karateRedIsTheLightPrimaryContainer() {
        assertEquals(KarateRed, FallbackLightColors.primaryContainer)
    }
}
