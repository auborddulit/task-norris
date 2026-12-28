package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncIntervalsTest {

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
