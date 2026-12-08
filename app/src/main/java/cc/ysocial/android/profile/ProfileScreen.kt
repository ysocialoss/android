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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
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
import cc.ysocial.android.navigation.LocalFloatingNavPadding
import cc.ysocial.android.post.PostCard
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.theme.YsocialTheme
import com.composables.icons.lucide.R as LucideR
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    modifier: Modifier = Modifier,
    displayName: String = "whz",
    handle: String = "whz",
    avatarUrl: String? = null,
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
    /** The tabs are still loading; the header shows what's already known. */
    loading: Boolean = false,
    /** Why the tabs couldn't be loaded, shown with a retry button instead of them. */
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
) {
    val tabPager = rememberPagerState(pageCount = { ProfileTab.entries.size })
    val scope = rememberCoroutineScope()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalFloatingNavPadding.current),
    ) {
        item(key = "header") {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                // IconButton insets its 24dp icon by 12dp; 4dp more puts the icon edge on the
                // banner's 16dp margin.
                Row(modifier = Modifier.align(Alignment.End).padding(end = 4.dp)) {
                    IconButton(onClick = onEditProfileClick) {
                        Icon(
                            painter = painterResource(LucideR.drawable.lucide_ic_pen),
                            contentDescription = stringResource(R.string.edit_profile),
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
                            UserAvatar(url = avatarUrl, modifier = Modifier.fillMaxSize())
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
                    if (joined != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        JoinedLabel(joined = joined)
                    }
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
                when {
                    loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    errorMessage != null -> Column(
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
                    else -> ProfileTabPage(tab = ProfileTab.entries[page], feed = feed)
                }
            }
        }
    }
}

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
                    thread.parent?.let { PostCard(post = it, connectToNext = true) }
                    PostCard(post = thread.reply, connectFromPrev = thread.parent != null)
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
