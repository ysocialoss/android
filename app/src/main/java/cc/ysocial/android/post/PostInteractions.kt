package cc.ysocial.android.post

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import cc.ysocial.shared.api.PostsApi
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
 * Likes, reposts and replies, sent to the API. Taps show at once and are corrected to the
 * server's counts when it answers, or undone if it fails. The state is kept per post id, so a
 * post shows the same in the feed and on the profile, until that post is loaded again with
 * different data (the fresh data wins then).
 *
 * Signed out, an action opens [signInPrompt] instead.
 */
class PostInteractions(
    private val api: PostsApi,
    private val scope: CoroutineScope,
    private val signedIn: () -> Boolean,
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

    /** A reply is being sent; the composer waits for it. */
    var replySending by mutableStateOf(false)
        private set
    var replyError by mutableStateOf<ApiError?>(null)
        private set

    /** Reused while retrying the same reply, so the server posts it only once. */
    private var replyClientId = UUID.randomUUID().toString()
    private var replyKey: Pair<String, String>? = null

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

    /** Whether the viewer can reply; signed out, the composer offers sign-in instead. */
    val canReply: Boolean get() = signedIn()

    /** Asks a signed-out viewer to sign in (see [signInPrompt]). */
    fun promptSignIn() {
        signInPrompt = true
    }

    fun clearReplyError() {
        replyError = null
    }

    /**
     * Posts [text] as a reply to [post] and calls [onSent] with it. Sending the same text to the
     * same post again (a retry after a failure) reuses the client id, so it's only posted once.
     */
    fun sendReply(post: Post, text: String, onSent: (Post) -> Unit = {}) = whenSignedIn {
        val content = text.trim()
        if (replySending || content.isEmpty()) return@whenSignedIn
        val key = post.id to content
        if (replyKey != key) {
            replyKey = key
            replyClientId = UUID.randomUUID().toString()
        }
        replySending = true
        replyError = null
        scope.launch {
            try {
                val reply = api.reply(post.id, content, clientId = replyClientId).toPost()
                update(post) { it.copy(replies = it.replies + 1) }
                replyKey = null
                _replies.tryEmit(reply)
                onSent(reply)
            } catch (failure: ApiError) {
                replyError = failure
            } finally {
                replySending = false
            }
        }
    }

    private val _replies = MutableSharedFlow<Post>(extraBufferCapacity = 8)

    /** Replies the viewer sent, so open post views can show them. */
    val replies: SharedFlow<Post> = _replies

    fun dismissSignInPrompt() {
        signInPrompt = false
    }

    private inline fun whenSignedIn(action: () -> Unit) {
        if (signedIn()) action() else signInPrompt = true
    }

    private fun update(post: Post, change: (PostState) -> PostState) {
        val loaded = post.loadedState
        val current = state(post)
        changes[post.id] = loaded to change(current)
    }
}

/** The app's [PostInteractions]; `null` in previews, where the buttons only toggle locally. */
val LocalPostInteractions = staticCompositionLocalOf<PostInteractions?> { null }

/**
 * What the reply button does: in a post view it points the composer at the post; elsewhere the
 * app opens the post's view ready to reply. Null in previews.
 */
val LocalReplyHandler = staticCompositionLocalOf<((Post) -> Unit)?> { null }
