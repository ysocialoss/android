package cc.ysocial.android.relations

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import cc.ysocial.android.post.PostAuthor
import cc.ysocial.android.post.PostInteractions
import cc.ysocial.shared.api.BlocksApi
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.contract.BlockedUser
import cc.ysocial.shared.contract.ProfilePage
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/**
 * Who the viewer follows and blocks, as far as the app has seen it, and changing that from posts,
 * profiles and settings. Posts don't say whether their author is followed, so that's loaded when
 * it's needed ([load]) and kept by account id while the app runs.
 */
class RelationsController(
    private val profiles: ProfilesApi,
    private val blocks: BlocksApi,
    private val interactions: PostInteractions,
    private val scope: CoroutineScope,
) {
    /** [following] is whether the viewer follows them. [knownAt] is when that was last true ([System.nanoTime]). */
    data class Relation(val following: Boolean, val knownAt: Long, val sending: Boolean = false)

    private var viewerId by mutableStateOf<String?>(null)
    private val relations = mutableStateMapOf<String, Relation>()
    private val loads = HashMap<String, Deferred<Boolean>>()

    /** Ids of the accounts the viewer blocked, from the moment they confirmed. Their posts are left out everywhere. */
    var blocked by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Blocks being sent or lifted right now; what's loaded meanwhile may be out of date. */
    private val blocking = HashSet<String>()

    /** Who the viewer is asked about blocking. */
    var confirmingBlock by mutableStateOf<PostAuthor?>(null)
        private set

    /** What just worked, to say once; clear it with [consumeNotice]. */
    var notice by mutableStateOf<RelationNotice?>(null)
        private set

    private val _changes = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Ids of accounts the viewer has just followed, unfollowed, blocked or unblocked, so counts can be loaded again. */
    val changes: SharedFlow<String> = _changes

    fun viewerChanged(id: String?) {
        if (id == viewerId) return
        viewerId = id
        loads.values.forEach { it.cancel() }
        loads.clear()
        relations.clear()
        blocking.clear()
        blocked = emptySet()
        confirmingBlock = null
        notice = null
    }

    /** Whether the viewer could follow or block [person]: signed in, approved, and not themself. */
    fun canRelateTo(person: PostAuthor): Boolean =
        viewerId != null && person.id.isNotEmpty() && person.id != viewerId && interactions.canReply

    /** Null while unknown. */
    fun relation(person: PostAuthor): Relation? = relations[person.id]

    fun isBlocked(id: String): Boolean = id in blocked

    /** Loads whether the viewer follows [person], unless that's known and recent. False if it's still unknown after. */
    suspend fun load(person: PostAuthor): Boolean {
        val known = relations[person.id]
        if (known != null && (known.sending || System.nanoTime() - known.knownAt < FRESH_NANOS)) return true
        val load = loads.getOrPut(person.id) {
            val since = System.nanoTime()
            scope.async {
                try {
                    record(person.id, profiles.card(person.handle).isFollowing, since)
                } catch (_: ApiError) {
                    // Stays as it was; asked again the next time.
                } finally {
                    loads.remove(person.id)
                }
                person.id in relations
            }
        }
        return load.await()
    }

    /** The server said so when asked at [since]; what the viewer did after that counts more. */
    fun record(id: String, following: Boolean, since: Long) {
        val known = relations[id]
        if (known != null && (known.sending || known.knownAt - since > 0)) return
        relations[id] = Relation(following, since)
    }

    /** [page] was asked for at [since]: the follow and block state come along. */
    fun record(page: ProfilePage, since: Long) {
        record(page.profile.id, page.isFollowing, since)
        if (page.profile.id !in blocking) setBlocked(page.profile.id, page.blocking)
    }

    /** Follows or unfollows [person]. Shows at once, and is undone if it fails. */
    fun toggleFollow(person: PostAuthor) {
        val before = relations[person.id] ?: return
        if (before.sending) return
        val viewer = viewerId
        val follow = !before.following
        relations[person.id] = Relation(follow, System.nanoTime(), sending = true)
        scope.launch {
            try {
                val state = if (follow) profiles.follow(person.handle) else profiles.unfollow(person.handle)
                if (viewer != viewerId) return@launch
                relations[person.id] = Relation(state.isFollowing, System.nanoTime())
                notice = RelationNotice(if (state.isFollowing) RelationNotice.Kind.Followed else RelationNotice.Kind.Unfollowed, person.handle)
                _changes.tryEmit(person.id)
            } catch (failure: ApiError) {
                if (viewer != viewerId) return@launch
                relations[person.id] = before
                interactions.onError(failure)
            }
        }
    }

    // ---- Blocking ----

    fun askToBlock(person: PostAuthor) {
        confirmingBlock = person
    }

    fun cancelBlock() {
        confirmingBlock = null
    }

    fun confirmBlock() {
        val person = confirmingBlock ?: return
        confirmingBlock = null
        block(person, true)
    }

    fun unblock(person: PostAuthor) = block(person, false)

    /** Their posts go (or come back) at once, and it's undone if it fails. */
    fun block(person: PostAuthor, block: Boolean) {
        if (!blocking.add(person.id)) return
        val viewer = viewerId
        setBlocked(person.id, block)
        scope.launch {
            try {
                val state = if (block) blocks.block(person.handle) else blocks.unblock(person.handle)
                if (viewer != viewerId) return@launch
                setBlocked(person.id, state.blocking)
                // Blocking ends following, both ways.
                if (state.blocking) relations[person.id] = Relation(following = false, System.nanoTime())
                notice = RelationNotice(if (state.blocking) RelationNotice.Kind.Blocked else RelationNotice.Kind.Unblocked, person.handle)
                blocking -= person.id
                _changes.tryEmit(person.id)
            } catch (failure: ApiError) {
                if (viewer != viewerId) return@launch
                setBlocked(person.id, !block)
                blocking -= person.id
                interactions.onError(failure)
            }
        }
    }

    /** Everyone the viewer blocked, last blocked first. */
    suspend fun blockedUsers(): List<BlockedUser> {
        val users = blocks.blocked().users
        blocked = blocked + users.map { it.id }.filter { it !in blocking }
        return users
    }

    private fun setBlocked(id: String, isBlocked: Boolean) {
        if (isBlocked != (id in blocked)) blocked = if (isBlocked) blocked + id else blocked - id
    }

    fun consumeNotice() {
        notice = null
    }

    private companion object {
        /** How long a loaded follow state is trusted without asking again. */
        const val FRESH_NANOS = 60_000_000_000L
    }
}

/** A follow or block that worked. Not a data class: doing the same thing again is said again. */
class RelationNotice(val kind: Kind, val handle: String) {
    enum class Kind { Followed, Unfollowed, Blocked, Unblocked }
}

/** The app's [RelationsController]; `null` in previews. */
val LocalRelations = staticCompositionLocalOf<RelationsController?> { null }
