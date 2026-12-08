package cc.ysocial.android.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.tooling.preview.Preview
import cc.ysocial.android.home.HomeScreen
import cc.ysocial.android.profile.ProfileScreen
import cc.ysocial.android.settings.AppearanceSettings
import cc.ysocial.android.settings.SettingsOverlay
import cc.ysocial.android.ui.components.PlaceholderScreen
import cc.ysocial.android.ui.theme.YsocialTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    appearance: AppearanceSettings = rememberPreviewAppearance(),
    onNewPostClick: () -> Unit = {},
    // Placeholder for previews; matches the sample profile.
    account: SignedInAccount? = SignedInAccount(displayName = "whz", handle = "whz"),
    onSignOut: (() -> Unit)? = null,
    // The Home tab, given whether the bars are compact. Previews show the sample feed.
    homeContent: @Composable (compact: Boolean) -> Unit = { compact -> HomeScreen(compact = compact) },
    // The Messages tab. Previews show a placeholder.
    messagesContent: @Composable () -> Unit = { PlaceholderScreen(title = BottomNavTab.Messages.label) },
    // The Profile tab: the account's profile, or sign-in when signed out. Previews show the sample.
    profileContent: @Composable (onSettingsClick: () -> Unit) -> Unit = { onSettingsClick ->
        ProfileScreen(onSettingsClick = onSettingsClick)
    },
) {
    val tabs = BottomNavTab.entries
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    val navScroll = rememberFloatingNavScrollState()
    // The screens are the haze source; the nav's glass and the bottom blur sample them.
    val hazeState = rememberHazeState()
    LaunchedEffect(pagerState.currentPage) { navScroll.reset() }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Content runs to the bottom of the screen behind the floating bar; scrolling screens add
            // LocalFloatingNavPadding at their end so nothing stays hidden under it.
            CompositionLocalProvider(LocalFloatingNavPadding provides floatingNavPadding()) {
                // Swipe between the bar's screens. The profile's own tab pager is nested inside;
                // swiping past its first tab hands the gesture back to this pager.
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(hazeState)
                        // The blur samples this layer, so it draws its own opaque background
                        // (after hazeSource, so the background is part of what's captured).
                        .background(MaterialTheme.colorScheme.background)
                        .nestedScroll(navScroll.connection)
                        .windowInsetsPadding(WindowInsets.statusBars),
                    // Keep the screens next to the current one built, so swiping onto the profile doesn't
                    // have to compose it during the gesture.
                    beyondViewportPageCount = 1,
                    key = { tabs[it] },
                ) { page ->
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        when (tabs[page]) {
                            BottomNavTab.Home -> homeContent(navScroll.compact)
                            BottomNavTab.Messages -> messagesContent()
                            BottomNavTab.Activity -> PlaceholderScreen(title = BottomNavTab.Activity.label)
                            BottomNavTab.Profile -> profileContent { settingsOpen = true }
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
                compact = navScroll.compact,
                onNewPostClick = onNewPostClick,
                hazeState = hazeState,
                modifier = Modifier.align(Alignment.BottomCenter),
                // Signed out, the tab keeps its plain icon.
                profile = account?.let { NavProfile(displayName = it.displayName, handle = it.handle, avatarUrl = it.avatarUrl) },
            )
            // Settings covers the whole app, nav bar included.
            SettingsOverlay(
                visible = settingsOpen,
                onClose = { settingsOpen = false },
                appearance = appearance,
                onSignOut = onSignOut?.let { signOut -> { settingsOpen = false; signOut() } },
            )
        }
    }
}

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

@Preview(name = "Signed out", showBackground = true)
@Composable
fun MainScreenSignedOutPreview() {
    YsocialTheme {
        MainScreen(account = null)
    }
}
