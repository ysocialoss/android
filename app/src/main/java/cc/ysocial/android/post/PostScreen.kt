package cc.ysocial.android.post

import cc.ysocial.android.post.composer.PostComposers
import cc.ysocial.android.post.composer.PostComposerDialog
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.post.menu.PostMenuButton
import cc.ysocial.android.relations.AuthorMenu
import cc.ysocial.android.relations.rememberAuthorTap
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import cc.ysocial.android.feed.TrackDetail
import cc.ysocial.android.feed.LocalFeedPlace
import cc.ysocial.android.ui.components.PaintedName
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** What the post view shows: the chain above the post, the post, and its replies as a tree. */
private data class LoadedThread(
    val ancestors: List<Post>,
    val post: Post,
    /** Replies in reading order, each with its depth below the post (1 = direct reply). */
    val replies: List<Pair<Post, Int>>,
    val truncated: Boolean,
)

/**
 * The thread with [reply] added after the last reply under its parent (siblings are oldest first),
 * one level deeper. Unchanged if it's already there or its parent isn't in the thread.
 */
private fun LoadedThread.withReply(reply: Post): LoadedThread {
    if (replies.any { it.first.id == reply.id }) return this
    if (reply.parentId == post.id) return copy(replies = replies + (reply to 1))
    val parent = replies.indexOfFirst { it.first.id == reply.parentId }
    if (parent < 0) return this
    val depth = replies[parent].second
    var end = parent + 1
    while (end < replies.size && replies[end].second > depth) end++
    return copy(replies = replies.take(end) + (reply to depth + 1) + replies.drop(end))
}

private const val LIVE_DEBOUNCE_MS = 400L

/** The thread without the [deleted] replies, those by [blocked] people, and everything below them. */
private fun LoadedThread.without(deleted: Set<String>, blocked: Set<String>): LoadedThread {
    if (deleted.isEmpty() && blocked.isEmpty()) return this
    val gone = deleted.toHashSet()
    // Parents come before their replies.
    return copy(
        ancestors = ancestors.filterNot { it.author.id in blocked },
        replies = replies.filterNot { (reply, _) ->
            (reply.id in gone || reply.parentId in gone || reply.author.id in blocked).also { if (it) gone += reply.id }
        },
    )
}

/**
 * One post with its conversation, like the web post page: earlier posts in the thread joined by
 * the thread line, the post itself larger with its full date, then every reply nested under the
 * one it answers ([ThreadList]). Tapping a post opens its own view (on top of this one).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostScreen(
    postId: String,
    api: PostsApi,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opened from a reply button: open the composer. */
    focusReply: Boolean = false,
    /** Where replies are written; without it (previews) the reply bar does nothing. */
    composers: PostComposers? = null,
    /** The viewer's avatar, for the composer. */
    avatarUrl: String? = null,
) {
    TrackDetail(postId, active = LocalFeedPlace.current?.active == true)
    val scope = rememberCoroutineScope()
    var thread by remember(postId) { mutableStateOf<LoadedThread?>(null) }
    var error by remember(postId) { mutableStateOf<ApiError?>(null) }
    var refreshing by remember(postId) { mutableStateOf(false) }

    suspend fun load() {
        try {
            val loaded = api.thread(postId)
            val children = loaded.replies.map { it.toPost() }.groupBy { it.parentId }
            val ordered = mutableListOf<Pair<Post, Int>>()
            fun walk(parentId: String, depth: Int) {
                for (reply in children[parentId].orEmpty()) {
                    ordered += reply to depth
                    walk(reply.id, depth + 1)
                }
            }
            walk(loaded.post.id, 1)
            thread = LoadedThread(loaded.ancestors.map { it.toPost() }, loaded.post.toPost(), ordered, loaded.truncated)
            error = null
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: ApiError) {
            error = failure
            // Deleted while it was being read.
            if (failure.status == 404) thread = null
        }
    }

    LaunchedEffect(postId) { load() }
    // What the composer replies to: the post, unless a reply's button picked that reply.
    var replyTargetId by rememberSaveable(postId) { mutableStateOf<String?>(null) }
    // The reply composer is open; a reply button opens it right away.
    var composing by rememberSaveable(postId) { mutableStateOf(focusReply) }
    // The reply just sent, to scroll to once the thread shows it.
    var scrollTo by remember(postId) { mutableStateOf<String?>(null) }
    // The viewer's replies go into the thread once posted, in place of their pending copies.
    val interactions = LocalPostInteractions.current
    LaunchedEffect(postId, interactions) {
        interactions?.replies?.collect { reply -> thread = thread?.withReply(reply) }
    }
    // Deleting a post takes its replies with it: leave when this one is gone (or its author blocked), else catch up
    // the counts.
    val menu = LocalPostMenu.current
    val deleted = menu?.deleted.orEmpty()
    val removed = menu?.removed.orEmpty()
    val blocked = menu?.relations?.blocked.orEmpty()
    val gone = thread?.let { it.post.id in deleted || it.post.author.id in blocked || it.ancestors.any { above -> above.id in deleted } } == true
    LaunchedEffect(gone) { if (gone) onBack() }
    LaunchedEffect(postId, menu) { menu?.deletions?.collect { load() } }
    // New replies and changed counts, one load for several at once.
    LaunchedEffect(postId, menu) {
        menu?.changes?.collectLatest { ids ->
            val shown = thread ?: return@collectLatest
            if (shown.post.id !in ids && shown.ancestors.none { it.id in ids } && shown.replies.none { it.first.id in ids }) return@collectLatest
            delay(LIVE_DEBOUNCE_MS)
            load()
        }
    }
    BackHandler(onBack = onBack)

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(modifier = Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.back))
                }
                Text(
                    stringResource(R.string.post_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                thread?.let { PostActivityButton(it.post, api, Modifier.padding(end = 4.dp)) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            val loaded = thread
            val failure = error
            when {
                loaded != null -> Column(Modifier.fillMaxSize()) {
                    // Replies still being sent show (dimmed) where they'll end up.
                    val outgoing = interactions?.outgoingReplies.orEmpty()
                    val shown = remember(loaded, outgoing, deleted, removed, blocked) {
                        outgoing.fold(loaded.without(deleted + removed, blocked)) { acc, reply -> acc.withReply(reply) }
                    }
                    val target = shown.replies.firstOrNull { it.first.id == replyTargetId }?.first ?: loaded.post
                    CompositionLocalProvider(
                        LocalReplyHandler provides { post ->
                            replyTargetId = post.id.takeIf { it != loaded.post.id }
                            composing = true
                        },
                    ) {
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = {
                        refreshing = true
                        scope.launch {
                            load()
                            refreshing = false
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    ThreadList(
                        ancestors = shown.ancestors,
                        post = shown.post,
                        replies = remember(shown) { shown.replies.map { it.first } },
                        truncated = shown.truncated,
                        scrollTo = scrollTo,
                        onScrolled = { scrollTo = null },
                    )
                }
                    }
                    ReplyBar(
                        threadId = postId,
                        target = target,
                        isThreadPost = target.id == loaded.post.id,
                        composers = composers,
                        avatarUrl = avatarUrl,
                        composing = composing,
                        onComposingChange = { composing = it },
                        onResetTarget = { replyTargetId = null },
                        onSend = { pendingId ->
                            replyTargetId = null
                            scrollTo = pendingId
                        },
                    )
                }
                failure != null -> Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    val notFound = failure.status == 404
                    Text(
                        text = if (notFound) stringResource(R.string.post_not_found)
                        else stringResource(R.string.post_load_failed, failure.traceCode),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!notFound) {
                        OutlinedButton(onClick = {
                            error = null
                            scope.launch { load() }
                        }) { Text(stringResource(R.string.retry)) }
                    }
                }
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
    }
}

/** The post the view is about: larger text and its full date. */
@Composable
internal fun FocusedPost(post: Post, connectFromPrev: Boolean) {
    // Edited or saved since the thread was loaded.
    @Suppress("NAME_SHADOWING")
    val post = LocalPostMenu.current?.current(post) ?: post
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                if (connectFromPrev) {
                    val x = (16.dp + AvatarSize / 2).toPx()
                    drawLine(lineColor, Offset(x, 0f), Offset(x, 8.dp.toPx()), 2.dp.toPx())
                }
            }
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp - ActionPadding),
    ) {
        val authorTap = rememberAuthorTap(post.author)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val toProfile = if (authorTap != null) Modifier.clickable(onClick = authorTap::tap) else Modifier
            Box {
                UserAvatar(post.author.avatarUrl, Modifier.size(44.dp).then(toProfile), userId = post.author.id)
                if (authorTap != null) AuthorMenu(authorTap)
            }
            Column(Modifier.weight(1f).then(toProfile)) {
                PaintedName(
                    post.author.displayName,
                    post.author.paint?.definition,
                    star = post.author.eveStar,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text("@" + post.author.handle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PostMenuButton(post)
        }
        PostBody(post = post, textStyle = FocusedPostTextStyle, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(post.createdAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (post.editedAt != null && !post.pending) EditedButton(post.id, Modifier.padding(start = 4.dp))
        }
        PostActions(post = post, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * The bar at the bottom of the post view that starts a reply: it shows who the reply is to (and
 * the start of a reply in progress), and opens the full composer, with images, GIFs, songs, voice
 * messages and polls. Signed out, it offers sign-in instead. A reply in progress is kept per post
 * replied to until it's sent or the thread is closed.
 */
@Composable
private fun ReplyBar(
    threadId: String,
    target: Post,
    isThreadPost: Boolean,
    composers: PostComposers?,
    avatarUrl: String?,
    composing: Boolean,
    onComposingChange: (Boolean) -> Unit,
    onResetTarget: () -> Unit,
    /** Called with the pending reply's id as it's sent. */
    onSend: (String) -> Unit,
) {
    val interactions = LocalPostInteractions.current ?: return
    // A failed reply comes back into its composer, unless this view is gone by then (a toast then).
    val alive = remember { booleanArrayOf(true) }
    DisposableEffect(threadId) {
        onDispose {
            alive[0] = false
            interactions.clearReplyError()
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        if (!interactions.canReply) {
            OutlinedButton(
                onClick = interactions::promptForAccess,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(stringResource(if (interactions.signedOut) R.string.sign_in_to_reply else R.string.awaiting_approval))
            }
            return@Surface
        }
        val error = interactions.replyError
        val draft = composers?.replyInProgress(threadId, target.id)?.text?.text?.trim().orEmpty()
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (!isThreadPost) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.replying_to, target.author.handle),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    IconButton(onClick = onResetTarget, modifier = Modifier.size(32.dp)) {
                        Icon(
                            painterResource(LucideR.drawable.lucide_ic_x),
                            stringResource(R.string.reply_to_post_instead),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            // Looks like a text field; tapping it opens the composer.
            Surface(
                onClick = {
                    interactions.clearReplyError()
                    onComposingChange(true)
                },
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp)) {
                    Text(
                        draft.ifEmpty { stringResource(R.string.reply_to, target.author.handle) },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (draft.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                    )
                    // Hints that a reply can carry more than text.
                    Icon(
                        painterResource(LucideR.drawable.lucide_ic_image),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp).size(20.dp),
                    )
                }
            }
            if (error != null) {
                Text(
                    interactionErrorMessage(error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                )
            }
        }
    }
    if (composing && composers != null) {
        val controller = composers.reply(threadId, target)
        PostComposerDialog(
            controller = controller,
            avatarUrl = avatarUrl,
            postError = interactions.replyError,
            onClearPostError = interactions::clearReplyError,
            // What's written stays in the controller, shown in the bar, until it's sent.
            onDismiss = { onComposingChange(false) },
            onPublish = { outgoing ->
                val pendingId = interactions.sendReply(target, outgoing) { failed ->
                    alive[0] && controller.restore(failed)
                }
                if (pendingId != null) {
                    onComposingChange(false)
                    onSend(pendingId)
                } else {
                    controller.restore(outgoing)
                }
            },
        )
    }
}
