package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncModeTest {

    @Test
    fun theTwoModesNeverShareAListId() {
        val agendula = SyncMode.Agendula.listIds
        val builtIn = SyncMode.BuiltIn.listIds
        assertTrue(1L in agendula)
        assertTrue(999_999_999L in agendula)
        assertFalse(SyncMode.FIRST_BUILT_IN_LIST_ID in agendula)
        assertTrue(SyncMode.FIRST_BUILT_IN_LIST_ID in builtIn)
        assertFalse(1L in builtIn)
        assertEquals(agendula.last + 1, builtIn.first)
        assertTrue(1L in SyncMode.ALL_LIST_IDS && SyncMode.FIRST_BUILT_IN_LIST_ID in SyncMode.ALL_LIST_IDS)
    }

    @Test
    fun anExistingInstallStaysOnAgendula() {
        assertEquals(SyncMode.Agendula, initialSyncMode(hasStoredSettings = true, installedBeforeThisVersion = false))
        assertEquals(SyncMode.Agendula, initialSyncMode(hasStoredSettings = false, installedBeforeThisVersion = true))
        assertEquals(SyncMode.Agendula, initialSyncMode(hasStoredSettings = true, installedBeforeThisVersion = true))
    }

    @Test
    fun aNewInstallChooses() {
        assertNull(initialSyncMode(hasStoredSettings = false, installedBeforeThisVersion = false))
    }

    @Test
    fun onlyKnownIntervalsAreKept() {
        SyncIntervals.PRESETS.forEach { assertEquals(it, SyncIntervals.sanitize(it)) }
        assertEquals(SyncIntervals.DEFAULT_MINUTES, SyncIntervals.sanitize(null))
        assertEquals(SyncIntervals.DEFAULT_MINUTES, SyncIntervals.sanitize(7))
        assertEquals(SyncIntervals.DEFAULT_MINUTES, SyncIntervals.sanitize(-1))
        assertTrue(SyncIntervals.DEFAULT_MINUTES in SyncIntervals.PRESETS)
        assertTrue("« à la main » est proposé", SyncIntervals.MANUAL in SyncIntervals.PRESETS)
    }

    @Test
    fun signingInAgainComesBeforeOtherNotices() {
        assertNull(syncAlertFor(needsSignIn = false, noticeCount = 0))
        assertEquals(SyncAlert.Notices, syncAlertFor(needsSignIn = false, noticeCount = 2))
        assertEquals(SyncAlert.SignInNeeded, syncAlertFor(needsSignIn = true, noticeCount = 0))
        assertEquals(SyncAlert.SignInNeeded, syncAlertFor(needsSignIn = true, noticeCount = 2))
    }
}
