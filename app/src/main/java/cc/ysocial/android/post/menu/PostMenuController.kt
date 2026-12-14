package cc.ysocial.android.post.menu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.PostInteractions
import cc.ysocial.android.post.composer.PostComposerController
import cc.ysocial.android.post.toPost
import cc.ysocial.android.profile.ProfileFeed
import cc.ysocial.android.relations.RelationsController
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.api.ReportsApi
import cc.ysocial.shared.composer.PostComposer
import cc.ysocial.shared.contract.LegalCategory
import cc.ysocial.shared.contract.ReportInput
import cc.ysocial.shared.contract.ReportReason
import cc.ysocial.shared.contract.ReportResult
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import cc.ysocial.shared.api.ReportTarget
import cc.ysocial.shared.api.ReportedMessage

/**
 * The menu on a post and what it does: edit, delete and pin the viewer's own posts, save any post,
 * and report other people's (following and blocking them is up to [relations]). It lives as long as the app, so an edit or report being written
 * survives the screen being recreated.
 *
 * Lists keep the posts they loaded; what changed since is kept here by post id, so a post shows
 * the same everywhere. Show a post as [current] says and leave out those [isHidden].
 */
class PostMenuController(
    private val posts: PostsApi,
    private val reports: ReportsApi,
    private val interactions: PostInteractions,
    val relations: RelationsController,
    private val scope: CoroutineScope,
    /** The text field of an edit, with its `#topic` and `@mention` suggestions. */
    private val newComposer: () -> PostComposerController,
) {
    private var viewerId by mutableStateOf<String?>(null)

    /** A post's saved or pinned state after the viewer changed it; [settledAt] is null while that's being sent. */
    private data class Flag(val on: Boolean, val settledAt: Long? = null)

    private val saved = mutableStateMapOf<String, Flag>()
    private val pinned = mutableStateMapOf<String, Flag>()

    /** Posts as the server returned them after an edit. */
    private val edited = mutableStateMapOf<String, Post>()

    /** Posts the viewer deleted, from the moment they confirmed; a failure takes them out again. */
    var deleted by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Posts shown before that the server doesn't have anymore: deleted by their author, or hidden. */
    var removed by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Posts that were shown somewhere, the latest last, to find out which of them are gone. */
    private val seen = LinkedHashSet<String>()

    private val _changes = MutableSharedFlow<Set<String>>(extraBufferCapacity = 32)

    /** Ids of posts that changed on the server: new replies, counts, edits or removed. */
    val changes: SharedFlow<Set<String>> = _changes

    private val _deletions = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Ids of posts as the server has deleted them, so counts can be loaded again. */
    val deletions: SharedFlow<String> = _deletions

    /** The post whose menu is open. */
    var menu by mutableStateOf<MenuTarget?>(null)
        private set

    /** The post waiting for the viewer to confirm deleting it. */
    var confirmingDelete by mutableStateOf<Post?>(null)
        private set

    /** The answer to "Why am I seeing this?" being shown. */
    var explaining by mutableStateOf<WhyShown?>(null)
        private set

    var editor by mutableStateOf<PostEditor?>(null)
        private set

    var report by mutableStateOf<Report?>(null)
        private set

    /** A report that was just sent, to thank for once; clear it with [consumeReportResult]. */
    var reportResult by mutableStateOf<ReportResult?>(null)
        private set

    /** Starts over when someone else signs in: what's saved and whose posts are whose depends on the viewer. */
    fun viewerChanged(id: String?) {
        if (id == viewerId) return
        viewerId = id
        saved.clear()
        pinned.clear()
        menu = null
        confirmingDelete = null
        explaining = null
        report = null
        reportResult = null
        closeEditor()
    }

    fun isMine(post: Post): Boolean = viewerId != null && post.author.id == viewerId

    /** Whether [post] gets a menu: for approved viewers, once the server has the post. */
    fun available(post: Post): Boolean = !post.pending && viewerId != null && interactions.canReply

    /** [post] with what the viewer changed since it was loaded. */
    fun current(post: Post): Post {
        // A copy loaded after the edit (or a later edit elsewhere) is newer than ours.
        val edit = edited[post.id]?.takeIf { (it.editedAt ?: 0) > (post.editedAt ?: 0) }
        val isSaved = saved[post.id]?.on ?: post.saved
        val isPinned = pinned[post.id]?.on ?: post.pinned
        if (edit == null && isSaved == post.saved && isPinned == post.pinned) return post
        return post.copy(
            text = edit?.text ?: post.text,
            editedAt = edit?.editedAt ?: post.editedAt,
            mentions = edit?.mentions ?: post.mentions,
            topics = edit?.topics ?: post.topics,
            saved = isSaved,
            pinned = isPinned,
        )
    }

    /**
     * Whether to leave [post] out: the viewer blocked its author, or deleted it or the post it
     * replies to, which takes its replies with it.
     */
    fun isHidden(post: Post): Boolean =
        isGone(post.id) || post.parentId?.let(::isGone) == true || relations.isBlocked(post.author.id)

    private fun isGone(id: String) = id in deleted || id in removed

    /** [id] is on the screen. */
    fun onShown(id: String) {
        seen -= id
        seen += id
        if (seen.size > MAX_SEEN) seen -= seen.first()
    }

    /** Live updates: these posts changed. Those that are gone leave every list. */
    fun onChanged(ids: List<String>) {
        _changes.tryEmit(ids.toSet())
        check(ids.filter { it in seen })
    }

    /** Changes may have been missed, e.g. in the background: asks about the posts shown last. */
    fun recheck() = check(seen.toList().takeLast(RECHECKED))

    private fun check(ids: List<String>) {
        if (ids.isEmpty()) return
        scope.launch {
            for (chunk in ids.distinct().chunked(50)) {
                val there = try {
                    posts.states(chunk).posts
                } catch (_: ApiError) {
                    return@launch
                }
                val found = there.mapTo(HashSet()) { it.id }
                val gone = chunk.filter { it !in found && !isGone(it) }
                // A hidden post can come back.
                removed = removed - found + gone
                for (post in there.map { it.toPost() }) {
                    if (post.editedAt != null && post.editedAt > (edited[post.id]?.editedAt ?: 0)) edited[post.id] = post
                }
                gone.forEach(_deletions::tryEmit)
            }
        }
    }

    /** A profile's tabs as they are now: without deleted posts and blocked people's, and the pinned post first. */
    fun current(feed: ProfileFeed): ProfileFeed {
        val (top, rest) = feed.posts.filterNot(::isHidden).map(::current).partition { it.pinned }
        return ProfileFeed(
            posts = top + rest.sortedByDescending { it.createdAt },
            replies = feed.replies.filterNot { isHidden(it.reply) }
                .map { thread -> if (thread.parent?.let(::isHidden) == true) thread.copy(parent = null) else thread },
            reposts = feed.reposts.filterNot { isHidden(it.post) },
        )
    }

    /**
     * [loaded] came from the server, asked for at [since] ([System.nanoTime]): where it's newer than
     * the viewer's last change here, it's right, e.g. after unpinning a post on the web.
     */
    fun onLoaded(loaded: List<Post>, since: Long) {
        for (post in loaded) {
            onShown(post.id)
            refresh(saved, post.id, post.saved, since)
            refresh(pinned, post.id, post.pinned, since)
        }
    }

    private fun refresh(flags: SnapshotStateMap<String, Flag>, id: String, on: Boolean, since: Long) {
        val settledAt = flags[id]?.settledAt ?: return
        if (settledAt - since < 0) flags[id] = Flag(on, settledAt)
    }

    /** [canPin] on the viewer's profile, where pinning shows; [whyShown] in a feed, for other people's posts. */
    fun open(post: Post, canPin: Boolean, whyShown: WhyShown? = null) {
        if (!available(post)) return
        val mine = isMine(post)
        menu = MenuTarget(post, canPin && mine && post.parentId == null, whyShown.takeIf { !mine })
    }

    fun closeMenu() {
        menu = null
    }

    fun explain(why: WhyShown) {
        explaining = why
    }

    fun closeExplanation() {
        explaining = null
    }

    // ---- Save and pin ----

    fun isSaving(post: Post): Boolean = saved[post.id]?.let { it.settledAt == null } == true

    fun isPinning(post: Post): Boolean = pinned[post.id]?.let { it.settledAt == null } == true

    fun toggleSaved(post: Post) {
        if (isSaving(post)) return
        toggle(saved, post.id, current(post).saved) { save ->
            (if (save) posts.save(post.id) else posts.unsave(post.id)).saved
        }
    }

    fun togglePinned(post: Post) {
        if (isPinning(post)) return
        toggle(pinned, post.id, current(post).pinned) { pin ->
            val result = if (pin) posts.pin(post.id) else posts.unpin(post.id)
            // A profile has one pinned post; this one took its place.
            result.previousPinnedId?.let { pinned[it] = Flag(false, System.nanoTime()) }
            result.pinned
        }
    }

    /** Flips at once; corrected to the server's answer, or undone if it fails. */
    private fun toggle(flags: SnapshotStateMap<String, Flag>, id: String, before: Boolean, send: suspend (Boolean) -> Boolean) {
        val viewer = viewerId
        flags[id] = Flag(!before)
        scope.launch {
            val after = try {
                send(!before)
            } catch (failure: ApiError) {
                interactions.onError(failure)
                before
            }
            if (viewer == viewerId) flags[id] = Flag(after, System.nanoTime())
        }
    }

    // ---- Delete ----

    fun askToDelete(post: Post) {
        confirmingDelete = post
    }

    fun cancelDelete() {
        confirmingDelete = null
    }

    /** Deletes the post being confirmed. It's gone at once, and comes back if that fails. */
    fun confirmDelete() {
        val post = confirmingDelete ?: return
        confirmingDelete = null
        deleted = deleted + post.id
        scope.launch {
            try {
                posts.delete(post.id)
            } catch (failure: ApiError) {
                // Deleted already, e.g. on another device: that's what was asked for.
                if (failure.status != 404) {
                    deleted = deleted - post.id
                    interactions.onError(failure)
                    return@launch
                }
            }
            _deletions.tryEmit(post.id)
        }
    }

    // ---- Edit ----

    /** The author can change the text for 15 minutes after posting. */
    fun canEdit(post: Post): Boolean = isMine(post) && System.currentTimeMillis() < (post.editExpiresAt ?: 0)

    fun edit(post: Post) {
        val latest = current(post)
        val composer = newComposer()
        composer.onTextChange(TextFieldValue(latest.text, TextRange(latest.text.length)))
        editor = PostEditor(latest, composer)
    }

    fun closeEditor() {
        editor?.composer?.dispose()
        editor = null
    }

    /** Saves the edit; the editor stays open until that worked, so nothing written is lost. */
    fun saveEdit() {
        val editing = editor ?: return
        if (!editing.canSave) return
        editing.saving = true
        editing.error = null
        scope.launch {
            try {
                val result = posts.edit(editing.post.id, editing.composer.text.text.trim())
                edited[editing.post.id] = result.toPost()
                if (editor === editing) closeEditor()
            } catch (failure: ApiError) {
                editing.error = failure
            } finally {
                editing.saving = false
            }
        }
    }

    // ---- Report ----

    fun startReport(post: Post) = startReport(ReportSubject.OfPost(post))

    fun startReport(subject: ReportSubject) {
        if (interactions.canReply) report = Report(subject) else interactions.promptForAccess()
    }

    fun closeReport() {
        report = null
    }

    fun sendReport() {
        val reporting = report ?: return
        val input = reporting.input?.takeIf { it.isComplete } ?: return
        if (reporting.sending) return
        reporting.sending = true
        reporting.error = null
        scope.launch {
            try {
                val result = reports.report(reporting.target, input)
                reportResult = result
                if (report === reporting) report = null
            } catch (failure: ApiError) {
                // Closed in the meantime: there's nowhere else to say it.
                if (report === reporting) reporting.error = failure else interactions.onError(failure)
            } finally {
                reporting.sending = false
            }
        }
    }

    fun consumeReportResult() {
        reportResult = null
    }

    private companion object {
        const val MAX_SEEN = 1000
        const val RECHECKED = 100
    }
}

/** The post a menu is open for, whether it offers pinning, and why the post is there if it explains that. */
data class MenuTarget(val post: Post, val canPin: Boolean, val whyShown: WhyShown? = null)

/** Why a post is in the Latest feed: the handle of who reposted it, if anyone, and how many others did. */
data class WhyShown(val repostedBy: String? = null, val otherReposters: Int = 0)

/** An edit being written. [post] is as it was when it started; [composer] holds the text. */
class PostEditor(val post: Post, val composer: PostComposerController) {
    var saving by mutableStateOf(false)
        internal set
    var error by mutableStateOf<ApiError?>(null)
        internal set

    /** Whether the post may be left without text. The server counts these, not quotes or voice chats. */
    val hasAttachment: Boolean = post.attachments.hasMedia || post.attachments.poll != null

    val changed: Boolean get() = composer.text.text.trim() != post.text.trim()

    val canSave: Boolean get() = !saving && PostComposer.canSaveEdit(post.text, composer.text.text, hasAttachment)
}

/** What a report is about. */
sealed interface ReportSubject {
    class OfPost(val post: Post) : ReportSubject

    class Person(val id: String, val handle: String) : ReportSubject

    /** A chat message, with what the same person wrote before it, oldest first. */
    class Message(val conversationId: String, val reported: ReportedMessage, val before: List<ReportedMessage>) : ReportSubject
}

/** A report being filled in. */
class Report(val subject: ReportSubject) {
    /** For a message: whether what they wrote before goes along. */
    var withContext by mutableStateOf(true)

    internal val target: ReportTarget
        get() = when (subject) {
            is ReportSubject.OfPost -> ReportTarget.post(subject.post.id)
            is ReportSubject.Person -> ReportTarget.user(subject.id)
            is ReportSubject.Message ->
                ReportTarget.message(subject.conversationId, (if (withContext) subject.before else emptyList()) + subject.reported)
        }

    var reason by mutableStateOf<ReportReason?>(null)
    var details by mutableStateOf("")
    var legalGround by mutableStateOf<LegalCategory?>(null)
    var goodFaith by mutableStateOf(false)
    var sending by mutableStateOf(false)
        internal set
    var error by mutableStateOf<ApiError?>(null)
        internal set

    val input: ReportInput? get() = reason?.let { ReportInput(it, details, legalGround, goodFaith) }
    val canSend: Boolean get() = !sending && input?.isComplete == true
}

/** The app's [PostMenuController]; `null` in previews, where posts have no menu. */
val LocalPostMenu = staticCompositionLocalOf<PostMenuController?> { null }
