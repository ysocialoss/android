package cc.ysocial.android.settings

import android.content.Intent
import androidx.compose.ui.text.style.TextOverflow
import android.content.ClipboardManager
import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import cc.ysocial.android.account.AccountApis
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.navigation.SignedInAccount
import cc.ysocial.android.profile.ProfileBanner
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.PaintedName
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.Invite
import cc.ysocial.shared.api.InviteList
import cc.ysocial.shared.api.InvitesApi
import cc.ysocial.shared.contract.Profile
import cc.ysocial.shared.contract.ProfileCard
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** The web's Account section: the profile, invites, and deleting the account. [approved] accounts can invite. */
@Composable
internal fun AccountSettings(
    apis: AccountApis,
    account: SignedInAccount,
    profile: Profile?,
    approved: Boolean,
    onEditProfile: () -> Unit,
    onDeleted: () -> Unit,
) {
    val context = LocalContext.current
    var deleting by rememberSaveable { mutableStateOf(false) }
    ProfileCard(account, profile, onEditProfile)
    if (approved) InviteSettings(apis.invites)
    SettingsGroupTitle(stringResource(R.string.account_danger))
    SettingsNote(stringResource(R.string.account_delete_body))
    OutlinedButton(
        onClick = { deleting = true },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
    ) {
        Icon(painterResource(LucideR.drawable.lucide_ic_trash_2), null, Modifier.padding(end = 8.dp).size(16.dp))
        Text(stringResource(R.string.account_delete))
    }
    if (deleting) {
        DeleteAccountDialog(
            handle = account.handle,
            delete = { apis.account.deleteAccount(account.handle) },
            onDeleted = {
                deleting = false
                Toast.makeText(context, R.string.account_deleted, Toast.LENGTH_LONG).show()
                onDeleted()
            },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun ProfileCard(account: SignedInAccount, profile: Profile?, onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
            .padding(12.dp),
    ) {
        Box(Modifier.padding(bottom = 36.dp)) {
            ProfileBanner(modifier = Modifier.fillMaxWidth(), url = profile?.bannerUrl, crop = profile?.bannerCrop)
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 12.dp, y = 36.dp)
                    .size(72.dp)
                    .clip(RoundedCornerShape(30))
                    .background(colors.background)
                    .padding(4.dp),
            ) { UserAvatar(url = profile?.avatarUrl ?: account.avatarUrl, modifier = Modifier.fillMaxSize()) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                PaintedName(
                    (profile?.displayName ?: account.displayName).ifBlank { account.handle },
                    profile?.paint?.definition,
                    star = profile?.eveStar,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    listOf("@${account.handle}", profile?.pronouns ?: account.pronouns).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Button(onClick = onEdit) { Text(stringResource(R.string.edit_profile)) }
        }
        if (profile != null) {
            Text(
                profile.bio.ifBlank { stringResource(R.string.account_no_bio) },
                style = MaterialTheme.typography.bodyMedium,
                color = if (profile.bio.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** Deleting needs the handle typed out, as on the web. */
@Composable
private fun DeleteAccountDialog(handle: String, delete: suspend () -> Unit, onDeleted: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.account_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.account_delete_body))
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.trim() },
                    enabled = !busy,
                    singleLine = true,
                    label = { Text(stringResource(R.string.account_delete_type, handle)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            delete()
                            onDeleted()
                        } catch (failure: ApiError) {
                            error = errorMessage(context, failure)
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && typed.removePrefix("@") == handle,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(if (busy) R.string.account_deleting else R.string.account_delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Links that let people join without waiting for approval. */
@Composable
private fun InviteSettings(api: InvitesApi) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<InviteList?>(null) }
    var loadError by remember { mutableStateOf<ApiError?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var revoking by remember { mutableStateOf<Invite?>(null) }
    LaunchedEffect(attempt) {
        loadError = null
        try {
            list = api.list()
        } catch (failure: ApiError) {
            loadError = failure
        }
    }

    fun act(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
                list = api.list()
            } catch (failure: ApiError) {
                error = errorMessage(context, failure)
            } finally {
                busy = false
            }
        }
    }

    SettingsGroupTitle(stringResource(R.string.invites))
    SettingsNote(stringResource(R.string.invites_body))
    val loaded = list
    val failure = loadError
    when {
        loaded != null -> {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        pluralStringResource(R.plurals.invites_left, loaded.remaining, loaded.remaining),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        stringResource(R.string.invites_used, loaded.used, loaded.allowance),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(onClick = { act { api.create() } }, enabled = !busy && loaded.remaining > 0) {
                    Text(stringResource(R.string.invites_create))
                }
            }
            error?.let { SettingsError(it) }
            loaded.invites.forEach { invite -> InviteRow(invite, enabled = !busy, onRevoke = { revoking = invite }) }
        }
        failure != null -> SettingsError("${stringResource(R.string.invites_failed)} (${failure.traceCode})") { attempt++ }
        else -> SettingsLoading()
    }
    Spacer(Modifier.height(16.dp))
    revoking?.let { invite ->
        ConfirmDialog(
            title = stringResource(R.string.invites_revoke_title),
            text = stringResource(R.string.invites_revoke_body),
            confirm = stringResource(R.string.invites_revoke),
            onConfirm = {
                revoking = null
                act { api.revoke(invite.id) }
            },
            onDismiss = { revoking = null },
        )
    }
}

@Composable
private fun InviteRow(invite: Invite, enabled: Boolean, onRevoke: () -> Unit) {
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (invite.isOpen) {
            val link = "${BuildConfig.API_URL.trimEnd('/')}/invite/${invite.code}"
            Column(Modifier.weight(1f)) {
                Text(
                    link.substringAfter("://"),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
                invite.expiresAtMillis?.let {
                    Text(stringResource(R.string.invites_expires, shortDate(it)), style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
            CopyButton(link, stringResource(R.string.invites_copy))
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
                context.startActivity(Intent.createChooser(send, null))
            }) { Icon(painterResource(LucideR.drawable.lucide_ic_share_2), stringResource(R.string.share), Modifier.size(18.dp)) }
            IconButton(onClick = onRevoke, enabled = enabled) {
                Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.invites_revoke), Modifier.size(18.dp), tint = muted)
            }
        } else {
            val state = when {
                invite.redeemedBy != null -> stringResource(R.string.invites_joined, invite.redeemedBy!!.handle)
                invite.status == "redeemed" -> stringResource(R.string.invites_redeemed)
                invite.status == "revoked" -> stringResource(R.string.invites_revoked)
                else -> stringResource(R.string.invites_expired)
            }
            Text(state, style = MaterialTheme.typography.bodyMedium, color = muted, modifier = Modifier.weight(1f))
            (invite.redeemedAtMillis ?: invite.createdAtMillis)?.let {
                Text(shortDate(it), style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(end = 12.dp))
            }
        }
    }
}

private fun shortDate(millis: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))

/** Copies [text]; the icon turns into a tick for a moment. */
@Composable
internal fun CopyButton(text: String, label: String) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    IconButton(onClick = {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
        copied = true
    }) {
        Icon(
            painterResource(if (copied) LucideR.drawable.lucide_ic_check else LucideR.drawable.lucide_ic_copy),
            if (copied) stringResource(R.string.copied) else label,
            Modifier.size(18.dp),
        )
    }
}
