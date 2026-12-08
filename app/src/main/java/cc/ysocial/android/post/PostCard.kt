package cc.ysocial.android.post

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.ui.components.UserAvatar

internal val AvatarSize = 36.dp
private val CardPadding = 12.dp
// The action buttons carry this much touch padding under their icons, so the card's own bottom
// padding is that much shorter to make the visible space match the top.
internal val ActionPadding = 6.dp

/**
 * One post, laid out like the web PostCard: 36dp avatar, name · @handle · time, text, then
 * like / reply / repost counts. [connectFromPrev] and [connectToNext] draw the thread line that
 * joins a reply to the post above it.
 */
@Composable
fun PostCard(
    post: Post,
    modifier: Modifier = Modifier,
    repostedBy: PostAuthor? = null,
    connectFromPrev: Boolean = false,
    connectToNext: Boolean = false,
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val openPost = LocalOpenPost.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            // Pending: dimmed, and nothing to open yet.
            .then(if (post.pending) Modifier.alpha(PendingAlpha) else Modifier)
            .then(if (openPost != null && !post.pending) Modifier.clickable { openPost(post.id) } else Modifier)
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
        if (repostedBy != null) RepostHeader(by = repostedBy)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            UserAvatar(url = post.author.avatarUrl, modifier = Modifier.size(AvatarSize))
            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = post.author.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alignByBaseline().weight(1f, fill = false),
                    )
                    Text(
                        text = "@${post.author.handle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alignByBaseline().weight(1f, fill = false),
                    )
                    Text(
                        text = timeAgo(post.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
                Text(
                    text = post.text,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
                PostActions(post = post, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** How a pending post (still being sent) is dimmed. */
internal const val PendingAlpha = 0.55f

/** Opens a post's own view by id. Provided by the app; previews leave it null and cards aren't clickable. */
val LocalOpenPost = staticCompositionLocalOf<((String) -> Unit)?> { null }
