package cc.ysocial.android.post

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.contract.PostTranslation
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Where a post's translation stands. */
sealed interface TranslationState {
    data object Loading : TranslationState
    data class Failed(@StringRes val reason: Int) : TranslationState

    /** Loaded; [shown] instead of the original, or kept to show again. */
    data class Done(val translation: PostTranslation, val shown: Boolean) : TranslationState
}

/**
 * Posts in the phone's language, asked for from a post's menu. Kept per post for as long as the app
 * runs, so a post shows the same in the feed and opened, and showing it again doesn't load it
 * again. An edited post starts over with its new text.
 */
class PostTranslations(
    private val api: PostsApi,
    private val scope: CoroutineScope,
    /** Whether the server translates for this viewer. */
    private val available: () -> Boolean,
    private val language: () -> String = { Locale.getDefault().language.ifBlank { "en" } },
) {
    private data class Entry(val content: String, val target: String, val state: TranslationState)

    private val entries = mutableStateMapOf<String, Entry>()

    fun canTranslate(post: Post): Boolean = available() && post.text.isNotBlank() && !post.pending

    /** The translation of [post]'s text as it is now, if one was asked for. */
    fun state(post: Post): TranslationState? = entries[post.id]?.takeIf { it.content == post.text }?.state

    /** Shows the translation, loading it first if needed, or the original again when it's shown. */
    fun toggle(post: Post) {
        val target = language()
        val entry = entries[post.id]?.takeIf { it.content == post.text && it.target == target }
        when (val state = entry?.state) {
            TranslationState.Loading -> Unit
            is TranslationState.Done -> entries[post.id] = entry.copy(state = state.copy(shown = !state.shown))
            else -> load(post, target)
        }
    }

    private fun load(post: Post, target: String) {
        val loading = Entry(post.text, target, TranslationState.Loading)
        entries[post.id] = loading
        scope.launch {
            val state = try {
                TranslationState.Done(api.translate(post.id, target), shown = true)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                TranslationState.Failed(translationError(failure))
            }
            // Edited meanwhile and asked for again: that one counts.
            if (entries[post.id] == loading) entries[post.id] = loading.copy(state = state)
        }
    }
}

@StringRes
private fun translationError(failure: Exception): Int {
    val error = failure as? ApiError ?: return R.string.error_generic
    return when {
        error.code == "translate_unavailable" -> R.string.translate_unavailable
        error.code == "translate_busy" -> R.string.translate_busy
        error.code == "translate_limit" || error.status == 429 -> R.string.translate_limit
        error.code == "translate_unsupported" -> R.string.translate_unsupported
        error.code == "post_not_found" -> R.string.error_post_not_found
        error.status == 0 -> R.string.error_offline
        else -> R.string.error_generic
    }
}

/** The app's [PostTranslations]; null in previews, where posts can't be translated. */
val LocalPostTranslations = staticCompositionLocalOf<PostTranslations?> { null }

/** Under a post's text: that it's being translated, from which language it was, or why it couldn't be. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TranslationLine(state: TranslationState, onShowOriginal: () -> Unit, modifier: Modifier = Modifier) {
    val text = when (state) {
        TranslationState.Loading -> stringResource(R.string.translating)
        is TranslationState.Failed -> stringResource(state.reason)
        is TranslationState.Done -> {
            if (!state.shown) return
            val source = state.translation.source
            when {
                !state.translation.translated -> stringResource(R.string.translate_not_needed)
                source == null -> stringResource(R.string.translated)
                else -> stringResource(R.string.translated_from, languageName(source))
            }
        }
    }
    val color = if (state is TranslationState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.bodySmall
    FlowRow(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painterResource(LucideR.drawable.lucide_ic_languages),
            null,
            Modifier.size(14.dp).align(Alignment.CenterVertically),
            tint = color,
        )
        Text(text, style = style, color = color)
        if (state is TranslationState.Done) {
            Text(
                stringResource(R.string.show_original),
                style = style.copy(textDecoration = TextDecoration.Underline),
                color = color,
                modifier = Modifier.clickable(role = Role.Button, onClick = onShowOriginal),
            )
        }
    }
}

private fun languageName(code: String): String =
    Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).ifBlank { code }
