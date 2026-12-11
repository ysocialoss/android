package cc.ysocial.android.share

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import cc.ysocial.android.dm.DmController
import cc.ysocial.android.dm.DmState
import cc.ysocial.android.dm.dmErrorMessage
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.contract.User
import cc.ysocial.shared.dm.DmSession
import cc.ysocial.shared.share.ShareLinks
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the share sheet shares: a post or a profile, as a link to its page. */
data class ShareTarget(val isPost: Boolean, val link: String) {
    companion object {
        fun post(id: String) = ShareTarget(true, ShareLinks.post(BuildConfig.API_URL, id))
        fun profile(handle: String) = ShareTarget(false, ShareLinks.profile(BuildConfig.API_URL, handle))
    }
}

/** Opens the share sheet. Null where sharing isn't available (previews): no share button. */
val LocalShare = staticCompositionLocalOf<((ShareTarget) -> Unit)?> { null }

/**
 * Like the web's share menu: copy the link, or pick people from recent chats (or by handle with
 * "More") and send it to each of them in Messages.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(target: ShareTarget, dm: DmController, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val session = dm.session
    val device = dm.ready?.device
    var copied by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // From the conversations the app already loaded, so they show at once. Kept while the sheet is
    // open, so sending doesn't reorder them.
    val people = remember(device, dm.conversationsLoaded) {
        if (device != null && dm.conversationsLoaded) DmSession.recentContacts(dm.conversations, device.userId) else null
    }
    val loadError = dm.listError
    val selected = remember { mutableStateListOf<User>() }
    // Per person (by id): false while sending, true once sent.
    val sent = remember { mutableStateMapOf<String, Boolean>() }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    fun toggle(user: User) {
        error = null
        if (!selected.removeAll { it.id == user.id }) selected += user
    }

    fun send() {
        if (session == null || device == null || sending || selected.isEmpty()) return
        scope.launch {
            sending = true
            error = null
            val failed = mutableListOf<User>()
            for (user in selected.toList()) {
                sent[user.id] = false
                try {
                    session.sendText(device, user.handle, target.link)
                    sent[user.id] = true
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (failure: Exception) {
                    failed += user
                    sent.remove(user.id)
                    error = context.getString(R.string.share_send_failed, user.handle, dmErrorMessage(failure))
                }
            }
            selected.clear()
            selected += failed
            sending = false
            if (failed.isEmpty()) {
                delay(900)
                // Slides down like it came up, then goes.
                sheetState.hide()
                onDismiss()
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (target.isPost) R.string.share_post else R.string.share_profile),
                style = MaterialTheme.typography.titleMedium,
            )
            val list = people
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "copy") {
                    Tile(caption = stringResource(if (copied) R.string.share_copied else R.string.share_copy_link), onClick = {
                        clipboard.setText(AnnotatedString(target.link))
                        copied = true
                    }) {
                        Circle {
                            Icon(
                                painterResource(if (copied) LucideR.drawable.lucide_ic_check else LucideR.drawable.lucide_ic_link_2),
                                contentDescription = null,
                                tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                if (device != null && !dm.conversationsLoaded) {
                    items(3) {
                        Column(Modifier.width(64.dp).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
                        }
                    }
                }
                if (list != null) {
                    items(list + selected.filter { user -> list.none { it.id == user.id } }, key = { it.id }) { user ->
                        val state = sent[user.id]
                        Tile(
                            caption = if (state == true) stringResource(R.string.share_sent) else user.displayName.ifBlank { user.handle },
                            selected = selected.any { it.id == user.id },
                            enabled = state == null && !sending,
                            onClick = { toggle(user) },
                        ) {
                            UserAvatar(user.avatarUrl, Modifier.size(48.dp), CircleShape)
                            if (state != null) {
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (state) Icon(painterResource(LucideR.drawable.lucide_ic_check), null, tint = MaterialTheme.colorScheme.primary)
                                    else CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                    }
                    item(key = "more") {
                        Tile(caption = stringResource(R.string.share_more), enabled = !sending, onClick = { picking = true }) {
                            Circle(border = true) { Icon(painterResource(LucideR.drawable.lucide_ic_plus), null) }
                        }
                    }
                }
            }
            val note = when {
                session == null || dm.state is DmState.Off ->
                    stringResource(if (target.isPost) R.string.share_sign_in_posts else R.string.share_sign_in_profiles)
                dm.state is DmState.Loading -> null
                device == null -> stringResource(R.string.share_dm_setup)
                loadError != null && list.isNullOrEmpty() -> loadError
                list != null && list.isEmpty() && selected.isEmpty() -> stringResource(R.string.share_no_recent)
                else -> null
            }
            note?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (it == loadError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            if (list != null) {
                Button(onClick = ::send, enabled = selected.isNotEmpty() && !sending, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        when {
                            sending -> stringResource(R.string.message_sending)
                            selected.size > 1 -> stringResource(R.string.share_send_to_many, selected.size)
                            selected.size == 1 -> stringResource(R.string.share_send_to, selected[0].displayName.ifBlank { selected[0].handle })
                            else -> stringResource(R.string.send)
                        },
                    )
                }
            }
        }
    }

    if (picking) {
        HandleDialog(
            onAdd = { handle ->
                picking = false
                if (selected.none { it.handle.equals(handle, ignoreCase = true) })
                    selected += User(id = "@$handle", handle = handle, displayName = handle, avatarUrl = null)
            },
            onDismiss = { picking = false },
        )
    }
}

/** "More": someone not in the recent chats, by handle. */
@Composable
private fun HandleDialog(onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf("") }
    val handle = value.trim().removePrefix("@").lowercase()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_send_to_title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(stringResource(R.string.handle_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (handle.isNotEmpty()) onAdd(handle) }),
            )
        },
        confirmButton = { TextButton(onClick = { onAdd(handle) }, enabled = handle.isNotEmpty()) { Text(stringResource(R.string.share_add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Tile(
    caption: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(64.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            content()
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.surface)
                }
            }
        }
        Text(caption, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Circle(border: Boolean = false, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(
                if (border) Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape)
                else Modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            ),
        contentAlignment = Alignment.Center,
    ) { content() }
}
