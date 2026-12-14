package cc.ysocial.android.post.composer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.ysocial.android.post.Post
import kotlinx.coroutines.CoroutineScope

/**
 * The app's composers, kept for as long as the process runs, so a post being written survives
 * closing the composer and the screen being recreated. There's one for new posts per viewer, one
 * while a quote is being written, and one per reply being written in an open thread.
 */
class PostComposers(
    private val context: Context,
    private val apis: ComposerApis,
    private val scope: CoroutineScope,
    private val canPost: () -> Boolean,
) {
    private var viewerId: String? = null

    /** The composer for new posts; null when nobody is signed in. */
    var newPost by mutableStateOf<PostComposerController?>(null)
        private set

    /** The composer for the quote being written, if any. */
    var quote by mutableStateOf<PostComposerController?>(null)
        private set

    /** Reply composers by thread (the post view's post) and the post replied to in it. */
    private val replies = mutableStateMapOf<Pair<String, String>, PostComposerController>()

    /** Starts over when someone else signs in: their uploads and drafts aren't the last viewer's. */
    fun viewerChanged(id: String?) {
        if (id == viewerId) return
        viewerId = id
        newPost?.dispose()
        endQuote()
        replies.values.forEach { it.dispose() }
        replies.clear()
        newPost = id?.let { PostComposerController(context, apis, scope, canPost = canPost) }
    }

    fun startQuote(post: Post) {
        endQuote()
        quote = PostComposerController(context, apis, scope, quote = post, canPost = canPost)
    }

    /** Closes the quote composer and drops what was uploaded for it. */
    fun endQuote() {
        quote?.dispose()
        quote = null
    }

    /** Closes the quote composer after its post was handed off; its uploads now belong to the post. */
    fun quoteSent() {
        quote = null
    }

    /**
     * The composer for a reply to [post] in the thread of [threadId], made on first use. What's
     * written in it stays until it's sent or the thread is closed ([endReplies]).
     */
    fun reply(threadId: String, post: Post): PostComposerController =
        replies.getOrPut(threadId to post.id) { PostComposerController(context, apis, scope, replyTo = post, canPost = canPost) }

    /** The reply to [postId] being written in [threadId]'s thread, if one was started. */
    fun replyInProgress(threadId: String, postId: String): PostComposerController? = replies[threadId to postId]

    /** A composer for changing a post's text; the caller disposes it. */
    fun edit(): PostComposerController = PostComposerController(context, apis, scope, draftsEnabled = false, canPost = canPost)

    /** Closes the thread of [threadId]: drops its unsent replies and what was uploaded for them. */
    fun endReplies(threadId: String) {
        replies.keys.filter { it.first == threadId }.forEach { key -> replies.remove(key)?.dispose() }
    }
}
