@file:OptIn(ExperimentalUuidApi::class)

package cc.ysocial.android.dm

import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.ysocial.shared.dm.ConversationContext
import cc.ysocial.shared.dm.DmCrypto
import cc.ysocial.shared.dm.DmMessage
import cc.ysocial.shared.dm.DmPayload
import cc.ysocial.shared.dm.DmSession
import cc.ysocial.shared.dm.LinkPreview
import cc.ysocial.shared.dm.LocalDevice
import cc.ysocial.shared.dm.MessageFile
import cc.ysocial.shared.dm.MessageGif
import cc.ysocial.shared.dm.MessagePoll
import cc.ysocial.shared.dm.MessageVoice
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import cc.ysocial.android.post.menu.ReportSubject
import cc.ysocial.shared.api.ReportedMessage

/** A file picked to send, already read (and photos re-encoded) by [DmMedia]. */
class PreparedFile(
    val bytes: ByteArray,
    val name: String,
    val mime: String,
    val width: Int? = null,
    val height: Int? = null,
)

/** A finished recording. */
class PreparedVoice(val bytes: ByteArray, val mime: String, val seconds: Double, val wave: List<Double>)

/**
 * A message being sent; shown under the thread until the server has it. Attachments upload
 * first ([progress]); [payload] is set once they're uploaded, so a retry only re-sends.
 */
data class OutgoingMessage(
    val id: String,
    val preview: DmPayload,
    val failed: String? = null,
    val progress: Float? = null,
    internal val payload: DmPayload? = null,
    internal val file: PreparedFile? = null,
    internal val voice: PreparedVoice? = null,
)

/**
 * One open conversation: its verified context, decrypted messages (oldest first), sending every
 * kind of message, and the actions on messages and the conversation.
 */
class ThreadController(
    private val session: DmSession,
    private val device: LocalDevice,
    val conversationId: String,
    private val scope: CoroutineScope,
    private val onSent: () -> Unit,
    /** Asked once the conversation is loaded, to share a group's older messages. */
    private val onLoaded: (ConversationContext) -> Unit = {},
) {
    var context by mutableStateOf<ConversationContext?>(null)
        private set
    var messages by mutableStateOf<List<DmMessage>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var hasOlder by mutableStateOf(false)
        private set
    var loadingOlder by mutableStateOf(false)
        private set
    var outgoing by mutableStateOf<List<OutgoingMessage>>(emptyList())
        private set
    var busy by mutableStateOf(false)
        private set
    var actionError by mutableStateOf<String?>(null)
        private set

    /** The message the composer replies to, or edits. */
    var replyingTo by mutableStateOf<DmMessage?>(null)
    var editing by mutableStateOf<DmMessage?>(null)
        private set

    /** Link previews by URL, once loaded; null when the site has none. */
    val previews = mutableStateMapOf<String, LinkPreview?>()

    /** The oldest message that was unread when the chat was opened; a line goes above it. */
    var firstUnread by mutableStateOf<String?>(null)
        private set

    /** A message to scroll to and point out. */
    var jumpTo by mutableStateOf<String?>(null)
        private set
    var jumping by mutableStateOf(false)
        private set

    /** Searching this conversation, while the search is open. */
    var search by mutableStateOf<ThreadSearch?>(null)
        private set

    private val newer = Mutex()
    private val older = Mutex()
    private var loadJob: Job? = null
    private val previewJobs = HashSet<String>()

    // Decrypted attachments stay in memory only (never written to disk), up to 48 MB.
    private val files = object : LruCache<String, ByteArray>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }
    private val downloads = HashMap<String, Deferred<Result<ByteArray>>>()

    val selfId: String get() = session.userId

    fun load() {
        loadJob?.cancel()
        loading = true
        error = null
        loadJob = scope.launch {
            try {
                val context = session.context(conversationId, device)
                val page = session.api.messages(conversationId, device)
                // Asked before marking them read.
                val unread = if (context.awaitingAnswer) emptyList() else unreadIds()
                this@ThreadController.context = context
                messages = session.decrypt(context, device, page.messages)
                hasOlder = page.more
                var pages = 1
                while (hasOlder && pages++ < UNREAD_PAGES && messages.count { it.id in unread } < unread.size) olderPage()
                firstUnread = messages.firstOrNull { it.id in unread }?.id
                markRead()
                onLoaded(context)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                error = dmErrorMessage(failure)
            } finally {
                loading = false
            }
        }
    }

    fun loadOlder() {
        if (loadingOlder || !hasOlder || messages.isEmpty()) return
        loadingOlder = true
        scope.launch {
            try {
                olderPage()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Scrolling up again retries.
            } finally {
                loadingOlder = false
            }
        }
    }

    private suspend fun olderPage() = older.withLock {
        val context = context ?: return@withLock
        val first = messages.firstOrNull() ?: return@withLock
        val page = session.api.messages(conversationId, device, before = first.sequence)
        val known = messages.mapTo(HashSet()) { it.id }
        messages = session.decrypt(context, device, page.messages.filter { it.id !in known }) + messages
        hasOlder = page.more
    }

    private suspend fun unreadIds(): Set<String> = try {
        session.api.unreadMessages(conversationId).toSet()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        emptySet()
    }

    /** Shows a message, loading the conversation back to it. */
    fun jump(messageId: String) {
        if (jumping) return
        jumping = true
        actionError = null
        scope.launch {
            try {
                var pages = 0
                while (messages.none { it.id == messageId } && hasOlder && pages++ < JUMP_PAGES) olderPage()
                if (messages.any { it.id == messageId }) jumpTo = messageId else onMissing()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                actionError = dmErrorMessage(failure)
            } finally {
                jumping = false
            }
        }
    }

    /** Whether the message to jump to couldn't be found. */
    var missing by mutableStateOf(false)
        private set

    private fun onMissing() {
        missing = true
    }

    fun clearMissing() {
        missing = false
    }

    fun jumped() {
        jumpTo = null
    }

    fun openSearch() {
        search = ThreadSearch(session, device, conversationId, scope).also { it.load() }
    }

    fun closeSearch() {
        search?.close()
        search = null
    }

    /**
     * Something changed: load the context again (members, invites, devices), what's new, and
     * [messageId] (an edit, reaction or vote) or the newest page (receipts).
     */
    fun onChanged(messageId: String? = null) {
        if (context == null) {
            if (!loading) load()
            return
        }
        scope.launch {
            newer.withLock {
                try {
                    val context = session.context(conversationId, device)
                    this@ThreadController.context = context
                    val after = messages.lastOrNull()?.sequence
                    var page = session.api.messages(conversationId, device, after = after)
                    val fresh = session.decrypt(context, device, page.messages).toMutableList()
                    while (page.more && after != null && fresh.isNotEmpty()) {
                        page = session.api.messages(conversationId, device, after = fresh.last().sequence)
                        fresh += session.decrypt(context, device, page.messages)
                    }
                    // Receipts, reactions, votes and edits on loaded messages may have changed too.
                    val refreshed = when {
                        after == null -> emptyList()
                        messageId != null && messages.any { it.id == messageId } ->
                            listOfNotNull(runCatching { session.reload(context, device, messageId) }.getOrNull())
                        else -> session.decrypt(context, device, session.api.messages(conversationId, device).messages)
                    }
                    val byId = refreshed.associateBy { it.id }
                    val known = messages.mapTo(HashSet()) { it.id }
                    // A deleted message is missing from the newest page; drop it if it was there.
                    val newestPage = if (messageId == null && refreshed.isNotEmpty()) refreshed.first().sequence.toLong() else null
                    messages = messages
                        .filter { old -> newestPage == null || old.sequence.toLong() < newestPage || old.id in byId }
                        .map { byId[it.id] ?: it } + fresh.filter { it.id !in known }
                    outgoing = outgoing.filter { pending -> messages.none { it.id == pending.id } }
                    if (fresh.isNotEmpty()) markRead()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    // The next change or reopening loads it.
                }
            }
        }
    }

    // ---- Sending ----

    fun sendText(text: String) {
        val trimmed = text.trim()
        val editing = editing
        if (editing != null) {
            edit(editing, trimmed)
            return
        }
        if (trimmed.isEmpty()) return
        queue(DmPayload(trimmed, replyTo = takeReply()))
    }

    fun sendGif(gif: MessageGif) = queue(DmPayload("", replyTo = takeReply(), gif = gif))

    fun sendPoll(poll: MessagePoll) = queue(DmPayload("", replyTo = takeReply(), poll = poll))

    /** [caption] is sent as the file's message text. */
    fun sendFile(file: PreparedFile, caption: String = "") {
        val preview = DmPayload(
            caption.trim(),
            replyTo = takeReply(),
            file = MessageFile("", "", "", file.mime, DmPayload.cleanFileName(file.name), file.bytes.size.toLong(), file.width, file.height),
        )
        start(OutgoingMessage(Uuid.random().toString(), preview, progress = 0f, file = file))
    }

    fun sendVoice(voice: PreparedVoice) {
        val preview = DmPayload("", replyTo = takeReply(), voice = MessageVoice("", "", "", voice.mime, voice.seconds, voice.wave))
        start(OutgoingMessage(Uuid.random().toString(), preview, progress = 0f, voice = voice))
    }

    private fun takeReply(): String? = replyingTo?.id.also { replyingTo = null }

    private fun queue(payload: DmPayload) {
        if (!payload.hasContent) return
        start(OutgoingMessage(Uuid.random().toString(), payload, payload = payload))
    }

    private fun start(message: OutgoingMessage) {
        firstUnread = null
        outgoing = outgoing + message
        transmit(message)
    }

    fun retry(message: OutgoingMessage) {
        val reset = message.copy(failed = null)
        update(message.id) { reset }
        transmit(reset)
    }

    fun discard(message: OutgoingMessage) {
        outgoing = outgoing.filter { it.id != message.id }
    }

    private fun update(id: String, change: (OutgoingMessage) -> OutgoingMessage) {
        outgoing = outgoing.map { if (it.id == id) change(it) else it }
    }

    private fun transmit(message: OutgoingMessage) {
        scope.launch {
            try {
                val payload = message.payload ?: upload(message)
                context = session.send(conversationId, device, payload, message.id)
                onSent()
                onChanged()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                update(message.id) { it.copy(failed = dmErrorMessage(failure), progress = null) }
            }
        }
    }

    /** Encrypts and uploads the attachment, then remembers the finished payload for retries. */
    private suspend fun upload(message: OutgoingMessage): DmPayload {
        val progress = { value: Float -> update(message.id) { it.copy(progress = value) } }
        val payload = when {
            message.file != null -> {
                val file = message.file
                val uploaded = session.uploadFile(conversationId, device, file.bytes, file.name, file.mime, file.width, file.height, progress)
                files.put(uploaded.id, file.bytes)
                message.preview.copy(file = uploaded)
            }
            message.voice != null -> {
                val voice = message.voice
                val uploaded = session.uploadVoice(conversationId, device, voice.bytes, voice.mime, voice.seconds, voice.wave, progress)
                files.put(uploaded.id, voice.bytes)
                message.preview.copy(voice = uploaded)
            }
            else -> message.preview
        }
        // Sent from now on without the bytes.
        update(message.id) { it.copy(payload = payload, file = null, voice = null, progress = null) }
        return payload
    }

    // ---- Message actions ----

    fun startEditing(message: DmMessage) {
        replyingTo = null
        editing = message
    }

    fun stopEditing() {
        editing = null
    }

    private fun edit(message: DmMessage, text: String) {
        val payload = message.payload ?: return
        val changed = payload.copy(text = text)
        if (!changed.hasContent || text == payload.text) {
            editing = null
            return
        }
        act {
            session.edit(conversationId, device, message.id, changed.encode())
            editing = null
            replace(message.copy(payload = changed, editedAt = message.editedAt ?: "now"))
            onChanged(message.id)
        }
    }

    fun delete(message: DmMessage) = act {
        session.api.remove(conversationId, message.id)
        messages = messages.filter { it.id != message.id }
        onSent()
    }

    /** Sets the viewer's reaction; choosing the current one removes it. */
    fun react(message: DmMessage, emoji: String) = act {
        val current = message.reactions.firstOrNull { it.userId == selfId }?.emoji
        val next = if (current == emoji) null else emoji
        session.api.react(conversationId, message.id, next)
        val others = message.reactions.filter { it.userId != selfId }
        replace(message.copy(reactions = others + listOfNotNull(next?.let { cc.ysocial.shared.dm.Reaction(selfId, it) })))
    }

    /** Votes for an option; the current one removes the vote. */
    fun vote(message: DmMessage, option: Int) = act {
        val current = message.votes.firstOrNull { it.userId == selfId }?.option
        val next = if (current == option) null else option
        session.api.vote(conversationId, message.id, next)
        val others = message.votes.filter { it.userId != selfId }
        replace(message.copy(votes = others + listOfNotNull(next?.let { cc.ysocial.shared.dm.PollVote(selfId, it) })))
    }

    private fun replace(message: DmMessage) {
        messages = messages.map { if (it.id == message.id) message else it }
    }

    /** What to report about a message: it, and up to five the same person wrote before. */
    fun report(message: DmMessage): ReportSubject.Message {
        fun DmMessage.reported() = ReportedMessage(id, payload?.summary().orEmpty())
        val before = messages
            .filter { it.senderId == message.senderId && it.payload != null && it.sequenceNumber < message.sequenceNumber }
            .takeLast(5)
        return ReportSubject.Message(conversationId, message.reported(), before.map { it.reported() })
    }

    // ---- Attachments and previews ----

    /** Decrypted bytes of a file or voice message, downloaded once and kept in memory. */
    suspend fun open(file: MessageFile): ByteArray = cached(file.id) { session.downloadFile(conversationId, file) }

    suspend fun open(voice: MessageVoice): ByteArray = cached(voice.id) { session.downloadVoice(conversationId, voice) }

    fun cachedFile(id: String): ByteArray? = files.get(id)

    private suspend fun cached(id: String, load: suspend () -> ByteArray): ByteArray {
        files.get(id)?.let { return it }
        val job = downloads.getOrPut(id) {
            // Never let this async fail. [scope] is a composition scope, and a failed async cancels
            // it (even if await() catches) and with it Compose's Recomposer. The UI then froze
            // silently. no crash, no log NOTHING. Errors go to the caller via getOrThrow() instead.
            // Bro this was such a pain to debug. I fucking hate my life - GaLiGrü whz (likebot)
            scope.async {
                try {
                    runCatching { load() }.onSuccess { files.put(id, it) }
                } finally {
                    downloads.remove(id)
                }
            }
        }
        return job.await().getOrThrow()
    }

    /** Loads a link's preview card once. */
    fun preview(url: String) {
        if (!previewJobs.add(url)) return
        scope.launch {
            previews[url] = try {
                session.api.linkPreview(url)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                null
            }
        }
    }

    /** A preview's `"image"` or `"icon"`. */
    suspend fun previewAsset(kind: String, url: String, key: String): ByteArray? = try {
        cached("preview:$kind:$key") { session.api.linkPreviewAsset(kind, url, key) }
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    }

    // ---- The conversation ----

    fun respond(accept: Boolean, onDeclined: () -> Unit) = act {
        session.api.respondToInvite(conversationId, device, accept)
        if (accept) onChanged() else onDeclined()
    }

    fun rename(name: String?) = act {
        session.api.rename(conversationId, name, device)
        onChanged()
        onSent()
    }

    fun addMembers(handles: List<String>, onDone: () -> Unit) = act {
        session.api.addMembers(conversationId, handles, device)
        onDone()
        onChanged()
    }

    fun removeMember(userId: String) = act {
        session.api.removeMember(conversationId, userId, device)
        onChanged()
    }

    fun makeOwner(userId: String) = act {
        session.api.makeOwner(conversationId, userId, device)
        onChanged()
    }

    fun leave(onLeft: () -> Unit) = act {
        session.api.leave(conversationId, device)
        onLeft()
    }

    fun clearActionError() {
        actionError = null
    }

    private suspend fun markRead() {
        val others = messages.filter { it.senderId != selfId && it.payload != null }.map { it.id }
        try {
            session.api.read(conversationId, device, others.takeLast(40))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Unread counts catch up on the next read.
        }
    }

    private fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        actionError = null
        scope.launch {
            try {
                block()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                actionError = dmErrorMessage(failure)
            } finally {
                busy = false
            }
        }
    }

    companion object {
        /** Pages to load at most to find the oldest unread message, or one to jump to. */
        private const val UNREAD_PAGES = 5
        private const val JUMP_PAGES = 40
        const val BYTE_LIMIT = DmCrypto.MESSAGE_BYTE_LIMIT
        const val FILE_LIMIT = DmPayload.FILE_SIZE - 16
    }
}
