package cc.ysocial.android.profile.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.shared.api.AccountApi
import cc.ysocial.shared.api.ProfileDetails
import cc.ysocial.shared.api.PronounSuggestions
import cc.ysocial.shared.composer.PostComposer
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import java.text.Normalizer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter

/** What's wrong with a display name, checked like the server does. Null when it's fine. */
@StringRes
internal fun displayNameProblem(value: String): Int? {
    val name = Normalizer.normalize(value, Normalizer.Form.NFC).trim().replace(Regex(" {2,}"), " ")
    return when {
        name.isEmpty() -> R.string.profile_name_blank
        name.codePointCount(0, name.length) > AccountApi.MAX_DISPLAY_NAME -> R.string.profile_name_long
        !allowedName.matches(name) -> R.string.profile_name_characters
        !Regex("[\\p{L}\\p{N}]").containsMatchIn(name) -> R.string.profile_name_letter
        Regex("^\\p{M}|\\p{M}{4,}").containsMatchIn(name) -> R.string.profile_name_accents
        name.count { it == '█' } > 4 -> R.string.profile_name_blocks
        else -> null
    }
}

private val allowedName = Regex("^[\\p{L}\\p{M}\\p{N} '’\\-_█]+$")

internal enum class HandleStatus { Available, Taken, Checking, Invalid, Unknown }

/** Whether [handle] can be used, asked a moment after typing stops. [current] is the viewer's own. */
@Composable
internal fun rememberHandleStatus(api: AccountApi, handle: String, current: String): HandleStatus {
    val valid = AccountApi.isHandle(handle)
    var result by remember { mutableStateOf<Pair<String, HandleStatus>?>(null) }
    LaunchedEffect(handle, current) {
        if (!valid || handle == current) return@LaunchedEffect
        delay(300)
        result = handle to try {
            if (api.handleAvailable(handle)) HandleStatus.Available else HandleStatus.Taken
        } catch (_: ApiError) {
            HandleStatus.Unknown
        }
    }
    return when {
        !valid -> HandleStatus.Invalid
        handle == current -> HandleStatus.Available
        result?.first == handle -> result?.second ?: HandleStatus.Checking
        else -> HandleStatus.Checking
    }
}

/** Name, username, pronouns and bio, as the web's form has them. */
@Composable
internal fun ProfileFields(
    draft: ProfileDetails,
    onChange: (ProfileDetails) -> Unit,
    handleStatus: HandleStatus,
    suggestions: PronounSuggestions,
    enabled: Boolean,
) {
    val nameProblem = if (draft.displayName.isEmpty()) null else displayNameProblem(draft.displayName)
    Field(stringResource(R.string.profile_name)) {
        OutlinedTextField(
            value = draft.displayName,
            onValueChange = { onChange(draft.copy(displayName = it.replace("\n", " "))) },
            enabled = enabled,
            singleLine = true,
            isError = nameProblem != null,
            supportingText = nameProblem?.let { { Text(stringResource(it)) } },
            shape = FieldShape,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Field(stringResource(R.string.profile_username)) {
        val problem = when (handleStatus) {
            HandleStatus.Taken -> R.string.profile_username_taken
            HandleStatus.Unknown -> R.string.profile_username_unknown
            HandleStatus.Invalid -> R.string.profile_username_rules
            else -> null
        }
        OutlinedTextField(
            value = draft.handle,
            onValueChange = { onChange(draft.copy(handle = it.trim().lowercase().take(32))) },
            enabled = enabled,
            singleLine = true,
            prefix = { Text("@") },
            trailingIcon = {
                when (handleStatus) {
                    HandleStatus.Available -> StatusIcon(LucideR.drawable.lucide_ic_check, R.string.profile_username_available, MaterialTheme.colorScheme.primary)
                    HandleStatus.Taken, HandleStatus.Invalid -> StatusIcon(LucideR.drawable.lucide_ic_x, null, MaterialTheme.colorScheme.error)
                    HandleStatus.Checking -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    HandleStatus.Unknown -> Unit
                }
            },
            isError = handleStatus == HandleStatus.Taken || handleStatus == HandleStatus.Invalid,
            supportingText = problem?.let { { Text(stringResource(it)) } },
            shape = FieldShape,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Field(stringResource(R.string.profile_pronouns)) {
        PronounsField(draft.pronouns, { onChange(draft.copy(pronouns = it)) }, suggestions, enabled)
    }
    Field(stringResource(R.string.profile_bio)) {
        OutlinedTextField(
            value = draft.bio,
            onValueChange = { onChange(draft.copy(bio = PostComposer.limitBlankLines(it).text.take(AccountApi.MAX_BIO))) },
            enabled = enabled,
            minLines = 3,
            maxLines = 6,
            supportingText = {
                Text("${draft.bio.length}/${AccountApi.MAX_BIO}", textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
            },
            shape = FieldShape,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val FieldShape = RoundedCornerShape(12.dp)

@Composable
private fun StatusIcon(icon: Int, label: Int?, tint: Color) =
    Icon(painterResource(icon), label?.let { stringResource(it) }, Modifier.size(18.dp), tint = tint)

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        content()
    }
}

/** Free text, with the server's suggestions under it while it's focused. */
@Composable
private fun PronounsField(value: String, onChange: (String) -> Unit, suggestions: PronounSuggestions, enabled: Boolean) {
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(suggestions.maxLength)) },
        enabled = enabled,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.profile_pronouns_placeholder)) },
        shape = FieldShape,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
    )
    val matches = suggestions.matching(value, java.util.Locale.getDefault().language).filter { it != value }
    if (focused && matches.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            matches.forEach { suggestion ->
                SuggestionChip(
                    onClick = {
                        onChange(suggestion)
                        focus.clearFocus()
                    },
                    label = { Text(suggestion) },
                )
            }
        }
    }
}
