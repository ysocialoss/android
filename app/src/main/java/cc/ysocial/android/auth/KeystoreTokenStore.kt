package cc.ysocial.android.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import cc.ysocial.shared.network.SessionTokenStore

/**
 * Keeps the session token, and the PKCE verifier of a sign-in in progress, encrypted in the
 * `session` preferences with an AES key that lives in the Android Keystore and can't be exported.
 * The shared client calls [get] on every request, so the token is cached in memory.
 *
 * A value that can't be decrypted (for example after the key was wiped) reads as absent.
 */
class KeystoreTokenStore(context: Context) : SessionTokenStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("session", Context.MODE_PRIVATE)

    private val cipher = KeystoreCipher("ysocial_session")

    private val lock = Any()
    private var loaded = false
    private var cached: String? = null

    /** Called after the token changes, e.g. when a 401 made the shared client remove it. */
    @Volatile
    var onChange: ((String?) -> Unit)? = null

    override fun get(): String? = synchronized(lock) {
        if (!loaded) {
            cached = read(KEY_TOKEN)
            loaded = true
        }
        cached
    }

    override fun set(token: String?) {
        val changed = synchronized(lock) {
            val before = if (loaded) cached else read(KEY_TOKEN)
            write(KEY_TOKEN, token)
            cached = token
            loaded = true
            before != token
        }
        if (changed) onChange?.invoke(token)
    }

    /** The verifier of the sign-in started in the browser. Survives the app being killed meanwhile. */
    var pendingVerifier: String?
        get() = synchronized(lock) { read(KEY_VERIFIER) }
        set(value) = synchronized(lock) { write(KEY_VERIFIER, value) }

    private fun read(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return cipher.decrypt(stored) ?: run {
            prefs.edit { remove(key) }
            null
        }
    }

    private fun write(key: String, value: String?) {
        if (value == null) {
            prefs.edit(commit = true) { remove(key) }
            return
        }
        prefs.edit(commit = true) { putString(key, cipher.encrypt(value)) }
    }

    private companion object {
        const val KEY_TOKEN = "token"
        const val KEY_VERIFIER = "verifier"
    }
}
