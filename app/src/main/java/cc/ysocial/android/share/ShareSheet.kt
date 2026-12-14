package cc.ysocial.android.share

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import cc.ysocial.android.dm.DmController
import cc.ysocial.android.dm.DmState
import cc.ysocial.android.dm.dmErrorMessage
import cc.ysocial.android.people.PeoplePickerSheet
import cc.ysocial.android.post.Post
import cc.ysocial.android.ui.components.GroupAvatar
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.SuggestionsApi
import cc.ysocial.shared.contract.User
import cc.ysocial.shared.dm.Conversation
import cc.ysocial.shared.dm.DmPayload
import cc.ysocial.shared.dm.DmSession
import cc.ysocial.shared.share.ShareLinks
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import cc.ysocial.android.ui.components.PaintedName

/** What the share sheet shares: a [post] or a profile, as a link to its page. */
data class ShareTarget(val link: String, val post: Post? = null) {
    companion object {
        fun post(post: Post) = ShareTarget(ShareLinks.post(BuildConfig.API_URL, post.id), post)
        fun profile(handle: String) = ShareTarget(ShareLinks.profile(BuildConfig.API_URL, handle))
    }
}

/** A chat the link can be sent to: a person, or a group the viewer is in. */
private sealed interface Recipient {
    val id: String

    data class Person(val user: User) : Recipient {
        override val id: String get() = user.id
    }

    data class Group(val chat: Conversation) : Recipient {
        override val id: String get() = chat.id
    }
}

/** Opens the share sheet. Null where sharing isn't available (previews): no share button. */
val LocalShare = staticCompositionLocalOf<((ShareTarget) -> Unit)?> { null }

/**
 * Like the web's share menu: copy the link, make an image of the post, hand the link to another
 * app, or pick groups and people from recent chats (or anyone by name with "More") and send it to
 * each of them in Messages, with a message if the viewer adds one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(
    target: ShareTarget,
    dm: DmController,
    suggestions: SuggestionsApi,
    /** Opens "Share as image" for the target's post, once the sheet is gone. */
    onShareImage: (Post) -> Unit,
    /** The link was copied, sent, or handed to another app. */
    onShared: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val session = dm.session
    val device = dm.ready?.device
    val isPost = target.post != null
    var copied by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // From the conversations the app already loaded, so they show at once. Kept while the sheet is
    // open, so sending doesn't reorder them.
    val recent = remember(device, dm.conversationsLoaded) {
        if (device != null && dm.conversationsLoaded) {
            DmSession.recentGroups(dm.conversations).map { Recipient.Group(it) } +
                DmSession.recentContacts(dm.conversations, device.userId).map { Recipient.Person(it) }
        } else {
            null
        }
    }
    val loadError = dm.listError
    // People found with "More", after the recent ones.
    val added = remember { mutableStateListOf<Recipient>() }
    val selected = remember { mutableStateListOf<Recipient>() }
    // Per recipient (by id): false while sending, true once sent.
    val sent = remember { mutableStateMapOf<String, Boolean>() }
    var note by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }

    val row = rememberLazyListState()
    // Someone just added is at the end, past the edge.
    LaunchedEffect(added.size) { if (added.isNotEmpty()) row.animateScrollToItem((row.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    /** Slides down like it came up, then goes. */
    fun close(then: () -> Unit = {}) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            then()
        }
    }

    fun toggle(recipient: Recipient) {
        error = null
        if (!selected.removeAll { it.id == recipient.id }) selected += recipient
    }

    val groupFallback = stringResource(R.string.group_chat)
    fun name(recipient: Recipient): String = when (recipient) {
        is Recipient.Person -> recipient.user.displayName.ifBlank { recipient.user.handle }
        is Recipient.Group -> recipient.chat.name
            ?: recipient.chat.members.filter { it.id != device?.userId }.joinToString(", ") { it.displayName }.ifEmpty { groupFallback }
    }

    fun send() {
        if (session == null || device == null || sending || selected.isEmpty()) return
        val text = DmSession.shareText(target.link, note)
        scope.launch {
            sending = true
            error = null
            val failed = mutableListOf<Recipient>()
            for (recipient in selected.toList()) {
                sent[recipient.id] = false
                try {
                    when (recipient) {
                        is Recipient.Person -> session.sendText(device, recipient.user.handle, text)
                        is Recipient.Group -> session.send(recipient.chat.id, device, DmPayload(text))
                    }
                    sent[recipient.id] = true
                    onShared()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (failure: Exception) {
                    failed += recipient
                    sent.remove(recipient.id)
                    val who = if (recipient is Recipient.Person) "@" + recipient.user.handle else name(recipient)
                    error = context.getString(R.string.share_send_failed, who, dmErrorMessage(failure))
                }
            }
            selected.clear()
            selected += failed
            sending = false
            if (failed.isEmpty()) {
                delay(900)
                close()
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (isPost) R.string.share_post else R.string.share_profile),
                style = MaterialTheme.typography.titleMedium,
            )
            LazyRow(state = row, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "copy") {
                    Tile(caption = stringResource(if (copied) R.string.share_copied else R.string.share_copy_link), onClick = {
                        clipboard.setText(AnnotatedString(target.link))
                        copied = true
                        onShared()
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
                target.post?.let { post ->
                    item(key = "image") {
                        Tile(caption = stringResource(R.string.share_image), enabled = !sending, onClick = { close { onShareImage(post) } }) {
                            Circle { Icon(painterResource(LucideR.drawable.lucide_ic_image), null) }
                        }
                    }
                }
                item(key = "apps") {
                    Tile(caption = stringResource(R.string.share_apps), onClick = { shareLink(context, target.link); onShared() }) {
                        Circle { Icon(painterResource(LucideR.drawable.lucide_ic_share_2), null) }
                    }
                }
                if (device != null && !dm.conversationsLoaded) {
                    items(3) {
                        Column(Modifier.width(64.dp).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
                        }
                    }
                }
                if (recent != null) {
                    val known = recent.mapTo(HashSet()) { it.id }
                    items(recent + added.filter { it.id !in known }, key = { it.id }) { recipient ->
                        val state = sent[recipient.id]
                        Tile(
                            caption = if (state == true) stringResource(R.string.share_sent) else name(recipient),
                            person = (recipient as? Recipient.Person)?.user?.takeIf { state != true },
                            selected = selected.any { it.id == recipient.id },
                            selectable = true,
                            enabled = state == null && !sending,
                            onClick = { toggle(recipient) },
                        ) {
                            when (recipient) {
                                is Recipient.Person -> UserAvatar(recipient.user.avatarUrl, Modifier.size(48.dp), CircleShape)
                                is Recipient.Group -> GroupAvatar(
                                    recipient.chat.members.filter { it.id != device?.userId }.map { it.avatarUrl },
                                    Modifier.size(48.dp).clip(CircleShape),
                                )
                            }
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
            val hint = when {
                session == null || dm.state is DmState.Off ->
                    stringResource(if (isPost) R.string.share_sign_in_posts else R.string.share_sign_in_profiles)
                dm.state is DmState.Loading -> null
                device == null -> stringResource(R.string.share_dm_setup)
                loadError != null && recent.isNullOrEmpty() -> loadError
                recent != null && recent.isEmpty() && added.isEmpty() -> stringResource(R.string.share_no_recent)
                else -> null
            }
            hint?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (it == loadError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            if (recent != null) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(DmSession.SHARE_NOTE_MAX) },
                    placeholder = { Text(stringResource(R.string.share_note)) },
                    enabled = !sending,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = ::send, enabled = selected.isNotEmpty() && !sending, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        when {
                            sending -> stringResource(R.string.message_sending)
                            selected.size > 1 -> stringResource(R.string.share_send_to_many, selected.size)
                            selected.size == 1 -> stringResource(R.string.share_send_to, name(selected[0]))
                            else -> stringResource(R.string.send)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (picking) {
        PeoplePickerSheet(
            title = stringResource(R.string.share_send_to_title),
            api = suggestions,
            selfId = device?.userId,
            onPick = { user ->
                picking = false
                val person = Recipient.Person(user)
                if (added.none { it.id == user.id }) added += person
                if (selected.none { it.id == user.id } && sent[user.id] == null) selected += person
            },
            onDismiss = { picking = false },
        )
    }
}

/** Hands [link] to another app, through Android's own share sheet. */
private fun shareLink(context: Context, link: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
    context.startActivity(Intent.createChooser(intent, null))
}

@Composable
private fun Tile(
    caption: String,
    onClick: () -> Unit,
    /** Whose name the caption is, for its paint. */
    person: User? = null,
    selected: Boolean = false,
    /** Tapping picks it, rather than doing something. */
    selectable: Boolean = false,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(64.dp)
            .clip(MaterialTheme.shapes.small)
            .then(
                if (selectable) Modifier.toggleable(value = selected, enabled = enabled, role = Role.Checkbox) { onClick() }
                else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            )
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
        PaintedName(caption, person?.paint?.definition, star = person?.eveStar, style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
