package cc.ysocial.android.voicechat

import kotlin.math.ceil
import org.json.JSONArray
import org.json.JSONObject

enum class VoiceChatStatus {
    Connecting, Live, Reconnecting, Ended, Failed;

    val active: Boolean get() = this == Connecting || this == Live || this == Reconnecting
}

/**
 * A voice chat to join: the one of a post, started by [hostId], or a call in a chat
 * ([conversationId]), which has no host. With [start] the call is started if there's none.
 */
data class VoiceChatTarget(
    val postId: String,
    val title: String,
    val hostId: String,
    val conversationId: String? = null,
    val start: Boolean = false,
) {
    val isCall: Boolean get() = conversationId != null

    fun sameAs(other: VoiceChatTarget) = postId == other.postId && conversationId == other.conversationId

    companion object {
        fun call(conversationId: String, title: String, start: Boolean) = VoiceChatTarget("", title, "", conversationId, start)
    }
}

/** Someone in the chat. [volume] (0 to 4, 1 is normal) and [mutedForMe] are only this phone's. */
data class VoiceChatPerson(
    val id: String,
    val name: String,
    val handle: String,
    val avatarUrl: String?,
    val local: Boolean,
    val speaking: Boolean,
    val muted: Boolean,
    /** Hears nobody. */
    val deafened: Boolean,
    /** Muted for everyone by the host. */
    val hostMuted: Boolean,
    /** Who in the chat voted to remove them. */
    val kickVoters: List<String>,
    val volume: Float,
    val mutedForMe: Boolean,
    /** Shares their screen. */
    val streaming: Boolean = false,
)

/** The voice chat this phone is in, or why it isn't anymore. */
data class VoiceChatSession(
    val target: VoiceChatTarget,
    val status: VoiceChatStatus,
    val people: List<VoiceChatPerson> = emptyList(),
    val muted: Boolean = false,
    val deafened: Boolean = false,
    /** The host muted us: the microphone stays off until they undo it. */
    val hostMuted: Boolean = false,
    /** The viewer shares their screen. */
    val sharing: Boolean = false,
    /** Whose screen the viewer watches. */
    val watching: String? = null,
    val streams: List<VoiceChatStream> = emptyList(),
    /** Why something went wrong, also while the chat goes on. */
    val error: String? = null,
)

/** How many votes remove someone from a chat of [people], or null when there are too few to vote. */
internal fun kickVotesNeeded(people: Int): Int? {
    val others = people - 1
    val needed = maxOf(2, ceil(others * 0.75).toInt())
    return needed.takeIf { others >= it }
}

/** Reads what the server says about someone: `{handle, avatarUrl}`. */
internal fun parsePersonMetadata(metadata: String?): Pair<String, String?> {
    val json = metadata?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return "" to null
    return json.optString("handle") to (json.opt("avatarUrl") as? String)
}

internal fun parseVoters(value: String?): List<String> {
    val ids = value?.let { runCatching { JSONArray(it) }.getOrNull() } ?: return emptyList()
    return (0 until ids.length()).mapNotNull { ids.opt(it) as? String }
}
