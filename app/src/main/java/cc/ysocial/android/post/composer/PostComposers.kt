package cc.ysocial.android.post.composer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.ysocial.android.post.Post
import kotlinx.coroutines.CoroutineScope

/**
 * The app's composers, kept for as long as the process runs, so a post being written survives
 * closing the composer and the screen being recreated. There's one for new posts per viewer, and
 * one while a quote is being written.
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

    /** Starts over when someone else signs in: their uploads and drafts aren't the last viewer's. */
    fun viewerChanged(id: String?) {
        if (id == viewerId) return
        viewerId = id
        newPost?.dispose()
        endQuote()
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
}
