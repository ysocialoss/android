package cc.ysocial.android.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import cc.ysocial.android.R
import cc.ysocial.shared.contract.NavigationItem
import com.composables.icons.lucide.R as LucideR

/** A shortcut in the bar at the bottom. Which of them it has, and in what order, is up to the viewer. */
enum class BottomNavTab(
    val item: NavigationItem,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    /** Only for accounts that were approved. */
    val needsApproval: Boolean = false,
) {
    Home(NavigationItem.FEED, R.string.nav_home, LucideR.drawable.lucide_ic_house),
    Following(NavigationItem.FOLLOWING, R.string.nav_following, LucideR.drawable.lucide_ic_users_round, needsApproval = true),
    Search(NavigationItem.SEARCH, R.string.search, LucideR.drawable.lucide_ic_search),
    Messages(NavigationItem.MESSAGES, R.string.nav_messages, LucideR.drawable.lucide_ic_mail),
    Activity(NavigationItem.ACTIVITY, R.string.nav_activity, LucideR.drawable.lucide_ic_heart),
    Profile(NavigationItem.PROFILE, R.string.nav_profile, LucideR.drawable.lucide_ic_user_round),
    Saved(NavigationItem.SAVED, R.string.saved_posts, LucideR.drawable.lucide_ic_bookmark, needsApproval = true),
    ;

    companion object {
        /** Home has Following next to it and search at the top, so they don't need a place in the bar. */
        val Default = listOf(Home, Messages, Activity, Profile)

        /** The shortcuts of [items], or the default ones without any choice. */
        fun of(items: List<NavigationItem>?): List<BottomNavTab> =
            items?.mapNotNull { item -> entries.find { it.item == item } } ?: Default
    }
}
