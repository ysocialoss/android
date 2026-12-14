package cc.ysocial.android.dm

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.dm.ConversationContext
import cc.ysocial.shared.dm.DmCrypto
import cc.ysocial.shared.dm.DmMember
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.ui.components.PaintedName

private const val GROUP_LIMIT = 10

/** Who's in the conversation, their security codes, and what the viewer can change. */
@Composable
fun ConversationInfoScreen(thread: ThreadController, context: ConversationContext, dm: DmController, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val owner = context.isGroup && context.self.role == "owner" && context.self.status == "accepted"
    var renaming by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var memberMenu by remember { mutableStateOf<String?>(null) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.back)) }
                Text(
                    stringResource(if (context.isGroup) R.string.dm_group_info else R.string.dm_chat_info),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ConversationAvatar(context, Modifier.size(72.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(threadTitle(context), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    if (!context.isGroup) Text("@" + context.peer.handle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (owner) TextButton(onClick = { renaming = true }) { Text(stringResource(R.string.dm_rename_group)) }
                }
                thread.actionError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp))
                }

                SectionTitle(stringResource(R.string.dm_security_codes))
                Text(
                    stringResource(R.string.dm_security_codes_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                context.people.forEach { person ->
                    val root = person.directory?.root
                    ListItem(
                        headlineContent = { PaintedName(person.member.displayName, person.member.paint?.definition, star = person.member.eveStar, maxLines = 1) },
                        supportingContent = {
                            Text(
                                root?.let { DmCrypto.formatCode(DmCrypto.fingerprint(it)) } ?: stringResource(R.string.dm_no_code),
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailingContent = {
                            if (person.changedIdentity != null) {
                                Text(stringResource(R.string.dm_code_changed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }

                if (context.isGroup) {
                    SectionTitle(stringResource(R.string.dm_members_title, context.members.size))
                    if (owner && context.members.size < GROUP_LIMIT) {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.dm_add_people)) },
                            leadingContent = { Icon(painterResource(LucideR.drawable.lucide_ic_user_plus), null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { adding = true },
                        )
                    }
                    context.members.forEach { member ->
                        MemberRow(
                            member = member,
                            self = member.id == context.self.id,
                            canManage = owner && member.id != context.self.id && member.role != "owner",
                            menuOpen = memberMenu == member.id,
                            onMenu = { memberMenu = if (it) member.id else null },
                            onMakeOwner = {
                                memberMenu = null
                                thread.makeOwner(member.id)
                            },
                            onRemove = {
                                memberMenu = null
                                thread.removeMember(member.id)
                            },
                        )
                    }
                }

                SectionTitle(stringResource(R.string.dm_actions))
                val muted = dm.conversations.find { it.id == context.id }?.muted == true
                ActionRow(
                    if (muted) LucideR.drawable.lucide_ic_bell else LucideR.drawable.lucide_ic_bell_off,
                    stringResource(if (muted) R.string.dm_unmute else R.string.dm_mute),
                    destructive = false,
                ) { dm.setMuted(context.id, !muted) }
                if (context.isGroup) {
                    ActionRow(LucideR.drawable.lucide_ic_log_out, stringResource(R.string.dm_leave_group), destructive = true) { confirmLeave = true }
                } else {
                    ActionRow(LucideR.drawable.lucide_ic_x, stringResource(R.string.dm_close_chat)) { dm.closeConversation(context.id) }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    if (renaming) {
        TextDialog(
            title = stringResource(R.string.dm_rename_group),
            label = stringResource(R.string.dm_group_name),
            initial = context.name.orEmpty(),
            maxLength = 64,
            allowEmpty = true,
            onConfirm = {
                renaming = false
                thread.rename(it.ifBlank { null })
            },
            onDismiss = { renaming = false },
        )
    }
    if (adding) {
        NewChatSheet(
            api = dm.suggestions,
            selfId = context.self.id,
            busy = thread.busy,
            error = thread.actionError,
            onStart = { handles, _ -> thread.addMembers(handles) { adding = false } },
            onDismiss = { adding = false },
            adding = true,
            limit = GROUP_LIMIT - context.members.size,
            excluded = context.members.mapTo(HashSet()) { it.id },
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.dm_leave_group)) },
            text = { Text(stringResource(R.string.dm_leave_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    thread.leave(onLeft = dm::left)
                }) { Text(stringResource(R.string.dm_leave), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun MemberRow(
    member: DmMember,
    self: Boolean,
    canManage: Boolean,
    menuOpen: Boolean,
    onMenu: (Boolean) -> Unit,
    onMakeOwner: () -> Unit,
    onRemove: () -> Unit,
) {
    val status = when {
        member.status == "pending" -> stringResource(R.string.dm_invited)
        member.role == "owner" -> stringResource(R.string.dm_owner)
        else -> null
    }
    ListItem(
        headlineContent = {
            Row {
                PaintedName(member.displayName, member.paint?.definition, Modifier.weight(1f, fill = false), star = member.eveStar, maxLines = 1)
                if (self) Text(" " + stringResource(R.string.dm_you))
            }
        },
        supportingContent = { Text(listOfNotNull("@" + member.handle, status).joinToString(" · ")) },
        leadingContent = { UserAvatar(member.avatarUrl, Modifier.size(40.dp)) },
        trailingContent = if (!canManage) null else {
            {
                Box {
                    IconButton(onClick = { onMenu(true) }) { Icon(painterResource(LucideR.drawable.lucide_ic_ellipsis_vertical), stringResource(R.string.dm_member_options)) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenu(false) }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.dm_make_owner)) },
                            leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_crown), null) },
                            onClick = onMakeOwner,
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.dm_remove_from_group), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_user_minus), null, tint = MaterialTheme.colorScheme.error) },
                            onClick = onRemove,
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp),
    )
}

@Composable
fun ActionRow(icon: Int, text: String, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    ListItem(
        headlineContent = { Text(text, color = color) },
        leadingContent = { Icon(painterResource(icon), null, tint = color) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
fun TextDialog(
    title: String,
    label: String,
    initial: String,
    maxLength: Int,
    allowEmpty: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.take(maxLength) },
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = allowEmpty || value.isNotBlank(), onClick = { onConfirm(value.trim()) }) { Text(stringResource(R.string.dm_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A security code shown large, to compare with someone. */
@Composable
fun CodeBlock(code: String) {
    Text(
        code,
        style = MaterialTheme.typography.titleMedium,
        fontFamily = FontFamily.Monospace,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
    )
}
