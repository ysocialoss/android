package cc.ysocial.android.dm

import android.content.Context
import androidx.core.content.edit
import cc.ysocial.android.auth.KeystoreCipher
import cc.ysocial.shared.dm.DmStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * DM keys and trust pins, encrypted in the `dm_keys` preferences with a Keystore key. Excluded
 * from backups: the keys must stay on this device (a restore would need the Keystore key anyway).
 *
 * Opening a chat reads many of them, so values are kept in memory once read: only the first read
 * of each goes to the Keystore.
 */
class KeystoreDmStore(context: Context) : DmStore {
    private val prefs = context.applicationContext.getSharedPreferences("dm_keys", Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher("ysocial_dm")

    /** Values read or written so far; null for keys known to be absent. */
    private val cache = HashMap<String, String?>()

    override suspend fun get(key: String): String? = withContext(Dispatchers.IO) {
        synchronized(cache) { if (cache.containsKey(key)) return@withContext cache[key] }
        val stored = prefs.getString(key, null)
        val value = stored?.let(cipher::decrypt)
        // A value that can't be decrypted isn't remembered, so a later read tries again.
        if (stored == null || value != null) synchronized(cache) { cache[key] = value }
        value
    }

    override suspend fun put(key: String, value: String) = withContext(Dispatchers.IO) {
        prefs.edit(commit = true) { putString(key, cipher.encrypt(value)) }
        synchronized(cache) { cache[key] = value }
    }

    override suspend fun remove(key: String) = withContext(Dispatchers.IO) {
        prefs.edit(commit = true) { remove(key) }
        synchronized(cache) { cache[key] = null }
    }
}
