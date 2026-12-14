package cc.ysocial.android.home

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Where someone stopped reading a feed: the post at the top of the screen, how far it was scrolled
 * out, and the newest post they had seen.
 */
data class FeedPosition(val postId: String, val offset: Int, val head: String?)

/** Remembers the place in the Following feed, per account, so it continues there after a restart. */
class FollowingPosition(private val prefs: SharedPreferences) {

    fun read(viewerId: String): FeedPosition? {
        val parts = prefs.getString(viewerId, null)?.split('|') ?: return null
        val offset = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return FeedPosition(parts[0], offset, parts.getOrNull(2)?.ifEmpty { null })
    }

    fun write(viewerId: String, position: FeedPosition?) = prefs.edit {
        if (position == null) remove(viewerId) else putString(viewerId, "${position.postId}|${position.offset}|${position.head.orEmpty()}")
    }

    companion object {
        fun create(context: Context) = FollowingPosition(context.getSharedPreferences("following_position", Context.MODE_PRIVATE))
    }
}
