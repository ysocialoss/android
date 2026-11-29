package cc.ysocial.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import cc.ysocial.android.ui.theme.YsocialTheme
import java.text.NumberFormat
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

// Same scrims enableEdgeToEdge() uses by default for 3-button navigation.
private val LightNavScrim = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DarkNavScrim = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appearance = AppearanceSettings(applicationContext)
        setContent {
            val dark = appearance.isDark()
            // Status and nav bar icons follow the app's theme, not the system's.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    ) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LightNavScrim, DarkNavScrim) { dark },
                )
                onDispose {}
            }
            YsocialTheme(darkTheme = dark, oledBlack = appearance.oledDark) {
                MainScreen(appearance = appearance)
            }
        }
    }
}

enum class BottomNavTab(
    val label: String,
    val icon: ImageVector,
) {
    Home("Home", Icons.Filled.Home),
    Messages("Messages", Icons.Filled.Email),
    Activity("Activity", Icons.Filled.Favorite),
    Profile("Profile", Icons.Filled.Person),
}

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    appearance: AppearanceSettings = rememberPreviewAppearance(),
    onNewPostClick: () -> Unit = {},
) {
    val tabs = BottomNavTab.entries
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            // Writing a post is a pen button, not a nav tab.
            floatingActionButton = {
                FloatingActionButton(onClick = onNewPostClick) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.new_post),
                    )
                }
            },
            bottomBar = {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = pagerState.currentPage == tab.ordinal,
                            onClick = { scope.launch { pagerState.animateScrollToPage(tab.ordinal) } },
                            icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
                            label = { Text(text = tab.label) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            // Swipe between the nav bar's screens. The profile's own tab pager is nested inside;
            // swiping past its first tab hands the gesture back to this pager.
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                // Keep the screens next to the current one built, so swiping onto the profile doesn't
                // have to compose it during the gesture.
                beyondViewportPageCount = 1,
                key = { tabs[it] },
            ) { page ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when (tabs[page]) {
                        BottomNavTab.Home -> Greeting(name = "whz")
                        BottomNavTab.Messages -> PlaceholderScreen(title = BottomNavTab.Messages.label)
                        BottomNavTab.Activity -> PlaceholderScreen(title = BottomNavTab.Activity.label)
                        BottomNavTab.Profile -> ProfileScreen(onSettingsClick = { settingsOpen = true })
                    }
                }
            }
        }
        // Settings covers the whole app, nav bar included.
        SettingsOverlay(
            visible = settingsOpen,
            onClose = { settingsOpen = false },
            appearance = appearance,
        )
    }
}

/** For previews, which have no activity to create the real settings. */
@Composable
private fun rememberPreviewAppearance(): AppearanceSettings = remember { AppearanceSettings.inMemory() }

@Composable
fun ProfileScreen(
    modifier: Modifier = Modifier,
    displayName: String = "whz",
    handle: String = "whz",
    pronouns: String = "",
    bio: String = "Hi, my name is whz!",
    joined: Date = GregorianCalendar(2026, Calendar.NOVEMBER, 1).time,
    feed: ProfileFeed = SampleProfileFeed,
    followerCount: Int = 0,
    followingCount: Int = 0,
    postCount: Int = feed.posts.size,
    onFollowersClick: () -> Unit = {},
    onFollowingClick: () -> Unit = {},
    onEditProfileClick: () -> Unit = {},
    onChangelogClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
) {
    val tabPager = rememberPagerState(pageCount = { ProfileTab.entries.size })
    val scope = rememberCoroutineScope()
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item(key = "header") {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                // IconButton insets its 24dp icon by 12dp; 4dp more puts the icon edge on the
                // banner's 16dp margin.
                Row(modifier = Modifier.align(Alignment.End).padding(end = 4.dp)) {
                    IconButton(onClick = onEditProfileClick) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.edit_profile),
                        )
                    }
                    IconButton(onClick = onChangelogClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_changelog),
                            contentDescription = stringResource(R.string.changelog),
                        )
                    }
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.settings),
                        )
                    }
                }
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    // Same proportions as the web profile: 3:1 banner, 64dp avatar hanging 32dp below it
                    // with a 4dp ring in the page colour, and 48dp between the banner and the name.
                    Box(modifier = Modifier.padding(bottom = 48.dp)) {
                        ProfileBanner(modifier = Modifier.fillMaxWidth())
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset(x = 12.dp, y = 36.dp)
                                .size(72.dp)
                                .clip(RoundedCornerShape(30))
                                .background(MaterialTheme.colorScheme.background)
                                .padding(4.dp),
                        ) {
                            DefaultAvatar(modifier = Modifier.fillMaxSize())
                        }
                    }
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "@$handle",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (pronouns.isNotBlank()) {
                        Text(
                            text = pronouns,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ProfileStat(
                            count = followerCount,
                            label = stringResource(R.string.followers),
                            onClick = onFollowersClick,
                        )
                        ProfileStat(
                            count = followingCount,
                            label = stringResource(R.string.following),
                            onClick = onFollowingClick,
                        )
                        ProfileStat(
                            count = postCount,
                            label = pluralStringResource(R.plurals.posts, postCount),
                        )
                    }
                    if (bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = bio, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    JoinedLabel(joined = joined)
                }
            }
        }
        item(key = "tabs") {
            ProfileTabs(
                selected = ProfileTab.entries[tabPager.currentPage],
                position = { tabPager.currentPage + tabPager.currentPageOffsetFraction },
                onSelect = { tab ->
                    scope.launch { tabPager.animateScrollToPage(tab.ordinal, animationSpec = TabSlide) }
                },
            )
        }
        item(key = "tab-pages") {
            HorizontalPager(
                state = tabPager,
                verticalAlignment = Alignment.Top,
                beyondViewportPageCount = 1,
                key = { ProfileTab.entries[it] },
            ) { page ->
                ProfileTabPage(tab = ProfileTab.entries[page], feed = feed)
            }
        }
    }
}

/** Same easing as the web's sliding tab underline. */
private val TabSlide = tween<Float>(durationMillis = 300, easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f))

@Composable
private fun ProfileTabPage(tab: ProfileTab, feed: ProfileFeed) {
    Column(modifier = Modifier.fillMaxWidth()) {
        when (tab) {
            ProfileTab.Posts -> feed.posts.forEach { post ->
                key(post.id) {
                    PostCard(post = post)
                    ProfileDivider()
                }
            }
            // Like the web, a reply is shown under the post it answers, joined by a thread line.
            ProfileTab.Replies -> feed.replies.forEach { thread ->
                key(thread.reply.id) {
                    PostCard(post = thread.parent, connectToNext = true)
                    PostCard(post = thread.reply, connectFromPrev = true)
                    ProfileDivider()
                }
            }
            ProfileTab.Reposts -> feed.reposts.forEach { repost ->
                key(repost.post.id) {
                    PostCard(post = repost.post, repostedBy = repost.by)
                    ProfileDivider()
                }
            }
        }
        val empty = when (tab) {
            ProfileTab.Posts -> feed.posts.isEmpty()
            ProfileTab.Replies -> feed.replies.isEmpty()
            ProfileTab.Reposts -> feed.reposts.isEmpty()
        }
        if (empty) {
            Text(
                text = stringResource(tab.empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

enum class ProfileTab(@StringRes val label: Int, @StringRes val empty: Int) {
    Posts(R.string.tab_posts, R.string.no_posts),
    Replies(R.string.tab_replies, R.string.no_replies),
    Reposts(R.string.tab_reposts, R.string.no_reposts),
}

/**
 * Equal-width tabs with one underline, like the web profile. [position] returns the pager's page
 * plus swipe fraction; it's only read while drawing the underline, so swiping moves the underline
 * every frame without rebuilding the tab row.
 */
@Composable
fun ProfileTabs(
    selected: ProfileTab,
    position: () -> Float,
    onSelect: (ProfileTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = ProfileTab.entries
    Box(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().selectableGroup()) {
            tabs.forEach { tab ->
                val isSelected = tab == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { onSelect(tab) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(tab.label),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
        ProfileDivider(modifier = Modifier.align(Alignment.BottomStart))
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(1f / tabs.size)
                .graphicsLayer { translationX = position() * size.width }
                .padding(horizontal = 12.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface),
        )
    }
}

/** "Joined November 2026" with a calendar icon, small and muted like the web profile. */
@Composable
fun JoinedLabel(joined: Date, modifier: Modifier = Modifier) {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    val month = remember(joined, locale) {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMMyyyy")
        SimpleDateFormat(pattern, locale).format(joined)
    }
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.DateRange,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(R.string.joined, month),
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}

/** "1,234 followers": bold count in the text colour, label muted, like the web profile. */
@Composable
fun ProfileStat(count: Int, label: String, onClick: (() -> Unit)? = null) {
    val countColor = MaterialTheme.colorScheme.onSurface
    val text = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = countColor)) {
            append(NumberFormat.getIntegerInstance().format(count))
        }
        append(" ")
        append(label)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (onClick == null) {
            Modifier
        } else {
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClick = onClick)
        },
    )
}

/** 3:1 banner; without an image it shows the web's muted top-left to bottom-right gradient. */
@Composable
fun ProfileBanner(modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = modifier
            .aspectRatio(3f)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(muted, muted.copy(alpha = 0.4f)))),
    )
}

/** Shown until the user uploads a profile picture. Same 30% rounded square as the web avatar. */
@Composable
fun DefaultAvatar(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(30))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Person,
            contentDescription = stringResource(R.string.avatar),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxSize(0.6f),
        )
    }
}

@Composable
fun PlaceholderScreen(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier,
    )
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Surface() {
        Text(
            text = "Hi, my name is $name!",
            modifier = modifier.padding(24.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    YsocialTheme {
        MainScreen()
    }
}

@Preview(showBackground = true)
@Composable
fun ProfileScreenPreview() {
    YsocialTheme {
        ProfileScreen(
            displayName = "whz",
            handle = "whz",
            pronouns = "they/them",
            bio = "Hi, my name is whz!",
            followerCount = 1234,
            followingCount = 56,
            postCount = 1,
        )
    }
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    YsocialTheme {
        Greeting("Android")
    }
}

/** Divider under the profile tabs and between posts; fainter than the Material default. */
@Composable
fun ProfileDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}
