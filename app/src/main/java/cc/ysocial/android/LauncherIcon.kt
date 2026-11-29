package cc.ysocial.android

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Launcher icon variants, one per `<activity-alias>` in AndroidManifest.xml.
 * [id] matches the web's BrandingId (web/src/lib/branding.ts) so the server's
 * `/api/celebrations` `branding` value can be passed straight to [LauncherIcon.fromBranding].
 */
enum class LauncherIcon(val id: String?, private val alias: String) {
    Default(null, "LauncherDefault"),
    WorldCancerDay("world-cancer-day", "LauncherWorldCancerDay"),
    BlackHistoryMonth("black-history-month", "LauncherBlackHistoryMonth"),
    EarthDay("earth-day", "LauncherEarthDay"),
    PrideMonth("pride-month", "LauncherPrideMonth");

    private fun component(context: Context) =
        ComponentName(context.packageName, "${context.packageName}.$alias")

    companion object {
        fun fromBranding(id: String?): LauncherIcon = entries.firstOrNull { it.id == id } ?: Default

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
