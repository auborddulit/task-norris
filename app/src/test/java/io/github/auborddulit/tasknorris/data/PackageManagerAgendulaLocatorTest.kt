package io.github.auborddulit.tasknorris.data

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class PackageManagerAgendulaLocatorTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val locator = PackageManagerAgendulaLocator(app)

    private fun install(build: AgendulaBuild, versionName: String, withProvider: Boolean = true) {
        val appInfo = ApplicationInfo().apply { packageName = build.packageName }
        val info = PackageInfo().apply {
            packageName = build.packageName
            this.versionName = versionName
            applicationInfo = appInfo
            if (withProvider) {
                providers = arrayOf(
                    ProviderInfo().apply {
                        authority = build.authority
                        packageName = build.packageName
                        name = "${build.packageName}.TasksProvider"
                        applicationInfo = appInfo
                    },
                )
            }
        }
        shadowOf(app.packageManager).installPackage(info)
    }

    @Test
    fun nothingInstalled() {
        assertEquals(AgendulaStatus.NotInstalled, locator.status())
    }

    @Test
    fun versionBefore120IsTooOld() {
        install(AgendulaBuild.RELEASE, "1.1.4")
        assertEquals(AgendulaStatus.TooOld("1.1.4"), locator.status())
    }

    @Test
    fun recentVersionWithoutProviderIsTooOld() {
        install(AgendulaBuild.RELEASE, "1.5.2", withProvider = false)
        assertEquals(AgendulaStatus.TooOld("1.5.2"), locator.status())
    }

    @Test
    fun recentVersionNeedsPermission() {
        install(AgendulaBuild.RELEASE, "1.5.2")
        assertEquals(AgendulaStatus.PermissionMissing(AgendulaBuild.RELEASE), locator.status())
    }

    @Test
    fun grantedPermissionsMakeAgendulaReady() {
        install(AgendulaBuild.RELEASE, "1.5.2")
        shadowOf(app).grantPermissions(*AgendulaBuild.RELEASE.permissions.toTypedArray())
        assertEquals(AgendulaStatus.Ready(AgendulaBuild.RELEASE), locator.status())
    }

    @Test
    fun offlineBuildIsFound() {
        install(AgendulaBuild.OFFLINE, "1.5.2")
        assertEquals(AgendulaStatus.PermissionMissing(AgendulaBuild.OFFLINE), locator.status())
    }

    @Test
    fun usableBuildWinsOverTooOldOne() {
        install(AgendulaBuild.RELEASE, "1.0.0")
        install(AgendulaBuild.OFFLINE, "1.5.2")
        assertEquals(AgendulaStatus.PermissionMissing(AgendulaBuild.OFFLINE), locator.status())
    }

    @Test
    fun readPermissionAloneIsNotEnough() {
        install(AgendulaBuild.RELEASE, "1.5.2")
        shadowOf(app).grantPermissions(AgendulaBuild.RELEASE.readPermission)
        assertEquals(AgendulaStatus.PermissionMissing(AgendulaBuild.RELEASE), locator.status())
    }
}
