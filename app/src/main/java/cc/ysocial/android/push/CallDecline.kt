package cc.ysocial.android.push

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import cc.ysocial.android.YsocialApp

/** "Decline" on a call's notification. */
class CallDecline : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val conversationId = intent.getStringExtra(EXTRA_CONVERSATION) ?: return
        NotificationManagerCompat.from(context).cancel(intent.getStringExtra(EXTRA_PATH), 0)
        val pending = goAsync()
        (context.applicationContext as YsocialApp).calls.decline(conversationId) { pending.finish() }
    }

    companion object {
        private const val EXTRA_CONVERSATION = "conversation"
        private const val EXTRA_PATH = "path"

        internal fun intent(context: Context, conversationId: String, path: String): PendingIntent = PendingIntent.getBroadcast(
            context,
            conversationId.hashCode(),
            Intent(context, CallDecline::class.java).putExtra(EXTRA_CONVERSATION, conversationId).putExtra(EXTRA_PATH, path),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
