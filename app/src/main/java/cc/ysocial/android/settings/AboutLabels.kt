package cc.ysocial.android.settings

import android.content.pm.ApplicationInfo
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import cc.ysocial.android.R

/** "Running ysocial 1.0 debug build", from the installed package, so it's always the real build. */
@Composable
internal fun BuildLabel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember(context) {
        // runCatching: the Android Studio preview has no installed package to look up.
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            .orEmpty()
    }
    val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    Text(
        text = stringResource(
            R.string.running_build,
            version,
            stringResource(if (debug) R.string.build_debug else R.string.build_prod),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

private const val SOURCE_CODE_URL = "https://git.ysocial.cc/android"

/** "ysocial is open source. Source code is available here." with "here" opening the repo. */
@Composable
internal fun SourceCodeLabel(modifier: Modifier = Modifier) {
    val linkText = stringResource(R.string.open_source_link)
    val sentence = stringResource(R.string.open_source, linkText)
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
        ),
    )
    val text = buildAnnotatedString {
        append(sentence)
        // Link the word wherever the (possibly translated) sentence puts it.
        val start = sentence.lastIndexOf(linkText)
        if (start >= 0) {
            addLink(LinkAnnotation.Url(SOURCE_CODE_URL, linkStyles), start, start + linkText.length)
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}
