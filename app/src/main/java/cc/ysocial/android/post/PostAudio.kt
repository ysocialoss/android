package cc.ysocial.android.post

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.clock
import cc.ysocial.android.ui.theme.VoiceGreen
import cc.ysocial.shared.contract.PostSong
import cc.ysocial.shared.contract.PostVoice
import cc.ysocial.shared.contract.SongLink
import kotlinx.coroutines.launch
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import android.os.SystemClock
import kotlinx.coroutines.awaitCancellation
import cc.ysocial.android.feed.LocalTrackPost
import cc.ysocial.shared.api.FeedEventType

/**
 * A voice message or audio file: round play button, green waveform (tap or drag to seek) and
 * "position / length".
 */
@Composable
internal fun VoiceAttachment(voice: PostVoice, pending: Boolean, modifier: Modifier = Modifier) {
    val media = LocalPostMedia.current ?: return
    val url = media.resolve(voice.url) ?: return
    val audio = media.audio
    val current = audio.current == url
    val playing = current && audio.playing
    val durationMs = if (current && audio.durationMs > 0) audio.durationMs else voice.durationMs
    val positionMs = if (current) audio.positionMs else 0L
    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val failed = audio.failed == url
    val track = LocalTrackPost.current
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        val since = SystemClock.elapsedRealtime()
        try {
            awaitCancellation()
        } finally {
            track(FeedEventType.VoicePlay, SystemClock.elapsedRealtime() - since, null)
        }
    }
    val label = if (voice.isAudioFile) voice.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.post_audio) else stringResource(R.string.post_voice_message)
    val speech = !voice.isAudioFile
    Column(
        modifier
            .fillMaxWidth()
            .clip(AttachmentShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        if (voice.isAudioFile) {
            Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(LucideR.drawable.lucide_ic_music), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundPlayButton(
                playing = playing,
                loading = current && audio.preparing,
                enabled = !pending,
                description = stringResource(if (playing) R.string.post_pause_named else R.string.post_play_named, label),
                onClick = { audio.toggle(url, speech) },
            )
            Spacer(Modifier.width(8.dp))
            VoiceWaveform(
                levels = voice.waveform,
                progress = progress,
                onSeek = { fraction -> if (current) audio.seek(url, fraction) else audio.play(url, speech, fraction) },
                modifier = Modifier.weight(1f).height(32.dp),
            )
            Text(
                "${clock((positionMs / 1000).toInt())} / ${clock(((durationMs + 999) / 1000).toInt())}",
                style = TabularSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(72.dp),
            )
        }
        if (failed) {
            Text(
                stringResource(R.string.post_voice_unavailable),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
            )
        }
    }
}

/** Bars 2 dp wide with 3 dp gaps, green, darker where played. Without levels, a thin progress line. */
@Composable
private fun VoiceWaveform(levels: List<Int>?, progress: Float, onSeek: (Float) -> Unit, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
    Canvas(
        modifier
            .pointerInput(Unit) { detectTapGestures { onSeek(it.x / size.width) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onSeek(change.position.x / size.width) } },
    ) {
        val playedTo = size.width * progress
        if (levels.isNullOrEmpty()) {
            val y = size.height / 2
            val stroke = 2.dp.toPx()
            drawLine(track, Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
            if (playedTo > 0f) drawLine(VoiceGreen, Offset(0f, y), Offset(playedTo, y), stroke, StrokeCap.Round)
            return@Canvas
        }
        val bar = 2.dp.toPx()
        val step = bar + 3.dp.toPx()
        val count = ((size.width + 3.dp.toPx()) / step).toInt().coerceAtLeast(1)
        for (index in 0 until count) {
            val level = levels[(index * levels.size / count).coerceAtMost(levels.lastIndex)] / 100f
            val height = (size.height * level).coerceAtLeast(bar)
            val x = index * step
            drawRoundRect(
                color = if (x < playedTo) VoiceGreen else VoiceGreen.copy(alpha = 0.6f),
                topLeft = Offset(x, (size.height - height) / 2),
                size = Size(bar, height),
                cornerRadius = CornerRadius(bar / 2),
            )
        }
    }
}

/**
 * A song: cover, title (scrolling when it doesn't fit), artist, a round button that plays the
 * 30 second preview with its progress around it, and logos that open it on music services.
 */
@Composable
internal fun SongCard(song: PostSong, modifier: Modifier = Modifier, compact: Boolean = false) {
    val media = LocalPostMedia.current ?: return
    LaunchedEffect(song.id) { media.watchSongLinks(song) }
    val current = media.song(song)
    val links = if (current.linksPending) emptyList() else current.services
    Column(
        modifier
            .fillMaxWidth()
            .clip(AttachmentShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, AttachmentShape)
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f))
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SongCover(current.coverMd5, if (compact) 44.dp else 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    current.title,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(initialDelayMillis = 1500, velocity = 14.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        current.artist,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (current.explicit) ExplicitBadge()
                }
            }
            Spacer(Modifier.width(8.dp))
            SongPreviewButton(current)
        }
        if (links.isNotEmpty()) ProviderRow(links, Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun SongCover(coverMd5: String?, size: Dp) {
    val media = LocalPostMedia.current ?: return
    val px = with(LocalDensity.current) { (size * 2).roundToPx() }
    var failed by remember(coverMd5) { mutableStateOf(false) }
    Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val url = media.songCover(coverMd5, px)
        if (url != null && !failed) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, onError = { failed = true }, modifier = Modifier.fillMaxSize())
        } else {
            Icon(painterResource(LucideR.drawable.lucide_ic_disc_3), null, Modifier.size(size / 2), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ExplicitBadge() {
    val label = stringResource(R.string.post_song_explicit)
    Box(
        Modifier
            .padding(start = 6.dp)
            .size(16.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text("E", style = TextStyle(fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
    }
}

/** 40 dp round button with a ring that fills as the preview plays. */
@Composable
private fun SongPreviewButton(song: PostSong) {
    val media = LocalPostMedia.current ?: return
    val url = media.songPreview(song.id)
    val audio = media.audio
    val current = audio.current == url
    val playing = current && (audio.playing || audio.preparing)
    val length = if (current && audio.durationMs > 0) audio.durationMs else PREVIEW_MS
    val progress by animateFloatAsState(if (current) (audio.positionMs.toFloat() / length).coerceIn(0f, 1f) else 0f, label = "preview")
    val ring = MaterialTheme.colorScheme.onSurface
    val name = stringResource(R.string.post_song_label, song.title, song.artist)
    val description = stringResource(if (playing) R.string.post_song_pause_preview else R.string.post_song_play_preview, name)
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .alpha(if (song.hasPreview) 1f else 0.4f)
            .clickable(enabled = song.hasPreview) { audio.toggle(url, speech = false) }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.5f / 40f * size.width
            val inset = 4f / 40f * size.width + stroke / 2
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(ring.copy(alpha = 0.15f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (progress > 0f) drawArc(ring, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        when {
            current && audio.preparing -> CircularProgressIndicator(Modifier.size(16.dp), color = ring, strokeWidth = 2.dp)
            else -> FilledPlayPause(playing, ring, Modifier.size(16.dp))
        }
    }
}

/** Service logos in a row; the ones that don't fit go in a "…" menu. */
@Composable
private fun ProviderRow(links: List<SongLink>, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    BoxWithConstraints(modifier.fillMaxWidth().height(28.dp)) {
        val capacity = ((maxWidth + 4.dp) / 32.dp).toInt().coerceAtLeast(1)
        val overflowing = links.size > capacity
        val shown = if (overflowing) links.take((capacity - 1).coerceAtLeast(0)) else links
        val hidden = links.drop(shown.size)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (overflowing) Arrangement.SpaceBetween else Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (link in shown) {
                val description = stringResource(R.string.post_song_open_on, link.service.displayName)
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { runCatching { uriHandler.openUri(link.url) } }
                        .semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    ProviderLogo(link.service, Modifier.size(24.dp))
                }
            }
            if (hidden.isNotEmpty()) {
                var open by remember { mutableStateOf(false) }
                val more = stringResource(R.string.post_song_more_services, hidden.size)
                Box {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { open = true }
                            .semantics { contentDescription = more },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_ellipsis), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (open) ProviderSheet(links, onDismiss = { open = false })
            }
        }
    }
}

/** Bottom drawer listing every service the song is on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderSheet(links: List<SongLink>, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Text(
            stringResource(R.string.post_song_listen_on),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            items(links, key = { it.service.name }) { link ->
                ListItem(
                    headlineContent = { Text(link.service.displayName) },
                    leadingContent = { ProviderLogo(link.service, Modifier.size(32.dp)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        runCatching { uriHandler.openUri(link.url) }
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (!sheetState.isVisible) onDismiss()
                        }
                    },
                )
            }
        }
    }
}

/** 32 dp round play button on a faint circle, with filled icons. */
@Composable
private fun RoundPlayButton(playing: Boolean, loading: Boolean, enabled: Boolean, description: String, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.1f))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, strokeWidth = 2.dp)
        } else {
            FilledPlayPause(playing, color, Modifier.size(16.dp))
        }
    }
}

/** Solid play triangle or pause bars, like the outlined icons filled in. */
@Composable
internal fun FilledPlayPause(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        if (playing) {
            val radius = CornerRadius(unit)
            drawRoundRect(color, Offset(6f * unit, 4f * unit), Size(4f * unit, 16f * unit), radius)
            drawRoundRect(color, Offset(14f * unit, 4f * unit), Size(4f * unit, 16f * unit), radius)
        } else {
            val path = Path().apply {
                moveTo(7f * unit, 4f * unit)
                lineTo(20f * unit, 12f * unit)
                lineTo(7f * unit, 20f * unit)
                close()
            }
            drawPath(path, color)
        }
    }
}

private val TabularSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum")
private const val PREVIEW_MS = 30_000L
