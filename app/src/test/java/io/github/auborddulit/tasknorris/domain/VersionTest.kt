package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {

    @Test
    fun parsesPlainAndDecoratedVersions() {
        assertEquals(Version(1, 5, 2), Version.parse("1.5.2"))
        assertEquals(Version(1, 2, 0), Version.parse("v1.2"))
        assertEquals(Version(2, 0, 0), Version.parse("2"))
        assertEquals(Version(1, 5, 2), Version.parse("1.5.2-beta1"))
        assertEquals(Version(1, 5, 2), Version.parse(" 1.5.2 (debug)"))
    }

    @Test
    fun rejectsTextWithoutNumber() {
        assertNull(Version.parse(null))
        assertNull(Version.parse(""))
        assertNull(Version.parse("beta"))
    }

    @Test
    fun comparesNumerically() {
        assertTrue(Version(1, 10, 0) > Version(1, 9, 9))
        assertTrue(Version(1, 1, 9) < AgendulaBuild.MIN_VERSION)
        assertTrue(Version(1, 2, 0) >= AgendulaBuild.MIN_VERSION)
        assertEquals("1.2.0", AgendulaBuild.MIN_VERSION.toString())
    }
}
