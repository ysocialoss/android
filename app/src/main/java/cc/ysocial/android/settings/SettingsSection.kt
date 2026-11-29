package cc.ysocial.android.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR

/** Same sections, in the same order, as the web's account settings. */
enum class SettingsSection(
    @StringRes val title: Int,
    // Same Lucide icons as the web's settings sections.
    @DrawableRes val icon: Int,
) {
    Account(R.string.settings_account, LucideR.drawable.lucide_ic_user),
    Appearance(R.string.settings_appearance, LucideR.drawable.lucide_ic_palette),
    Connections(R.string.settings_connections, LucideR.drawable.lucide_ic_link_2),
    Notifications(R.string.settings_notifications, LucideR.drawable.lucide_ic_bell),
    Privacy(R.string.settings_privacy, LucideR.drawable.lucide_ic_shield_check),
}
