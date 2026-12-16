package io.github.auborddulit.tasknorris.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import io.github.auborddulit.tasknorris.domain.AgendulaBuild
import io.github.auborddulit.tasknorris.domain.AgendulaLocator
import io.github.auborddulit.tasknorris.domain.AgendulaStatus
import io.github.auborddulit.tasknorris.domain.Version

/**
 * Cherche Agendula avec le PackageManager. Les paquets et les autorités sont
 * déclarés dans `<queries>` du manifeste, sinon Android les cache.
 */
class PackageManagerAgendulaLocator(
    private val context: Context,
    private val builds: List<AgendulaBuild> = AgendulaBuild.KNOWN,
) : AgendulaLocator {

    override fun status(): AgendulaStatus {
        val pm = context.packageManager
        var tooOld: String? = null
        for (build in builds) {
            val info = pm.packageInfoOrNull(build.packageName) ?: continue
            val version = Version.parse(info.versionName)
            val hasProvider = info.providers.orEmpty().any { provider ->
                provider.authority?.split(';')?.contains(build.authority) == true
            }
            if (!hasProvider || (version != null && version < AgendulaBuild.MIN_VERSION)) {
                tooOld = tooOld ?: info.versionName.orEmpty()
                continue
            }
            val granted = build.permissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
            return if (granted) AgendulaStatus.Ready(build) else AgendulaStatus.PermissionMissing(build)
        }
        return tooOld?.let { AgendulaStatus.TooOld(it) } ?: AgendulaStatus.NotInstalled
    }

    /** Infos du paquet, avec ses fournisseurs de contenu. */
    private fun PackageManager.packageInfoOrNull(packageName: String): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PROVIDERS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            getPackageInfo(packageName, PackageManager.GET_PROVIDERS)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }
}
