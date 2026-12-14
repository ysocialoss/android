package cc.ysocial.android.post

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.ui.theme.VoiceChatBlack
import cc.ysocial.android.ui.theme.VoiceChatDeep
import cc.ysocial.android.ui.theme.VoiceChatGreen
import cc.ysocial.shared.contract.PostPoll
import cc.ysocial.shared.contract.PostQuote
import cc.ysocial.shared.contract.PostVoiceChat
import cc.ysocial.shared.contract.WebsitePreview
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import cc.ysocial.shared.contract.Post as ApiPost
import androidx.compose.ui.semantics.role
import cc.ysocial.android.voicechat.LocalVoiceChat
import cc.ysocial.android.voicechat.VoiceChatStatus
import cc.ysocial.android.voicechat.VoiceChatTarget
import cc.ysocial.android.ui.components.PaintedName

private val SmallText @Composable get() = MaterialTheme.typography.bodySmall
private val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

/**
 * A poll's results, like a fieldset: the title with whether votes are public, each option's share
 * as a bar behind it (the viewer's own vote in the brand colour, with a check), and the total.
 * With [onVote], tapping an option votes for it.
 */
@Composable
internal fun PollCard(poll: PostPoll, modifier: Modifier = Modifier, onVote: ((Int) -> Unit)? = null) {
    val total = poll.totalVotes
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, AttachmentShape)
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(bottom = 6.dp)) {
            val privacy = stringResource(if (poll.anonymous) R.string.post_poll_anonymous else R.string.post_poll_public)
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(if (poll.anonymous) LucideR.drawable.lucide_ic_eye_off else LucideR.drawable.lucide_ic_globe),
                    contentDescription = privacy,
                    tint = Muted,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(poll.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            poll.options.forEachIndexed { index, option ->
                val share by animateFloatAsState(poll.share(option), tween(500), label = "share")
                val selected = poll.selectedOption == index
                val votes = pluralStringResource(R.plurals.post_votes, option.votes, option.votes)
                val percent = "${(poll.share(option) * 100).roundToInt()}%"
                val yourVote = stringResource(R.string.post_poll_your_vote)
                val fill = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .drawBehind {
                            if (share > 0f) drawRoundRect(fill, size = size.copy(width = size.width * share), cornerRadius = CornerRadius(8.dp.toPx()))
                        }
                        .then(
                            if (onVote == null) Modifier
                            else Modifier.selectable(selected = selected, role = Role.RadioButton) { onVote(index) },
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = listOfNotNull(option.label, percent, votes, yourVote.takeIf { selected }).joinToString(", ")
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        percent,
                        style = SmallText.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(40.dp),
                    )
                    Text(
                        option.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    if (selected) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        Text(
            pluralStringResource(R.plurals.post_votes, total, total),
            style = SmallText.copy(fontFeatureSettings = "tnum"),
            color = Muted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** The post a quote embeds: author line, text, and its media small. Tapping it opens that post. */
@Composable
internal fun QuotedPostCard(quote: PostQuote, modifier: Modifier = Modifier) {
    val quoted = quote.post
    if (quoted == null) {
        val outline = MaterialTheme.colorScheme.outlineVariant
        Text(
            stringResource(R.string.post_quote_deleted),
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            modifier = modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRoundRect(
                        outline,
                        cornerRadius = CornerRadius(12.dp.toPx()),
                        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                    )
                }
                .padding(12.dp),
        )
        return
    }
    val openPost = LocalOpenPost.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(AttachmentShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, AttachmentShape)
            .then(if (openPost != null) Modifier.clickable { openPost(quoted.id) } else Modifier)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UserAvatar(url = quoted.author.avatarUrl, modifier = Modifier.size(20.dp))
            PaintedName(
                quoted.author.displayName,
                quoted.author.paint?.definition,
                star = quoted.author.eveStar,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                "@${quoted.author.handle}",
                style = SmallText,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(timeAgo(quoted.createdAtMillis), style = SmallText, color = Muted, maxLines = 1)
        }
        if (quoted.content.isNotEmpty()) {
            PostTextView(
                postId = quoted.id,
                content = quoted.content,
                mentions = quoted.mentions,
                topics = emptyList(),
                style = PostTextStyle,
                version = quoted.editedAt?.hashCode()?.toLong(),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        quoted.gif?.let { GifAttachment(it, Modifier.padding(top = 8.dp), maxHeight = 192.dp) }
        quoted.song?.let { SongCard(it, Modifier.padding(top = 8.dp), compact = true) }
        if (quoted.images.isNotEmpty()) PostImages(quoted.images, Modifier.padding(top = 8.dp), compact = true)
        quoted.pollTitle?.let { QuoteNote(LucideR.drawable.lucide_ic_chart_no_axes_column, stringResource(R.string.post_poll_title, it)) }
        if (quoted.isQuote) QuoteNote(LucideR.drawable.lucide_ic_quote, stringResource(R.string.post_quote_has_quote))
    }
}

@Composable
private fun QuoteNote(icon: Int, text: String) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(14.dp), tint = Muted)
        Spacer(Modifier.width(6.dp))
        Text(text, style = SmallText, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A voice chat post: live ones on a dark green gradient with how many are talking and Join;
 * ended ones outlined, with how long they lasted.
 */
@OptIn(ExperimentalTime::class)
@Composable
internal fun VoiceChatCard(chat: PostVoiceChat, modifier: Modifier = Modifier, target: VoiceChatTarget? = null) {
    val voiceChat = LocalVoiceChat.current
    val interactions = LocalPostInteractions.current
    val session = voiceChat?.session?.takeIf { it.target.postId == target?.postId }
    val joined = session?.status?.active == true
    val ended = !chat.isLive || session?.status == VoiceChatStatus.Ended
    val (audienceIcon, audienceLabel) = when (chat.audience) {
        "people" -> LucideR.drawable.lucide_ic_users to R.string.post_voice_chat_people_only
        "friends" -> LucideR.drawable.lucide_ic_user_round_check to R.string.post_voice_chat_friends_only
        else -> LucideR.drawable.lucide_ic_globe to R.string.post_voice_chat_anyone
    }
    val text = if (ended) MaterialTheme.colorScheme.onSurface else Color.White
    val secondary = if (ended) Muted else Color.White.copy(alpha = 0.75f)
    Row(
        modifier
            .fillMaxWidth()
            .clip(AttachmentShape)
            .then(
                if (ended) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, AttachmentShape)
                } else {
                    Modifier.background(Brush.linearGradient(listOf(VoiceChatGreen, VoiceChatDeep, VoiceChatBlack)))
                },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (ended) MaterialTheme.colorScheme.surfaceVariant else Color.White.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(LucideR.drawable.lucide_ic_audio_lines), null, Modifier.size(16.dp), tint = if (ended) Muted else Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(
                    when {
                        ended -> R.string.post_voice_chat_ended
                        joined -> R.string.post_voice_chat_in
                        else -> R.string.post_voice_chat_live
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = text,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(audienceIcon), stringResource(audienceLabel), Modifier.size(14.dp), tint = secondary)
                Spacer(Modifier.width(4.dp))
                val detail = if (ended) {
                    val minutes = chat.endedAt?.let {
                        runCatching { ((Instant.parse(it) - Instant.parse(chat.startedAt)).inWholeSeconds / 60.0).roundToInt() }.getOrNull()
                    }?.coerceAtLeast(1) ?: 1
                    if (minutes < 60) {
                        stringResource(R.string.post_voice_chat_lasted_minutes, minutes)
                    } else {
                        stringResource(R.string.post_voice_chat_lasted_hours, minutes / 60, minutes % 60)
                    }
                } else {
                    val count = session?.people?.size?.takeIf { it > 0 } ?: chat.participantCount
                    pluralStringResource(R.plurals.post_voice_chat_talking, count, count)
                }
                Text(detail, style = SmallText.copy(fontFeatureSettings = "tnum"), color = secondary)
            }
        }
        if (!ended && target != null && voiceChat != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(if (joined) R.string.voice_chat_leave else R.string.post_voice_chat_join),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = VoiceChatDeep,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(role = Role.Button) {
                        when {
                            joined -> voiceChat.leave()
                            interactions?.canReply == false -> interactions.promptForAccess()
                            else -> voiceChat.request(target)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

/** A website's card: its image, host with icon, title and description. Image links show just the image. */
@Composable
internal fun WebsiteCard(postId: String, preview: WebsitePreview, modifier: Modifier = Modifier) {
    val media = LocalPostMedia.current ?: return
    val uriHandler = LocalUriHandler.current
    val open = { runCatching { uriHandler.openUri(preview.href) } }
    val image = preview.imageKey?.let { media.linkPreviewImage(postId, it) }
    var imageFailed by remember(image) { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    if (preview.isImage) {
        if (image == null) return
        AutoSizedImage(
            image,
            preview.title,
            384.dp,
            ContentScale.Fit,
            modifier
                .padding(top = 12.dp)
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .clickable { open() },
        )
        return
    }
    Column(
        modifier
            .padding(top = 12.dp)
            .widthIn(max = EmbedMaxWidth)
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { open() },
    ) {
        if (image != null && !imageFailed) {
            AsyncImage(
                model = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxWidth().aspectRatio(1200f / 630f).background(MaterialTheme.colorScheme.surfaceVariant),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SiteIcon(preview.iconKey?.let { media.linkPreviewIcon(postId, it) })
                Spacer(Modifier.width(6.dp))
                Text(hostOf(preview.href), style = SmallText, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(preview.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            preview.description?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A card for a link to a post: its author, time, text and media, or "View post" when it can't be shown. */
@Composable
internal fun PostEmbedCard(href: String, post: ApiPost?, modifier: Modifier = Modifier) {
    val openPost = LocalOpenPost.current
    val uriHandler = LocalUriHandler.current
    Box(
        modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(AttachmentShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, AttachmentShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
            .clickable {
                if (post != null && openPost != null) openPost(post.id) else runCatching { uriHandler.openUri(href) }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (post == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.post_embed_view_post), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.post_embed_unavailable), style = SmallText, color = Muted)
                }
                Icon(painterResource(LucideR.drawable.lucide_ic_arrow_up_right), null, Modifier.size(16.dp), tint = Muted)
            }
            return@Box
        }
        Row {
            UserAvatar(post.author.avatarUrl, Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaintedName(
                        post.author.displayName,
                        post.author.paint?.definition,
                        star = post.author.eveStar,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        "@${post.author.handle}",
                        style = SmallText,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(timeAgo(post.createdAtMillis), style = SmallText, color = Muted, maxLines = 1)
                }
                if (post.content.isNotEmpty()) {
                    Text(post.content, style = PostTextStyle, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                post.poll?.let { EmbedNote(LucideR.drawable.lucide_ic_list_checks, it.title, lines = 2) }
                post.gif?.let { GifAttachment(it, maxHeight = CompactImageHeight) }
                post.song?.let { EmbedNote(LucideR.drawable.lucide_ic_disc_3, stringResource(R.string.post_song_by, it.title, it.artist)) }
                if (post.images.isNotEmpty()) PostImages(post.images, compact = true)
            }
        }
    }
}

@Composable
private fun EmbedNote(icon: Int, text: String, lines: Int = 1) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(painterResource(icon), null, Modifier.padding(top = 2.dp).size(16.dp), tint = Muted)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = lines, overflow = TextOverflow.Ellipsis)
    }
}

/** The outline of the card that's loading under the text. */
@Composable
internal fun EmbedSkeleton(website: Boolean) {
    val block = MaterialTheme.colorScheme.surfaceVariant
    val shape = if (website) RoundedCornerShape(8.dp) else AttachmentShape
    Column(
        Modifier
            .padding(top = if (website) 12.dp else 8.dp)
            .then(if (website) Modifier.widthIn(max = EmbedMaxWidth) else Modifier)
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        if (website) {
            Box(Modifier.fillMaxWidth().aspectRatio(1200f / 630f).background(block))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Row(Modifier.padding(12.dp)) {
            if (!website) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(30)).background(block))
                Spacer(Modifier.width(10.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(96.dp).height(12.dp).clip(RoundedCornerShape(4.dp)).background(block))
                Box(Modifier.fillMaxWidth(0.75f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(block))
                Box(Modifier.fillMaxWidth(0.5f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(block))
            }
        }
    }
}

private fun hostOf(href: String) = runCatching { java.net.URI(href).host }.getOrNull().orEmpty()
