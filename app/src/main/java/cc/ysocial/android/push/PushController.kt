package cc.ysocial.android.push

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import cc.ysocial.android.R
import cc.ysocial.shared.api.NotificationSettingsApi
import cc.ysocial.shared.api.PushSubscription
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.unifiedpush.android.connector.UnifiedPush

/**
 * This phone's push notifications. The server sends them as Web Push, as it does to browsers;
 * Google's push service takes those too and hands them to the app ([YsocialPushService]), still
 * encrypted for this phone. Phones without Google's services can't get them.
 *
 * The server ties a subscription to the session that made it, so signing out ends it.
 */
class PushController(
    private val context: Context,
    private val api: NotificationSettingsApi,
    private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("push", Context.MODE_PRIVATE)
    private var timeout: Job? = null

    /** Whether this phone gets notifications, as far as it knows. */
    var enabled by mutableStateOf(prefs.getBoolean(KEY_ON, false))
        private set

    /** Turning on or off. */
    var busy by mutableStateOf(false)
        private set

    /** Why the last attempt failed. */
    @get:StringRes
    var problem by mutableStateOf<Int?>(null)
        private set

    val supported: Boolean by lazy {
        runCatching { context.packageManager.getPackageInfo("com.google.android.gms", 0) }.isSuccess
    }

    val endpoint: String? get() = prefs.getString(KEY_ENDPOINT, null)

    /** Registers again when the app starts, in case the endpoint changed or the server forgot it. */
    fun onSignedIn() {
        if (!enabled || busy) return
        scope.launch {
            val config = try {
                api.pushConfig(endpoint)
            } catch (_: ApiError) {
                return@launch
            }
            val key = config.publicKey ?: return@launch
            if (!config.subscribed || endpoint == null) register(key)
        }
    }

    fun onSignedOut() {
        if (enabled || endpoint != null) forget()
    }

    /** Turns notifications on when the server's config isn't at hand. */
    fun turnOn() {
        scope.launch {
            try {
                api.pushConfig(endpoint).publicKey?.let(::turnOn)
            } catch (_: ApiError) {
                problem = R.string.push_failed
            }
        }
    }

    /** [publicKey] is the server's, from its push config. */
    fun turnOn(publicKey: String) {
        if (busy) return
        busy = true
        problem = null
        register(publicKey)
        timeout = scope.launch {
            delay(REGISTER_TIMEOUT_MS)
            if (busy) fail(R.string.push_failed)
        }
    }

    fun turnOff() {
        if (busy) return
        busy = true
        problem = null
        scope.launch {
            try {
                endpoint?.let { api.unsubscribe(it) }
                forget()
            } catch (_: ApiError) {
                problem = R.string.push_off_failed
            } finally {
                busy = false
            }
        }
    }

    private fun register(publicKey: String) {
        try {
            // Always the one built into the app: the server only sends to known push services.
            UnifiedPush.saveDistributor(context, context.packageName)
            UnifiedPush.register(context, vapid = publicKey)
        } catch (_: UnifiedPush.VapidNotValidException) {
            fail(R.string.push_failed)
        }
    }

    internal fun onEndpoint(subscription: PushSubscription) {
        scope.launch {
            val before = endpoint
            try {
                api.subscribe(subscription)
                if (before != null && before != subscription.endpoint) runCatching { api.unsubscribe(before) }
                prefs.edit { putString(KEY_ENDPOINT, subscription.endpoint).putBoolean(KEY_ON, true) }
                enabled = true
                done()
            } catch (_: ApiError) {
                if (busy) fail(R.string.push_failed)
            }
        }
    }

    internal fun onRegistrationFailed() {
        if (busy) fail(R.string.push_failed)
    }

    internal fun onUnregistered() {
        prefs.edit { remove(KEY_ENDPOINT) }
    }

    private fun fail(reason: Int) {
        problem = reason
        done()
    }

    private fun done() {
        timeout?.cancel()
        busy = false
    }

    private fun forget() {
        enabled = false
        prefs.edit { clear() }
        UnifiedPush.unregister(context)
        NotificationManagerCompat.from(context).cancelAll()
    }

    private companion object {
        const val KEY_ON = "on"
        const val KEY_ENDPOINT = "endpoint"
        const val REGISTER_TIMEOUT_MS = 25_000L
    }
}
