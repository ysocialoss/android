package cc.ysocial.android.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.share.LocalShare
import cc.ysocial.android.share.ShareTarget
import cc.ysocial.android.navigation.LocalFloatingNavPadding
import cc.ysocial.android.post.PostCard
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.theme.YsocialTheme
import cc.ysocial.shared.contract.BannerCrop
import com.composables.icons.lucide.R as LucideR
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import androidx.compose.ui.semantics.contentDescription
import cc.ysocial.android.ui.components.PaintedName
import cc.ysocial.shared.contract.Paint
import cc.ysocial.shared.contract.EveStar
import androidx.compose.foundation.clickable
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.post.ImageViewer
import cc.ysocial.android.presence.OwnStatusChip
import cc.ysocial.android.presence.StatusBadge
import cc.ysocial.shared.contract.Profile
import cc.ysocial.shared.network.MediaUrl
import androidx.compose.runtime.mutableStateOf
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.advent.LocalAdvent
import cc.ysocial.android.advent.BannerFrame
import cc.ysocial.android.advent.BannerFrameMargin
import cc.ysocial.android.advent.BannerFrameTop
import cc.ysocial.android.advent.ProfileSnow
import cc.ysocial.shared.contract.AdventDay

@Composable
fun ProfileScreen(
    modifier: Modifier = Modifier,
    displayName: String = "whz",
    paint: Paint? = null,
    eveStar: EveStar? = null,
    handle: String = "whz",
    avatarUrl: String? = null,
    bannerUrl: String? = null,
    bannerCrop: BannerCrop? = null,
    pronouns: String = "",
    bio: String = "Hi, my name is whz!",
    /** `null` while unknown: the label is left out. */
    joined: Date? = GregorianCalendar(2026, Calendar.NOVEMBER, 1).time,
    feed: ProfileFeed = SampleProfileFeed,
    /** The counts are `null` while unknown: the row is left out rather than showing zeros. */
    followerCount: Int? = 0,
    followingCount: Int? = 0,
    postCount: Int? = feed.posts.size,
    onFollowersClick: () -> Unit = {},
    onFollowingClick: () -> Unit = {},
    onEditProfileClick: () -> Unit = {},
    onChangelogClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onSavedPostsClick: () -> Unit = {},
    /** The tabs are still loading; the header shows what's already known. */
    loading: Boolean = false,
    /** Why the tabs couldn't be loaded, shown with a retry button instead of them. */
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    /**
     * Someone else's profile: a back button replaces the account's own edit, changelog and settings
     * buttons.
     */
    onBack: (() -> Unit)? = null,
    /** Next to the share button on someone else's profile, e.g. a menu. */
    topAction: (@Composable () -> Unit)? = null,
    /** They follow the viewer: "Follows you" next to the handle. */
    followsYou: Boolean = false,
    /** Shown across from the avatar, under the banner, e.g. the follow button. */
    headerAction: (@Composable () -> Unit)? = null,
    /** Shown instead of the tabs' contents, e.g. when the account is blocked or banned. */
    notice: String? = null,
    /** Badges, linked accounts and why they're banned come from here, once it's loaded. */
    details: Profile? = null,
    /** Their Twitch login, while they're live there. */
    liveOnTwitch: String? = null,
    /** Loads more of a tab when it's scrolled to the end; null when everything is already here. */
    paging: ProfilePaging? = null,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val tab = ProfileTab.entries[selected]
    val position by animateFloatAsState(selected.toFloat(), TabSlide, label = "tab")
    val list = rememberLazyListState()
    val shownFeed = LocalPostMenu.current?.current(feed) ?: feed
    val banned = details?.takeIf { it.bannedAt != null }
    val showTab = !loading && errorMessage == null && notice == null && banned == null
    var pictureOpen by rememberSaveable { mutableStateOf(false) }
    val picture = MediaUrl.resolve(BuildConfig.API_URL, avatarUrl)
    if (pictureOpen && picture != null) ImageViewer(listOf(picture), 0) { pictureOpen = false }
    LaunchedEffect(list, tab, paging, showTab) {
        if (paging == null || !showTab) return@LaunchedEffect
        snapshotFlow {
            val info = list.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 5
        }
            .distinctUntilChanged()
            .filter { it && paging.failed != tab }
            .collect { paging.load(tab) }
    }
    val swipe = with(LocalDensity.current) { 56.dp.toPx() }
    LazyColumn(
        state = list,
        modifier = modifier
            .fillMaxSize()
            // Swiping sideways changes the tab, as the pager did; posts that scroll sideways get the swipe first.
            .pointerInput(Unit) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = {
                        if (dragged < -swipe && selected < ProfileTab.entries.lastIndex) selected++
                        else if (dragged > swipe && selected > 0) selected--
                    },
                ) { _, amount -> dragged += amount }
            },
        contentPadding = PaddingValues(bottom = LocalFloatingNavPadding.current),
    ) {
        item(key = "header") {
            val share = LocalShare.current
            val shareButton: @Composable () -> Unit = {
                if (share != null) {
                    IconButton(onClick = { share(ShareTarget.profile(handle)) }) {
                        Icon(
                            painter = painterResource(LucideR.drawable.lucide_ic_send_horizontal),
                            contentDescription = stringResource(R.string.share),
                        )
                    }
                }
            }
            val cosmetics = LocalAdvent.current?.cosmetics(details?.id, details?.cosmetics.orEmpty()) ?: details?.cosmetics.orEmpty()
            Box {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                if (onBack != null) {
                    // Lines the arrow's edge up with the banner's 16dp margin, like the actions below.
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        IconButton(onClick = onBack) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_arrow_left),
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                        Row {
                            shareButton()
                            topAction?.invoke()
                        }
                    }
                } else {
                    // IconButton insets its 24dp icon by 12dp; 4dp more puts the icon edge on the
                    // banner's 16dp margin.
                    Row(modifier = Modifier.align(Alignment.End).padding(end = 4.dp)) {
                        shareButton()
                        IconButton(onClick = onEditProfileClick) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_pen),
                                contentDescription = stringResource(R.string.edit_profile),
                            )
                        }
                        IconButton(onClick = onSavedPostsClick) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_bookmark),
                                contentDescription = stringResource(R.string.saved_posts),
                            )
                        }
                        IconButton(onClick = onChangelogClick) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_megaphone),
                                contentDescription = stringResource(R.string.changelog),
                            )
                        }
                        IconButton(onClick = onSettingsClick) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_settings),
                                contentDescription = stringResource(R.string.settings),
                            )
                        }
                    }
                }
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    // Same proportions as the web profile: 3:1 banner, 64dp avatar hanging 32dp below it
                    // with a 4dp ring in the page colour, and 48dp between the banner and the name.
                    val framed = cosmetics.any { it.day == AdventDay.FRAME }
                    Box(
                        modifier = Modifier
                            .padding(bottom = 48.dp)
                            .then(if (framed) Modifier.padding(horizontal = BannerFrameMargin).padding(top = BannerFrameTop) else Modifier),
                    ) {
                        ProfileBanner(modifier = Modifier.fillMaxWidth(), url = bannerUrl, crop = bannerCrop)
                        if (framed) BannerFrame(Modifier.fillMaxWidth())
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .offset(x = 12.dp, y = 36.dp)
                                .size(72.dp)
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(30))
                                .padding(4.dp),
                        ) {
                            UserAvatar(
                                url = avatarUrl,
                                hat = true,
                                modifier = Modifier.fillMaxSize().then(
                                    if (picture == null) Modifier
                                    else Modifier.clickable(onClickLabel = stringResource(R.string.profile_picture_open)) { pictureOpen = true },
                                ),
                            )
                        }
                        if (details != null && onBack != null) {
                            Box(Modifier.align(Alignment.BottomStart).offset(x = 16.dp, y = 32.dp).size(64.dp)) {
                                StatusBadge(details.id, 64.dp)
                            }
                        }
                        if (headerAction != null) {
                            // In the 48dp gap under the banner, across from the avatar.
                            Box(modifier = Modifier.align(Alignment.BottomEnd).offset(y = 44.dp)) {
                                headerAction()
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        PaintedName(
                            name = displayName,
                            paint = paint?.definition,
                            star = LocalAdvent.current?.star(details?.id, eveStar) ?: eveStar.takeIf { LocalAdvent.current == null },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (liveOnTwitch != null) LiveOnTwitch(liveOnTwitch)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "@$handle",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (followsYou) {
                            Text(
                                text = stringResource(R.string.follows_you),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (pronouns.isNotBlank()) {
                        Text(
                            text = pronouns,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val badges = if (details != null) shownBadges(details, cosmetics) else emptyList()
                    if (onBack == null || badges.isNotEmpty()) {
                        Row(
                            modifier = Modifier.padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onBack == null) OwnStatusChip()
                            BadgeTray(badges)
                        }
                    }
                    if (followerCount != null && followingCount != null && postCount != null) {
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
                    }
                    if (bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = bio, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (details != null) ProfileLinks(details, Modifier.padding(top = 12.dp))
                    if (joined != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        JoinedLabel(joined = joined)
                    }
                }
            }
            if (cosmetics.any { it.day == AdventDay.SNOW }) ProfileSnow()
            }
        }
        item(key = "tabs") {
            ProfileTabs(
                labels = ProfileTab.entries.map { stringResource(it.label) },
                selected = selected,
                position = { position },
                onSelect = { selected = it },
            )
        }
        when {
            loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            errorMessage != null -> item(key = "error") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
                }
            }
            banned != null -> item(key = "banned") {
                BanDetails(banned, LocalOpenProfile.current, Modifier.padding(16.dp))
            }
            notice != null -> item(key = "notice") {
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            else -> profileTab(tab, shownFeed, paging)
        }
    }
}

/**
 * [tab]'s posts as the list's own items, so only those on screen are laid out and the list ends
 * where the tab does; then the next page loading, or why it couldn't.
 */
private fun LazyListScope.profileTab(tab: ProfileTab, feed: ProfileFeed, paging: ProfilePaging?) {
    when (tab) {
        ProfileTab.Posts -> items(feed.posts, key = { "post-${it.id}" }) { post ->
            Column {
                PostCard(post = post, onProfile = true)
                ProfileDivider()
            }
        }
        // Like the web, a reply is shown under the post it answers, joined by a thread line.
        ProfileTab.Replies -> items(feed.replies, key = { "reply-${it.reply.id}" }) { thread ->
            Column {
                thread.parent?.let { PostCard(post = it, connectToNext = true) }
                PostCard(post = thread.reply, connectFromPrev = thread.parent != null, showReplyContext = thread.parent == null)
                ProfileDivider()
            }
        }
        ProfileTab.Reposts -> items(feed.reposts, key = { "repost-${it.post.id}" }) { repost ->
            Column {
                PostCard(post = repost.post, repostedBy = repost.by)
                ProfileDivider()
            }
        }
    }
    val more = paging?.hasMore(tab) == true
    when {
        paging?.loading == tab -> item(key = "more-$tab") {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp))
            }
        }
        more && paging.failed == tab -> item(key = "more-failed-$tab") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.profile_more_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                OutlinedButton(onClick = { paging.load(tab) }) { Text(stringResource(R.string.try_again)) }
            }
        }
    }
    val empty = when (tab) {
        ProfileTab.Posts -> feed.posts.isEmpty()
        ProfileTab.Replies -> feed.replies.isEmpty()
        ProfileTab.Reposts -> feed.reposts.isEmpty()
    }
    if (empty && !more) {
        item(key = "empty-$tab") {
            Text(
                text = stringResource(tab.empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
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
