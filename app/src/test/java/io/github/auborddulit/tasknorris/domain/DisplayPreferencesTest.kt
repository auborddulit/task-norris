package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayPreferencesTest {

    @Test
    fun oldThemeValuesBecomeKitKeys() {
        assertEquals("systeme", migrateThemeKey("Auto"))
        assertEquals("clair", migrateThemeKey("Light"))
        assertEquals("sombre", migrateThemeKey("Dark"))
    }

    @Test
    fun missingThemeFollowsTheSystem() {
        assertEquals(APPEARANCE_SYSTEM, migrateThemeKey(null))
        assertEquals(APPEARANCE_SYSTEM, migrateThemeKey(""))
    }

    @Test
    fun kitKeysAreKept() {
        assertEquals("sombre", migrateThemeKey("sombre"))
        assertFalse(isLegacyThemeKey("sombre"))
        assertFalse(isLegacyThemeKey(null))
        assertTrue(isLegacyThemeKey("Dark"))
    }

    @Test
    fun defaultsFollowTheSystem() {
        assertEquals(APPEARANCE_SYSTEM, DisplayPreferences().theme)
        assertEquals(APPEARANCE_SYSTEM, DisplayPreferences().accent)
    }
}
