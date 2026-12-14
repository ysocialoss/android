package cc.ysocial.android.auth

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.withLink
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import cc.ysocial.android.share.openInBrowser

/** [text] with links to the terms (%1$s) and the privacy policy (%2$s) where it names them. */
@Composable
internal fun LegalText(
    @StringRes text: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    align: TextAlign = TextAlign.Start,
) {
    val context = LocalContext.current
    val links = listOf(R.string.legal_terms to "terms", R.string.legal_privacy to "privacy").map { (name, page) -> stringResource(name) to page }
    // Placeholders that can be found again, so the sentence can have any order.
    val sentence = stringResource(text, "\u0001", "\u0002")
    val linkStyle = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.onSurface, textDecoration = TextDecoration.Underline))
    Text(
        buildAnnotatedString {
            for (character in sentence) {
                val (name, page) = links.getOrNull(character.code - 1) ?: run {
                    append(character)
                    null
                } ?: continue
                withLink(LinkAnnotation.Clickable(page, linkStyle) { openInBrowser(context, legalPage(page)) }) { append(name) }
            }
        },
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        modifier = modifier,
    )
}

internal fun legalPage(page: String) = "${BuildConfig.API_URL.trimEnd('/')}/legal/$page"
