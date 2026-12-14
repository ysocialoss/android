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

/** What the server sends for a notification. [path] is the page of the site it's about. */
internal data class PushNotification(val id: String, val title: String, val body: String, val path: String) {

    private val isMessage get() = path.startsWith("/messages")

    fun show(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val channel = if (isMessage) CHANNEL_MESSAGES else CHANNEL_ACTIVITY
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(channel, if (isMessage) NotificationManagerCompat.IMPORTANCE_HIGH else NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(if (isMessage) R.string.push_channel_messages else R.string.push_channel_activity))
                .build(),
        )
        val open = Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN)
            .putExtra(EXTRA_PATH, path)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(LucideR.drawable.lucide_ic_bell)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(if (isMessage) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_SOCIAL)
            .setContentIntent(
                PendingIntent.getActivity(context, id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            .setAutoCancel(true)
            .build()
        // One per conversation; anything else is its own.
        manager.notify(if (isMessage) path else id, 0, notification)
    }

    companion object {
        const val ACTION_OPEN = "cc.ysocial.android.OPEN_NOTIFICATION"
        const val EXTRA_PATH = "path"
        private const val CHANNEL_MESSAGES = "messages"
        private const val CHANNEL_ACTIVITY = "activity"

        /** Null when [json] isn't a notification. */
        fun parse(json: String): PushNotification? = runCatching {
            val content = JSONObject(json)
            PushNotification(
                id = content.getString("id"),
                title = content.getString("title"),
                body = content.optString("body"),
                path = content.getString("url").takeIf { it.startsWith("/") } ?: "/",
            )
        }.getOrNull()
    }
}

/** A place in the app that a notification leads to. */
internal sealed interface OpenTarget {
    data class Post(val id: String) : OpenTarget
    data class Profile(val handle: String) : OpenTarget

    /** Null: the list of conversations. */
    data class Messages(val conversationId: String?) : OpenTarget

    companion object {
        fun of(path: String): OpenTarget? {
            val parts = path.substringBefore('?').split('/').filter { it.isNotEmpty() }
            return when {
                parts.size == 2 && parts[0] == "posts" -> Post(parts[1])
                parts.size == 1 && parts[0].length > 1 && parts[0][0] == '@' -> Profile(parts[0].drop(1))
                parts.firstOrNull() == "messages" -> Messages(parts.getOrNull(1))
                else -> null
            }
        }
    }
}
