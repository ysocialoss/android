package cc.ysocial.android.dm

import android.media.MediaPlayer
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.shared.dm.DmMessage
import cc.ysocial.shared.dm.DmPayload
import cc.ysocial.shared.dm.LinkPreview
import cc.ysocial.shared.dm.MessageFile
import cc.ysocial.shared.dm.MessageGif
import cc.ysocial.shared.dm.MessagePoll
import cc.ysocial.shared.dm.MessageVoice
import cc.ysocial.shared.network.MediaUrl
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** What a message bubble needs from its thread for attachments. */
class MessageMedia(
    val thread: ThreadController,
    val baseUrl: String,
    /** Save a file to the phone (the screen asks where). */
    val onSave: (MessageFile) -> Unit,
    /** Show a photo full screen. */
    val onView: (MessageFile) -> Unit,
)

private val linkPattern = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

/** http(s) links in [text], without trailing punctuation. */
fun linksIn(text: String): List<String> = linkPattern.findAll(text)
    .map { it.value.trimEnd('.', ',', '!', '?', ':', ';', ')', ']', '\'', '"') }
    .filter { it.length > 8 }
    .toList()

/** The text, with links tappable. */
fun linkedText(text: String, color: Color): AnnotatedString = buildAnnotatedString {
    var index = 0
    val styles = TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline))
    for (match in linkPattern.findAll(text)) {
        val url = match.value.trimEnd('.', ',', '!', '?', ':', ';', ')', ']', '\'', '"')
        append(text, index, match.range.first)
        withLink(LinkAnnotation.Url(url, styles)) { append(url) }
        index = match.range.first + url.length
    }
    append(text, index, text.length)
}

/** The parts of a message besides its text: GIF, poll, voice, file, link preview. */
@Composable
fun MessageAttachments(message: DmMessage, payload: DmPayload, own: Boolean, media: MessageMedia, selfId: String) {
    payload.file?.let { file ->
        if (file.isImage) PhotoView(file, media) else FileView(file, own, media)
    }
    payload.voice?.let { VoiceView(it, own, media.thread) }
    payload.gif?.let { GifView(it, media.baseUrl) }
    payload.poll?.let { PollView(it, message, selfId, media.thread) }
    if (payload.file == null && payload.voice == null && payload.gif == null && payload.poll == null) {
        linksIn(payload.text).firstOrNull { it.startsWith("https://", ignoreCase = true) }?.let { url ->
            LinkPreviewCard(url, media.thread)
        }
    }
}

@Composable
private fun PhotoView(file: MessageFile, media: MessageMedia) {
    val bytes by produceState(media.thread.cachedFile(file.id), file.id) {
        if (value == null) value = runCatching { media.thread.open(file) }.getOrNull() ?: ByteArray(0)
    }
    val ratio = if (file.width != null && file.height != null) (file.width!!.toFloat() / file.height!!).coerceIn(0.5f, 2f) else 1f
    Box(
        modifier = Modifier
            .widthIn(max = 260.dp)
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = bytes?.isNotEmpty() == true) { media.onView(file) },
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bytes
        when {
            loaded == null -> CircularProgressIndicator(Modifier.size(24.dp))
            loaded.isEmpty() -> Text(stringResource(R.string.dm_file_unavailable), style = MaterialTheme.typography.bodySmall)
            else -> AsyncImage(
                model = loaded,
                contentDescription = stringResource(R.string.dm_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun FileView(file: MessageFile, own: Boolean, media: MessageMedia) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (own) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.widthIn(max = 280.dp),
    ) {
        Row(
            modifier = Modifier.clickable { media.onSave(file) }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tint = if (own) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            Icon(painterResource(LucideR.drawable.lucide_ic_file_text), null, tint = tint)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f, fill = false)) {
                Text(file.name, color = tint, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(Formatter.formatShortFileSize(context, file.size), color = tint.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.width(10.dp))
            Icon(painterResource(LucideR.drawable.lucide_ic_download), stringResource(R.string.dm_save_file), tint = tint)
        }
    }
}

@Composable
private fun VoiceView(voice: MessageVoice, own: Boolean, thread: ThreadController) {
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    DisposableEffect(voice.id) { onDispose { player?.release() } }
    LaunchedEffect(playing) {
        while (playing && isActive) {
            player?.let { if (it.duration > 0) progress = it.currentPosition.toFloat() / it.duration }
            delay(100)
        }
    }
    val tint = if (own) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (own) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.width(240.dp),
    ) {
        Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                enabled = !loading && voice.id.isNotEmpty(),
                onClick = {
                    val current = player
                    when {
                        current != null && playing -> {
                            current.pause()
                            playing = false
                        }
                        current != null -> {
                            current.start()
                            playing = true
                        }
                        else -> scope.launch {
                            loading = true
                            failed = false
                            try {
                                val created = DmMedia.player(thread.open(voice))
                                created.setOnCompletionListener {
                                    playing = false
                                    progress = 0f
                                    it.seekTo(0)
                                }
                                player = created
                                created.start()
                                playing = true
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: Exception) {
                                failed = true
                            } finally {
                                loading = false
                            }
                        }
                    }
                },
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = tint, strokeWidth = 2.dp)
                } else {
                    Icon(
                        painterResource(if (playing) LucideR.drawable.lucide_ic_pause else LucideR.drawable.lucide_ic_play),
                        stringResource(if (playing) R.string.dm_pause else R.string.dm_play),
                        tint = tint,
                    )
                }
            }
            Waveform(voice.wave, progress, tint, Modifier.weight(1f).height(28.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (failed) "!" else clock(voice.seconds.toInt()),
                color = tint,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
    }
}

fun clock(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
fun Waveform(wave: List<Double>?, progress: Float, color: Color, modifier: Modifier = Modifier) {
    val bars = wave?.takeIf { it.isNotEmpty() } ?: List(36) { 0.35 + 0.3 * kotlin.math.abs(kotlin.math.sin(it * 1.7)) }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        bars.forEachIndexed { index, level ->
            val played = index.toFloat() / bars.size < progress
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(level.toFloat().coerceIn(0.12f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (played) color else color.copy(alpha = 0.45f)),
            )
        }
    }
}

@Composable
private fun GifView(gif: MessageGif, baseUrl: String) {
    val ratio = if (gif.width != null && gif.height != null && gif.height!! > 0) (gif.width!!.toFloat() / gif.height!!).coerceIn(0.5f, 2.5f) else 1.3f
    AsyncImage(
        model = MediaUrl.gif(baseUrl, gif.url),
        contentDescription = gif.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .widthIn(max = 240.dp)
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

@Composable
private fun PollView(poll: MessagePoll, message: DmMessage, selfId: String, thread: ThreadController) {
    val counts = message.votes.groupingBy { it.option }.eachCount()
    val total = message.votes.size
    val mine = message.votes.firstOrNull { it.userId == selfId }?.option
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(LucideR.drawable.lucide_ic_chart_no_axes_column), null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(poll.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            poll.options.forEachIndexed { index, option ->
                val count = counts[index] ?: 0
                val share = if (total == 0) 0f else count.toFloat() / total
                val chosen = mine == index
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(
                            1.dp,
                            if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(10.dp),
                        )
                        .clickable(enabled = !thread.busy && message.id.isNotEmpty()) { thread.vote(message, index) },
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(share)
                            .height(40.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = if (chosen) 0.25f else 0.12f)),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (chosen) {
                            Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(option, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(count.toString(), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Text(
                androidx.compose.ui.res.pluralStringResource(R.plurals.dm_votes, total, total),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LinkPreviewCard(url: String, thread: ThreadController) {
    LaunchedEffect(url) { thread.preview(url) }
    val preview: LinkPreview = thread.previews[url] ?: return
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val image by produceState<ByteArray?>(null, preview.imageKey) {
        value = preview.imageKey?.let { thread.previewImage(url, it) }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth().padding(top = 4.dp),
    ) {
        Column(Modifier.clickable { runCatching { uriHandler.openUri(preview.href) } }) {
            image?.let {
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.91f),
                )
            }
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    preview.siteName ?: runCatching { java.net.URI(preview.href).host }.getOrNull().orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(preview.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                preview.description?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A quote of the message being replied to, above a bubble or the composer. */
@Composable
fun ReplyQuote(name: String, summary: String, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .padding(start = 10.dp, end = if (onClose == null) 10.dp else 0.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f, fill = onClose != null)) {
            Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                summary.ifEmpty { stringResource(R.string.dm_message_unavailable) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontStyle = if (summary.isEmpty()) FontStyle.Italic else FontStyle.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        onClose?.let {
            IconButton(onClick = it) { Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.cancel), Modifier.size(18.dp)) }
        }
    }
}

/** A photo over everything, with a save button. */
@Composable
fun PhotoViewer(file: MessageFile, thread: ThreadController, onSave: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val bytes by produceState(thread.cachedFile(file.id), file.id) {
            if (value == null) value = runCatching { thread.open(file) }.getOrNull()
        }
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onDismiss)) {
            bytes?.let {
                AsyncImage(model = it, contentDescription = stringResource(R.string.dm_photo), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
            Row(Modifier.align(Alignment.TopEnd).padding(top = 32.dp, end = 8.dp)) {
                TextButton(onClick = onSave) { Text(stringResource(R.string.dm_save_file), color = Color.White) }
                IconButton(onClick = onDismiss) { Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.close), tint = Color.White) }
            }
        }
    }
}
