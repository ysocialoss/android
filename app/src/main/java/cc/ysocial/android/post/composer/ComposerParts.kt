package cc.ysocial.android.post.composer

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.media.MediaPlayer
import cc.ysocial.android.R
import cc.ysocial.android.dm.DmMedia
import cc.ysocial.android.ui.components.Waveform
import cc.ysocial.android.ui.components.clock
import cc.ysocial.shared.api.VoiceDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import cc.ysocial.android.post.LocalOpenPost
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.QuotedPostCard
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.DraftPoll
import cc.ysocial.shared.api.TopicCount
import cc.ysocial.shared.composer.PostComposer
import cc.ysocial.shared.contract.PostQuote
import cc.ysocial.shared.contract.QuotedPost
import cc.ysocial.shared.contract.User
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import cc.ysocial.android.ui.components.PaintedName

private val RingYellow = Color(0xFFE8C547)
private val RingRed = Color(0xFFF0524A)

/** A small ring that fills and turns from yellow to red as the limit nears; hidden until then. */
@Composable
internal fun LimitRing(length: Int, modifier: Modifier = Modifier) {
    val visible = PostComposer.ringVisible(length)
    val progress by animateFloatAsState(PostComposer.ringProgress(length), label = "LimitRing")
    val alpha by animateFloatAsState(if (visible) 1f else 0f, label = "LimitRingAlpha")
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    val label = stringResource(R.string.composer_limit, length, PostComposer.LIMIT)
    Box(
        modifier
            .size(28.dp)
            .semantics { if (visible) contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            if (alpha == 0f) return@Canvas
            val stroke = 2.5.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track.copy(alpha = track.alpha * alpha), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(
                lerp(RingYellow, RingRed, progress).copy(alpha = alpha),
                -90f,
                360f * progress,
                false,
                Offset(inset, inset),
                arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/** The poll being written: title, 2 to 6 options, and anonymous voting. */
@Composable
internal fun PollFields(poll: DraftPoll, onChange: (DraftPoll) -> Unit, onRemove: () -> Unit, enabled: Boolean) {
    val duplicates = PostComposer.duplicateOptions(poll.options)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(LucideR.drawable.lucide_ic_chart_no_axes_column),
                null,
                Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.composer_poll), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.size(32.dp)) {
                Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.composer_remove_poll), Modifier.size(16.dp))
            }
        }
        OutlinedTextField(
            value = poll.title,
            onValueChange = { onChange(poll.copy(title = it.take(PostComposer.POLL_TITLE_MAX))) },
            placeholder = { Text(stringResource(R.string.composer_poll_title)) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        poll.options.forEachIndexed { index, option ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = option,
                    onValueChange = { value ->
                        onChange(poll.copy(options = poll.options.toMutableList().also { it[index] = value.take(PostComposer.POLL_OPTION_MAX) }))
                    },
                    placeholder = { Text(stringResource(R.string.composer_poll_option, index + 1)) },
                    singleLine = true,
                    enabled = enabled,
                    isError = index in duplicates,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                if (index >= PostComposer.POLL_MIN_OPTIONS && index == poll.options.lastIndex) {
                    IconButton(onClick = { onChange(poll.copy(options = poll.options.dropLast(1))) }, enabled = enabled) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.composer_poll_remove_option), Modifier.size(16.dp))
                    }
                }
            }
        }
        if (duplicates.isNotEmpty()) {
            Text(
                stringResource(R.string.composer_poll_duplicates),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (poll.options.size < PostComposer.POLL_MAX_OPTIONS) {
            TextButton(onClick = { onChange(poll.copy(options = poll.options + "")) }, enabled = enabled) {
                Icon(painterResource(LucideR.drawable.lucide_ic_plus), null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.composer_poll_add_option))
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled) { onChange(poll.copy(anonymous = !poll.anonymous)) },
        ) {
            Checkbox(checked = poll.anonymous, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(8.dp))
            Text(stringResource(R.string.composer_poll_anonymous), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The attached images, small: each can be cropped by tapping it or its button, or removed; a spinner while it's checked. */
@Composable
internal fun ComposerImages(images: List<ComposerImage>, onRemove: (ComposerImage) -> Unit, onCrop: (ComposerImage) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
        images.forEachIndexed { index, image ->
            Box(
                Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = image.model,
                    contentDescription = stringResource(R.string.composer_image, index + 1),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (image is ComposerImage.Checking) {
                    val checking = stringResource(R.string.composer_checking_image, index + 1)
                    Box(
                        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).semantics { contentDescription = checking },
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    }
                } else {
                    RemoveButton(stringResource(R.string.composer_remove_image, index + 1), Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                        onRemove(image)
                    }
                    RoundButton(
                        LucideR.drawable.lucide_ic_crop,
                        stringResource(R.string.composer_crop_image, index + 1),
                        Modifier.align(Alignment.BottomStart).padding(4.dp),
                    ) { onCrop(image) }
                }
            }
        }
    }
}

/** A small round X over an attachment. */
@Composable
internal fun RemoveButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    RoundButton(LucideR.drawable.lucide_ic_x, label, modifier, onClick)

@Composable
private fun RoundButton(@DrawableRes icon: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = modifier.size(26.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), label, Modifier.size(14.dp))
        }
    }
}

/** Topics that start with the `#prefix` being typed. */
@Composable
internal fun TopicSuggestions(topics: List<TopicCount>, onPick: (String) -> Unit) {
    SuggestionCard {
        topics.forEach { topic ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPick(topic.name) }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    stringResource(R.string.composer_topic_posts, topic.name),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    pluralStringResource(R.plurals.composer_topic_count, topic.count, topic.count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Accounts matching the `@handle` being typed. */
@Composable
internal fun MentionSuggestions(users: List<User>, onPick: (User) -> Unit) {
    SuggestionCard {
        users.forEach { user ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPick(user) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                UserAvatar(url = user.avatarUrl, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    PaintedName(user.displayName, user.paint?.definition, star = user.eveStar, style = MaterialTheme.typography.bodyMedium, maxLines = 1,)
                    Text(
                        "@" + user.handle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth().sizeIn(maxHeight = 240.dp),
    ) {
        Column(Modifier.padding(4.dp)) { content() }
    }
}

/** The post being quoted, as it will show under the quote; not tappable here. */
/**
 * The post a reply answers, above the reply in the composer: its author and the start of its
 * text, then "Replying to @handle".
 */
@Composable
internal fun ComposerReplyContext(post: Post, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(url = post.author.avatarUrl, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            PaintedName(
                post.author.displayName,
                post.author.paint?.definition,
                star = post.author.eveStar,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                " @" + post.author.handle,
                style = MaterialTheme.typography.labelLarge,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (post.text.isNotBlank()) {
            Text(
                post.text,
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 32.dp),
            )
        }
        Text(
            stringResource(R.string.replying_to, post.author.handle),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 32.dp),
        )
    }
}

@OptIn(ExperimentalTime::class)
@Composable
internal fun ComposerQuotePreview(post: Post, modifier: Modifier = Modifier) {
    val quoted = QuotedPost(
        id = post.id,
        author = User(id = post.author.handle, handle = post.author.handle, displayName = post.author.displayName, avatarUrl = post.author.avatarUrl, paint = post.author.paint, eveStar = post.author.eveStar),
        content = post.text,
        createdAt = Instant.fromEpochMilliseconds(post.createdAt).toString(),
        imageIds = post.attachments.images.map { it.id },
        imageDetails = post.attachments.images,
        gif = post.attachments.gif,
        song = post.attachments.song,
        pollTitle = post.attachments.poll?.title,
        isQuote = post.attachments.quote != null,
        mentions = post.mentions,
    )
    CompositionLocalProvider(LocalOpenPost provides null) {
        QuotedPostCard(PostQuote(quoted), modifier)
    }
}

/**
 * The voice message or audio file about to be posted, played from [local] (the server only serves
 * it once it's posted). Without [local] it shows without playback.
 */
@Composable
internal fun ComposerVoicePreview(draft: VoiceDraft, local: ByteArray?, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var player by remember(local) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(local) { mutableStateOf(false) }
    var progress by remember(local) { mutableFloatStateOf(0f) }
    var failed by remember(local) { mutableStateOf(false) }
    DisposableEffect(local) { onDispose { player?.release() } }
    LaunchedEffect(playing) {
        while (playing && isActive) {
            player?.let { if (it.duration > 0) progress = it.currentPosition.toFloat() / it.duration }
            delay(100)
        }
    }
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val label = if (draft.isAudioFile) draft.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.post_audio) else stringResource(R.string.post_voice_message)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                enabled = local != null && !failed,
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
                        local != null -> scope.launch {
                            try {
                                val created = withContext(Dispatchers.IO) { DmMedia.player(local) }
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
                            }
                        }
                    }
                },
            ) {
                Icon(
                    painterResource(if (playing) LucideR.drawable.lucide_ic_pause else LucideR.drawable.lucide_ic_play),
                    stringResource(if (playing) R.string.dm_pause else R.string.dm_play),
                    tint = tint,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Waveform(draft.waveform?.map { it / 100.0 }, progress, MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth().height(24.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                clock((draft.durationMs / 1000).toInt()),
                color = tint,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(end = 36.dp),
            )
        }
    }
}
