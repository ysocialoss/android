package cc.ysocial.android.post

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import cc.ysocial.android.post.composer.OutgoingPost
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.contract.PostPoll
import cc.ysocial.shared.network.ApiError
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/** What the action row shows for a post: the viewer's like/repost and the counts. */
data class PostState(
    val liked: Boolean,
    val likes: Int,
    val reposted: Boolean,
    val reposts: Int,
    val replies: Int,
)

private val Post.loadedState get() = PostState(liked, likes, reposted, reposts, replies)

/**
 * Likes, reposts, poll votes and replies, sent to the API. Taps show at once and are corrected to the
 * server's counts when it answers, or undone if it fails. The state is kept per post id, so a
 * post shows the same in the feed and on the profile, until that post is loaded again with
 * different data (the fresh data wins then).
 *
 * Signed out, an action opens [signInPrompt] instead; signed in but still waiting for approval,
 * it opens [approvalPrompt].
 */
class PostInteractions(
    private val api: PostsApi,
    private val scope: CoroutineScope,
    private val signedIn: () -> Boolean,
    /** Off the waitlist. Only asked when [signedIn]. */
    private val approved: () -> Boolean = { true },
    /** Who's signed in, as their own pending posts show them. */
    private val viewer: () -> PostAuthor? = { null },
) {
    /** Called with failures to show, e.g. as a toast. */
    var onError: (ApiError) -> Unit = {}

    /** Per post: the state it was loaded with, and the state after the viewer's changes. */
    private val changes = mutableStateMapOf<String, Pair<PostState, PostState>>()
    private val likeJobs = HashMap<String, Job>()
    private val repostJobs = HashMap<String, Job>()

    /** Set when a signed-out viewer tried to act; the UI asks them to sign in. */
    var signInPrompt by mutableStateOf(false)
        private set

    /** Set when a waitlisted viewer tried to act; the UI explains they have to wait for approval. */
    var approvalPrompt by mutableStateOf(false)
        private set

    /** Why the last reply failed, shown under the composer. */
    var replyError by mutableStateOf<ApiError?>(null)
        private set

    fun state(post: Post): PostState {
        val loaded = post.loadedState
        val (base, current) = changes[post.id] ?: return loaded
        return if (base == loaded) current else loaded
    }

    fun toggleLike(post: Post) = whenSignedIn {
        val before = state(post)
        val like = !before.liked
        update(post) { it.copy(liked = like, likes = (it.likes + if (like) 1 else -1).coerceAtLeast(0)) }
        // The last tap decides; an earlier request still running is superseded.
        likeJobs.remove(post.id)?.cancel()
        likeJobs[post.id] = scope.launch {
            try {
                val result = if (like) api.like(post.id) else api.unlike(post.id)
                update(post) { it.copy(liked = result.liked, likes = result.likes) }
            } catch (failure: ApiError) {
                update(post) { it.copy(liked = before.liked, likes = before.likes) }
                onError(failure)
            }
        }
    }

    fun toggleRepost(post: Post) = whenSignedIn {
        val before = state(post)
        val repost = !before.reposted
        update(post) { it.copy(reposted = repost, reposts = (it.reposts + if (repost) 1 else -1).coerceAtLeast(0)) }
        repostJobs.remove(post.id)?.cancel()
        repostJobs[post.id] = scope.launch {
            try {
                val result = if (repost) api.repost(post.id) else api.unrepost(post.id)
                update(post) { it.copy(reposted = result.reposted, reposts = result.reposts) }
            } catch (failure: ApiError) {
                update(post) { it.copy(reposted = before.reposted, reposts = before.reposts) }
                onError(failure)
            }
        }
    }

    /** Per post with a poll: the poll it was loaded with, and the poll after the viewer's vote. */
    private val polls = mutableStateMapOf<String, Pair<PostPoll, PostPoll>>()
    private val voting = HashSet<String>()

    /** The post's poll with the viewer's vote, or null if it has none. */
    fun poll(post: Post): PostPoll? {
        val loaded = post.attachments.poll ?: return null
        val (base, current) = polls[post.id] ?: return loaded
        return if (base == loaded) current else loaded
    }

    /** Votes for an option of the post's poll, or moves the vote there. A vote can't be taken back. */
    fun vote(post: Post, option: Int) = whenSignedIn {
        val loaded = post.attachments.poll ?: return@whenSignedIn
        val before = poll(post) ?: return@whenSignedIn
        if (before.selectedOption == option || !voting.add(post.id)) return@whenSignedIn
        polls[post.id] = loaded to before.withVote(option)
        scope.launch {
            try {
                polls[post.id] = loaded to api.vote(post.id, option)
            } catch (failure: ApiError) {
                polls[post.id] = loaded to before
                onError(failure)
            } finally {
                voting -= post.id
            }
        }
    }

    /**
     * Whether the viewer can like, reply, repost and post: signed in and approved. Otherwise the
     * composer offers [promptForAccess] instead.
     */
    val canReply: Boolean get() = signedIn() && approved()

    /** Signed out; [canReply] is false for this or for waiting on approval. */
    val signedOut: Boolean get() = !signedIn()

    /** Asks a signed-out viewer to sign in, or tells a waitlisted one to wait for approval. */
    fun promptForAccess() {
        if (signedIn()) approvalPrompt = true else signInPrompt = true
    }

    fun clearReplyError() {
        replyError = null
    }

    /** Client ids of sends that failed, by what was sent, so retrying it doesn't post it twice. */
    private val retryIds = HashMap<String, String>()

    /** A post of the viewer's, shown at once while it's sent. Null when there's no viewer. */
    private fun pendingPost(content: String, clientId: String, parentId: String?): Post? {
        val author = viewer() ?: return null
        return Post(
            id = PENDING_PREFIX + clientId,
            author = author,
            text = content,
            createdAt = System.currentTimeMillis(),
            parentId = parentId,
            pending = true,
        )
    }

    /** Replies being sent, shown (dimmed) in their thread until the server has them. */
    var outgoingReplies by mutableStateOf<List<Post>>(emptyList())
        private set

    /**
     * Sends [outgoing] (from a reply composer) as a reply to [post]. It shows in [outgoingReplies]
     * at once, attachments and all, and the reply count goes up; once posted it comes out of
     * [replies]. If it fails, the count goes back, [replyError] says why, and [onFailed] gets it
     * back (return false when nothing could take it, and it becomes a toast). Sending the same
     * reply again reuses the client id, so it's only posted once. Returns the pending reply's id,
     * or null when nothing was sent.
     */
    fun sendReply(post: Post, outgoing: OutgoingPost, onFailed: (OutgoingPost) -> Boolean = { false }): String? {
        if (!canReply) {
            promptForAccess()
            return null
        }
        if (post.pending) return null
        val key = post.id + "\n" + outgoing.input.copy(clientId = null)
        val clientId = retryIds.getOrPut(key) { UUID.randomUUID().toString() }
        val pending = pendingPost(outgoing.input.content, clientId, post.id)
            ?.copy(attachments = outgoing.attachments)
            ?: return null
        // A double tap on send: the first one is already on its way.
        if (outgoingReplies.any { it.id == pending.id }) return null
        outgoingReplies = outgoingReplies + pending
        update(post) { it.copy(replies = it.replies + 1) }
        replyError = null
        scope.launch {
            try {
                val reply = api.publishReply(post.id, outgoing.input.copy(clientId = clientId)).toPost()
                retryIds.remove(key)
                _replies.tryEmit(reply)
            } catch (failure: ApiError) {
                update(post) { it.copy(replies = (it.replies - 1).coerceAtLeast(0)) }
                replyError = failure
                if (!onFailed(outgoing)) onError(failure)
            } finally {
                outgoingReplies = outgoingReplies.filter { it.id != pending.id }
            }
        }
        return pending.id
    }

    /** New posts being sent, newest first, shown (dimmed) at the top of the feed. */
    var outgoingPosts by mutableStateOf<List<Post>>(emptyList())
        private set

    var postError by mutableStateOf<ApiError?>(null)
        private set

    fun clearPostError() {
        postError = null
    }

    /**
     * Sends [outgoing] as a new top-level post (or quote). It shows in [outgoingPosts] at once;
     * once posted, [onSent] gets the server's post in the same step it leaves [outgoingPosts], so
     * it can take its place without a gap. If it fails, [postError] says why and [onFailed] gets it
     * back. Sending the same post again reuses the client id, so it's only posted once.
     */
    fun sendPost(outgoing: OutgoingPost, onSent: (Post) -> Unit = {}, onFailed: (OutgoingPost) -> Unit = {}) = whenSignedIn {
        val key = outgoing.input.copy(clientId = null).toString()
        val clientId = retryIds.getOrPut(key) { UUID.randomUUID().toString() }
        val pending = pendingPost(outgoing.input.content, clientId, parentId = null)
            ?.copy(attachments = outgoing.attachments)
            ?: return@whenSignedIn
        if (outgoingPosts.any { it.id == pending.id }) return@whenSignedIn
        outgoingPosts = listOf(pending) + outgoingPosts
        postError = null
        scope.launch {
            try {
                val post = api.publish(outgoing.input.copy(clientId = clientId)).toPost()
                retryIds.remove(key)
                onSent(post)
            } catch (failure: ApiError) {
                postError = failure
                onFailed(outgoing)
            } finally {
                outgoingPosts = outgoingPosts.filter { it.id != pending.id }
            }
        }
    }

    private val _replies = MutableSharedFlow<Post>(extraBufferCapacity = 8)

    /** Replies the viewer sent, so open post views can show them. */
    val replies: SharedFlow<Post> = _replies

    fun dismissSignInPrompt() {
        signInPrompt = false
    }

    fun dismissApprovalPrompt() {
        approvalPrompt = false
    }

    private inline fun whenSignedIn(action: () -> Unit) {
        if (canReply) action() else promptForAccess()
    }

    private fun update(post: Post, change: (PostState) -> PostState) {
        val loaded = post.loadedState
        val current = state(post)
        changes[post.id] = loaded to change(current)
    }
}

/** The poll as it looks once the viewer's vote is on [option] instead of where it was. */
internal fun PostPoll.withVote(option: Int): PostPoll = copy(
    options = options.mapIndexed { index, it ->
        val change = (if (index == option) 1 else 0) - (if (index == selectedOption) 1 else 0)
        if (change == 0) it else it.copy(votes = (it.votes + change).coerceAtLeast(0))
    },
    selectedOption = option,
)

/** Marks the id of a [Post.pending] post, which the server doesn't know. */
const val PENDING_PREFIX = "pending:"

/** The app's [PostInteractions]; `null` in previews, where the buttons only toggle locally. */
val LocalPostInteractions = staticCompositionLocalOf<PostInteractions?> { null }

/**
 * What the reply button does: in a post view it points the composer at the post; elsewhere the
 * app opens the post's view ready to reply. Null in previews.
 */
val LocalReplyHandler = staticCompositionLocalOf<((Post) -> Unit)?> { null }

/** What the repost menu's "Quote" does: opens a composer for a quote of the post. Null in previews. */
val LocalQuoteHandler = staticCompositionLocalOf<((Post) -> Unit)?> { null }
