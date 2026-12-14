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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.navigation.LocalFloatingNavPadding
import cc.ysocial.android.post.timeAgo
import cc.ysocial.android.ui.components.GroupAvatar
import cc.ysocial.shared.dm.ApprovalRequest
import cc.ysocial.shared.dm.Conversation
import cc.ysocial.shared.dm.DeviceState
import cc.ysocial.shared.dm.DmCrypto
import cc.ysocial.shared.dm.InviteStatus
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.ui.components.PaintedName
import cc.ysocial.android.presence.StatusAvatar
import androidx.annotation.StringRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.menu.MenuRow
import kotlinx.coroutines.launch
import androidx.compose.ui.res.pluralStringResource
import android.content.Context
import androidx.compose.ui.platform.LocalContext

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
                if (controller.canReadAll) {
                    IconButton(onClick = controller::readAll, enabled = !controller.busy) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_check_check), stringResource(R.string.dm_read_all))
                    }
                }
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
        NewChatSheet(
            api = controller.suggestions,
            selfId = ready.device.userId,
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

/** Which conversations the list shows. */
private enum class ChatFilter(@StringRes val label: Int, @StringRes val empty: Int) {
    All(R.string.dm_filter_all, R.string.messages_empty),
    Requests(R.string.dm_filter_requests, R.string.dm_no_requests),
    Unread(R.string.dm_filter_unread, R.string.dm_no_unread),
}

private fun Conversation.shownIn(filter: ChatFilter, selfId: String) = when (filter) {
    ChatFilter.All -> !isRequestFor(selfId) && !isBlockedBy(selfId)
    ChatFilter.Requests -> isRequestFor(selfId) || isBlockedBy(selfId)
    ChatFilter.Unread -> isUnreadFor(selfId)
}

@Composable
private fun ConversationList(controller: DmController, ready: DeviceState.Ready, onCompose: () -> Unit) {
    val selfId = ready.device.userId
    var approving by remember { mutableStateOf<ApprovalRequest?>(null) }
    var filter by rememberSaveable { mutableStateOf(ChatFilter.All) }
    var held by remember { mutableStateOf<String?>(null) }
    val shown = controller.conversations.filter { it.shownIn(filter, selfId) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChatFilter.entries.forEach { entry ->
            val count = when (entry) {
                ChatFilter.All -> 0
                ChatFilter.Requests -> controller.conversations.count { it.isRequestFor(selfId) }
                ChatFilter.Unread -> controller.conversations.count { it.isUnreadFor(selfId) }
            }
            FilterPill(stringResource(entry.label), count, selected = entry == filter) { filter = entry }
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = LocalFloatingNavPadding.current),
    ) {
        items(ready.requests, key = { "request:" + it.device.id }) { request ->
            DeviceRequestCard(request, onApprove = { approving = request })
        }
        (controller.listError ?: controller.actionError)?.let { error ->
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
        } else if (shown.isEmpty() && controller.listError == null) {
            item(key = "empty") {
                Text(
                    text = stringResource(filter.empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable(enabled = filter == ChatFilter.All, onClick = onCompose).padding(32.dp),
                )
            }
        }
        items(shown, key = { it.id }) { conversation ->
            ConversationRow(
                conversation = conversation,
                selfId = selfId,
                typing = controller.typing[conversation.id].orEmpty().isNotEmpty(),
                onClick = { controller.open(conversation.id) },
                onHold = { held = conversation.id },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    }
    controller.conversations.find { it.id == held }?.let { ConversationActions(it, selfId, controller) { held = null } }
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
private fun FilterPill(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val content = if (selected) colors.surface else colors.onSurfaceVariant
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (selected) colors.onSurface else colors.surfaceVariant.copy(alpha = 0.6f))
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 34.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = content)
        if (count > 0) {
            Box(
                Modifier
                    .background(if (selected) content.copy(alpha = 0.2f) else colors.primary, CircleShape)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (count > 99) "99+" else "$count",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) content else colors.onPrimary,
                )
            }
        }
    }
}

/** What a long press on a chat offers. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversationActions(conversation: Conversation, selfId: String, controller: DmController, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit) {
        scope.launch { sheet.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                conversationTitle(conversation, selfId),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            MenuRow(
                if (conversation.muted) LucideR.drawable.lucide_ic_bell else LucideR.drawable.lucide_ic_bell_off,
                stringResource(if (conversation.muted) R.string.dm_unmute else R.string.dm_mute),
            ) { choose { controller.setMuted(conversation.id, !conversation.muted) } }
            MenuRow(
                if (conversation.isGroup) LucideR.drawable.lucide_ic_users else LucideR.drawable.lucide_ic_shield_check,
                stringResource(if (conversation.isGroup) R.string.dm_group_info else R.string.dm_security_code),
            ) { choose { controller.open(conversation.id, info = true) } }
            val openProfile = LocalOpenProfile.current
            val peer = conversation.peer
            if (!conversation.isGroup && peer != null && openProfile != null) {
                MenuRow(LucideR.drawable.lucide_ic_user, stringResource(R.string.open_profile)) { choose { openProfile(peer.handle) } }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            if (conversation.isGroup) {
                MenuRow(LucideR.drawable.lucide_ic_log_out, stringResource(R.string.dm_leave_group), destructive = true) { leaving = true }
            } else {
                MenuRow(LucideR.drawable.lucide_ic_eye_off, stringResource(R.string.dm_close_chat), destructive = true) {
                    choose { controller.closeConversation(conversation.id) }
                }
            }
        }
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.dm_leave_group)) },
            text = { Text(stringResource(R.string.dm_leave_body)) },
            confirmButton = {
                TextButton(onClick = {
                    leaving = false
                    choose { controller.leaveGroup(conversation.id) }
                }) { Text(stringResource(R.string.dm_leave), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: Conversation,
    selfId: String,
    typing: Boolean,
    onClick: () -> Unit,
    onHold: () -> Unit,
) {
    val title = conversationTitle(conversation, selfId)
    val inCall = LocalCalls.current?.of(conversation.id)?.participants?.size ?: 0
    val subtitle = when {
        inCall > 0 -> pluralStringResource(R.plurals.call_people, inCall, inCall)
        typing -> stringResource(R.string.typing)
        conversation.isBlockedBy(selfId) -> stringResource(R.string.dm_blocked)
        conversation.isRequestFor(selfId) -> stringResource(if (conversation.isGroup) R.string.dm_group_invite else R.string.message_request)
        conversation.inviteStatus == InviteStatus.Pending -> stringResource(R.string.request_sent)
        conversation.inviteStatus == InviteStatus.Declined -> stringResource(R.string.dm_request_declined)
        else -> conversation.lastMessageAtMillis?.let { timeAgo(it) } ?: ""
    }
    Row(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onHold).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (conversation.isGroup) {
            GroupAvatar(conversation.members.filter { it.id != selfId }.map { it.avatarUrl }, Modifier.size(44.dp))
        } else {
            StatusAvatar(conversation.peer?.avatarUrl, conversation.peer?.id, 44.dp)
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
                    color = if (inCall > 0) CallGreen else if (typing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (conversation.muted) {
            Icon(
                painterResource(LucideR.drawable.lucide_ic_bell_off),
                stringResource(R.string.dm_muted),
                Modifier.padding(horizontal = 8.dp).size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
fun Conversation.title(context: Context, selfId: String): String =
    name
        ?: peer?.displayName
        ?: members.filter { it.id != selfId }.joinToString(", ") { it.displayName }.ifEmpty { context.getString(R.string.group_chat) }

@Composable
fun conversationTitle(conversation: Conversation, selfId: String): String = conversation.title(LocalContext.current, selfId)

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
