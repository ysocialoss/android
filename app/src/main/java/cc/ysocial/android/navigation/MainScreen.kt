package cc.ysocial.android.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.tooling.preview.Preview
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.home.HomeMenuDrawer
import cc.ysocial.android.home.HomeMenuItem
import cc.ysocial.android.home.HomeScreen
import cc.ysocial.android.profile.ProfileScreen
import cc.ysocial.android.settings.AppearanceSettings
import cc.ysocial.android.settings.SettingsOverlay
import cc.ysocial.android.ui.components.PlaceholderScreen
import cc.ysocial.android.ui.theme.YsocialTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.semantics.selected
import cc.ysocial.android.settings.SettingsSection
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    appearance: AppearanceSettings = rememberPreviewAppearance(),
    onNewPostClick: () -> Unit = {},
    // Each new one moves to its tab, e.g. Home after posting.
    showTab: ShowTab? = null,
    // The shortcuts in the bar, and those that aren't. Hidden ones open from a button at its end, if there is one.
    tabs: List<BottomNavTab> = BottomNavTab.Default,
    hiddenTabs: List<BottomNavTab> = emptyList(),
    showHidden: Boolean = false,
    onProfileTabHold: () -> Unit = {},
    // What has to be seen about the account, across the top.
    banners: List<TopBanner> = emptyList(),
    // Placeholder for previews; matches the sample profile.
    account: SignedInAccount? = SignedInAccount(displayName = "whz", handle = "whz"),
    onSignOut: (() -> Unit)? = null,
    // Something chosen in the menu that opens from the Home tab's header.
    onMenuItem: (HomeMenuItem) -> Unit = {},
    // The Home tab, given whether the bars are compact, whether it's the one being looked at, and what opens the menu. Previews show the sample feed.
    homeContent: @Composable (compact: Boolean, active: Boolean, onMenuClick: () -> Unit) -> Unit = { compact, _, onMenuClick ->
        HomeScreen(compact = compact, onMenuClick = onMenuClick)
    },
    // The tabs that aren't in the bar unless the viewer wants them.
    followingContent: @Composable (active: Boolean) -> Unit = {},
    searchContent: @Composable () -> Unit = {},
    savedContent: @Composable (active: Boolean) -> Unit = {},
    // The Messages tab. Previews show a placeholder.
    messagesContent: @Composable () -> Unit = { PlaceholderScreen(title = "Messages") },
    // The Activity tab, given whether it's the one being looked at. Previews show a placeholder.
    activityContent: @Composable (active: Boolean) -> Unit = { PlaceholderScreen(title = "Activity") },
    // Called when the viewer goes from the Activity tab to another one.
    onActivityLeft: () -> Unit = {},
    // Unread messages and notifications, shown on their tabs.
    unreadMessages: Int = 0,
    unreadActivity: Int = 0,
    // Settings about the account, by section. Previews show none.
    settingsContent: @Composable ColumnScope.(SettingsSection) -> Unit = {},
    // The Profile tab: the account's profile, or sign-in when signed out. Previews show the sample.
    profileContent: @Composable (onSettingsClick: () -> Unit) -> Unit = { onSettingsClick ->
        ProfileScreen(onSettingsClick = onSettingsClick)
    },
) {
    // A hidden tab that was opened comes after the others, where the button for them is.
    var opened by rememberSaveable { mutableStateOf<BottomNavTab?>(null) }
    val extra = opened?.takeIf { it in hiddenTabs }
    val pages = remember(tabs, extra) { tabs + listOfNotNull(extra) }.ifEmpty { listOf(BottomNavTab.Home) }
    val start = remember { maxOf(0, tabs.indexOf(BottomNavTab.Home)) }
    val pagerState = rememberPagerState(initialPage = start, pageCount = { pages.size })
    var hiddenOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    val menu = rememberDrawerState(DrawerValue.Closed)
    val navScroll = rememberFloatingNavScrollState()
    // The screens are the haze source; the nav's glass and the bottom blur sample them.
    val hazeState = rememberHazeState()
    LaunchedEffect(pagerState.currentPage) { navScroll.reset() }
    val onActivityTab = pages.getOrNull(pagerState.settledPage) == BottomNavTab.Activity
    val activityLeft by rememberUpdatedState(onActivityLeft)
    DisposableEffect(onActivityTab) {
        onDispose { if (onActivityTab) activityLeft() }
    }
    val latestPages by rememberUpdatedState(pages)
    suspend fun goTo(tab: BottomNavTab) {
        if (tab !in tabs && opened != tab) {
            opened = tab
            // Once it has its page.
            withTimeoutOrNull(500) { snapshotFlow { latestPages }.first { tab in it } }
        }
        val page = latestPages.indexOf(tab)
        if (page >= 0) pagerState.animateScrollToPage(page)
    }
    LaunchedEffect(showTab) {
        if (showTab != null) {
            settingsOpen = false
            goTo(showTab.tab)
        }
    }

    HomeMenuDrawer(state = menu, onSelect = onMenuItem) {
        Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Content runs to the bottom of the screen behind the floating bar; scrolling screens add
                // LocalFloatingNavPadding at their end so nothing stays hidden under it.
                Column(modifier = Modifier.fillMaxSize()) {
                    TopBanners(banners)
                    CompositionLocalProvider(LocalFloatingNavPadding provides floatingNavPadding()) {
                        // Swipe between the bar's screens. The profile's own tab pager is nested inside;
                        // swiping past its first tab hands the gesture back to this pager.
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .hazeSource(hazeState)
                                // The blur samples this layer, so it draws its own opaque background
                                // (after hazeSource, so the background is part of what's captured).
                                .background(MaterialTheme.colorScheme.background)
                                .nestedScroll(navScroll.connection)
                                // A banner already sits below the status bar.
                                .then(
                                    if (banners.isNotEmpty()) {
                                        Modifier.consumeWindowInsets(WindowInsets.statusBars)
                                    } else {
                                        Modifier.windowInsetsPadding(WindowInsets.statusBars)
                                    },
                                ),
                            // Keep the screens next to the current one built, so swiping onto the profile doesn't
                            // have to compose it during the gesture.
                            beyondViewportPageCount = 1,
                            key = { pages.getOrElse(it) { _ -> it } },
                        ) { page ->
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                when (pages.getOrNull(page)) {
                                    BottomNavTab.Home -> homeContent(navScroll.compact, pagerState.settledPage == page && !settingsOpen) { scope.launch { menu.open() } }
                                    BottomNavTab.Following -> followingContent(pagerState.settledPage == page && !settingsOpen)
                                    BottomNavTab.Search -> searchContent()
                                    BottomNavTab.Saved -> savedContent(pagerState.settledPage == page && !settingsOpen)
                                    BottomNavTab.Messages -> messagesContent()
                                    BottomNavTab.Activity -> activityContent(pagerState.settledPage == page && !settingsOpen)
                                    BottomNavTab.Profile -> profileContent { settingsOpen = true }
                                    null -> Unit
                                }
                            }
                        }
                    }
                }
                FloatingNavScrim(
                    hazeState = hazeState,
                    compact = navScroll.compact,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                val badges = { tab: BottomNavTab ->
                    when (tab) {
                        BottomNavTab.Messages -> unreadMessages
                        BottomNavTab.Activity -> unreadActivity
                        else -> 0
                    }
                }
                // The way to the settings is on the profile, so there's always one to that.
                val hiddenButton = hiddenTabs.isNotEmpty() && (showHidden || extra != null || BottomNavTab.Profile in hiddenTabs)
                FloatingNavigation(
                    tabs = tabs,
                    selected = pagerState.currentPage,
                    position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                    onSelect = { scope.launch { pagerState.animateScrollToPage(it) } },
                    onProfileHold = onProfileTabHold,
                    compact = navScroll.compact,
                    onNewPostClick = onNewPostClick,
                    hazeState = hazeState,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    badges = badges,
                    onHiddenClick = if (hiddenButton) ({ hiddenOpen = true }) else null,
                    hiddenUnread = hiddenTabs.sumOf(badges),
                    // Signed out, the tab keeps its plain icon.
                    profile = account?.let { NavProfile(displayName = it.displayName, handle = it.handle, avatarUrl = it.avatarUrl) },
                )
                if (hiddenOpen) {
                    HiddenTabsSheet(
                        tabs = hiddenTabs,
                        open = extra?.takeIf { pagerState.currentPage == tabs.size },
                        badges = badges,
                        onSelect = { scope.launch { goTo(it) } },
                        onDismiss = { hiddenOpen = false },
                    )
                }
                // Settings covers the whole app, nav bar included.
                SettingsOverlay(
                    visible = settingsOpen,
                    onClose = { settingsOpen = false },
                    appearance = appearance,
                    onSignOut = onSignOut?.let { signOut -> { settingsOpen = false; signOut() } },
                    sectionContent = settingsContent,
                )
            }
        }
    }
}

/** A request to go to [tab]; a new one each time. */
class ShowTab(val tab: BottomNavTab)

/** Who is signed in, as far as the main screen shows it. */
data class SignedInAccount(val displayName: String, val handle: String, val pronouns: String = "", val avatarUrl: String? = null)

/** For previews, which have no activity to create the real settings. */
@Composable
private fun rememberPreviewAppearance(): AppearanceSettings = remember { AppearanceSettings.inMemory() }

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    YsocialTheme {
        MainScreen()
    }
}

@Preview(name = "With a banner", showBackground = true)
@Composable
fun MainScreenBannerPreview() {
    YsocialTheme {
        MainScreen(banners = listOf(TopBanner(LucideR.drawable.lucide_ic_clock, "Awaiting approval", "You can look around already.")))
    }
}

@Preview(name = "Signed out", showBackground = true)
@Composable
fun MainScreenSignedOutPreview() {
    YsocialTheme {
        MainScreen(account = null)
    }
}
