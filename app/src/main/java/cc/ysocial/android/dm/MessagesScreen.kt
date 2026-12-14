package cc.ysocial.android.dm

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.navigation.LocalFloatingNavPadding
import cc.ysocial.android.post.timeAgo
import cc.ysocial.android.ui.components.GroupAvatar
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.dm.ApprovalRequest
import cc.ysocial.shared.dm.Conversation
import cc.ysocial.shared.dm.DeviceState
import cc.ysocial.shared.dm.DmCrypto
import cc.ysocial.shared.dm.InviteStatus
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.ui.components.PaintedName

/** Why the Messages tab can't show conversations, if it can't. */
enum class MessagesAccess { SignedOut, Waitlisted, Allowed }

/** The Messages tab: setting up this phone's keys, then the conversation list. */
@Composable
fun MessagesScreen(
    controller: DmController,
    access: MessagesAccess,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var composing by rememberSaveable { mutableStateOf(false) }
    val ready = controller.ready
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.messages_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (access == MessagesAccess.Allowed && ready != null) {
                IconButton(onClick = controller::openSettings) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_settings), stringResource(R.string.dm_settings_title))
                }
                IconButton(onClick = { composing = true }) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_square_pen), stringResource(R.string.new_message))
                }
            }
        }
        when {
            access == MessagesAccess.SignedOut -> Notice(
                icon = LucideR.drawable.lucide_ic_lock,
                body = stringResource(R.string.messages_signed_out),
            ) {
                Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sign_in)) }
            }
            access == MessagesAccess.Waitlisted -> Notice(
                icon = LucideR.drawable.lucide_ic_lock,
                body = stringResource(R.string.messages_waitlist),
            )
            else -> when (val state = controller.state) {
                DmState.Off, DmState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is DmState.Failed -> Notice(icon = LucideR.drawable.lucide_ic_circle_alert, body = state.message) {
                    OutlinedButton(onClick = { controller.refresh() }) { Text(stringResource(R.string.retry)) }
                }
                is DmState.Device -> DeviceContent(controller, state.device, onCompose = { composing = true })
            }
        }
    }
    if (composing && ready != null) {
        NewMessageDialog(
            busy = controller.busy,
            error = controller.actionError,
            onStart = { handles, name ->
                if (handles.size == 1) controller.startConversation(handles.single()) { composing = false }
                else controller.startGroup(handles, name) { composing = false }
            },
            onDismiss = {
                composing = false
                controller.clearActionError()
            },
        )
    }
}

@Composable
private fun DeviceContent(controller: DmController, device: DeviceState, onCompose: () -> Unit) {
    when (device) {
        is DeviceState.Pending -> Notice(
            icon = LucideR.drawable.lucide_ic_key_round,
            title = stringResource(R.string.messages_pending_title),
            body = stringResource(R.string.messages_pending_body),
            code = DmCrypto.formatCode(device.requestCode),
            error = controller.actionError,
        ) {
            OutlinedButton(onClick = { controller.refresh(quiet = true) }) { Text(stringResource(R.string.check_again)) }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            RecoveryRestoreButton(controller)
            ResetIdentitySection(controller)
        }
        is DeviceState.Confirm -> Notice(
            icon = LucideR.drawable.lucide_ic_shield_check,
            title = stringResource(R.string.messages_confirm_title),
            body = stringResource(R.string.messages_confirm_body),
            code = device.code,
            error = controller.actionError,
        ) {
            Button(onClick = controller::confirmIdentity, enabled = !controller.busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.messages_codes_match))
            }
        }
        is DeviceState.Revoked -> Notice(
            icon = LucideR.drawable.lucide_ic_shield_alert,
            title = stringResource(R.string.messages_revoked_title),
            body = stringResource(R.string.messages_revoked_body),
            error = controller.actionError,
        ) {
            Button(onClick = controller::setUpAgain, enabled = !controller.busy) { Text(stringResource(R.string.messages_set_up_again)) }
        }
        is DeviceState.DeviceLimit -> Notice(
            icon = LucideR.drawable.lucide_ic_shield_alert,
            body = stringResource(R.string.messages_device_limit),
            error = controller.actionError,
        ) {
            OutlinedButton(onClick = { controller.refresh() }) { Text(stringResource(R.string.retry)) }
            if (device.root != null) ResetIdentitySection(controller)
        }
        is DeviceState.Ready -> if (device.recoveryRequired) {
            val save = rememberRecoverySaver(controller)
            Notice(
                icon = LucideR.drawable.lucide_ic_key_round,
                title = stringResource(R.string.dm_recovery_setup_title),
                body = stringResource(R.string.dm_recovery_setup_body),
                error = controller.actionError ?: controller.notice,
            ) {
                Button(onClick = save, enabled = !controller.busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.dm_create_recovery))
                }
            }
        } else {
            ConversationList(controller, device, onCompose)
        }
    }
}

@Composable
private fun ConversationList(controller: DmController, ready: DeviceState.Ready, onCompose: () -> Unit) {
    var approving by remember { mutableStateOf<ApprovalRequest?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalFloatingNavPadding.current),
    ) {
        items(ready.requests, key = { "request:" + it.device.id }) { request ->
            DeviceRequestCard(request, onApprove = { approving = request })
        }
        controller.listError?.let { error ->
            item(key = "error") {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        if (!controller.conversationsLoaded) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (controller.conversations.isEmpty() && controller.listError == null) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.messages_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onCompose).padding(32.dp),
                )
            }
        }
        items(controller.conversations, key = { it.id }) { conversation ->
            ConversationRow(
                conversation = conversation,
                selfId = ready.device.userId,
                typing = controller.typing[conversation.id].orEmpty().isNotEmpty(),
                onClick = { controller.open(conversation.id) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    }
    approving?.let { request ->
        AlertDialog(
            onDismissRequest = { approving = null },
            title = { Text(stringResource(R.string.device_request_title, request.device.label ?: stringResource(R.string.unnamed_device))) },
            text = { Text(stringResource(R.string.device_request_body, DmCrypto.formatCode(request.code))) },
            confirmButton = {
                TextButton(onClick = {
                    controller.approve(request)
                    approving = null
                }) { Text(stringResource(R.string.approve)) }
            },
            dismissButton = { TextButton(onClick = { approving = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun DeviceRequestCard(request: ApprovalRequest, onApprove: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(LucideR.drawable.lucide_ic_smartphone), contentDescription = null)
            Spacer(Modifier.size(12.dp))
            Text(
                text = stringResource(R.string.device_request_title, request.device.label ?: stringResource(R.string.unnamed_device)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onApprove) { Text(stringResource(R.string.approve)) }
        }
    }
}

@Composable
private fun ConversationRow(conversation: Conversation, selfId: String, typing: Boolean, onClick: () -> Unit) {
    val title = conversationTitle(conversation, selfId)
    val subtitle = when {
        typing -> stringResource(R.string.typing)
        conversation.inviteStatus == InviteStatus.Pending && conversation.invitedBy != null && conversation.invitedBy != selfId ->
            stringResource(R.string.message_request)
        conversation.inviteStatus == InviteStatus.Pending && conversation.invitedBy == selfId -> stringResource(R.string.request_sent)
        else -> conversation.lastMessageAtMillis?.let { timeAgo(it) } ?: ""
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (conversation.isGroup) {
            GroupAvatar(conversation.members.filter { it.id != selfId }.map { it.avatarUrl }, Modifier.size(44.dp))
        } else {
            UserAvatar(conversation.peer?.avatarUrl, Modifier.size(44.dp))
        }
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            PaintedName(
                title,
                conversation.peer?.paint?.definition.takeIf { !conversation.isGroup },
                star = conversation.peer?.eveStar.takeIf { !conversation.isGroup },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (conversation.unread > 0) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (typing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (conversation.unread > 0) {
            val label = stringResource(R.string.unread_count, conversation.unread)
            Box(
                modifier = Modifier
                    .widthIn(min = 22.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = conversation.unread.coerceAtMost(99).toString(),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.semanticsLabel(label),
                )
            }
        }
    }
}

/** The group's name, or who's in it besides the viewer. */
@Composable
fun conversationTitle(conversation: Conversation, selfId: String): String =
    conversation.name
        ?: conversation.peer?.displayName
        ?: conversation.members.filter { it.id != selfId }.joinToString(", ") { it.displayName }.ifEmpty { stringResource(R.string.group_chat) }

@Composable
private fun NewMessageDialog(busy: Boolean, error: String?, onStart: (List<String>, String?) -> Unit, onDismiss: () -> Unit) {
    var handle by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val handles = parseHandles(handle)
    // Up to 9 others in a group; several handles start one.
    val valid = handles.size in 1..9
    val group = handles.size > 1
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_message)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text(stringResource(R.string.handle_label)) },
                    supportingText = { Text(stringResource(R.string.dm_handles_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (valid && !busy) onStart(handles, name.ifBlank { null }) }),
                )
                if (group) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(64) },
                        label = { Text(stringResource(R.string.dm_group_name_optional)) },
                        singleLine = true,
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onStart(handles, name.ifBlank { null }) }, enabled = valid && !busy) {
                Text(stringResource(if (group) R.string.dm_start_group else R.string.start_chat))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A centered message with an icon, optional title, a code to compare, and actions. */
@Composable
internal fun Notice(
    icon: Int,
    body: String,
    title: String? = null,
    code: String? = null,
    error: String? = null,
    actions: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = LocalFloatingNavPadding.current),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
        }
        title?.let { Text(it, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center) }
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        code?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        actions()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
    }
}

private fun Modifier.semanticsLabel(label: String): Modifier =
    this.then(Modifier.semantics { contentDescription = label })
