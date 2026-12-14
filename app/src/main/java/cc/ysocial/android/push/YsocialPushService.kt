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
        notification.show(applicationContext)
    }

    override fun onRegistrationFailed(reason: FailedReason, instance: String) = push.onRegistrationFailed()

    override fun onUnregistered(instance: String) = push.onUnregistered()
}
