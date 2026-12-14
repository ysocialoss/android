package cc.ysocial.android.push

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import cc.ysocial.android.YsocialApp
import cc.ysocial.shared.api.PushKeys
import cc.ysocial.shared.api.PushSubscription
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import cc.ysocial.android.dm.label
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Gets this phone's push address and what's sent to it, already decrypted. */
class YsocialPushService : PushService() {
    private val push get() = (application as YsocialApp).push

    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        val keys = endpoint.pubKeySet ?: return push.onRegistrationFailed()
        push.onEndpoint(PushSubscription(endpoint.url, PushKeys(p256dh = keys.pubKey, auth = keys.auth)))
    }

    override fun onMessage(message: PushMessage, instance: String) {
        if (!message.decrypted || !push.enabled) return
        val notification = PushNotification.parse(message.content.decodeToString()) ?: return
        // Someone using the app sees it there, live.
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val app = application as YsocialApp
        app.scope.launch {
            val shown = withTimeoutOrNull(READ_MS) { read(app, notification) }
            if (shown == null) notification.show(app)
        }
    }

    /** Shows more than the server can say: that someone is calling, or what a message says. Null when it didn't. */
    private suspend fun read(app: YsocialApp, notification: PushNotification): Unit? {
        val conversationId = notification.conversationId ?: return null
        val recipient = notification.chatRecipient
        if (recipient == null) {
            val ringMs = app.calls.ringing(conversationId) ?: return null
            return notification.showCall(app, conversationId, ringMs)
        }
        val opened = app.dm.preview(notification.id, recipient) ?: return null
        val text = opened.payload.label(app).replace(Regex("\\s+"), " ").trim().ifEmpty { return null }
        val author = opened.author.displayName.ifBlank { opened.author.handle }
        // In a group the server's text names it: "New message in Book club".
        val shown = if (opened.group) notification.copy(title = author, body = text, subText = notification.body) else notification.copy(title = author, body = text)
        return shown.show(app)
    }

    override fun onRegistrationFailed(reason: FailedReason, instance: String) = push.onRegistrationFailed()

    override fun onUnregistered(instance: String) = push.onUnregistered()

    private companion object {
        /** A phone that just woke up for this doesn't stay awake long. */
        const val READ_MS = 8_000L
    }
}
