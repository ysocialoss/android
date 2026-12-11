package cc.ysocial.android.changelog

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import cc.ysocial.shared.api.BuildChangelogApi
import cc.ysocial.shared.contract.ChangelogPage
import cc.ysocial.shared.contract.ChangelogRelease
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the "What's new" popup shows. [releases] is empty when the changelog has nothing for this build. */
data class WhatsNew(val releases: List<ChangelogRelease>, val versionName: String)

/**
 * The app's changelog, from `changelog.json` in the releases repo (android-testing-releases),
 * and when to show "What's new": once after each update, until it is confirmed.
 */
class ChangelogController(
    private val api: BuildChangelogApi,
    private val prefs: SharedPreferences,
    private val versionCode: Int,
    private val versionName: String,
    /** The app was installed as an update over an older build, not freshly. */
    private val installedAsUpdate: Boolean,
    private val scope: CoroutineScope,
) {
    /** The popup to show, or `null`. */
    var whatsNew by mutableStateOf<WhatsNew?>(null)
        private set

    private var checking = false

    /**
     * Shows "What's new" if this build is newer than the last one confirmed. Costs nothing
     * otherwise. If the changelog can't be fetched, the next check tries again.
     */
    fun check() {
        if (whatsNew != null || checking) return
        val stored = prefs.getInt(KEY_VERSION, NONE)
        // Builds before this feature never stored a version: an update over them still counts.
        val updated = if (stored == NONE) installedAsUpdate else stored < versionCode
        if (!updated) {
            // A fresh install has nothing to catch up on.
            if (stored == NONE) prefs.edit { putInt(KEY_VERSION, versionCode) }
            return
        }
        checking = true
        scope.launch {
            try {
                val changelog = api.fetch(System.currentTimeMillis())
                whatsNew = WhatsNew(changelog.whatsNew(stored.takeIf { it != NONE }, versionCode), versionName)
            } catch (_: ApiError) {
                // Offline or the file is broken: try again on the next return to the app.
            } finally {
                checking = false
            }
        }
    }

    /** The popup was read to its end and confirmed. */
    fun confirm() {
        whatsNew = null
        prefs.edit { putInt(KEY_VERSION, versionCode) }
    }

    /** Every build up to this one, newest first, for the full changelog. */
    suspend fun history(): ChangelogPage = api.fetch(System.currentTimeMillis()).toPage(versionCode)

    companion object {
        private const val KEY_VERSION = "acknowledged_version_code"
        private const val NONE = -1

        fun create(context: Context, api: BuildChangelogApi, versionCode: Int, versionName: String, scope: CoroutineScope): ChangelogController {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            return ChangelogController(
                api = api,
                prefs = context.getSharedPreferences("changelog", Context.MODE_PRIVATE),
                versionCode = versionCode,
                versionName = versionName,
                installedAsUpdate = info.lastUpdateTime > info.firstInstallTime,
                scope = scope,
            )
        }
    }
}
