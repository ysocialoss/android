package cc.ysocial.android.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import cc.ysocial.android.relations.AuthorMenu
import cc.ysocial.android.relations.rememberAuthorTap
import cc.ysocial.android.ui.theme.ExtraColors
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.post.menu.PinnedHeader
import cc.ysocial.android.post.menu.PostMenuButton
import cc.ysocial.android.post.menu.WhyShown
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.feed.LocalTrackPost
import cc.ysocial.android.feed.TrackedPost
import cc.ysocial.android.feed.trackSeen
import cc.ysocial.shared.api.FeedEventType
import cc.ysocial.android.ui.components.PaintedName
import androidx.compose.runtime.LaunchedEffect

internal val AvatarSize = 36.dp
private val CardPadding = 12.dp
// The action buttons carry this much touch padding under their icons, so the card's own bottom
// padding is that much shorter to make the visible space match the top.
internal val ActionPadding = 6.dp

/**
 * One post: 36dp avatar, name · @handle · time, text and
 * attachments, then like / reply / repost counts. [connectFromPrev] and [connectToNext] draw the
 * thread line that joins a reply to the post above it. [showReplyContext] adds "Replying to
 * @handle" to replies, for lists that don't show the parent above them. [onProfile] is for the Posts
 * tab of a profile: the pinned post says so, and the viewer's own can be pinned.
 * [whyShown] is for feeds: the menu then answers "Why am I seeing this?".
 */
@Composable
fun PostCard(
    post: Post,
    modifier: Modifier = Modifier,
    repostedBy: PostAuthor? = null,
    connectFromPrev: Boolean = false,
    connectToNext: Boolean = false,
    showReplyContext: Boolean = true,
    onProfile: Boolean = false,
    whyShown: WhyShown? = null,
) {
    // Edited, saved or pinned since the list loaded it.
    val menu = LocalPostMenu.current
    LaunchedEffect(menu, post.id) { if (!post.pending) menu?.onShown(post.id) }
    @Suppress("NAME_SHADOWING")
    val post = menu?.current(post) ?: post
    TrackedPost(post.id, post.author.handle) {
        TrackedCard(post, modifier, repostedBy, connectFromPrev, connectToNext, showReplyContext, onProfile, whyShown)
    }
}

@Composable
private fun TrackedCard(
    post: Post,
    modifier: Modifier,
    repostedBy: PostAuthor?,
    connectFromPrev: Boolean,
    connectToNext: Boolean,
    showReplyContext: Boolean,
    onProfile: Boolean,
    whyShown: WhyShown?,
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val openPost = LocalOpenPost.current
    val track = LocalTrackPost.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (post.pending) Modifier else Modifier.trackSeen(post.id))
            // Pending: dimmed, and nothing to open yet.
            .then(if (post.pending) Modifier.alpha(PendingAlpha) else Modifier)
            .then(if (openPost != null && !post.pending) Modifier.clickable {
                track(FeedEventType.Open, null, null)
                openPost(post.id)
            } else Modifier)
            .drawBehind {
                val x = (16.dp + AvatarSize / 2).toPx()
                val stroke = 2.dp.toPx()
                if (connectFromPrev) {
                    drawLine(lineColor, Offset(x, 0f), Offset(x, (CardPadding - 4.dp).toPx()), stroke)
                }
                if (connectToNext) {
                    val top = (CardPadding + AvatarSize + 4.dp).toPx()
                    drawLine(lineColor, Offset(x, top), Offset(x, size.height), stroke, StrokeCap.Round)
                }
            }
            .padding(start = 16.dp, end = 16.dp, top = CardPadding, bottom = CardPadding - ActionPadding),
    ) {
        if (repostedBy != null) RepostHeader(by = repostedBy) else if (onProfile && post.pinned) PinnedHeader()
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val authorTap = rememberAuthorTap(post.author)
            val toProfile = if (authorTap != null) Modifier.clickable(onClick = authorTap::tap) else Modifier
            Box {
                UserAvatar(url = post.author.avatarUrl, modifier = Modifier.size(AvatarSize).then(toProfile), userId = post.author.id)
                if (authorTap != null) AuthorMenu(authorTap)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        PaintedName(
                            post.author.displayName,
                            post.author.paint?.definition,
                            star = post.author.eveStar,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.alignByBaseline().weight(1f, fill = false).then(toProfile),
                        )
                        Text(
                            text = "@${post.author.handle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alignByBaseline().weight(1f, fill = false).then(toProfile),
                        )
                        Text(
                            text = timeAgo(post.createdAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.alignByBaseline(),
                        )
                        if (post.editedAt != null && !post.pending) EditedButton(post.id, Modifier.align(Alignment.CenterVertically))
                    }
                    PostMenuButton(post, canPin = onProfile, whyShown = whyShown, modifier = Modifier.padding(start = 8.dp))
                }
                if (showReplyContext) post.replyTo?.let { ReplyContext(it.handle) }
                PostBody(post = post, textStyle = PostTextStyle, modifier = Modifier.padding(top = 4.dp))
                PostActions(post = post, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** "Replying to @handle", with the handle styled as a mention. */
@Composable
internal fun ReplyContext(handle: String, modifier: Modifier = Modifier.padding(top = 2.dp)) {
    val full = stringResource(R.string.replying_to, handle)
    val mention = ExtraColors.current.mention
    val text = remember(full, handle, mention) {
        val at = full.lastIndexOf("@$handle")
        buildAnnotatedString {
            append(full)
            if (at >= 0) addStyle(SpanStyle(color = mention, fontWeight = FontWeight.Medium), at, at + handle.length + 1)
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** How a pending post (still being sent) is dimmed. */
internal const val PendingAlpha = 0.55f

/** Opens a post's own view by id. Provided by the app; previews leave it null and cards aren't clickable. */
val LocalOpenPost = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** Opens someone's profile by handle. Provided by the app; previews leave it null. */
val LocalOpenProfile = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** Opens the page of a topic (lowercase, without `#`). Provided by the app; previews leave it null. */
val LocalOpenTopic = staticCompositionLocalOf<((String) -> Unit)?> { null }
