package cc.ysocial.android.account

import android.webkit.CookieManager
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR

/**
 * A page of the site, or one that leads back to it, signed in as the viewer. The app's session is
 * a token, but these pages need it as the site's `session` cookie: connecting an account only works
 * in the browser that asked for it. The cookie goes to the site alone, and is gone when this closes.
 *
 * [onUrl] sees every page before it opens and returns true to handle it itself.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SignedInBrowser(url: String, title: String, token: () -> String?, onUrl: (Uri) -> Boolean, onClose: () -> Unit) {
    val handle by rememberUpdatedState(onUrl)
    var host by remember { mutableStateOf(url.toUri().host.orEmpty()) }
    var loading by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { setSessionCookie(null) } }
    Dialog(
        onDismissRequest = { if (canGoBack) page?.goBack() else onClose() },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.close))
                    }
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // Which site is asking for a password must always be visible.
                        Text(
                            host,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.StartEllipsis,
                        )
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val next = request.url
                                    if (request.isForMainFrame && handle(next)) return true
                                    // Only pages: a link into some other app isn't part of this.
                                    return next.scheme != "https" && next.host != BuildConfig.API_URL.toUri().host
                                }

                                override fun onPageStarted(view: WebView, started: String?, favicon: Bitmap?) {
                                    // Redirects of a form post don't always ask above.
                                    val next = started?.toUri() ?: return
                                    if (handle(next)) return view.stopLoading()
                                    loading = true
                                    host = next.host.orEmpty()
                                }

                                override fun onPageFinished(view: WebView, finished: String?) {
                                    loading = false
                                }

                                override fun doUpdateVisitedHistory(view: WebView, visited: String?, isReload: Boolean) {
                                    canGoBack = view.canGoBack()
                                }
                            }
                            page = this
                            setSessionCookie(token()) { loadUrl(url) }
                        }
                    },
                    onRelease = { it.destroy() },
                )
            }
        }
    }
}

/** Signs the web view in to the site as [token], or out with null. */
private fun setSessionCookie(token: String?, then: () -> Unit = {}) {
    val secure = if (BuildConfig.API_URL.startsWith("https://")) "; Secure" else ""
    val expiry = if (token == null) "; Max-Age=0" else ""
    CookieManager.getInstance().setCookie(
        BuildConfig.API_URL,
        "session=${token.orEmpty()}; Path=/; HttpOnly; SameSite=Lax$secure$expiry",
    ) { then() }
}

/** Whether [this] is a page of the site itself. */
internal fun Uri.isSite(): Boolean = BuildConfig.API_URL.toUri().let { it.scheme == scheme && it.authority == authority }
