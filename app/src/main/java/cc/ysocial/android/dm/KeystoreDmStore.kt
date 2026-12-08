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
 */
class KeystoreDmStore(context: Context) : DmStore {
    private val prefs = context.applicationContext.getSharedPreferences("dm_keys", Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher("ysocial_dm")

    override suspend fun get(key: String): String? = withContext(Dispatchers.IO) {
        prefs.getString(key, null)?.let(cipher::decrypt)
    }

    override suspend fun put(key: String, value: String) = withContext(Dispatchers.IO) {
        prefs.edit(commit = true) { putString(key, cipher.encrypt(value)) }
    }

    override suspend fun remove(key: String) = withContext(Dispatchers.IO) {
        prefs.edit(commit = true) { remove(key) }
    }
}
