package cc.ysocial.android.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import cc.ysocial.android.R
import cc.ysocial.shared.contract.Ban
import com.composables.icons.lucide.R as LucideR
import java.text.DateFormat
import java.util.Date
import kotlin.time.Instant

/** For accounts from before there was a choice of feeds. Can't be closed without choosing. */
@Composable
internal fun FeedChoiceDialog(busy: Boolean, error: AuthError?, onChoose: (personalize: Boolean) -> Unit) {
    var picked by remember { mutableStateOf<Boolean?>(null) }
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.feed_choice_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.feed_choice_body))
                FeedDataLists()
                FeedChoices(picked, enabled = !busy) { picked = it }
                LegalText(R.string.feed_choice_details)
                ErrorText(error)
            }
        },
        confirmButton = {
            Button(onClick = { picked?.let(onChoose) }, enabled = picked != null && !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.continue_label))
            }
        },
    )
}

/** The account got off the waitlist. */
@Composable
internal fun WelcomeDialog(onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(painterResource(LucideR.drawable.lucide_ic_party_popper), null) },
    title = { Text(stringResource(R.string.welcome_title)) },
    text = { Text(stringResource(R.string.welcome_body)) },
    confirmButton = { Button(onClick = onDismiss) { Text(stringResource(R.string.welcome_confirm)) } },
)

/** Why, when and by whom the account was banned. */
@Composable
internal fun BanDialog(ban: Ban, onOpenProfile: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ban_title)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.ban_body))
                Fact(R.string.ban_reason, ban.reason?.ifBlank { null } ?: stringResource(R.string.ban_no_reason))
                Fact(R.string.ban_when, formatMoment(ban.at))
                val handle = ban.byProfileHandle
                Fact(
                    R.string.ban_by,
                    ban.by ?: stringResource(R.string.ban_by_team),
                    onClick = handle?.let {
                        {
                            onDismiss()
                            onOpenProfile(it)
                        }
                    },
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ban_continue)) } },
    )
}

@Composable
private fun Fact(label: Int, value: String, onClick: (() -> Unit)? = null) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = if (onClick != null) TextDecoration.Underline else null,
            modifier = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
        )
    }
}

/** An ISO 8601 time as the phone writes dates. */
internal fun formatMoment(iso: String): String =
    DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(Instant.parse(iso).toEpochMilliseconds()))
