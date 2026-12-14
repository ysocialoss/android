package cc.ysocial.android.dm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.ysocial.shared.api.DmEvent
import cc.ysocial.shared.api.GifsApi
import cc.ysocial.shared.dm.DirectoryDevice
import cc.ysocial.shared.dm.DmPreferences
import cc.ysocial.shared.dm.RecoveryFileException
import cc.ysocial.shared.dm.RecoveryKey
import cc.ysocial.shared.dm.ApprovalRequest
import cc.ysocial.shared.dm.Conversation
import cc.ysocial.shared.dm.DeviceState
import cc.ysocial.shared.dm.DeviceTrustException
import cc.ysocial.shared.dm.DmApi
import cc.ysocial.shared.dm.DmSession
import cc.ysocial.shared.dm.DmTrust
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import cc.ysocial.shared.api.SuggestionsApi
import cc.ysocial.shared.dm.ConversationContext
import cc.ysocial.shared.dm.OpenedNotification

sealed interface DmState {
    /** Signed out, or the account can't message (waitlisted or banned). */
    data object Off : DmState

    data object Loading : DmState

    data class Failed(val message: String) : DmState

    data class Device(val device: DeviceState) : DmState
}

/** An unsent message: its text, and the file to send with it. */
class Draft {
    var text by mutableStateOf("")
    var file by mutableStateOf<PreparedFile?>(null)
}

/** Something changed in a conversation; an open thread loads what's new. Null: anything may have. */
data class ConversationChange(val id: String?, val messageId: String? = null)

/**
 * Messages for the signed-in account: this phone's DM device, the conversation list, and which
 * chat is open. Keys and verification are in the shared [DmSession]; live events come from the
 * DM socket through [onSocketEvent].
 */
class DmController(
    private val api: DmApi,
    private val trust: DmTrust,
    private val scope: CoroutineScope,
    val gifs: GifsApi,
    /** Finds people to write to. */
    val suggestions: SuggestionsApi,
    val baseUrl: String,
    private val deviceLabel: String,
    private val deviceKind: String,
    /** Off on Do Not Disturb. */
    private val soundAllowed: () -> Boolean,
    private val playSound: () -> Unit,
) {
    /** Messages settings (devices, recovery key, preferences), shown over the tabs. */
    var settingsOpen by mutableStateOf(false)
        private set
    var preferences by mutableStateOf<DmPreferences?>(null)
        private set

    /** A recovery key waiting to be saved by the user before it's activated. */
    var pendingRecovery by mutableStateOf<RecoveryKey?>(null)
        private set

    /** Sharing older messages with the account's other devices. */
    var backfilling by mutableStateOf(false)
        private set
    var backfilled by mutableStateOf(0)
        private set
    private var backfillKey: String? = null
    private var backfillJob: Job? = null

    /** Shown once after an action, e.g. "Recovery key saved". */
    var notice by mutableStateOf<String?>(null)

    var session: DmSession? = null
        private set
    var state by mutableStateOf<DmState>(DmState.Off)
        private set
    var conversations by mutableStateOf<List<Conversation>>(emptyList())
        private set
    var listError by mutableStateOf<String?>(null)
        private set

    /** [conversations] has been loaded (or failed) at least once; until then it's unknown, not empty. */
    var conversationsLoaded by mutableStateOf(false)
        private set

    /** Unread messages in all chats, for the tab's badge. Known even before this phone's keys are set up. */
    var unreadCount by mutableIntStateOf(0)
        private set
    private var unreadKnown = false
    private var unreadJob: Job? = null
    var busy by mutableStateOf(false)
        private set
    var actionError by mutableStateOf<String?>(null)
        private set

    /** The open chat, shown over the tabs. */
    var openConversationId by mutableStateOf<String?>(null)
        private set

    /** Who is typing, by conversation id. Entries expire after a few seconds. */
    val typing = mutableStateMapOf<String, Set<String>>()

    private val _changes = MutableSharedFlow<ConversationChange>(extraBufferCapacity = 64)
    val changes: SharedFlow<ConversationChange> = _changes

    private var loadJob: Job? = null
    private var listJob: Job? = null
    private val typingJobs = mutableMapOf<String, Job>()

    val ready: DeviceState.Ready? get() = (state as? DmState.Device)?.device as? DeviceState.Ready

    /** The signed-in account changed. Null when it can't message. */
    fun viewerChanged(userId: String?) {
        if (userId == session?.userId && state !is DmState.Off) return
        loadJob?.cancel()
        listJob?.cancel()
        conversations = emptyList()
        conversationsLoaded = false
        listError = null
        openConversationId = null
        settingsOpen = false
        preferences = null
        pendingRecovery = null
        backfillJob?.cancel()
        backfillKey = null
        typing.clear()
        drafts.clear()
        historyShared.clear()
        unreadJob?.cancel()
        unreadCount = 0
        unreadKnown = false
        session = userId?.let { DmSession(api, trust, it) }
        state = if (userId == null) DmState.Off else DmState.Loading
        if (userId != null) {
            refresh()
            refreshUnread()
        }
    }

    /**
     * Reads the message a notification is about with this phone's keys, also before the app was
     * opened. Null when that isn't possible: then nobody learns more than "New message".
     */
    suspend fun preview(notificationId: String, userId: String): OpenedNotification? = try {
        val device = trust.localDevice(userId)
        if (device == null) null else (session?.takeIf { it.userId == userId } ?: DmSession(api, trust, userId)).openNotification(notificationId, device)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    /** Counts the unread messages again; several calls in a row count once. */
    fun refreshUnread() {
        if (session == null) return
        unreadJob?.cancel()
        unreadJob = scope.launch {
            delay(UNREAD_DEBOUNCE_MS)
            try {
                unreadCount = api.unread().unread
                unreadKnown = true
            } catch (_: ApiError) {
                // The next event or check updates it.
            }
        }
    }

    /** Reads this device's state again and, once ready, the conversations. */
    fun refresh(quiet: Boolean = false) {
        val session = session ?: return
        loadJob?.cancel()
        if (!quiet && state !is DmState.Device) state = DmState.Loading
        loadJob = scope.launch {
            state = try {
                DmState.Device(session.deviceState(deviceLabel, deviceKind))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (quiet && state is DmState.Device) return@launch
                DmState.Failed(dmErrorMessage(error))
            }
            if (ready != null) {
                loadConversations()
                backfillOthers()
            }
        }
    }

    /**
     * Shares messages this device can read with the account's other verified devices that are
     * missing them, whenever that set changes (like the web client does).
     */
    private fun backfillOthers() {
        val ready = ready ?: return
        val session = session ?: return
        val targets = ready.backfillTargets
        val key = ready.device.id + ":" + targets.map { it.id }.sorted().joinToString(",")
        if (targets.isEmpty() || key == backfillKey) return
        backfillKey = key
        backfillJob?.cancel()
        backfillJob = scope.launch {
            backfilling = true
            var total = 0
            try {
                for (target in targets) {
                    try {
                        total += session.backfill(ready.device, target)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        // The next change of devices tries again.
                    }
                }
                backfilled = total
            } finally {
                backfilling = false
            }
        }
    }

    fun openSettings() {
        settingsOpen = true
        loadPreferences()
        refresh(quiet = true)
    }

    fun closeSettings() {
        settingsOpen = false
    }

    fun loadPreferences() {
        scope.launch {
            try {
                preferences = api.preferences()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Shown as loading; opening settings again retries.
            }
        }
    }

    /** Turning Messages off hides the account from new chats; existing ones stay readable. */
    fun setMessaging(enabled: Boolean) = act {
        val device = ready?.device ?: return@act
        api.setMessaging(device, enabled)
        preferences = (preferences ?: DmPreferences()).copy(enabled = enabled)
        loadConversations()
    }

    fun setReadReceipts(enabled: Boolean) = act {
        api.setReadReceipts(enabled)
        preferences = (preferences ?: DmPreferences()).copy(readReceipts = enabled)
    }

    fun renameDevice(target: DirectoryDevice, label: String) = act {
        val ready = ready ?: return@act
        session?.renameDevice(ready.device, target.id, label)
        refresh(quiet = true)
    }

    fun revokeDevice(target: DirectoryDevice) = act {
        val ready = ready ?: return@act
        session?.revokeDevice(ready.device, target.id)
        refresh(quiet = true)
    }

    /** Makes a recovery key file for the user to save; [activateRecovery] once it is saved. */
    fun prepareRecovery(onReady: (RecoveryKey) -> Unit) = act {
        val key = session?.prepareRecovery() ?: return@act
        pendingRecovery = key
        onReady(key)
    }

    fun cancelRecovery() {
        pendingRecovery = null
    }

    /** The file was saved: register the key, retiring the previous one. */
    fun activateRecovery() = act {
        val ready = ready ?: return@act
        val key = pendingRecovery ?: return@act
        session?.activateRecovery(ready.device, key, ready.recovery)
        pendingRecovery = null
        notice = "Recovery key saved. Keep the file somewhere safe."
        refresh(quiet = true)
    }

    /** Approves this (pending) phone with a recovery key file's contents. */
    fun restoreRecovery(fileText: String) = act {
        val pending = (state as? DmState.Device)?.device as? DeviceState.Pending ?: return@act
        session?.restoreFromRecovery(pending.device, fileText)
        refresh()
    }

    /** Lost every verified device: start a new chat identity here. */
    fun resetIdentity() = act {
        val session = session ?: return@act
        val (device, root) = when (val current = (state as? DmState.Device)?.device) {
            is DeviceState.Pending -> current.device to current.root
            is DeviceState.DeviceLimit -> current.device to (current.root ?: return@act)
            else -> return@act
        }
        session.resetIdentity(device, deviceLabel, deviceKind, root)
        refresh()
    }

    /** Starts a group with [handles] and opens it. */
    fun startGroup(handles: List<String>, name: String?, onDone: () -> Unit) = act {
        val ready = ready ?: return@act
        val id = api.createGroup(handles, name, ready.device)
        onDone()
        open(id)
        loadConversations()
    }

    /** Muted, a conversation sends no notifications and doesn't ring. */
    fun setMuted(id: String, muted: Boolean) {
        val before = conversations
        conversations = before.map { if (it.id == id) it.copy(muted = muted) else it }
        scope.launch {
            try {
                api.setMuted(id, muted)
            } catch (error: ApiError) {
                conversations = conversations.map { if (it.id == id) it.copy(muted = !muted) else it }
                listError = dmErrorMessage(error)
            }
        }
    }

    /** More is unread than what waits under the requests. */
    val canReadAll: Boolean
        get() {
            val selfId = ready?.device?.userId ?: return false
            return conversations.any { it.isUnreadFor(selfId) } ||
                unreadKnown && unreadCount > conversations.filter { it.isRequestFor(selfId) }.sumOf { it.unread }
        }

    /** Marks every chat as read, except requests. */
    fun readAll() = act {
        val ready = ready ?: return@act
        api.readAll(ready.device)
        val selfId = ready.device.userId
        conversations = conversations.map { if (it.isRequestFor(selfId)) it else it.copy(unread = 0) }
        refreshUnread()
        loadConversations()
    }

    /** Leaves a group from the list. */
    fun leaveGroup(id: String) = act {
        val ready = ready ?: return@act
        api.leave(id, ready.device)
        if (openConversationId == id) openConversationId = null
        loadConversations()
    }

    /** Hides a conversation until something new arrives. */
    fun closeConversation(id: String) = act {
        val ready = ready ?: return@act
        api.close(id, ready.device)
        if (openConversationId == id) openConversationId = null
        loadConversations()
    }

    /** Undoes declining a message request. */
    fun unblock(id: String) = act {
        val ready = ready ?: return@act
        api.unblock(id, ready.device)
        loadConversations()
        _changes.tryEmit(ConversationChange(id))
    }

    /** The thread left the conversation or declined it: close it and reload the list. */
    fun left() {
        openConversationId = null
        loadConversations()
    }

    fun loadConversations() {
        val session = session ?: return
        val device = ready?.device ?: return
        listJob?.cancel()
        listJob = scope.launch {
            try {
                conversations = session.conversations(device)
                listError = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                listError = dmErrorMessage(error)
            }
            conversationsLoaded = true
        }
    }

    fun approve(request: ApprovalRequest) = act {
        val ready = ready ?: return@act
        session?.approve(ready.device, request)
        refresh(quiet = true)
    }

    fun confirmIdentity() = act {
        val confirm = (state as? DmState.Device)?.device as? DeviceState.Confirm ?: return@act
        session?.confirmOwnIdentity(confirm)
        refresh(quiet = true)
    }

    /** After this phone was removed: forget its keys and register a new device. */
    fun setUpAgain() = act {
        val revoked = (state as? DmState.Device)?.device as? DeviceState.Revoked ?: return@act
        session?.forgetDevice(revoked.device)
        refresh()
    }

    /** Starts (or finds) the direct chat with [handle] and opens it. */
    fun startConversation(handle: String, onFailed: ((String) -> Unit)? = null, onDone: () -> Unit) = act(onFailed) {
        val ready = ready ?: return@act
        val id = session?.open(ready.device, handle) ?: return@act
        onDone()
        open(id)
        loadConversations()
    }

    /** Opens a conversation, with [info] at who's in it. */
    fun open(id: String, info: Boolean = false) {
        openInfo = info
        openConversationId = id
    }

    private val drafts = HashMap<String, Draft>()

    /** What's typed in a conversation but not sent yet; kept while the app runs. */
    fun draft(conversationId: String): Draft = drafts.getOrPut(conversationId) { Draft() }

    private val historyShared = HashSet<String>()

    /**
     * Gives people who were added to a group later the messages from before, once per device of
     * theirs: the server can't, it only has them encrypted for those who were there.
     */
    fun shareHistory(context: ConversationContext) {
        val device = ready?.device ?: return
        val session = session ?: return
        if (!context.isGroup || context.self.status != "accepted") return
        val accepted = context.members.filter { it.status == "accepted" && it.id != device.userId }.mapTo(HashSet()) { it.id }
        val targets = context.recipients.filter { it.userId in accepted && historyShared.add("${context.id}:${it.id}") }
        if (targets.isEmpty()) return
        scope.launch {
            for (target in targets) {
                try {
                    session.shareGroupHistory(device, context.id, target)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    historyShared.remove("${context.id}:${target.id}")
                }
            }
        }
    }

    private val announced = HashSet<String>()

    /**
     * Plays the message sound for a new message in a chat that isn't open. Not in muted chats, and
     * in groups only when it mentions the viewer.
     */
    private fun announce(conversationId: String) {
        val device = ready?.device ?: return
        val session = session ?: return
        if (openConversationId == conversationId || !soundAllowed()) return
        scope.launch {
            try {
                if (conversations.find { it.id == conversationId }?.muted == true) return@launch
                val context = session.context(conversationId, device)
                val newest = api.messages(conversationId, device).messages.lastOrNull() ?: return@launch
                if (newest.senderId == device.userId || !announced.add(newest.id)) return@launch
                val message = session.decrypt(context, device, listOf(newest)).single()
                val text = message.payload?.text ?: return@launch
                if (System.currentTimeMillis() - message.createdAtMillis > SOUND_MAX_AGE_MS) return@launch
                if (context.isGroup && !mentions(text, context.self.handle)) return@launch
                playSound()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // No sound then.
            }
        }
    }

    fun close() {
        openConversationId = null
        loadConversations()
    }

    /** Whether the conversation was opened for its info. */
    var openInfo = false
        private set

    fun clearActionError() {
        actionError = null
    }

    fun onSocketEvent(event: DmEvent) {
        if (event == DmEvent.Ready || (event is DmEvent.Event && event.type in UnreadEvents)) refreshUnread()
        when (event) {
            // Reconnected: events may have been missed.
            DmEvent.Ready -> if (ready != null) {
                loadConversations()
                _changes.tryEmit(ConversationChange(null))
            }
            is DmEvent.Disconnected -> Unit
            is DmEvent.Event -> {
                val id = event.string("id")
                when (event.type) {
                    "devices" -> refresh(quiet = true)
                    "conversation" -> {
                        loadConversations()
                        val message = event.string("message")
                        _changes.tryEmit(ConversationChange(id, message))
                        // New messages come without a message id; edits, reads and changed members say so.
                        val arrived = message == null && !event.flag("read") && !event.flag("receipts") && !event.flag("roster")
                        if (id != null && arrived) announce(id)
                    }
                    "typing" -> {
                        val userId = event.string("userId")
                        if (id != null && userId != null) showTyping(id, userId)
                    }
                }
            }
        }
    }

    private fun showTyping(conversationId: String, userId: String) {
        typing[conversationId] = (typing[conversationId] ?: emptySet()) + userId
        val key = "$conversationId:$userId"
        typingJobs[key]?.cancel()
        typingJobs[key] = scope.launch {
            delay(TYPING_VISIBLE_MS)
            typing[conversationId] = (typing[conversationId] ?: emptySet()) - userId
            typingJobs.remove(key)
        }
    }

    /** A new message from [userId] ends their typing indicator. */
    fun stopTyping(conversationId: String, userId: String) {
        typingJobs.remove("$conversationId:$userId")?.cancel()
        typing[conversationId] = (typing[conversationId] ?: emptySet()) - userId
    }

    private fun act(onFailed: ((String) -> Unit)? = null, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        actionError = null
        scope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (onFailed != null) onFailed(dmErrorMessage(error)) else actionError = dmErrorMessage(error)
            } finally {
                busy = false
            }
        }
    }

    private companion object {
        const val TYPING_VISIBLE_MS = 5_000L
        const val UNREAD_DEBOUNCE_MS = 120L
        const val SOUND_MAX_AGE_MS = 60_000L

        // Messages came in or were read, or the viewer changed which notifications they get.
        val UnreadEvents = setOf("conversation", "notifications")
    }
}

/** Whether [text] mentions @[handle]. */
internal fun mentions(text: String, handle: String): Boolean =
    Regex("(?<![\\p{L}\\p{N}_@/.])@${Regex.escape(handle)}(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE).containsMatchIn(text)

/** A sentence for a failed DM action, like the web client's messages. */
fun dmErrorMessage(error: Throwable): String = when (error) {
    is DeviceTrustException -> error.message ?: "Something couldn't be verified."
    is RecoveryFileException -> error.message ?: "This is not a recovery key file."
    is ApiError -> dmApiMessages[error.code] ?: when {
        error.status == 0 || error.code == "network_unavailable" -> "Couldn't reach Messages. Check your connection and try again."
        error.status == 429 -> "You're doing that too often. Try again in a moment."
        else -> "Something went wrong in Messages (${error.traceCode})."
    }
    is IllegalArgumentException -> error.message ?: "That message can't be sent."
    else -> "Something went wrong in Messages. Try again."
}

private val dmApiMessages = mapOf(
    "dm_user_not_found" to "No available user has that handle.",
    "dm_self" to "Choose someone other than yourself.",
    "dm_identity_changed" to "The account's chat identity changed. Reload Messages and try again.",
    "dm_device_limit" to "This account has reached its device limit.",
    "dm_device_unverified" to "This phone needs to be approved first.",
    "invalid_dm_device_access" to "Couldn't verify this phone. Check that its clock is set correctly.",
    "dm_device_not_found" to "The device request has expired.",
    "dm_device_unavailable" to "The device request has expired or was removed.",
    "dm_device_revoked" to "This phone was removed from Messages.",
    "dm_conversation_not_found" to "This conversation is unavailable.",
    "dm_conversation_unavailable" to "This conversation is unavailable.",
    "dm_recipient_not_enrolled" to "The other person needs to open Messages first.",
    "dm_invite_required" to "Messages are available after the invite is accepted.",
    "dm_request_limit" to "You've sent the 3 messages a request allows. You can write again once they accept.",
    "dm_opted_out" to "Messages are turned off for your account.",
    "dm_recipient_opted_out" to "This person has turned off Messages.",
    "dm_blocked" to "Messages between you and this person are turned off.",
    "dm_invite_already_answered" to "This invite has already been answered.",
    "dm_device_roster_changed" to "The verified devices changed. Send again to use the current list.",
    "dm_attachment_limit" to "Too many files are still uploading. Send or wait for them first.",
    "dm_attachment_not_found" to "This file is no longer available.",
    "dm_attachment_unavailable" to "Files can't be sent right now.",
    "dm_block_owner_required" to "Only the person who declined this chat can turn it back on.",
    "dm_group_forbidden" to "Only group owners can do that.",
    "dm_group_limit" to "Groups can have up to 10 people.",
    "dm_group_required" to "That only works in groups.",
    "dm_member_not_found" to "That person isn't in this group.",
    "dm_message_not_found" to "This message was deleted.",
    "dm_message_owner_required" to "You can only change your own messages.",
    "dm_message_id_used" to "This message was already sent.",
    "dm_invite_recipient_required" to "Only the person invited can answer this.",
    "invalid_dm_reaction" to "That reaction isn't available.",
)
