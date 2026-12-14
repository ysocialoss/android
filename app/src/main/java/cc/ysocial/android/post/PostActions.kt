package cc.ysocial.android.post

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.share.LocalShare
import cc.ysocial.android.share.ShareTarget
import cc.ysocial.android.ui.components.AnimatedCounter
import cc.ysocial.android.ui.theme.LikeRed
import cc.ysocial.android.ui.theme.RepostGreen
import com.composables.icons.lucide.R as LucideR

/**
 * Like / reply / repost / share. Liking fills the heart red and reposting turns the button green, each
 * counting up or down by one, like the web. With [LocalPostInteractions] the taps are sent to the
 * API; without it (previews) they only toggle locally.
 */
@Composable
internal fun PostActions(post: Post, modifier: Modifier = Modifier) {
    val interactions = LocalPostInteractions.current
    // A pending post has no server id yet: its counts show, but there's nothing to act on.
    if (post.pending) {
        PostActionRow(
            state = PostState(post.liked, post.likes, post.reposted, post.reposts, post.replies),
            onLike = {},
            onReply = {},
            onRepost = {},
            modifier = modifier,
        )
        return
    }
    if (interactions == null) {
        LocalPostActions(post, modifier)
        return
    }
    val state = interactions.state(post)
    val replyHandler = LocalReplyHandler.current
    val quoteHandler = LocalQuoteHandler.current
    val share = LocalShare.current
    PostActionRow(
        state = state,
        onLike = { interactions.toggleLike(post) },
        onReply = { replyHandler?.invoke(post) },
        onRepost = { interactions.toggleRepost(post) },
        onQuote = quoteHandler?.let { quote -> { quote(post) } },
        onShare = share?.let { open -> { open(ShareTarget.post(post)) } },
        modifier = modifier,
    )
}

@Composable
private fun LocalPostActions(post: Post, modifier: Modifier) {
    var liked by remember(post.id) { mutableStateOf(post.liked) }
    var reposted by remember(post.id) { mutableStateOf(post.reposted) }
    PostActionRow(
        state = PostState(
            liked = liked,
            likes = post.likes + delta(post.liked, liked),
            reposted = reposted,
            reposts = post.reposts + delta(post.reposted, reposted),
            replies = post.replies,
        ),
        onLike = { liked = !liked },
        onReply = {},
        onRepost = { reposted = !reposted },
        modifier = modifier,
    )
}

@Composable
private fun PostActionRow(
    state: PostState,
    onLike: () -> Unit,
    onReply: () -> Unit,
    onRepost: () -> Unit,
    modifier: Modifier = Modifier,
    /** With this, the repost button opens a menu: repost (or undo it) and quote. Holding it skips the menu and reposts. */
    onQuote: (() -> Unit)? = null,
    /** With this, a share button opens the share sheet. */
    onShare: (() -> Unit)? = null,
) {
    val liked = state.liked
    val reposted = state.reposted
    Row(
        modifier = modifier.offset(x = (-8).dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PostAction(
            // Lucide's heart, filled when liked like the web (Lucide ships outlines only).
            icon = painterResource(if (liked) R.drawable.ic_heart_filled else LucideR.drawable.lucide_ic_heart),
            label = stringResource(R.string.like),
            count = state.likes,
            active = liked,
            activeColor = LikeRed,
            onClick = onLike,
        )
        PostAction(
            icon = painterResource(LucideR.drawable.lucide_ic_message_circle),
            label = stringResource(R.string.reply),
            count = state.replies,
            onClick = onReply,
        )
        if (onQuote == null) {
            PostAction(
                icon = painterResource(LucideR.drawable.lucide_ic_repeat_2),
                label = stringResource(R.string.repost),
                count = state.reposts,
                active = reposted,
                activeColor = RepostGreen,
                onClick = onRepost,
            )
        } else {
            var menu by remember { mutableStateOf(false) }
            Box {
                PostAction(
                    icon = painterResource(LucideR.drawable.lucide_ic_repeat_2),
                    label = stringResource(R.string.repost),
                    count = state.reposts,
                    active = reposted,
                    activeColor = RepostGreen,
                    onClick = { menu = true },
                    onLongClickLabel = stringResource(if (reposted) R.string.undo_repost else R.string.repost),
                    onLongClick = onRepost,
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (reposted) R.string.undo_repost else R.string.repost)) },
                        leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_repeat_2), null, Modifier.size(18.dp)) },
                        onClick = {
                            menu = false
                            onRepost()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.quote)) },
                        leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_quote), null, Modifier.size(18.dp)) },
                        onClick = {
                            menu = false
                            onQuote()
                        },
                    )
                }
            }
        }
        if (onShare != null) {
            val label = stringResource(R.string.share)
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_send_horizontal),
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = label, onClick = onShare)
                    .padding(horizontal = 8.dp, vertical = ActionPadding)
                    .size(14.dp),
            )
        }
    }
}

/** How far the viewer's toggle moves a count from what the post was loaded with. */
internal fun delta(initially: Boolean, now: Boolean) = (if (now) 1 else 0) - (if (initially) 1 else 0)

/** [active] is null for plain buttons (reply), true/false for toggles (like, repost). */
@Composable
private fun PostAction(
    icon: Painter,
    label: String,
    count: Int,
    active: Boolean? = null,
    activeColor: Color = Color.Unspecified,
    onClick: () -> Unit = {},
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val color by animateColorAsState(
        targetValue = if (active == true) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "PostActionColor",
    )
    val interaction = if (active == null) {
        Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
    } else if (onLongClick != null) {
        // Vibrates on the long press by itself.
        Modifier
            .semantics { toggleableState = ToggleableState(active) }
            .combinedClickable(
                role = Role.Button,
                onClickLabel = label,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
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
