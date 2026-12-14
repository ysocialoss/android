package cc.ysocial.android.post

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR

/** The server's limit for a post's text, counted in code points like the web. */
internal const val MAX_REPLY_LENGTH = 2000

/** Shown when a signed-out viewer taps like, reply or repost. */
@Composable
fun SignInPromptDialog(onSignIn: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sign_in_to_interact_title)) },
        text = { Text(stringResource(R.string.sign_in_to_interact)) },
        confirmButton = { TextButton(onClick = onSignIn) { Text(stringResource(R.string.sign_in)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Shown when a waitlisted viewer taps post, like, reply or repost. */
@Composable
fun ApprovalPromptDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(LucideR.drawable.lucide_ic_clock), contentDescription = null) },
        title = { Text(stringResource(R.string.awaiting_approval)) },
        text = { Text(stringResource(R.string.awaiting_approval_body)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

/** A failed like, repost or reply, in words, with the trace code. */
@Composable
fun interactionErrorMessage(error: ApiError, invalidContent: Int = R.string.error_invalid_reply): String {
    val message = when {
        error.code == "approval_required" -> stringResource(R.string.error_approval_required)
        error.code == "account_banned" -> stringResource(R.string.error_account_banned)
        error.code == "post_not_found" -> stringResource(R.string.error_post_not_found)
        error.code == "invalid_content" -> stringResource(invalidContent)
        error.code == "edit_window_expired" -> stringResource(R.string.error_edit_window_expired)
        error.code == "invalid_pin" -> stringResource(R.string.error_invalid_pin)
        error.code == "blocked" -> stringResource(R.string.error_blocked)
        error.code == "own_content" -> stringResource(R.string.error_own_content)
        error.code == "report_rate_limited" -> stringResource(R.string.error_report_rate_limited)
        error.status == 429 -> stringResource(R.string.error_rate_limited)
        error.status == 0 -> stringResource(R.string.error_offline)
        else -> stringResource(R.string.error_generic)
    }
    return "$message (${error.traceCode})"
}
