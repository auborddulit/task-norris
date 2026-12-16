package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListColorsTest {

    private val darkSurface = 0xFF141218.toInt()
    private val lightSurface = 0xFFFEF7FF.toInt()

    @Test
    fun readableColorIsKept() {
        val red = 0xFFC62828.toInt()
        assertEquals(red, ListColors.ensureContrast(red, lightSurface))
    }

    @Test
    fun darkColorIsLightenedOnDarkTheme() {
        val navy = 0xFF0D1B4C.toInt()
        val adjusted = ListColors.ensureContrast(navy, darkSurface)
        assertTrue(ListColors.contrast(adjusted, darkSurface) >= ListColors.MIN_CONTRAST)
        assertTrue(ListColors.luminance(adjusted) > ListColors.luminance(navy))
    }

    @Test
    fun lightColorIsDarkenedOnLightTheme() {
        val yellow = 0xFFFFEB3B.toInt()
        val adjusted = ListColors.ensureContrast(yellow, lightSurface)
        assertTrue(ListColors.contrast(adjusted, lightSurface) >= ListColors.MIN_CONTRAST)
        assertTrue(ListColors.luminance(adjusted) < ListColors.luminance(yellow))
    }

    @Test
    fun transparencyIsDropped() {
        val translucentRed = 0x80C62828.toInt()
        assertEquals(0xFFC62828.toInt(), ListColors.ensureContrast(translucentRed, lightSurface))
    }

    @Test
    fun contrastMatchesWcagReferenceValues() {
        assertEquals(21.0, ListColors.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, ListColors.contrast(0xFF777777.toInt(), 0xFF777777.toInt()), 0.0001)
    }
}
