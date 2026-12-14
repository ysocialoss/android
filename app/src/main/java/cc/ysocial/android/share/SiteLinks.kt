package cc.ysocial.android.share

import android.content.Context
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.push.OpenTarget
import cc.ysocial.android.R
import cc.ysocial.android.settings.SettingsRow
import com.composables.icons.lucide.R as LucideR

private const val SITE = "ysocial.cc"

/** What a link leads to in the app, or null for other sites and pages the app doesn't have. */
internal fun Uri.inApp(): OpenTarget? =
    if (host == SITE || host == BuildConfig.API_URL.toUri().host) OpenTarget.of(path.orEmpty()) else null

/** Keeps links to the site in the app; [others] opens the rest. */
internal class SiteLinks(private val others: UriHandler, private val onOpen: (OpenTarget) -> Unit) : UriHandler {
    override fun openUri(uri: String) {
        val target = uri.toUri().inApp()
        if (target != null) onOpen(target) else others.openUri(uri)
    }
}

/**
 * Leads to the phone's page about which links this app opens. Links from other apps only open here
 * once that's switched on there. Before Android 12 the phone asks on its own.
 */
@Composable
internal fun SiteLinksSetting() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val context = LocalContext.current
    var on by remember { mutableStateOf(opensSiteLinks(context)) }
    LifecycleResumeEffect(Unit) {
        on = opensSiteLinks(context)
        onPauseOrDispose {}
    }
    SettingsRow(
        title = stringResource(R.string.site_links),
        description = stringResource(if (on) R.string.site_links_on else R.string.site_links_off),
        icon = painterResource(LucideR.drawable.lucide_ic_external_link),
        onClick = {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, "package:${context.packageName}".toUri()))
            }
        },
    )
}

@RequiresApi(Build.VERSION_CODES.S)
private fun opensSiteLinks(context: Context): Boolean {
    val state = context.getSystemService(DomainVerificationManager::class.java)?.getDomainVerificationUserState(context.packageName) ?: return false
    return state.isLinkHandlingAllowed && state.hostToStateMap[SITE].let { it != null && it != DomainVerificationUserState.DOMAIN_STATE_NONE }
}
