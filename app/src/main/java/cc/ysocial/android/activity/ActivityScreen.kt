package cc.ysocial.android.activity

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import cc.ysocial.android.dm.Notice
import cc.ysocial.android.navigation.LocalFloatingNavPadding
import cc.ysocial.android.post.EmbedSkeleton
import cc.ysocial.android.post.LinkedPost
import cc.ysocial.android.post.LocalOpenPost
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.LocalPostMedia
import cc.ysocial.android.post.PostEmbedCard
import cc.ysocial.android.post.interactionErrorMessage
import cc.ysocial.android.post.timeAgo
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.contract.NotificationKind
import cc.ysocial.shared.contract.SocialNotification
import cc.ysocial.shared.network.ApiError
import cc.ysocial.shared.share.ShareLinks
import com.composables.icons.lucide.R as LucideR
import java.util.Calendar
import kotlinx.coroutines.flow.distinctUntilChanged
import cc.ysocial.android.ui.components.paintedSpan

/**
 * The Activity tab, like the web's: what's new under Priority, then today's and older
 * notifications. They're marked as read once they're on the screen while the tab is [active], i.e.
 * the selected one with nothing on top of it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    controller: NotificationsController,
    signedIn: Boolean,
    active: Boolean,
    canMarkRead: Boolean,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.activity_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (signedIn && canMarkRead && controller.items.isNotEmpty()) {
                TextButton(
                    onClick = controller::markAllRead,
                    enabled = controller.unreadCount > 0 && !controller.markingAll,
                ) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_check_check), null, Modifier.size(16.dp))
                    Text(stringResource(R.string.activity_mark_all_read), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        if (!signedIn) {
            Notice(icon = LucideR.drawable.lucide_ic_bell, body = stringResource(R.string.activity_signed_out)) {
                Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sign_in)) }
            }
            return@Column
        }
        controller.actionError?.let { ErrorText(it, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) }
        val list = rememberLazyListState()
        if (active) MarkVisibleAsRead(controller, list)
        PullToRefreshBox(
            isRefreshing = controller.refreshing,
            onRefresh = { controller.refresh(pulled = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            NotificationList(controller, list)
        }
    }
}

/** Marks rows as read once at least half of them shows, like the web. */
@Composable
private fun MarkVisibleAsRead(controller: NotificationsController, list: LazyListState) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(controller, list, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshotFlow {
                val layout = list.layoutInfo
                // The end of the viewport is behind the navigation bar.
                val end = layout.viewportEndOffset - layout.afterContentPadding
                val unread = controller.items.filter { it.readAt == null }.mapTo(HashSet()) { it.id }
                layout.visibleItemsInfo.filter { row ->
                    val shown = minOf(row.offset + row.size, end) - maxOf(row.offset, layout.viewportStartOffset)
                    row.key in unread && shown * 2 >= row.size
                }.map { it.key as String }
            }.distinctUntilChanged().collect { if (it.isNotEmpty()) controller.markSeen(it) }
        }
    }
}

private enum class Section(@StringRes val title: Int) {
    Priority(R.string.activity_priority),
    Today(R.string.activity_today),
    Older(R.string.activity_older),
}

@Composable
private fun NotificationList(controller: NotificationsController, list: LazyListState) {
    val today = startOfToday()
    val priority = controller.priority
    val sections = remember(controller.items, priority, today) {
        controller.items.groupBy {
            when {
                it.id in priority -> Section.Priority
                it.createdAtMillis >= today -> Section.Today
                else -> Section.Older
            }
        }
    }
    val nearEnd by remember(list) {
        derivedStateOf {
            val info = list.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, controller.canLoadMore, controller.items.size) {
        if (nearEnd && controller.canLoadMore && controller.loadMoreError == null) controller.loadMore()
    }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalFloatingNavPadding.current),
    ) {
        controller.error?.let { error ->
            item(key = "error") { ErrorWithRetry(error) { controller.refresh() } }
        }
        Section.entries.forEach { section ->
            val items = sections[section] ?: return@forEach
            item(key = "section:$section", contentType = "section") {
                Text(
                    stringResource(section.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
                )
            }
            items(items, key = { it.id }, contentType = { "notification" }) { item ->
                NotificationRow(item, hideContent = controller.hideContent, onOpen = { controller.markSeen(listOf(item.id)) })
                ProfileDivider()
            }
        }
        val loadMoreError = controller.loadMoreError
        when {
            controller.items.isEmpty() && controller.error != null -> Unit
            controller.items.isEmpty() && controller.loading -> item(key = "loading") { Loading() }
            controller.items.isEmpty() -> item(key = "empty") { NoNotifications() }
            loadMoreError != null -> item(key = "more-error") { ErrorWithRetry(loadMoreError, controller::loadMore) }
            controller.loadingMore -> item(key = "more") { Loading() }
        }
    }
}

@Composable
private fun NotificationRow(item: SocialNotification, hideContent: Boolean, onOpen: () -> Unit) {
    val openPost = LocalOpenPost.current
    val openProfile = LocalOpenProfile.current
    val postId = item.postId
    val name = item.actor.displayName.ifBlank { item.actor.handle }
    val unread = stringResource(R.string.activity_unread)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                onOpen()
                if (postId != null) openPost?.invoke(postId) else openProfile?.invoke(item.actor.handle)
            }
            .semantics { if (item.readAt == null) stateDescription = unread }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val viewProfile = stringResource(R.string.activity_view_profile, item.actor.handle)
        Box(
            Modifier
                .clickable(onClickLabel = viewProfile) {
                    onOpen()
                    openProfile?.invoke(item.actor.handle)
                }
                .semantics { contentDescription = viewProfile },
        ) {
            UserAvatar(item.actor.avatarUrl, Modifier.size(40.dp))
            KindBadge(item.kind, Modifier.align(Alignment.BottomEnd).offset(x = 5.dp, y = 5.dp))
        }
        Column(Modifier.weight(1f)) {
            val action = stringResource(item.kind.text(item.onReply))
            val nameStyle = paintedSpan(item.actor.paint?.definition, name, MaterialTheme.typography.bodyMedium, FontWeight.SemiBold)
            Text(
                buildAnnotatedString {
                    withStyle(nameStyle) { append(name) }
                    append(' ')
                    append(action)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (postId != null && !hideContent) PostPreview(postId)
            Text(
                timeAgo(item.createdAtMillis),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** The post it's about, as the same card a link to it gets. */
@Composable
private fun PostPreview(postId: String) {
    val media = LocalPostMedia.current ?: return
    LaunchedEffect(postId) { media.loadLinkedPost(postId) }
    when (val linked = media.linkedPost(postId)) {
        null -> EmbedSkeleton(website = false)
        else -> PostEmbedCard(ShareLinks.post(BuildConfig.API_URL, postId), (linked as? LinkedPost.Found)?.post)
    }
}

/** What happened, as a small coloured icon on the avatar. */
@Composable
private fun KindBadge(kind: NotificationKind, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val colors = kind.colors
    val dark = background.luminance() < 0.5f
    Box(
        modifier
            .background(background, CircleShape)
            .padding(2.dp)
            .background(if (dark) colors.darkSurface else colors.lightSurface, CircleShape)
            .size(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(kind.icon), null, Modifier.size(12.dp), tint = if (dark) colors.darkIcon else colors.lightIcon)
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun ErrorText(error: ApiError, modifier: Modifier = Modifier) {
    Text(
        interactionErrorMessage(error),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
private fun ErrorWithRetry(error: ApiError, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ErrorText(error)
        OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
    }
}

@Composable
private fun NoNotifications() {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(LucideR.drawable.lucide_ic_bell),
            contentDescription = null,
            tint = muted,
            modifier = Modifier
                .padding(bottom = 4.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                .padding(16.dp)
                .size(24.dp),
        )
        Text(stringResource(R.string.activity_empty), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text(
            stringResource(R.string.activity_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 256.dp),
        )
    }
}

private fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

@StringRes
private fun NotificationKind.text(onReply: Boolean): Int = when (this) {
    NotificationKind.Like -> if (onReply) R.string.activity_liked_reply else R.string.activity_liked_post
    NotificationKind.Repost -> if (onReply) R.string.activity_reposted_reply else R.string.activity_reposted_post
    NotificationKind.FriendsRepost -> if (onReply) R.string.activity_friends_reposted_reply else R.string.activity_friends_reposted_post
    NotificationKind.Quote -> R.string.activity_quoted
    NotificationKind.Reply -> R.string.activity_replied
    NotificationKind.Mention -> R.string.activity_mentioned
    NotificationKind.Follow -> R.string.activity_followed
    NotificationKind.Friend -> R.string.activity_friend
    NotificationKind.VoiceChatInvite -> R.string.activity_voice_chat
}

private val NotificationKind.icon: Int
    get() = when (this) {
        NotificationKind.Like -> LucideR.drawable.lucide_ic_heart
        NotificationKind.Repost, NotificationKind.FriendsRepost -> LucideR.drawable.lucide_ic_repeat_2
        NotificationKind.Quote -> LucideR.drawable.lucide_ic_quote
        NotificationKind.Reply, NotificationKind.Mention -> LucideR.drawable.lucide_ic_message_circle
        NotificationKind.Follow, NotificationKind.Friend -> LucideR.drawable.lucide_ic_user_plus
        NotificationKind.VoiceChatInvite -> LucideR.drawable.lucide_ic_mic
    }

/** The web's badge colours: Tailwind 100 behind 600 in light, 950 behind 400 in dark. */
private class KindColors(val lightSurface: Color, val lightIcon: Color, val darkSurface: Color, val darkIcon: Color)

private val Rose = KindColors(Color(0xFFFFE4E6), Color(0xFFEC003F), Color(0xFF4D0218), Color(0xFFFF637E))
private val Emerald = KindColors(Color(0xFFD0FAE5), Color(0xFF009966), Color(0xFF002C22), Color(0xFF00D492))
private val Amber = KindColors(Color(0xFFFEF3C6), Color(0xFFE17100), Color(0xFF461901), Color(0xFFFFB900))
private val Sky = KindColors(Color(0xFFDFF2FE), Color(0xFF0084D1), Color(0xFF052F4A), Color(0xFF00BCFF))
private val Violet = KindColors(Color(0xFFEDE9FE), Color(0xFF7F22FE), Color(0xFF2F0D68), Color(0xFFA684FF))
private val Green = KindColors(Color(0xFFDCFCE7), Color(0xFF00A63E), Color(0xFF032E15), Color(0xFF05DF72))

private val NotificationKind.colors: KindColors
    get() = when (this) {
        NotificationKind.Like -> Rose
        NotificationKind.Repost, NotificationKind.FriendsRepost -> Emerald
        NotificationKind.Quote -> Amber
        NotificationKind.Reply, NotificationKind.Mention -> Sky
        NotificationKind.Follow, NotificationKind.Friend -> Violet
        NotificationKind.VoiceChatInvite -> Green
    }
