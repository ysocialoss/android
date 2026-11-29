package cc.ysocial.android.navigation

import androidx.annotation.DrawableRes
import com.composables.icons.lucide.R as LucideR

enum class BottomNavTab(
    val label: String,
    // Same Lucide icons as the web's navigation (web/src/components/layout/navigation.ts).
    @DrawableRes val icon: Int,
) {
    Home("Home", LucideR.drawable.lucide_ic_house),
    Messages("Messages", LucideR.drawable.lucide_ic_mail),
    Activity("Activity", LucideR.drawable.lucide_ic_heart),
    Profile("Profile", LucideR.drawable.lucide_ic_user_round),
}
