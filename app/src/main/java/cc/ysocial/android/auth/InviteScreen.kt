package cc.ysocial.android.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.InviteCheck
import cc.ysocial.shared.api.InvitesApi
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.launch

/** What an invite can do for whoever opened it. */
enum class InviteViewer { New, Waitlisted, Member }

/** An invite link: who it's from, and the way in without the waitlist. */
@Composable
fun InviteScreen(
    code: String,
    api: InvitesApi,
    viewer: InviteViewer,
    onSignIn: (inviter: String?) -> Unit,
    onRedeemed: () -> Unit,
    onClose: () -> Unit,
) {
    var check by remember(code) { mutableStateOf<InviteCheck?>(null) }
    var failed by remember(code) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var redeeming by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(code, attempt) {
        failed = false
        try {
            check = api.check(code)
        } catch (_: ApiError) {
            failed = true
        }
    }
    BackHandler(onBack = onClose)
    AuthPage {
        val result = check
        val inviter = result?.inviter
        val name = inviter?.let { it.displayName.ifBlank { it.handle } }
        when {
            failed -> {
                Title(stringResource(R.string.invite_failed_title), stringResource(R.string.invite_failed_body))
                Button(onClick = { attempt++ }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.try_again)) }
            }
            result == null -> CircularProgressIndicator()
            !result.valid -> Title(stringResource(R.string.invite_gone_title), stringResource(R.string.invite_gone_body))
            else -> {
                if (name != null) {
                    Row(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                            Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
                        }
                        Column(Modifier.padding(end = 8.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                stringResource(R.string.invite_from, inviter.handle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (viewer == InviteViewer.Member) {
                    Title(stringResource(R.string.invite_member_title), stringResource(R.string.invite_member_body))
                } else {
                    Title(
                        stringResource(R.string.invite_title),
                        if (name != null) stringResource(R.string.invite_spot, name) else stringResource(R.string.invite_spot_plain),
                    )
                    Button(
                        onClick = {
                            if (viewer == InviteViewer.New) {
                                onSignIn(name)
                            } else {
                                redeeming = true
                                error = null
                                scope.launch {
                                    try {
                                        api.redeem(code)
                                        onRedeemed()
                                    } catch (failure: ApiError) {
                                        error = errorMessage(context, failure)
                                    } finally {
                                        redeeming = false
                                    }
                                }
                            }
                        },
                        enabled = !redeeming,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        if (redeeming) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text(stringResource(if (viewer == InviteViewer.New) R.string.invite_accept else R.string.invite_use))
                        }
                    }
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
        if (failed || result != null) {
            TextButton(onClick = onClose, enabled = !redeeming) {
                Text(stringResource(if (viewer == InviteViewer.Member) R.string.invite_go else R.string.invite_later))
            }
        }
    }
}

@Composable
private fun Title(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** For an invite that came as text: takes the link or only its code. */
@Composable
fun EnterInviteDialog(onCode: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val code = InvitesApi.codeIn(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(LucideR.drawable.lucide_ic_ticket), null) },
        title = { Text(stringResource(R.string.invite_enter_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.invite_enter_hint)) },
                singleLine = true,
                isError = text.isNotBlank() && code == null && text.length > 16,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { code?.let(onCode) }, enabled = code != null) { Text(stringResource(R.string.continue_label)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
