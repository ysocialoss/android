package cc.ysocial.android

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import cc.ysocial.android.ui.theme.LikeRed
import cc.ysocial.android.ui.theme.RepostGreen

data class PostAuthor(val displayName: String, val handle: String)

data class Post(
    val id: String,
    val author: PostAuthor,
    val text: String,
    val createdAt: Long,
    val likes: Int = 0,
    val replies: Int = 0,
    val reposts: Int = 0,
    /** Whether the viewer had already liked / reposted it when it was loaded. */
    val liked: Boolean = false,
    val reposted: Boolean = false,
)

/** A reply on the Replies tab, shown under the post it answers. */
data class ReplyThread(val parent: Post, val reply: Post)

/** A post on the Reposts tab and who reposted it. */
data class Repost(val post: Post, val by: PostAuthor)

data class ProfileFeed(
    val posts: List<Post> = emptyList(),
    val replies: List<ReplyThread> = emptyList(),
    val reposts: List<Repost> = emptyList(),
)

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR

/** Placeholder content until the profile is loaded from the API. */
val SampleProfileFeed: ProfileFeed = run {
    val now = System.currentTimeMillis()
    val whz = PostAuthor("whz", "whz")
    val moth = PostAuthor("moh", "moth")
    val azyybb = PostAuthor("azy", "azyybb")
    val ysocial = PostAuthor("ysocial", "ysocial")
    ProfileFeed(
        posts = listOf(
            Post("p1", whz, "what do i even write here??? 😭 🙏 ✅", now - 2 * HOUR, likes = 12, replies = 3, reposts = 1),
        ),
        replies = listOf(
            ReplyThread(
                parent = Post("r1p", moth, "What's everyone working on this weekend?", now - DAY - 3 * HOUR, likes = 8, replies = 5),
                reply = Post("r1", whz, "Building the ysocial Android app!", now - DAY, likes = 4, replies = 1),
            ),
            ReplyThread(
                parent = Post("r2p", azyybb, "Hot take: I hate monorepos.", now - 3 * DAY, likes = 21, replies = 9, reposts = 2),
                reply = Post("r2", whz, "fuh no i love monorepos", now - 3 * DAY + 40 * MINUTE, likes = 6),
            ),
        ),
        reposts = listOf(
            Repost(Post("s1", ysocial, "ysocial is one month old! Thanks for being here.", now - 5 * HOUR, likes = 340, replies = 41, reposts = 58, reposted = true), whz),
            Repost(Post("s2", moth, "I drew the first original meme on ysocial.", now - 2 * DAY, likes = 27, replies = 4, reposts = 3, reposted = true), whz),
            Repost(Post("s3", azyybb, "Reminder to drink some MONSTER today.", now - 6 * DAY, likes = 102, replies = 7, reposts = 19, reposted = true), whz),
        ),
    )
}

private val AvatarSize = 36.dp
private val CardPadding = 12.dp
// The action buttons carry this much touch padding under their icons, so the card's own bottom
// padding is that much shorter to make the visible space match the top.
private val ActionPadding = 6.dp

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
    Column(
        modifier = modifier
            .fillMaxWidth()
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
            DefaultAvatar(modifier = Modifier.size(AvatarSize))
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

/** "whz reposted" above a post on the Reposts tab, lined up with the post text. */
@Composable
private fun RepostHeader(by: PostAuthor) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.padding(start = AvatarSize + 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_repost),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(by.displayName) }
                append(" ")
                append(stringResource(R.string.reposted))
            },
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Like / reply / repost. Liking fills the heart red and reposting turns the button green, each
 * counting up or down by one, like the web. Local only: nothing is sent or saved, and the state
 * resets when the post leaves the screen.
 */
@Composable
private fun PostActions(post: Post, modifier: Modifier = Modifier) {
    var liked by remember(post.id) { mutableStateOf(post.liked) }
    var reposted by remember(post.id) { mutableStateOf(post.reposted) }
    Row(
        modifier = modifier.offset(x = (-8).dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PostAction(
            icon = rememberVectorPainter(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder),
            label = stringResource(R.string.like),
            count = post.likes + delta(post.liked, liked),
            active = liked,
            activeColor = LikeRed,
            onClick = { liked = !liked },
        )
        PostAction(
            icon = painterResource(R.drawable.ic_reply),
            label = stringResource(R.string.reply),
            count = post.replies,
        )
        PostAction(
            icon = painterResource(R.drawable.ic_repost),
            label = stringResource(R.string.repost),
            count = post.reposts + delta(post.reposted, reposted),
            active = reposted,
            activeColor = RepostGreen,
            onClick = { reposted = !reposted },
        )
    }
}

/** How far the viewer's toggle moves a count from what the post was loaded with. */
private fun delta(initially: Boolean, now: Boolean) = (if (now) 1 else 0) - (if (initially) 1 else 0)

/** [active] is null for plain buttons (reply), true/false for toggles (like, repost). */
@Composable
private fun PostAction(
    icon: Painter,
    label: String,
    count: Int,
    active: Boolean? = null,
    activeColor: Color = Color.Unspecified,
    onClick: () -> Unit = {},
) {
    val color by animateColorAsState(
        targetValue = if (active == true) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "PostActionColor",
    )
    val interaction = if (active == null) {
        Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
    } else {
        Modifier.toggleable(value = active, role = Role.Button, onValueChange = { onClick() })
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .then(interaction)
            .padding(horizontal = 8.dp, vertical = ActionPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(painter = icon, contentDescription = label, tint = color, modifier = Modifier.size(14.dp))
        AnimatedCounter(count = count, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/** Same buckets as the web's timeAgo: "now", "5 minutes ago", "an hour ago", "3 days ago". */
@Composable
fun timeAgo(time: Long, now: Long = System.currentTimeMillis()): String {
    val elapsed = (now - time).coerceAtLeast(0)
    return when {
        elapsed >= DAY -> (elapsed / DAY).toInt().let { pluralStringResource(R.plurals.days_ago, it, it) }
        elapsed >= HOUR -> (elapsed / HOUR).toInt().let { pluralStringResource(R.plurals.hours_ago, it, it) }
        elapsed >= MINUTE -> (elapsed / MINUTE).toInt().let { pluralStringResource(R.plurals.minutes_ago, it, it) }
        else -> stringResource(R.string.just_now)
    }
}
