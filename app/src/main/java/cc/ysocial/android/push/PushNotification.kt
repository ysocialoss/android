package cc.ysocial.android.push

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.Manifest
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cc.ysocial.android.MainActivity
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.flow.filter
import org.json.JSONObject
import android.app.Notification
import android.media.AudioAttributes
import androidx.core.net.toUri
import cc.ysocial.shared.api.InvitesApi

/**
 * What the server sends for a notification. [path] is the page of the site it's about. With a
 * [chatRecipient] it's a message to that account, which this phone may read with its own keys.
 */
internal data class PushNotification(
    val id: String,
    val title: String,
    val body: String,
    val path: String,
    val chatRecipient: String? = null,
    /** Where it happened, if that isn't clear. */
    val subText: String? = null,
) {
    val isMessage get() = path.startsWith("/messages")

    /** The chat it's about. */
    val conversationId: String? get() = (OpenTarget.of(path) as? OpenTarget.Messages)?.conversationId

    fun show(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        if (!allowed(context)) return
        val channel = if (isMessage) CHANNEL_MESSAGES else CHANNEL_ACTIVITY
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(channel, if (isMessage) NotificationManagerCompat.IMPORTANCE_HIGH else NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(if (isMessage) R.string.push_channel_messages else R.string.push_channel_activity))
                .build(),
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(LucideR.drawable.lucide_ic_bell)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(subText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(if (isMessage) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_SOCIAL)
            .setContentIntent(open(context, path))
            .setAutoCancel(true)
            .build()
        // One per conversation; anything else is its own.
        manager.notify(if (isMessage) path else id, 0, notification)
    }

    /** Rings for a call in the chat for [ringMs], with buttons to answer and decline. */
    fun showCall(context: Context, conversationId: String, ringMs: Long) {
        if (!allowed(context)) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_CALLS, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.push_channel_calls))
                .setSound(
                    "android.resource://${context.packageName}/${R.raw.ringtone}".toUri(),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                .setVibrationEnabled(true)
                .setVibrationPattern(longArrayOf(0, 900, 1_100, 900, 1_100, 900, 1_100))
                .build(),
        )
        val show = open(context, path)
        val notification = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(LucideR.drawable.lucide_ic_phone)
            .setContentTitle(body)
            .setContentText(context.getString(R.string.call_incoming))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(show)
            // Keeps it on top of other apps as long as it rings.
            .setFullScreenIntent(show, true)
            .addAction(0, context.getString(R.string.decline), CallDecline.intent(context, conversationId, path))
            .addAction(0, context.getString(R.string.accept), open(context, "$path?$ANSWER"))
            .setTimeoutAfter(ringMs)
            .setAutoCancel(true)
            .setOngoing(true)
            .build()
            // The sound goes on until it's answered, declined or over.
            .apply { flags = flags or Notification.FLAG_INSISTENT }
        manager.notify(path, 0, notification)
    }

    private fun allowed(context: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val ACTION_OPEN = "cc.ysocial.android.OPEN_NOTIFICATION"
        const val EXTRA_PATH = "path"
        private const val CHANNEL_MESSAGES = "messages"
        private const val CHANNEL_ACTIVITY = "activity"
        private const val CHANNEL_CALLS = "calls"
        internal const val ANSWER = "answer=1"

        private fun open(context: Context, path: String): PendingIntent = PendingIntent.getActivity(
            context,
            path.hashCode(),
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN)
                .putExtra(EXTRA_PATH, path)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** Removes what's shown about a chat that's open now. */
        fun clear(context: Context, conversationId: String) = NotificationManagerCompat.from(context).cancel("/messages/$conversationId", 0)

        /** Null when [json] isn't a notification. */
        fun parse(json: String): PushNotification? = runCatching {
            val content = JSONObject(json)
            PushNotification(
                id = content.getString("id"),
                title = content.getString("title"),
                body = content.optString("body"),
                path = content.getString("url").takeIf { it.startsWith("/") } ?: "/",
                chatRecipient = content.optString("chatRecipient").ifEmpty { null },
            )
        }.getOrNull()
    }
}

/** A place in the app that a notification leads to. */
internal sealed interface OpenTarget {
    data class Post(val id: String) : OpenTarget
    data class Profile(val handle: String) : OpenTarget

    /** Null: the list of conversations. With [answer] the chat's call is joined too. */
    data class Messages(val conversationId: String?, val answer: Boolean = false) : OpenTarget

    data class Invite(val code: String) : OpenTarget

    companion object {
        fun of(path: String): OpenTarget? {
            val parts = path.substringBefore('?').split('/').filter { it.isNotEmpty() }
            return when {
                parts.size == 2 && parts[0] == "posts" -> Post(parts[1])
                parts.size == 1 && parts[0].length > 1 && parts[0][0] == '@' -> Profile(parts[0].drop(1))
                parts.size == 2 && parts[0] == "invite" -> InvitesApi.codeIn(parts[1])?.let(::Invite)
                parts.firstOrNull() == "messages" -> Messages(parts.getOrNull(1), answer = path.substringAfter('?', "") == PushNotification.ANSWER)
                else -> null
            }
        }
    }
}
