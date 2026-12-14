package cc.ysocial.android.share

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import cc.ysocial.android.R
import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri

/** Opens [url] in the phone's browser, on top of the app. Does nothing when there is no browser. */
fun openInBrowser(context: Context, url: String) {
    runCatching { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, url.toUri()) }
}

/** Puts [url] on the clipboard, and says so where the system doesn't. */
fun Context.copyLink(url: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(url, url))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(this, R.string.link_copied, Toast.LENGTH_SHORT).show()
}
