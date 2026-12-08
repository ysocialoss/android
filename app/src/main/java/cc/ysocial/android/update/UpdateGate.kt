package cc.ysocial.android.update

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleResumeEffect
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import cc.ysocial.android.auth.AuthPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/*
 * Forced update for test builds. Release builds read a small JSON manifest
 * (BuildConfig.UPDATE_MANIFEST_URL) and block the app while it lists a newer versionCode.
 * Blank URL (debug, or the public release) = no check at all.
 *
 * Manifest: { "versionCode": 42, "versionName": "0.1.42", "url": "https://…/ysocial-42.apk", "notes": "…" }
 */

sealed interface UpdateState {
    data object UpToDate : UpdateState
    data class Required(val versionName: String, val url: String, val notes: String?) : UpdateState
}

class UpdateChecker(private val manifestUrl: String, private val installedVersionCode: Int) {
    /** Fails open: any network or parse problem counts as up to date, so testers aren't locked out. */
    suspend fun check(): UpdateState = withContext(Dispatchers.IO) {
        runCatching {
            // raw.githubusercontent caches ~5 min; a per-minute query string gets past that.
            val bust = System.currentTimeMillis() / 60_000
            val separator = if ('?' in manifestUrl) '&' else '?'
            val connection = URL("$manifestUrl${separator}t=$bust").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.useCaches = false
                connection.setRequestProperty("Cache-Control", "no-cache")
                if (connection.responseCode !in 200..299) return@runCatching UpdateState.UpToDate
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val latest = json.getInt("versionCode")
                val url = json.getString("url")
                if (latest > installedVersionCode && url.isNotBlank()) {
                    UpdateState.Required(
                        versionName = json.optString("versionName").ifBlank { latest.toString() },
                        url = url,
                        notes = json.optString("notes").takeIf { it.isNotBlank() },
                    )
                } else {
                    UpdateState.UpToDate
                }
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(UpdateState.UpToDate)
    }
}

/** Shows [content], covered by a blocking screen while a newer test build is out. */
@Composable
fun UpdateGate(content: @Composable () -> Unit) {
    val manifestUrl = BuildConfig.UPDATE_MANIFEST_URL
    if (manifestUrl.isBlank()) {
        content()
        return
    }
    val checker = remember { UpdateChecker(manifestUrl, BuildConfig.VERSION_CODE) }
    var state by remember { mutableStateOf<UpdateState>(UpdateState.UpToDate) }
    val scope = rememberCoroutineScope()
    // On launch and every return to the app: catches a build shipped while open, and clears the
    // gate once the tester comes back from installing.
    LifecycleResumeEffect(checker) {
        val job = scope.launch { state = checker.check() }
        onPauseOrDispose { job.cancel() }
    }
    Box {
        content()
        (state as? UpdateState.Required)?.let { UpdateRequiredScreen(it) }
    }
}

@Composable
private fun UpdateRequiredScreen(update: UpdateState.Required) {
    val activity = LocalContext.current as? Activity
    val uriHandler = LocalUriHandler.current
    BackHandler { activity?.finish() }
    // AuthPage's Surface fills the screen and takes all touches, so the app underneath stays blocked.
    AuthPage {
        Text(stringResource(R.string.update_required_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.update_required_body, update.versionName),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        update.notes?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Button(onClick = { runCatching { uriHandler.openUri(update.url) } }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.update_required_download))
        }
    }
}
