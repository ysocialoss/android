package cc.ysocial.android.post

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.unit.times
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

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

/** Deeper replies than this get a "continue" link instead of more indentation. */
private const val MAX_DEPTH = 5

/**
 * One post with its conversation, like the web post page: earlier posts in the thread joined by
 * the thread line, the post itself larger with its full date, then every reply nested under the
 * one it answers. Tapping a post opens its own view (on top of this one).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostScreen(
    postId: String,
    api: PostsApi,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opened from a reply button: focus the composer. */
    focusReply: Boolean = false,
) {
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
        }
    }

    LaunchedEffect(postId) { load() }
    // What the composer replies to: the post, unless a reply's button picked that reply.
    var replyTargetId by rememberSaveable(postId) { mutableStateOf<String?>(null) }
    val composerFocus = remember { FocusRequester() }
    var focusPending by rememberSaveable(postId) { mutableStateOf(focusReply) }
    // The reply just sent, to scroll to once the thread shows it.
    var scrollTo by remember(postId) { mutableStateOf<String?>(null) }
    // The viewer's replies go into the thread once posted, in place of their pending copies.
    val interactions = LocalPostInteractions.current
    LaunchedEffect(postId, interactions) {
        interactions?.replies?.collect { reply -> thread = thread?.withReply(reply) }
    }
    BackHandler(onBack = onBack)

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(modifier = Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.back))
                }
                Text(stringResource(R.string.post_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            val loaded = thread
            val failure = error
            when {
                loaded != null -> Column(Modifier.fillMaxSize()) {
                    // Replies still being sent show (dimmed) where they'll end up.
                    val outgoing = interactions?.outgoingReplies.orEmpty()
                    val shown = remember(loaded, outgoing) { outgoing.fold(loaded) { acc, reply -> acc.withReply(reply) } }
                    val target = loaded.replies.firstOrNull { it.first.id == replyTargetId }?.first ?: loaded.post
                    LaunchedEffect(focusPending) {
                        if (focusPending) {
                            composerFocus.requestFocus()
                            focusPending = false
                        }
                    }
                    CompositionLocalProvider(
                        LocalReplyHandler provides { post ->
                            replyTargetId = post.id.takeIf { it != loaded.post.id }
                            focusPending = true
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
                    ThreadList(shown, scrollTo = scrollTo, onScrolled = { scrollTo = null })
                }
                    }
                    ReplyComposer(
                        postId = postId,
                        target = target,
                        isThreadPost = target.id == loaded.post.id,
                        focus = composerFocus,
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

@Composable
private fun ThreadList(thread: LoadedThread, scrollTo: String?, onScrolled: () -> Unit) {
    val listState = rememberLazyListState()
    // Start at the post, not the top of the chain above it.
    LaunchedEffect(thread.post.id) { listState.scrollToItem(thread.ancestors.size) }
    val visibleReplies = thread.replies.filter { it.second <= MAX_DEPTH }
    // After sending, show the new reply once the reloaded thread has it.
    LaunchedEffect(scrollTo, thread) {
        val index = visibleReplies.indexOfFirst { it.first.id == scrollTo }
        if (scrollTo == null || index < 0) return@LaunchedEffect
        // Ancestors, the post, and the "no replies" row come first.
        listState.animateScrollToItem(thread.ancestors.size + 1 + index)
        onScrolled()
    }
    val openPost = LocalOpenPost.current
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        items(thread.ancestors, key = { "up:" + it.id }) { post ->
            PostCard(post = post, connectFromPrev = post !== thread.ancestors.first(), connectToNext = true, showReplyContext = false)
        }
        item(key = "post:" + thread.post.id) {
            FocusedPost(thread.post, connectFromPrev = thread.ancestors.isNotEmpty())
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (thread.replies.isEmpty()) {
            item(key = "none") {
                Text(
                    stringResource(R.string.post_no_replies),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
        }
        items(visibleReplies, key = { "reply:" + it.first.id }) { (reply, depth) ->
            val beyond = depth == MAX_DEPTH && thread.replies.any { it.first.parentId == reply.id }
            Column {
                if (depth == 1 && reply !== thread.replies.first().first) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
                Box(modifier = Modifier.padding(start = (depth - 1) * 20.dp).nestingGuides(depth)) {
                    PostCard(post = reply, showReplyContext = false)
                }
                if (beyond && openPost != null) {
                    Text(
                        stringResource(R.string.post_continue_thread),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(start = depth * 20.dp + 16.dp, bottom = 8.dp)
                            .clickable { openPost(reply.id) },
                    )
                }
            }
        }
        if (thread.truncated) {
            item(key = "truncated") {
                Text(
                    stringResource(R.string.post_thread_truncated),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }
}

/** Thin lines left of a nested reply, one per level, like an indented thread. */
@Composable
private fun Modifier.nestingGuides(depth: Int): Modifier {
    if (depth <= 1) return this
    val color = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        val step = 20.dp.toPx()
        for (level in 1 until depth) {
            val x = -step * level + step / 2
            drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
        }
    }
}

/** The post the view is about: larger text and its full date. */
@Composable
private fun FocusedPost(post: Post, connectFromPrev: Boolean) {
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
        val openProfile = LocalOpenProfile.current
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = if (openProfile != null) Modifier.clickable { openProfile(post.author.handle) } else Modifier,
        ) {
            UserAvatar(post.author.avatarUrl, Modifier.size(44.dp))
            Column {
                Text(
                    post.author.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("@" + post.author.handle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
 * Writes a reply at the bottom of the post view. Signed out, it offers sign-in instead. The text
 * is kept per post view while it's open, and cleared once the reply is posted.
 */
@Composable
private fun ReplyComposer(
    postId: String,
    target: Post,
    isThreadPost: Boolean,
    focus: FocusRequester,
    onResetTarget: () -> Unit,
    /** Called with the pending reply's id as it's sent. */
    onSend: (String) -> Unit,
) {
    val interactions = LocalPostInteractions.current ?: return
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
        var text by rememberSaveable(postId) { mutableStateOf("") }
        val trimmed = text.trim()
        val length = trimmed.codePointCount(0, trimmed.length)
        val error = interactions.replyError
        // A failed reply's text comes back here, unless this composer is gone by then (a toast then).
        val alive = remember { booleanArrayOf(true) }
        DisposableEffect(postId) {
            onDispose {
                alive[0] = false
                interactions.clearReplyError()
            }
        }
        Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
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
            Row(verticalAlignment = Alignment.Bottom) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        if (error != null) interactions.clearReplyError()
                    },
                    placeholder = { Text(stringResource(R.string.reply_to, target.author.handle)) },
                    isError = length > MAX_REPLY_LENGTH || error != null,
                    supportingText = when {
                        error != null -> ({ Text(interactionErrorMessage(error)) })
                        length > MAX_REPLY_LENGTH - 200 -> ({ Text("$length / $MAX_REPLY_LENGTH") })
                        else -> null
                    },
                    maxLines = 6,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = {
                            // Shows in the thread at once; the text comes back if it fails.
                            val pendingId = interactions.sendReply(target, text) { failed ->
                                if (alive[0] && text.isBlank()) text = failed
                                alive[0]
                            }
                            if (pendingId != null) {
                                text = ""
                                onSend(pendingId)
                            }
                        },
                        enabled = length in 1..MAX_REPLY_LENGTH,
                    ) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_send_horizontal), stringResource(R.string.reply))
                    }
                }
            }
        }
    }
}
