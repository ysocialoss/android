package cc.ysocial.android.auth

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.navigation.LocalFloatingNavPadding
import cc.ysocial.android.ui.theme.YsocialTheme
import com.composables.icons.lucide.R as LucideR

private val HandlePattern = Regex("^[a-z0-9_]{3,32}$")
private const val PRONOUNS_LIMIT = 80

@Composable
fun AuthLoadingScreen(modifier: Modifier = Modifier) {
    AuthPage(modifier = modifier) {
        CircularProgressIndicator()
    }
}

/**
 * The Profile tab while signed out: says so and offers sign-in. Settings stay reachable, since
 * Appearance works without an account.
 */
@Composable
fun SignedOutProfileScreen(
    error: AuthError?,
    onSignIn: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    onChangelogClick: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxSize().padding(bottom = LocalFloatingNavPadding.current)) {
        // Same place as the changelog and settings buttons on the signed-in profile.
        Row(modifier = Modifier.align(Alignment.End).padding(end = 4.dp)) {
            IconButton(onClick = onChangelogClick) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_megaphone),
                    contentDescription = stringResource(R.string.changelog),
                )
            }
            IconButton(onClick = onSettingsClick) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_settings),
                    contentDescription = stringResource(R.string.settings),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(30))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_user_round),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(text = stringResource(R.string.signed_out_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                text = stringResource(R.string.sign_in_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.sign_in))
            }
            ErrorText(error)
        }
    }
}

@Composable
fun UnreachableScreen(
    error: AuthError,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthPage(modifier = modifier) {
        Text(text = stringResource(R.string.unreachable_title), style = MaterialTheme.typography.headlineSmall)
        ErrorText(error)
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.try_again))
        }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sign_out))
        }
    }
}

/** First sign-in: pick a handle and accept the terms, like the web's /onboarding. */
@Composable
fun OnboardingScreen(
    suggestedHandle: String,
    suggestedDisplayName: String,
    busy: Boolean,
    error: AuthError?,
    onSubmit: (handle: String, pronouns: String, displayName: String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var handle by rememberSaveable { mutableStateOf(suggestedHandle.lowercase()) }
    var displayName by rememberSaveable { mutableStateOf(suggestedDisplayName) }
    var pronouns by rememberSaveable { mutableStateOf("") }
    var accepted by rememberSaveable { mutableStateOf(false) }
    val handleValid = HandlePattern.matches(handle)

    AuthPage(modifier = modifier) {
        Text(text = stringResource(R.string.onboarding_title), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = handle,
            onValueChange = { handle = it.lowercase().trim() },
            label = { Text(stringResource(R.string.handle)) },
            prefix = { Text("@") },
            supportingText = { Text(stringResource(R.string.handle_rules)) },
            isError = handle.isNotEmpty() && !handleValid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text(stringResource(R.string.display_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = pronouns,
            onValueChange = { pronouns = it.take(PRONOUNS_LIMIT) },
            label = { Text(stringResource(R.string.pronouns)) },
            placeholder = { Text(stringResource(R.string.pronouns_placeholder)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        TermsCheckbox(checked = accepted, onCheckedChange = { accepted = it })
        Button(
            onClick = { onSubmit(handle, pronouns.trim(), displayName.trim()) },
            enabled = handleValid && accepted && !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.continue_label))
        }
        ErrorText(error)
        OutlinedButton(onClick = onSignOut, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sign_out))
        }
    }
}

/** The terms changed since this account accepted them. */
@Composable
fun AcceptTermsScreen(
    busy: Boolean,
    error: AuthError?,
    onAccept: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var accepted by rememberSaveable { mutableStateOf(false) }
    AuthPage(modifier = modifier) {
        Text(text = stringResource(R.string.terms_updated_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            text = stringResource(R.string.terms_updated_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TermsCheckbox(checked = accepted, onCheckedChange = { accepted = it })
        Button(onClick = onAccept, enabled = accepted && !busy, modifier = Modifier.fillMaxWidth()) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.continue_label))
        }
        ErrorText(error)
        OutlinedButton(onClick = onSignOut, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sign_out))
        }
    }
}

@Composable
private fun TermsCheckbox(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text = stringResource(R.string.accept_terms), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ErrorText(error: AuthError?) {
    if (error == null) return
    Text(
        text = authErrorMessage(error),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun authErrorMessage(error: AuthError): String {
    val message = when (error.code) {
        "invalid_handle" -> stringResource(R.string.error_invalid_handle)
        "invalid_profile" -> stringResource(R.string.error_invalid_profile)
        "invalid_login_code", "invalid_login_state" -> stringResource(R.string.error_login_expired)
        "network_unavailable" -> stringResource(R.string.error_offline)
        "access_denied" -> stringResource(R.string.error_login_cancelled)
        else -> stringResource(R.string.error_generic)
    }
    return if (error.traceCode != null) "$message (${error.traceCode})" else message
}

@Composable
internal fun AuthPage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            content()
        }
    }
}

@Preview(name = "Signed out profile", showBackground = true)
@Composable
fun SignedOutProfileScreenPreview() {
    YsocialTheme {
        SignedOutProfileScreen(error = AuthError("login_failed", "YS-9123"), onSignIn = {}, onSettingsClick = {})
    }
}

@Preview(name = "Onboarding · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun OnboardingScreenPreview() {
    YsocialTheme(darkTheme = true) {
        OnboardingScreen(
            suggestedHandle = "whz",
            suggestedDisplayName = "whz",
            busy = false,
            error = null,
            onSubmit = { _, _, _ -> },
            onSignOut = {},
        )
    }
}
