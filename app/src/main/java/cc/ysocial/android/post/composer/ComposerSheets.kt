package cc.ysocial.android.post.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ysocial.android.R
import cc.ysocial.android.post.ExplicitBadge
import cc.ysocial.android.post.SongCover
import cc.ysocial.android.post.timeAgo
import cc.ysocial.shared.api.PostDraft
import cc.ysocial.shared.api.SongSearchItem
import cc.ysocial.shared.network.MediaUrl
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** Searches songs on Deezer and attaches the one tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SongPickerSheet(controller: PostComposerController, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val items = remember { mutableStateListOf<SongSearchItem>() }
    var nextIndex by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<ComposerMessage?>(null) }
    val list = rememberLazyListState()
    val songs = controller.songsApi

    suspend fun load(reset: Boolean) {
        val term = query.trim()
        if (term.isEmpty()) {
            items.clear()
            nextIndex = null
            return
        }
        loading = true
        error = null
        try {
            val page = songs.search(term, if (reset) 0 else nextIndex ?: return)
            if (reset) items.clear()
            items += page.items.filter { item -> items.none { it.id == item.id } }
            nextIndex = page.nextIndex
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            error = composerMessage(failure)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(query) {
        delay(350)
        load(reset = true)
    }
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .filter { it >= items.size - 4 && nextIndex != null && !loading && items.isNotEmpty() }
            .collect { load(reset = false) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(100) },
                placeholder = { Text(stringResource(R.string.composer_search_songs)) },
                leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_search), null, Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { MessageText(it, Modifier.padding(8.dp)) }
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxWidth().heightIn(min = 300.dp, max = 560.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = picking == null) {
                                picking = item.id
                                controller.pickSong(item) { picked ->
                                    picking = null
                                    if (picked) onDismiss()
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        SongCover(item.coverMd5, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    listOfNotNull(item.artist, item.album).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (item.explicit) ExplicitBadge()
                            }
                        }
                        if (picking == item.id) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else if (item.duration > 0) {
                            Text(
                                "%d:%02d".format(item.duration / 60, item.duration % 60),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (!loading && items.isEmpty() && query.isNotBlank() && error == null) {
                    item {
                        Text(
                            stringResource(R.string.composer_songs_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                        )
                    }
                }
            }
            if (loading) {
                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
            }
            Text(
                stringResource(R.string.composer_songs_by_deezer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
            )
        }
    }
}

/** The viewer's drafts: tap one to open it, or delete it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DraftsSheet(controller: PostComposerController, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { controller.loadDrafts() }
    val term = query.trim().lowercase()
    val shown = controller.drafts.filter { draft ->
        term.isEmpty() ||
            draft.content.lowercase().contains(term) ||
            draft.poll?.let { poll -> poll.title.lowercase().contains(term) || poll.options.any { it.lowercase().contains(term) } } == true ||
            draft.song?.let { "${it.title} ${it.artist}".lowercase().contains(term) } == true ||
            draft.gif?.title?.lowercase()?.contains(term) == true
    }
    val now = System.currentTimeMillis()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.composer_drafts), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
            if (controller.drafts.size > 3) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.composer_drafts_search)) },
                    leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_search), null, Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
            when {
                controller.drafts.isEmpty() && controller.draftsLoading ->
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
                controller.drafts.isEmpty() -> EmptyNote(stringResource(R.string.composer_drafts_empty))
                shown.isEmpty() -> EmptyNote(stringResource(R.string.composer_drafts_no_match))
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(bottom = 16.dp),
            ) {
                items(shown, key = { it.id }) { draft ->
                    DraftRow(
                        draft = draft,
                        baseUrl = controller.baseUrl,
                        image = controller::serverImage,
                        now = now,
                        onOpen = {
                            controller.openDraft(draft)
                            onDismiss()
                        },
                        onDelete = { controller.deleteDraft(draft) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
    )
}

@Composable
private fun DraftRow(draft: PostDraft, baseUrl: String, image: (String) -> Any, now: Long, onOpen: () -> Unit, onDelete: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, top = 6.dp, bottom = 12.dp, end = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                timeAgo(draft.updatedAtMillis, now),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (draft.expiresSoon(now)) {
                Spacer(Modifier.width(8.dp))
                val days = draft.daysLeft(now)
                Text(
                    if (days == 0) stringResource(R.string.composer_draft_expires_today) else pluralStringResource(R.plurals.composer_draft_expires, days, days),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB45309),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x26F59E0B))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDelete) {
                Icon(painterResource(LucideR.drawable.lucide_ic_trash_2), stringResource(R.string.composer_draft_delete), Modifier.size(18.dp))
            }
        }
        Text(
            draft.content.ifBlank { stringResource(R.string.composer_draft_untitled) },
            style = MaterialTheme.typography.bodyMedium,
            color = if (draft.content.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 10.dp),
        )
        if (draft.imageIds.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
            ) {
                draft.imageIds.forEach { id ->
                    AsyncImage(
                        model = image(id),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
            }
        }
        draft.gif?.let { gif ->
            AsyncImage(
                model = MediaUrl.gif(baseUrl, gif.previewUrl),
                contentDescription = gif.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(top = 8.dp).heightIn(max = 120.dp).clip(RoundedCornerShape(8.dp)),
            )
        }
        draft.song?.let { song ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                SongCover(song.coverMd5, 36.dp)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(song.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        draft.poll?.let { poll ->
            Column(Modifier.padding(top = 8.dp, end = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_chart_no_axes_column), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text(poll.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                }
                Text(
                    poll.options.filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (poll.anonymous) {
                    Text(stringResource(R.string.composer_draft_anonymous_poll), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A [ComposerMessage] as text, with its trace code. */
@Composable
internal fun messageText(message: ComposerMessage): String {
    val text = stringResource(message.text, *message.args.toTypedArray())
    return message.trace?.let { "$text ($it)" } ?: text
}

@Composable
internal fun MessageText(message: ComposerMessage, modifier: Modifier = Modifier) {
    Text(
        messageText(message),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = modifier,
    )
}
