package cc.ysocial.android.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.changelog.WhatsNew
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.launch
import cc.ysocial.android.celebrations.LocalCelebrations
import cc.ysocial.android.celebrations.Wordmark
import cc.ysocial.android.advent.LocalAdvent

/** The web's header menu: the same entries in the same order. Pages the app doesn't have open in the browser. */
enum class HomeMenuItem(@StringRes val label: Int, @DrawableRes val icon: Int, private val path: String?) {
    WhatsNew(R.string.menu_whats_new, LucideR.drawable.lucide_ic_megaphone, null),
    Events(R.string.menu_events, LucideR.drawable.lucide_ic_trophy, "/events"),
    /** Only in December. */
    Advent(R.string.advent_calendar, LucideR.drawable.lucide_ic_gift, null),
    Report(R.string.menu_report, LucideR.drawable.lucide_ic_flag, "/report"),
    Bug(R.string.menu_bug, LucideR.drawable.lucide_ic_bug, "/bug"),
    Privacy(R.string.menu_privacy, LucideR.drawable.lucide_ic_file_text, "/legal/privacy"),
    Terms(R.string.menu_terms, LucideR.drawable.lucide_ic_file_text, "/legal/terms"),
    Imprint(R.string.menu_imprint, LucideR.drawable.lucide_ic_file_text, "/legal/imprint"),
    Contact(R.string.menu_contact, LucideR.drawable.lucide_ic_mail, "/contact"),
    OpenSource(R.string.menu_open_source, LucideR.drawable.lucide_ic_code_xml, "https://git.ysocial.cc/"),
    ;

    /** The page to open, or null for what the app shows itself. */
    fun url(baseUrl: String): String? = path?.let { if (it.startsWith("/")) baseUrl.trimEnd('/') + it else it }
}

/** The header menu, as a drawer that slides in from the left over the whole app ([content]), navigation included. */
@Composable
fun HomeMenuDrawer(state: DrawerState, onSelect: (HomeMenuItem) -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    ModalNavigationDrawer(
        drawerState = state,
        // Only to swipe it closed: swiping to the right goes back or changes tabs.
        gesturesEnabled = state.isOpen,
        drawerContent = {
            // Swiping back closes it too.
            ModalDrawerSheet(
                drawerState = state,
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.width(288.dp),
            ) {
                Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Wordmark(
                        LocalCelebrations.current?.branding,
                        Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp),
                    )
                    val advent = LocalAdvent.current?.available == true
                    HomeMenuItem.entries.filter { it != HomeMenuItem.Advent || advent }.forEach { item ->
                        NavigationDrawerItem(
                            label = { Text(stringResource(item.label)) },
                            icon = { Icon(painterResource(item.icon), null, Modifier.size(20.dp)) },
                            selected = false,
                            onClick = {
                                scope.launch { state.close() }
                                onSelect(item)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                        )
                    }
                }
            }
        },
        content = content,
    )
}
