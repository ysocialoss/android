package cc.ysocial.android.celebrations

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Launcher icon variants, one per `<activity-alias>` in AndroidManifest.xml.
 * Which one shows follows the app's logo, see [Branding].
 */
enum class LauncherIcon(private val alias: String) {
    Default("LauncherDefault"),
    WorldCancerDay("LauncherWorldCancerDay"),
    BlackHistoryMonth("LauncherBlackHistoryMonth"),
    EarthDay("LauncherEarthDay"),
    PrideMonth("LauncherPrideMonth"),
    Christmas("LauncherChristmas"),
    Anniversary("LauncherAnniversary");

    private fun component(context: Context) =
        ComponentName(context.packageName, "${context.packageName}.$alias")

    companion object {
        fun current(context: Context): LauncherIcon {
            val pm = context.packageManager
            return entries.firstOrNull { icon ->
                when (pm.getComponentEnabledSetting(icon.component(context))) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == Default
                    else -> false
                }
            } ?: Default
        }

        /**
         * Shows [icon] in the launcher. Enables the new alias before disabling the old one so
         * there is never a moment without a launcher entry. Launchers may take a few seconds
         * to pick up the change, and some move or drop existing home-screen shortcuts.
         */
        fun apply(context: Context, icon: LauncherIcon) {
            if (current(context) == icon) return
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                icon.component(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            for (other in entries) {
                if (other == icon) continue
                pm.setComponentEnabledSetting(
                    other.component(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
