package io.github.auborddulit.tasknorris.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class AgendulaBuildTest {

    @Test
    fun releaseNamesFollowTheContract() {
        val build = AgendulaBuild.RELEASE
        assertEquals("de.jeanlucmakiola.agendula.tasks", build.authority)
        assertEquals("de.jeanlucmakiola.agendula.permission.READ_TASKS", build.readPermission)
        assertEquals("de.jeanlucmakiola.agendula.permission.WRITE_TASKS", build.writePermission)
    }

    @Test
    fun offlineNamesFollowTheContract() {
        val build = AgendulaBuild.OFFLINE
        assertEquals("de.jeanlucmakiola.agendula.offline.tasks", build.authority)
        assertEquals(
            listOf(
                "de.jeanlucmakiola.agendula.offline.permission.READ_TASKS",
                "de.jeanlucmakiola.agendula.offline.permission.WRITE_TASKS",
            ),
            build.permissions,
        )
    }

    @Test
    fun releaseIsPreferredOverOffline() {
        assertEquals(listOf(AgendulaBuild.RELEASE, AgendulaBuild.OFFLINE), AgendulaBuild.KNOWN)
    }
}
