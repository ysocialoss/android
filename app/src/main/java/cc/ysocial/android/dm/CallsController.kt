package cc.ysocial.android.dm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.ysocial.shared.api.DmEvent
import cc.ysocial.shared.contract.User
import cc.ysocial.shared.dm.DmCall
import cc.ysocial.shared.dm.DmCallsApi
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A call in a chat: who's in it, who it still rings for, and whether it rings here. */
data class ChatCall(
    val id: String,
    val conversationId: String,
    val startedBy: String,
    val participants: List<User>,
    val ringing: List<User>,
    val ringingMe: Boolean,
) {
    val caller: User? get() = participants.find { it.id == startedBy } ?: participants.firstOrNull()
}

/**
 * The calls going on in the viewer's chats, while the app is open. The DM socket says when one
 * changed; how long one rings is counted down here.
 */
class CallsController(
    private val api: DmCallsApi,
    private val scope: CoroutineScope,
    private val selfId: () -> String?,
) {
    private inner class Loaded(val call: DmCall, val at: Long) {
        fun shown(now: Long) = ChatCall(
            call.id,
            call.conversationId,
            call.startedBy,
            call.participants,
            call.ringing.filter { at + it.ringMs > now }.map { it.user },
            call.myRingMs?.let { at + it > now } == true && call.id !in answered,
        )

        fun nextChange(now: Long): Long? = (call.ringing.map { it.ringMs } + listOfNotNull(call.myRingMs)).map { at + it }.filter { it > now }.minOrNull()
    }

    /** Calls that rang here and were answered or declined. */
    private val answered = HashSet<String>()

    var calls by mutableStateOf<List<ChatCall>>(emptyList())
        private set

    private var loaded: List<Loaded> = emptyList()
    private var pollJob: Job? = null
    private var loadJob: Job? = null
    private var ringJob: Job? = null

    fun of(conversationId: String): ChatCall? = calls.find { it.conversationId == conversationId }

    fun onSocketEvent(event: DmEvent) {
        if (event == DmEvent.Ready || event is DmEvent.Event && event.type == "call") load()
    }

    /** Looks now and then, as long as the app is open and the account can use chats. */
    fun start() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (true) {
                load()
                delay(POLL_MS)
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
        loadJob?.cancel()
        replace(emptyList())
    }

    private fun load() {
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                val calls = api.calls()
                val now = System.currentTimeMillis()
                replace(calls.map { Loaded(it, now) })
            } catch (_: ApiError) {
                // The next look.
            }
        }
    }

    private fun replace(next: List<Loaded>) {
        loaded = next
        show()
    }

    private fun show() {
        ringJob?.cancel()
        val now = System.currentTimeMillis()
        calls = loaded.map { it.shown(now) }
        val next = loaded.mapNotNull { it.nextChange(now) }.minOrNull() ?: return
        ringJob = scope.launch {
            delay(next - now + 20)
            show()
        }
    }

    /** How long the chat's call still rings for the viewer, asked now. Null when it doesn't. */
    suspend fun ringing(conversationId: String): Long? = try {
        api.calls().find { it.conversationId == conversationId }?.myRingMs?.takeIf { it > 0 }
    } catch (_: ApiError) {
        null
    }

    /** Stops ringing here: it was answered or declined. */
    fun quiet(conversationId: String) {
        loaded.filter { it.call.conversationId == conversationId }.forEach { answered += it.call.id }
        show()
    }

    fun decline(conversationId: String, then: () -> Unit = {}) {
        quiet(conversationId)
        scope.launch {
            try {
                api.decline(conversationId)
            } catch (_: ApiError) {
                // It stops ringing by itself.
            } finally {
                then()
            }
        }
    }

    /** The viewer hung up. */
    fun left(conversationId: String) {
        quiet(conversationId)
        val self = selfId()
        replace(
            loaded.mapNotNull {
                if (it.call.conversationId != conversationId) return@mapNotNull it
                val people = it.call.participants.filter { person -> person.id != self }
                if (people.isEmpty()) null else Loaded(it.call.copy(participants = people), it.at)
            },
        )
    }

    private companion object {
        const val POLL_MS = 30_000L
    }
}
