package cc.ysocial.android.dm

import android.Manifest
import android.content.pm.PackageManager
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.GroupAvatar
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.dm.ConversationContext
import cc.ysocial.shared.dm.DmMessage
import cc.ysocial.shared.dm.DmPayload
import cc.ysocial.shared.dm.DmSession
import cc.ysocial.shared.dm.InviteStatus
import cc.ysocial.shared.dm.LocalDevice
import cc.ysocial.shared.dm.MessageFile
import cc.ysocial.shared.dm.SystemEvent
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import cc.ysocial.android.ui.components.PaintedName
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import cc.ysocial.android.post.MessageTextView
import cc.ysocial.shared.contract.PostMention
import kotlinx.coroutines.delay
import android.text.format.Formatter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import cc.ysocial.android.post.composer.ImageCropDialog
import cc.ysocial.android.post.composer.MentionSuggestions
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.post.menu.PostMenuController
import cc.ysocial.android.ui.components.EmojiPickerSheet
import cc.ysocial.shared.composer.MentionQuery
import coil3.compose.AsyncImage
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.res.pluralStringResource
import cc.ysocial.android.voicechat.LocalVoiceChat
import cc.ysocial.android.voicechat.VoiceChatTarget

/** Quick reactions, like the web client's. */
private val reactionChoices = listOf("👍", "❤️", "😂", "🎉", "😮", "🙏", "👀")

/** An open conversation, over the tabs. */
@Composable
fun ThreadScreen(
    dm: DmController,
    session: DmSession,
    device: LocalDevice,
    conversationId: String,
    onTyping: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current
    val thread = remember(conversationId, device.id) {
        ThreadController(session, device, conversationId, scope, onSent = dm::loadConversations, onLoaded = dm::shareHistory)
    }
    LaunchedEffect(thread) {
        thread.load()
        dm.changes.filter { it.id == null || it.id == conversationId }.collect { thread.onChanged(it.messageId) }
    }
    var infoOpen by rememberSaveable(conversationId) { mutableStateOf(dm.openInfo) }
    var viewing by remember { mutableStateOf<MessageFile?>(null) }
    var saving by remember { mutableStateOf<MessageFile?>(null) }
    var actionsFor by remember { mutableStateOf<DmMessage?>(null) }
    var infoFor by remember { mutableStateOf<String?>(null) }
    var reactingTo by remember { mutableStateOf<String?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }

    BackHandler {
        when {
            infoOpen -> infoOpen = false
            thread.search != null -> thread.closeSearch()
            else -> dm.close()
        }
    }

    // Decrypted files are written only where the user chose to save them.
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val file = saving ?: return@rememberLauncherForActivityResult
        saving = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val bytes = thread.open(file)
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }
                saveError = null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                saveError = dmErrorMessage(failure)
            }
        }
    }
    val media = remember(thread) {
        MessageMedia(
            thread = thread,
            baseUrl = dm.baseUrl,
            onSave = { file ->
                saving = file
                saveLauncher.launch(file.name)
            },
            onView = { viewing = it },
        )
    }
    val context = thread.context
    // New messages from someone end their typing indicator.
    LaunchedEffect(thread.messages.lastOrNull()?.id) {
        thread.messages.lastOrNull()?.let { dm.stopTyping(conversationId, it.senderId) }
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            val search = thread.search
            if (search != null && context != null) {
                ThreadSearchBar(search, context.isGroup, context.peer.displayName, onClose = thread::closeSearch)
            } else {
                ThreadHeader(context, onBack = dm::close, onSearch = thread::openSearch, onInfo = { infoOpen = true })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            if (context != null) CallBanner(conversationId, threadTitle(context))
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    thread.loading && context == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    thread.error != null && context == null -> Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(thread.error.orEmpty(), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = thread::load) { Text(stringResource(R.string.retry)) }
                    }
                    context != null -> MessageList(
                        thread = thread,
                        context = context,
                        typing = dm.typing[conversationId].orEmpty(),
                        media = media,
                        readReceipts = dm.preferences?.readReceipts != false,
                        onActions = { actionsFor = it },
                        onInfo = { infoOpen = true },
                    )
                }
                if (search != null && search.active && context != null) {
                    ThreadSearchResults(search, context, thread.selfId, onPick = {
                        thread.closeSearch()
                        thread.jump(it)
                    })
                }
                if (thread.jumping) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            }
            saveError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            }
            if (context != null && search == null) {
                ThreadFooter(thread, context, dm, onTyping = { onTyping(conversationId) }, onDeclined = dm::left)
            }
        }
    }

    if (thread.missing) {
        val missing = stringResource(R.string.dm_message_gone)
        LaunchedEffect(Unit) {
            Toast.makeText(appContext, missing, Toast.LENGTH_SHORT).show()
            thread.clearMissing()
        }
    }
    actionsFor?.let { message ->
        MessageActionsSheet(
            message = message,
            thread = thread,
            own = message.senderId == thread.selfId,
            canInteract = context?.let { it.inviteStatus == InviteStatus.Accepted || it.isGroup } ?: false,
            reports = LocalPostMenu.current,
            onInfo = { infoFor = message.id },
            onMoreEmoji = { reactingTo = message.id },
            onDismiss = { actionsFor = null },
        )
    }
    // By id: reads and reactions change the message meanwhile.
    thread.messages.find { it.id == infoFor }?.let { message ->
        if (context != null) MessageInfoSheet(message, context, dm.preferences?.readReceipts != false) { infoFor = null }
    }
    thread.messages.find { it.id == reactingTo }?.let { message ->
        EmojiPickerSheet(
            onPick = {
                reactingTo = null
                thread.react(message, it)
            },
            onDismiss = { reactingTo = null },
        )
    }
    viewing?.let { file ->
        PhotoViewer(file, thread, onSave = { media.onSave(file) }, onDismiss = { viewing = null })
    }
    if (infoOpen && context != null) {
        ConversationInfoScreen(thread, context, dm, onBack = { infoOpen = false })
    }
}

@Composable
private fun ThreadHeader(context: ConversationContext?, onBack: () -> Unit, onSearch: () -> Unit, onInfo: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().height(56.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.back))
        }
        if (context != null) {
            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onInfo).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConversationAvatar(context, Modifier.size(36.dp))
                Spacer(Modifier.size(10.dp))
                Column {
                    PaintedName(
                        threadTitle(context),
                        context.peer.paint?.definition.takeIf { !context.isGroup },
                        star = context.peer.eveStar.takeIf { !context.isGroup },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        if (context.isGroup) stringResource(R.string.dm_member_count, context.members.size) else "@" + context.peer.handle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            CallButton(context)
            IconButton(onClick = onSearch) {
                Icon(painterResource(LucideR.drawable.lucide_ic_search), stringResource(R.string.dm_search), Modifier.size(22.dp))
            }
            IconButton(onClick = onInfo) {
                Icon(painterResource(LucideR.drawable.lucide_ic_info), stringResource(R.string.dm_conversation_info))
            }
        }
    }
}

/** Starts a call in the chat, or joins the one that's going on. */
@Composable
private fun CallButton(context: ConversationContext) {
    val voiceChat = LocalVoiceChat.current ?: return
    val call = LocalCalls.current?.of(context.id)
    val inCall = voiceChat.conversationId == context.id
    val possible = if (context.isGroup) context.self.status == "accepted" else context.inviteStatus == InviteStatus.Accepted
    val title = threadTitle(context)
    IconButton(
        onClick = { voiceChat.request(VoiceChatTarget.call(context.id, title, start = call == null)) },
        enabled = possible && !inCall,
    ) {
        Icon(
            painterResource(LucideR.drawable.lucide_ic_phone),
            stringResource(if (inCall) R.string.call_in else if (call != null) R.string.call_join_label else R.string.call_start),
            Modifier.size(22.dp),
            tint = if (inCall || call != null) CallGreen else LocalContentColor.current.copy(alpha = if (possible) 1f else 0.38f),
        )
    }
}

/** The chat's picture: the peer's avatar, or a group's grid of the other members'. */
@Composable
fun ConversationAvatar(context: ConversationContext, modifier: Modifier = Modifier) {
    if (context.isGroup) GroupAvatar(context.others.map { it.avatarUrl }, modifier)
    else UserAvatar(context.peer.avatarUrl, modifier)
}

/** A member's (or former member's) avatar URL. */
private fun ConversationContext.avatarOf(userId: String): String? =
    members.find { it.id == userId }?.avatarUrl ?: former.find { it.id == userId }?.avatarUrl

/**
 * When a message was sent, by the clock (following the phone's 12/24-hour setting): "14:10"
 * today, "Yesterday 14:10", else with the date ("3 Dec, 14:10"; the year only if it isn't this one).
 */
@Composable
internal fun messageTime(millis: Long): String {
    val context = LocalContext.current
    val time = DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_TIME)
    return when {
        DateUtils.isToday(millis) -> time
        DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS) -> stringResource(R.string.dm_yesterday_at, time)
        else -> DateUtils.formatDateTime(
            context,
            millis,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
        )
    }
}

/** Messages closer than this from the same sender share one avatar, name and time. */
private const val RUN_GAP_MS = 10 * 60 * 1000L

/** Whether [newer] directly continues [older]'s run: same sender, no event between, no long pause. */
private fun sameRun(older: DmMessage?, newer: DmMessage?): Boolean =
    older != null && newer != null && older.system == null && newer.system == null &&
        older.senderId == newer.senderId && newer.createdAtMillis - older.createdAtMillis <= RUN_GAP_MS

fun threadTitle(context: ConversationContext): String =
    context.name ?: if (context.isGroup) context.others.joinToString(", ") { it.displayName } else context.peer.displayName

@Composable
private fun MessageList(
    thread: ThreadController,
    context: ConversationContext,
    typing: Set<String>,
    media: MessageMedia,
    readReceipts: Boolean,
    onActions: (DmMessage) -> Unit,
    onInfo: () -> Unit,
) {
    val listState = rememberLazyListState()
    // Newest at the bottom: the list is reversed, so index 0 is the newest.
    val items = thread.messages.asReversed()
    val newestId = thread.messages.lastOrNull()?.id
    val pendingCount = thread.outgoing.size
    val byId = remember(thread.messages) { thread.messages.associateBy { it.id } }
    // Read receipts go under the viewer's newest message someone has read.
    val seen = remember(thread.messages, readReceipts) {
        if (!readReceipts) null else thread.messages.lastOrNull { message ->
            message.senderId == thread.selfId && message.readBy.any { it.userId != thread.selfId }
        }
    }
    LaunchedEffect(newestId, pendingCount) {
        if (listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0)
    }
    val mentions = remember(context) {
        (context.members.map { it.toUser() } + context.former).map { PostMention(it.id, it.handle, it.handle) }
    }
    // Lazy items before the newest message.
    val before = thread.outgoing.size + if (typing.isNotEmpty()) 1 else 0
    // The list is reversed: a negative offset moves the item up from the bottom edge.
    suspend fun show(id: String, up: Float) {
        val index = items.indexOfFirst { it.id == id }
        if (index >= 0) listState.scrollToItem(before + index, -(listState.layoutInfo.viewportSize.height * up).toInt())
    }
    LaunchedEffect(thread.firstUnread) { thread.firstUnread?.let { show(it, 0.6f) } }
    var pointedOut by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(thread.jumpTo) {
        val id = thread.jumpTo ?: return@LaunchedEffect
        show(id, 0.4f)
        pointedOut = id
        delay(1_600)
        pointedOut = null
        thread.jumped()
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .filter { it >= listState.layoutInfo.totalItemsCount - 5 }
            .collect { thread.loadOlder() }
    }
    LazyColumn(
        state = listState,
        reverseLayout = true,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (typing.isNotEmpty()) {
            item(key = "typing") {
                val name = context.nameOf(typing.first()) ?: stringResource(R.string.someone)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    // Everyone typing, their avatars stacked like on the web.
                    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                        typing.take(3).forEach { id -> UserAvatar(context.avatarOf(id), Modifier.size(20.dp)) }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.is_typing, name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(thread.outgoing.asReversed(), key = { "out:" + it.id }) { message ->
            OutgoingRow(message, thread)
        }
        itemsIndexed(items, key = { _, message -> message.id }) { index, message ->
            // Reversed: the next item is the older message. A new sender, or a long pause, starts a
            // run that gets the avatar (and, in groups, the name), like the web's message headers;
            // only its last message shows the time.
            val runStart = !sameRun(items.getOrNull(index + 1), message)
            val runEnd = !sameRun(message, items.getOrNull(index - 1))
            val row = @Composable {
                MessageRow(
                    message = message,
                    context = context,
                    own = message.senderId == thread.selfId,
                    showName = context.isGroup && runStart,
                    showAvatar = runStart,
                    showTime = runEnd,
                    quoted = message.payload?.replyTo?.let { byId[it] },
                    media = media,
                    mentions = mentions,
                    pointedOut = message.id == pointedOut,
                    selfId = thread.selfId,
                    readers = if (message.id == seen?.id) seen.readBy.map { it.userId }.filter { it != thread.selfId }.distinct() else emptyList(),
                    onActions = { onActions(message) },
                    onInfo = onInfo,
                )
            }
            if (message.id == thread.firstUnread) {
                // Reversed only among items: inside one, this comes first.
                Column {
                    UnreadSeparator()
                    Spacer(Modifier.height(4.dp))
                    row()
                }
            } else {
                row()
            }
        }
        if (thread.loadingOlder) {
            item(key = "older") {
                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                }
            }
        }
        if (items.isEmpty() && thread.outgoing.isEmpty()) {
            item(key = "empty") { Caption(stringResource(R.string.no_messages_yet), own = false, center = true) }
        }
        if (!thread.hasOlder) {
            item(key = "e2e") {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_lock), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.encrypted_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun OutgoingRow(message: OutgoingMessage, thread: ThreadController) {
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
        val preview = message.preview
        val label = when {
            preview.file != null -> (if (preview.file!!.isImage) stringResource(R.string.dm_photo) else preview.file!!.name)
            preview.voice != null -> stringResource(R.string.dm_voice_message)
            preview.gif != null -> "GIF"
            preview.poll != null -> stringResource(R.string.dm_poll_label, preview.poll!!.title)
            else -> null
        }
        label?.let { Bubble(AnnotatedString(it), own = true, faded = true, italic = true) }
        if (preview.text.isNotBlank()) Bubble(AnnotatedString(preview.text), own = true, faded = true)
        val failed = message.failed
        when {
            failed != null -> {
                Text(stringResource(R.string.message_failed, failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(onClick = { thread.discard(message) }) { Text(stringResource(R.string.discard)) }
                    TextButton(onClick = { thread.retry(message) }) { Text(stringResource(R.string.retry)) }
                }
            }
            message.progress != null -> LinearProgressIndicator(
                progress = { message.progress },
                modifier = Modifier.widthIn(max = 160.dp).padding(vertical = 4.dp),
            )
            else -> Caption(stringResource(R.string.message_sending), own = true)
        }
    }
}

@Composable
private fun MessageRow(
    message: DmMessage,
    context: ConversationContext,
    own: Boolean,
    showName: Boolean,
    /** Others' messages: the first of a run shows the sender's avatar, the rest leave its space. */
    showAvatar: Boolean,
    /** The last message of a run shows when it was sent; the others only "edited" or receipts. */
    showTime: Boolean,
    quoted: DmMessage?,
    media: MessageMedia,
    mentions: List<PostMention>,
    /** Just jumped to. */
    pointedOut: Boolean,
    selfId: String,
    /** Who has read this message (the viewer's newest read one); empty everywhere else. */
    readers: List<String>,
    onActions: () -> Unit,
    /** Opens the conversation info with everyone's security code. */
    onInfo: () -> Unit,
) {
    val system = message.system
    if (system?.type == SystemEvent.IDENTITY_CHANGED) {
        SecurityCodeNote(systemText(system, context), onInfo)
        return
    }
    if (system != null) {
        if (system.type == SystemEvent.CALL) CallNote(system, systemText(system, context), context.self.id)
        else Caption(systemText(system, context), own = false, center = true)
        return
    }
    val glow by animateColorAsState(
        if (pointedOut) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent,
        tween(if (pointedOut) 150 else 700),
        label = "pointed out",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (showAvatar && !own) 6.dp else 0.dp)
            .background(glow, RoundedCornerShape(14.dp))
            .then(if (message.payload != null) Modifier.holdAnywhere(stringResource(R.string.dm_message_actions), onActions) else Modifier),
    ) {
        if (!own) {
            if (showAvatar) UserAvatar(context.avatarOf(message.senderId), Modifier.size(AvatarSize))
            else Spacer(Modifier.width(AvatarSize))
            Spacer(Modifier.width(8.dp))
        }
        Column(
            horizontalAlignment = if (own) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.weight(1f),
        ) {
            if (showName && !own) {
                val sender = context.userOf(message.senderId)
                PaintedName(
                    sender?.displayName ?: stringResource(R.string.someone),
                    sender?.paint?.definition,
                    star = sender?.eveStar,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp),
                )
            }
            val payload = message.payload
            if (payload == null) {
                Bubble(AnnotatedString(stringResource(R.string.message_unreadable)), own = own, italic = true)
            } else {
                if (payload.replyTo != null) {
                    ReplyQuote(
                        name = quoted?.let { context.nameOf(it.senderId) } ?: stringResource(R.string.someone),
                        author = quoted?.let { context.userOf(it.senderId) },
                        summary = quoted?.payload?.summary().orEmpty(),
                        modifier = Modifier.widthIn(max = 260.dp).clickable { media.thread.jump(payload.replyTo!!) },
                    )
                }
                MessageAttachments(message, payload, own, media, selfId)
                if (payload.text.isNotBlank() && !isOnlyCard(payload.text)) {
                    if (isEmojiOnly(payload.text)) {
                        Bubble(AnnotatedString(payload.text), own = own, emojiOnly = true)
                    } else {
                        TextBubble(own) { tint -> MessageTextView(message.id, payload.text, mentions, MaterialTheme.typography.bodyLarge, tint) }
                    }
                }
                // Like on the web: cards for the text's links, under it.
                if (payload.text.isNotBlank()) MessageEmbedCards(payload.text, media.thread)
            }
            val reactions = message.reactions.groupingBy { it.emoji }.eachCount()
            if (reactions.isNotEmpty()) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.clickable(onClick = onActions)) {
                    Text(
                        reactions.entries.joinToString(" ") { (emoji, count) -> if (count > 1) "$emoji $count" else emoji },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            val time = listOfNotNull(
                messageTime(message.createdAtMillis).takeIf { showTime },
                stringResource(R.string.dm_edited).takeIf { message.edited },
            ).joinToString(" · ")
            if (context.isGroup && readers.isNotEmpty()) {
                // Groups show who read it as small stacked avatars, like the web.
                val label = stringResource(R.string.dm_seen_by, readers.joinToString(", ") { context.nameOf(it) ?: "?" })
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
                    if (time.isNotEmpty()) {
                        Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy((-4).dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
                    ) {
                        readers.take(MAX_READER_AVATARS).forEach { id ->
                            UserAvatar(
                                context.avatarOf(id),
                                Modifier
                                    .size(16.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.background, RoundedCornerShape(30)),
                            )
                        }
                        if (readers.size > MAX_READER_AVATARS) {
                            Text(
                                "+${readers.size - MAX_READER_AVATARS}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            } else {
                val receipt = if (readers.isNotEmpty()) stringResource(R.string.dm_seen) else null
                val caption = listOfNotNull(time.ifEmpty { null }, receipt).joinToString(" · ")
                if (caption.isNotEmpty()) Caption(caption, own = own)
            }
        }
    }
}

/** A long press on anything inside, also on links and buttons, which then don't get the tap. */
@Composable
private fun Modifier.holdAnywhere(label: String, onHold: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val hold by rememberUpdatedState(onHold)
    return this
        .semantics {
            onLongClick(label) {
                hold()
                true
            }
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val held = try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val moved = event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }
                            if (moved || event.changes.size > 1 || event.changes.none { it.pressed }) break
                        }
                        false
                    }
                } catch (_: PointerEventTimeoutCancellationException) {
                    true
                }
                if (held) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    hold()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
        }
}

private val AvatarSize = 32.dp
private const val MAX_READER_AVATARS = 6

private fun isEmojiOnly(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.length > 16) return false
    return trimmed.codePoints().allMatch { Character.getType(it) == Character.OTHER_SYMBOL.toInt() || it == 0x200D || it == 0xFE0F || Character.isSurrogate(it.toChar()) || (it in 0x1F3FB..0x1F3FF) || Character.isWhitespace(it) }
}

@Composable
private fun systemText(event: SystemEvent, context: ConversationContext): String {
    val self = context.self.id
    val you = stringResource(R.string.dm_you_lowercase)
    val actor = if (event.actorId == self) stringResource(R.string.you) else context.nameOf(event.actorId) ?: stringResource(R.string.someone)
    val targets = event.targetIds.mapNotNull { if (it == self) you else context.nameOf(it) }.joinToString(", ")
    return when (event.type) {
        "created" -> stringResource(R.string.system_created, actor)
        "added" -> if (targets.isEmpty()) stringResource(R.string.system_added, actor) else stringResource(R.string.dm_system_added_names, actor, targets)
        "removed" -> if (targets.isEmpty()) stringResource(R.string.system_removed, actor) else stringResource(R.string.dm_system_removed_names, actor, targets)
        "left" -> stringResource(R.string.system_left, actor)
        "renamed" -> event.name?.let { stringResource(R.string.dm_system_renamed_to, actor, it) } ?: stringResource(R.string.system_renamed, actor)
        SystemEvent.IDENTITY_CHANGED ->
            if (context.isGroup) stringResource(R.string.dm_system_code_changed, actor)
            else stringResource(R.string.dm_system_code_changed_direct, actor)
        SystemEvent.CALL -> {
            val lasted = event.call?.lastedSeconds
            when {
                lasted == null -> stringResource(R.string.call_started, actor)
                event.missedBy(self) -> stringResource(R.string.call_missed, actor, callLength(lasted))
                else -> stringResource(R.string.call_started_lasted, actor, callLength(lasted))
            }
        }
        "demoted" -> stringResource(R.string.dm_system_demoted, actor, targets)
        "promoted" -> if (targets.isEmpty()) stringResource(R.string.system_role, actor) else stringResource(R.string.dm_system_promoted, actor, targets)
        else -> stringResource(R.string.system_role, actor)
    }
}

/** The call is over, and [userId] was never in it. */
private fun SystemEvent.missedBy(userId: String) =
    call?.endedAt != null && actorId != userId && userId !in call?.joinedIds.orEmpty()

@Composable
private fun callLength(seconds: Long): String {
    val minutes = (seconds / 60).toInt()
    return when {
        minutes < 1 -> stringResource(R.string.call_length_seconds)
        minutes < 60 -> pluralStringResource(R.plurals.call_length_minutes, minutes, minutes)
        else -> pluralStringResource(R.plurals.call_length_hours, minutes / 60, minutes / 60)
    }
}

/** A call in the history. */
@Composable
private fun CallNote(event: SystemEvent, text: String, selfId: String) {
    val missed = event.missedBy(selfId)
    val color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .widthIn(max = 320.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(if (missed) LucideR.drawable.lucide_ic_phone_missed else LucideR.drawable.lucide_ic_phone), null, Modifier.size(14.dp), tint = color)
            Text(text, style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
private fun Bubble(text: AnnotatedString, own: Boolean, faded: Boolean = false, italic: Boolean = false, emojiOnly: Boolean = false) {
    if (emojiOnly) {
        Text(text, fontSize = 40.sp, lineHeight = 46.sp, modifier = Modifier.padding(horizontal = 4.dp))
        return
    }
    val background = if (own) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val foreground = if (own) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (faded) background.copy(alpha = 0.6f) else background,
        modifier = Modifier.widthIn(max = 300.dp),
    ) {
        Text(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.bodyLarge,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

/** A bubble around a message's formatted text, in the colour it gets. */
@Composable
private fun TextBubble(own: Boolean, content: @Composable (Color) -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (own) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.widthIn(max = 300.dp),
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
            content(if (own) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** Above the first message that was unread when the chat was opened. */
@Composable
private fun UnreadSeparator() {
    val color = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HorizontalDivider(Modifier.weight(1f), color = color.copy(alpha = 0.5f))
        Text(stringResource(R.string.dm_new_messages), style = MaterialTheme.typography.labelMedium, color = color)
        HorizontalDivider(Modifier.weight(1f), color = color.copy(alpha = 0.5f))
    }
}

/** A tappable note that someone's security code changed, like WhatsApp's; it opens the codes. */
@Composable
private fun SecurityCodeNote(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            onClick = onClick,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(painterResource(LucideR.drawable.lucide_ic_shield), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Caption(text: String, own: Boolean, center: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (center) TextAlign.Center else if (own) TextAlign.End else TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Long press on a message: react, reply, copy, edit, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageActionsSheet(
    message: DmMessage,
    thread: ThreadController,
    own: Boolean,
    canInteract: Boolean,
    reports: PostMenuController?,
    onInfo: () -> Unit,
    onMoreEmoji: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val payload = message.payload ?: return
    val mine = message.reactions.firstOrNull { it.userId == thread.selfId }?.emoji
    var confirmDelete by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 16.dp)) {
            if (canInteract) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    reactionChoices.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (emoji == mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    thread.react(message, emoji)
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center,
                        ) { Text(emoji, fontSize = 22.sp) }
                    }
                    // Any other emoji; the viewer's own one shows here if it's not among the quick ones.
                    val other = mine?.takeIf { it !in reactionChoices }
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (other != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                onMoreEmoji()
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (other != null) Text(other, fontSize = 22.sp)
                        else Icon(painterResource(LucideR.drawable.lucide_ic_smile_plus), stringResource(R.string.dm_more_reactions), Modifier.size(20.dp))
                    }
                }
            }
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                headlineContent = { Text(stringResource(R.string.dm_reply)) },
                leadingContent = { Icon(painterResource(LucideR.drawable.lucide_ic_reply), null) },
                modifier = Modifier.clickable {
                    thread.stopEditing()
                    thread.replyingTo = message
                    onDismiss()
                },
            )
            if (payload.text.isNotBlank()) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(stringResource(R.string.dm_copy_text)) },
                    leadingContent = { Icon(painterResource(LucideR.drawable.lucide_ic_copy), null) },
                    modifier = Modifier.clickable {
                        clipboard.setText(AnnotatedString(payload.text))
                        onDismiss()
                    },
                )
            }
            if (own) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(stringResource(R.string.dm_info)) },
                    leadingContent = { Icon(painterResource(LucideR.drawable.lucide_ic_info), null) },
                    modifier = Modifier.clickable {
                        onInfo()
                        onDismiss()
                    },
                )
            } else if (reports != null) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(stringResource(R.string.report_message), color = MaterialTheme.colorScheme.error) },
                    leadingContent = { Icon(painterResource(LucideR.drawable.lucide_ic_flag), null, tint = MaterialTheme.colorScheme.error) },
                    modifier = Modifier.clickable {
                        reports.startReport(thread.report(message))
                        onDismiss()
                    },
                )
            }
            if (own && payload.voice == null) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(stringResource(R.string.dm_edit)) },
                    leadingContent = { Icon(painterResource(LucideR.drawable.lucide_ic_pencil), null) },
                    modifier = Modifier.clickable {
                        thread.startEditing(message)
                        onDismiss()
                    },
                )
            }
            if (own) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(stringResource(R.string.dm_delete_for_everyone), color = MaterialTheme.colorScheme.error) },
                    leadingContent = { Icon(painterResource(LucideR.drawable.lucide_ic_trash_2), null, tint = MaterialTheme.colorScheme.error) },
                    modifier = Modifier.clickable { confirmDelete = true },
                )
            }
        }
    }
    if (confirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.dm_delete_title)) },
            text = { Text(stringResource(R.string.dm_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    thread.delete(message)
                    confirmDelete = false
                    onDismiss()
                }) { Text(stringResource(R.string.dm_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Invite answers, warnings, or the composer, depending on what the conversation allows. */
@Composable
private fun ThreadFooter(thread: ThreadController, context: ConversationContext, dm: DmController, onTyping: () -> Unit, onDeclined: () -> Unit) {
    val changed = context.focus?.changedIdentity
    Column(modifier = Modifier.fillMaxWidth()) {
        thread.actionError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
        }
        val declinedByMe = !context.isGroup && context.inviteStatus == InviteStatus.Declined && context.invitedBy != null && context.invitedBy != context.self.id
        when {
            changed != null -> Banner(stringResource(R.string.identity_unverified, context.peer.displayName))
            context.awaitingAnswer -> Banner(stringResource(R.string.invite_body, context.nameOf(context.invitedBy!!) ?: stringResource(R.string.someone))) {
                OutlinedButton(onClick = { thread.respond(false, onDeclined) }, enabled = !thread.busy) { Text(stringResource(R.string.decline)) }
                Button(onClick = { thread.respond(true) {} }, enabled = !thread.busy) { Text(stringResource(R.string.accept)) }
            }
            declinedByMe -> Banner(stringResource(R.string.dm_declined_body)) {
                Button(onClick = { dm.unblock(context.id) }, enabled = !dm.busy) { Text(stringResource(R.string.dm_turn_on_messages)) }
            }
            context.inviteStatus == InviteStatus.Declined && !context.isGroup -> Banner(stringResource(R.string.dm_unavailable_body))
            else -> {
                if (!context.isGroup && context.inviteStatus == InviteStatus.Pending) {
                    Banner(stringResource(R.string.request_progress, context.requestSent))
                }
                Composer(thread, context, dm, onTyping = onTyping)
            }
        }
    }
}

@Composable
private fun Banner(text: String, actions: @Composable () -> Unit = {}) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) { actions() }
    }
}

@Composable
private fun Composer(thread: ThreadController, context: ConversationContext, dm: DmController, onTyping: () -> Unit) {
    val appContext = LocalContext.current
    val scope = rememberCoroutineScope()
    // What was typed stays when the chat is left.
    val draft = remember(context.id) { dm.draft(context.id) }
    var field by rememberSaveable(context.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(draft.text, TextRange(draft.text.length)))
    }
    val text = field.text
    val attached = draft.file
    var cropping by remember { mutableStateOf(false) }
    fun write(value: String) {
        field = TextFieldValue(value, TextRange(value.length))
    }
    var lastTyping by remember { mutableLongStateOf(0L) }
    var menu by remember { mutableStateOf(false) }
    var gifs by remember { mutableStateOf(false) }
    var poll by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<VoiceRecorder?>(null) }
    var pickError by remember { mutableStateOf<String?>(null) }
    val editing = thread.editing
    val replying = thread.replyingTo

    // Editing puts the message's text in the field.
    LaunchedEffect(editing?.id) {
        // Leaving the edit brings the draft back.
        if (editing != null) write(editing.payload?.text.orEmpty()) else if (text != draft.text) write(draft.text)
    }

    fun pick(uri: android.net.Uri?, asPhoto: Boolean) {
        if (uri == null) return
        scope.launch {
            try {
                val file = DmMedia.read(appContext, uri, asPhoto)
                pickError = null
                draft.file = file
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                pickError = failure.message ?: appContext.getString(R.string.dm_file_unreadable)
            }
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { pick(it, asPhoto = true) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { pick(it, asPhoto = false) }

    fun startRecording() {
        try {
            recorder = VoiceRecorder(appContext).also { it.start() }
            pickError = null
        } catch (_: Exception) {
            recorder = null
            pickError = appContext.getString(R.string.dm_recording_failed)
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else pickError = appContext.getString(R.string.dm_microphone_needed)
    }
    // Leaving the thread mid-recording throws it away.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { recorder?.cancel() } }

    // The limit counts the encoded message, reply and attachment included.
    val encoded = (editing?.payload?.copy(text = text.trim()) ?: DmPayload(text.trim(), replying?.id)).encode()
    val tooLong = encoded.encodeToByteArray().size > ThreadController.BYTE_LIMIT
    val canSend = !tooLong &&
        (text.isNotBlank() || (if (editing == null) attached != null else editing.payload?.copy(text = "")?.hasContent == true))
    val active = recorder

    Column(Modifier.fillMaxWidth()) {
        pickError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
        when {
            editing != null -> ReplyQuote(
                name = stringResource(R.string.dm_editing),
                summary = editing.payload?.summary().orEmpty(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                onClose = thread::stopEditing,
            )
            replying != null -> ReplyQuote(
                name = context.nameOf(replying.senderId) ?: stringResource(R.string.someone),
                author = context.userOf(replying.senderId),
                replying = true,
                summary = replying.payload?.summary().orEmpty(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                onClose = { thread.replyingTo = null },
            )
        }
        if (active != null) {
            RecordingBar(
                recorder = active,
                onCancel = {
                    active.cancel()
                    recorder = null
                },
                onSend = {
                    val voice = active.finish()
                    recorder = null
                    if (voice != null) thread.sendVoice(voice) else pickError = appContext.getString(R.string.dm_recording_failed)
                },
            )
            return@Column
        }
        if (attached != null && editing == null) {
            AttachedFile(attached, onCrop = { cropping = true }, onRemove = { draft.file = null })
        }
        // Who "@…" could mean, in groups.
        val mention = if (context.isGroup && field.selection.collapsed) MentionQuery.at(text, field.selection.start) else null
        val people = if (mention == null) emptyList() else context.others.map { it.toUser() }.filter { person ->
            person.handle.startsWith(mention.query, ignoreCase = true) ||
                person.displayName.split(' ').any { it.startsWith(mention.query, ignoreCase = true) }
        }
        if (mention != null && people.isNotEmpty()) {
            Box(Modifier.padding(horizontal = 8.dp)) {
                MentionSuggestions(people, onPick = { person ->
                    val done = mention.complete(text, person.handle)
                    field = TextFieldValue(done.text, TextRange(done.caret))
                    if (editing == null) draft.text = done.text
                })
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.Bottom) {
            if (editing == null) {
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.padding(bottom = 4.dp)) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_plus), stringResource(R.string.dm_attach))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.dm_photo)) },
                            leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_image), null) },
                            onClick = {
                                menu = false
                                photoPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.dm_file)) },
                            leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_paperclip), null) },
                            onClick = {
                                menu = false
                                filePicker.launch("*/*")
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("GIF") },
                            leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_sticker), null) },
                            onClick = {
                                menu = false
                                gifs = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.dm_poll)) },
                            leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_chart_no_axes_column), null) },
                            onClick = {
                                menu = false
                                poll = true
                            },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = field,
                onValueChange = { value ->
                    val it = value.text
                    field = value
                    if (editing == null) draft.text = it
                    // The server takes one typing frame every two seconds.
                    val now = System.currentTimeMillis()
                    if (editing == null && it.isNotBlank() && now - lastTyping > 2_500) {
                        lastTyping = now
                        onTyping()
                    }
                },
                placeholder = { Text(stringResource(R.string.message_placeholder)) },
                isError = tooLong,
                maxLines = 6,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f),
            )
            if (text.isBlank() && editing == null && attached == null) {
                IconButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) startRecording() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                ) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_mic), stringResource(R.string.dm_record_voice))
                }
            } else {
                IconButton(
                    onClick = {
                        if (editing != null) {
                            thread.sendText(text)
                        } else {
                            if (attached != null) thread.sendFile(attached, caption = text) else thread.sendText(text)
                            draft.file = null
                            draft.text = ""
                            write("")
                        }
                        lastTyping = 0
                    },
                    enabled = canSend && !thread.busy,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                ) {
                    Icon(
                        painterResource(if (editing != null) LucideR.drawable.lucide_ic_check else LucideR.drawable.lucide_ic_send_horizontal),
                        stringResource(if (editing != null) R.string.dm_save_edit else R.string.send),
                    )
                }
            }
        }
    }
    if (cropping && attached != null) {
        ImageCropDialog(
            load = { withContext(Dispatchers.Default) { DmMedia.decode(attached.bytes) } },
            onSave = { bitmap ->
                cropping = false
                scope.launch { DmMedia.cropped(bitmap, attached.name)?.let { draft.file = it } }
            },
            onDismiss = { cropping = false },
        )
    }
    if (gifs) {
        GifPickerSheet(dm.gifs, dm.baseUrl, onPick = {
            gifs = false
            thread.sendGif(it)
        }, onDismiss = { gifs = false })
    }
    if (poll) {
        PollDialog(onCreate = {
            poll = false
            thread.sendPoll(it)
        }, onDismiss = { poll = false })
    }
}

/** A picked file above the composer, to look at before it's sent: photos can be cropped. */
@Composable
private fun AttachedFile(file: PreparedFile, onCrop: () -> Unit, onRemove: () -> Unit) {
    val photo = file.mime.startsWith("image/")
    val appContext = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (photo) {
            AsyncImage(
                model = file.bytes,
                contentDescription = stringResource(R.string.dm_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)),
            )
        } else {
            Box(
                Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(LucideR.drawable.lucide_ic_file_text), null) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(file.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                Formatter.formatShortFileSize(appContext, file.bytes.size.toLong()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (photo && file.mime != "image/gif" && file.mime != "image/svg+xml") {
            IconButton(onClick = onCrop) { Icon(painterResource(LucideR.drawable.lucide_ic_crop), stringResource(R.string.crop_image), Modifier.size(20.dp)) }
        }
        IconButton(onClick = onRemove) { Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.dm_attachment_remove), Modifier.size(20.dp)) }
    }
}
