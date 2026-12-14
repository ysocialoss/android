package cc.ysocial.android.dm

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.PaintedName
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.dm.ConversationContext
import cc.ysocial.shared.dm.DmSession
import cc.ysocial.shared.dm.LocalDevice
import cc.ysocial.shared.dm.MessageContent
import cc.ysocial.shared.dm.MessageHit
import cc.ysocial.shared.dm.MessageSearch
import cc.ysocial.shared.dm.SearchSender
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Searches one conversation on this phone: only it can read the messages, so they're all loaded
 * and decrypted, newest first, while results already show.
 */
class ThreadSearch(
    private val session: DmSession,
    private val device: LocalDevice,
    private val conversationId: String,
    private val scope: CoroutineScope,
) {
    var query by mutableStateOf("")
    var sender by mutableStateOf(SearchSender.Anyone)
    var content by mutableStateOf<MessageContent?>(null)
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val index = MessageSearch(session.userId)
    private var pages by mutableIntStateOf(0)
    private var job: Job? = null

    /** Something to look for was chosen. */
    val active: Boolean get() = query.isNotBlank() || sender != SearchSender.Anyone || content != null

    /** Reading [pages] finds more as they load. */
    val hits: List<MessageHit> get() = if (pages == 0) emptyList() else index.find(query, sender, content)

    fun load() {
        job?.cancel()
        loading = true
        error = null
        job = scope.launch {
            try {
                val context = session.context(conversationId, device)
                var before: String? = null
                var count = 0
                do {
                    val page = session.api.messages(conversationId, device, before = before)
                    index.add(session.decrypt(context, device, page.messages))
                    before = page.messages.firstOrNull()?.sequence
                    pages++
                } while (page.more && before != null && ++count < MessageSearch.MAX_PAGES)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                error = dmErrorMessage(failure)
            } finally {
                loading = false
            }
        }
    }

    fun close() {
        job?.cancel()
    }
}

/** The search in place of the chat's header, with its filters below. */
@Composable
internal fun ThreadSearchBar(search: ThreadSearch, group: Boolean, peerName: String, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    Column {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.dm_search_close))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (search.query.isEmpty()) {
                    Text(stringResource(R.string.dm_search), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BasicTextField(
                    value = search.query,
                    onValueChange = { search.query = it.take(200) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (search.query.isNotEmpty()) {
                IconButton(onClick = { search.query = "" }) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.dm_search_clear), Modifier.size(18.dp))
                }
            }
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Filter(stringResource(R.string.dm_search_from_you), search.sender == SearchSender.Me) {
                search.sender = if (it) SearchSender.Me else SearchSender.Anyone
            }
            Filter(
                if (group) stringResource(R.string.dm_search_from_others) else stringResource(R.string.dm_search_from, peerName),
                search.sender == SearchSender.Others,
            ) { search.sender = if (it) SearchSender.Others else SearchSender.Anyone }
            VerticalDivider(Modifier.height(20.dp))
            contents.forEach { (content, label) ->
                Filter(stringResource(label), search.content == content) { search.content = if (it) content else null }
            }
        }
        // Keeps its space, so the results don't move when it's done.
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            if (search.loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        }
    }
}

private val contents = listOf(
    MessageContent.Link to R.string.dm_search_links,
    MessageContent.Poll to R.string.dm_search_polls,
    MessageContent.Voice to R.string.dm_search_voice,
    MessageContent.Gif to R.string.dm_search_gif,
    MessageContent.File to R.string.dm_search_files,
)

@Composable
private fun Filter(label: String, selected: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(selected, onClick = { onChange(!selected) }, label = { Text(label, maxLines = 1) })
}

/** What the search found, over the messages. */
@Composable
internal fun ThreadSearchResults(search: ThreadSearch, context: ConversationContext, selfId: String, onPick: (String) -> Unit) {
    val hits = search.hits
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (hits.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                val error = search.error
                when {
                    error != null -> Text(error, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
                    search.loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    else -> Text(stringResource(R.string.dm_search_empty), textAlign = TextAlign.Center, color = muted)
                }
            }
            return@Box
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(hits, key = { it.message.id }) { hit ->
                val sender = context.userOf(hit.message.senderId)
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(hit.message.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    UserAvatar(sender?.avatarUrl, Modifier.size(36.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PaintedName(
                                if (hit.message.senderId == selfId) stringResource(R.string.you) else sender?.displayName ?: stringResource(R.string.someone),
                                sender?.paint?.definition,
                                star = sender?.eveStar,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            Text(messageTime(hit.message.createdAtMillis), style = MaterialTheme.typography.labelSmall, color = muted)
                        }
                        Text(
                            snippet(hit),
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** The text around the first match, which stands out. */
@Composable
private fun snippet(hit: MessageHit) = buildAnnotatedString {
    val text = hit.text.replace('\n', ' ')
    val from = if (hit.at > 40) hit.at - 30 else 0
    if (from > 0) append("…")
    append(text, from, hit.at)
    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)) {
        append(text, hit.at, hit.at + hit.length)
    }
    append(text, hit.at + hit.length, text.length)
}
