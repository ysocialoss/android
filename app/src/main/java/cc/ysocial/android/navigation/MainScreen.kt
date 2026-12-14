package cc.ysocial.android.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import cc.ysocial.android.settings.SettingsSection

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    appearance: AppearanceSettings = rememberPreviewAppearance(),
    onNewPostClick: () -> Unit = {},
    // Each new one moves to its tab, e.g. Home after posting.
    showTab: ShowTab? = null,
    onProfileTabHold: () -> Unit = {},
    // Signed in but still on the waitlist: a banner across the top says so.
    awaitingApproval: Boolean = false,
    // Placeholder for previews; matches the sample profile.
    account: SignedInAccount? = SignedInAccount(displayName = "whz", handle = "whz"),
    onSignOut: (() -> Unit)? = null,
    // Something chosen in the menu that opens from the Home tab's header.
    onMenuItem: (HomeMenuItem) -> Unit = {},
    // The Home tab, given whether the bars are compact, whether it's the one being looked at, and what opens the menu. Previews show the sample feed.
    homeContent: @Composable (compact: Boolean, active: Boolean, onMenuClick: () -> Unit) -> Unit = { compact, _, onMenuClick ->
        HomeScreen(compact = compact, onMenuClick = onMenuClick)
    },
    // The Messages tab. Previews show a placeholder.
    messagesContent: @Composable () -> Unit = { PlaceholderScreen(title = BottomNavTab.Messages.label) },
    // The Activity tab, given whether it's the one being looked at. Previews show a placeholder.
    activityContent: @Composable (active: Boolean) -> Unit = { PlaceholderScreen(title = BottomNavTab.Activity.label) },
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
    val tabs = BottomNavTab.entries
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    val menu = rememberDrawerState(DrawerValue.Closed)
    val navScroll = rememberFloatingNavScrollState()
    // The screens are the haze source; the nav's glass and the bottom blur sample them.
    val hazeState = rememberHazeState()
    LaunchedEffect(pagerState.currentPage) { navScroll.reset() }
    val onActivityTab = tabs[pagerState.settledPage] == BottomNavTab.Activity
    val activityLeft by rememberUpdatedState(onActivityLeft)
    DisposableEffect(onActivityTab) {
        onDispose { if (onActivityTab) activityLeft() }
    }
    LaunchedEffect(showTab) {
        if (showTab != null) {
            settingsOpen = false
            pagerState.animateScrollToPage(tabs.indexOf(showTab.tab))
        }
    }

    HomeMenuDrawer(state = menu, onSelect = onMenuItem) {
        Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Content runs to the bottom of the screen behind the floating bar; scrolling screens add
                // LocalFloatingNavPadding at their end so nothing stays hidden under it.
                Column(modifier = Modifier.fillMaxSize()) {
                    if (awaitingApproval) ApprovalBanner()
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
                                // The banner already sits below the status bar.
                                .then(if (awaitingApproval) Modifier else Modifier.windowInsetsPadding(WindowInsets.statusBars)),
                            // Keep the screens next to the current one built, so swiping onto the profile doesn't
                            // have to compose it during the gesture.
                            beyondViewportPageCount = 1,
                            key = { tabs[it] },
                        ) { page ->
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                when (tabs[page]) {
                                    BottomNavTab.Home -> homeContent(navScroll.compact, pagerState.settledPage == page && !settingsOpen) { scope.launch { menu.open() } }
                                    BottomNavTab.Messages -> messagesContent()
                                    BottomNavTab.Activity -> activityContent(pagerState.settledPage == page && !settingsOpen)
                                    BottomNavTab.Profile -> profileContent { settingsOpen = true }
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
                    badges = { tab ->
                        when (tab) {
                            BottomNavTab.Messages -> unreadMessages
                            BottomNavTab.Activity -> unreadActivity
                            else -> 0
                        }
                    },
                    // Signed out, the tab keeps its plain icon.
                    profile = account?.let { NavProfile(displayName = it.displayName, handle = it.handle, avatarUrl = it.avatarUrl) },
                )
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

/** The web's ApprovalBanner: across the top, below the status bar, while the account is reviewed. */
@Composable
private fun ApprovalBanner() {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_clock),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.awaiting_approval),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            Text(
                text = stringResource(R.string.awaiting_approval_banner),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
    HorizontalDivider()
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

@Preview(name = "Awaiting approval", showBackground = true)
@Composable
fun MainScreenAwaitingApprovalPreview() {
    YsocialTheme {
        MainScreen(awaitingApproval = true)
    }
}

@Preview(name = "Signed out", showBackground = true)
@Composable
fun MainScreenSignedOutPreview() {
    YsocialTheme {
        MainScreen(account = null)
    }
}
