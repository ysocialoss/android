package cc.ysocial.android.post

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.AnimatedCounter
import cc.ysocial.android.ui.theme.LikeRed
import cc.ysocial.android.ui.theme.RepostGreen
import com.composables.icons.lucide.R as LucideR

/**
 * Like / reply / repost. Liking fills the heart red and reposting turns the button green, each
 * counting up or down by one, like the web. Local only: nothing is sent or saved, and the state
 * resets when the post leaves the screen.
 */
@Composable
internal fun PostActions(post: Post, modifier: Modifier = Modifier) {
    var liked by remember(post.id) { mutableStateOf(post.liked) }
    var reposted by remember(post.id) { mutableStateOf(post.reposted) }
    Row(
        modifier = modifier.offset(x = (-8).dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PostAction(
            // Lucide's heart, filled when liked like the web (Lucide ships outlines only).
            icon = painterResource(if (liked) R.drawable.ic_heart_filled else LucideR.drawable.lucide_ic_heart),
            label = stringResource(R.string.like),
            count = post.likes + delta(post.liked, liked),
            active = liked,
            activeColor = LikeRed,
            onClick = { liked = !liked },
        )
        PostAction(
            icon = painterResource(LucideR.drawable.lucide_ic_message_circle),
            label = stringResource(R.string.reply),
            count = post.replies,
        )
        PostAction(
            icon = painterResource(LucideR.drawable.lucide_ic_repeat_2),
            label = stringResource(R.string.repost),
            count = post.reposts + delta(post.reposted, reposted),
            active = reposted,
            activeColor = RepostGreen,
            onClick = { reposted = !reposted },
        )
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
