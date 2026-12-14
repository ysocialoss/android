package cc.ysocial.android.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.UserAvatar
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.ui.components.PaintedName

/** How far each level of replies is indented. */
private val LevelIndent = 28.dp

/** From a card's edge to the thread line, which runs through the middle of its avatar. */
private val LineX = 16.dp + AvatarSize / 2
private val LineWidth = 2.dp

/** Where an elbow meets a reply: the middle of its avatar. */
private val CardElbowY = 12.dp + AvatarSize / 2
private val SlimRowHeight = 44.dp

/**
 * The chain above the post, the post, and its replies joined by thread lines like the web. Tapping
 * a line collapses the thread it belongs to; the bar it leaves opens it again.
 */
@Composable
internal fun ThreadList(
    ancestors: List<Post>,
    post: Post,
    replies: List<Post>,
    truncated: Boolean,
    /** A reply the viewer just sent, to scroll to; [onScrolled] once it's shown. */
    scrollTo: String?,
    onScrolled: () -> Unit,
) {
    var allAncestors by rememberSaveable(post.id) { mutableStateOf(false) }
    var collapsed by rememberSaveable(post.id) { mutableStateOf(emptySet<String>()) }
    var revealed by rememberSaveable(post.id) { mutableStateOf(emptySet<String>()) }
    val above = remember(ancestors, allAncestors) { shownAncestors(ancestors, allAncestors) }
    val rows = remember(post.id, replies, collapsed, revealed) { threadRows(post.id, replies, collapsed, revealed) }

    val listState = rememberLazyListState()
    // Start at the post, not the top of the chain above it.
    LaunchedEffect(post.id) { listState.scrollToItem(above.size) }
    // After sending, show the new reply, opening what it's in if that's collapsed.
    LaunchedEffect(scrollTo, replies) {
        if (scrollTo == null) return@LaunchedEffect
        val parents = parentsInThread(scrollTo, replies).toSet()
        collapsed = collapsed - parents
        revealed = revealed + parents
        val index = threadRows(post.id, replies, collapsed, revealed).indexOfFirst { it is ThreadRow.Reply && it.post.id == scrollTo }
        if (index < 0) return@LaunchedEffect
        listState.animateScrollToItem(above.size + 1 + index)
        onScrolled()
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        items(above, key = { if (it == null) "gap" else "up:" + it.id }) { earlier ->
            if (earlier == null) {
                EarlierPosts(hiddenAncestors(ancestors.size), onClick = { allAncestors = true }, Modifier.animateItem())
            } else {
                PostCard(
                    post = earlier,
                    connectFromPrev = earlier !== ancestors.first(),
                    connectToNext = true,
                    showReplyContext = false,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        item(key = "post:" + post.id) {
            FocusedPost(post, connectFromPrev = ancestors.isNotEmpty())
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (replies.isEmpty()) {
            item(key = "none") {
                Text(
                    stringResource(R.string.post_no_replies),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
        }
        items(rows, key = { it.key }) { row ->
            Column(Modifier.animateItem()) {
                if (row is ThreadRow.Reply && row.placement == ReplyPlacement.Top && !row.first) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
                ThreadRowView(
                    row = row,
                    onCollapse = { collapsed = collapsed + it },
                    onExpand = { collapsed = collapsed - it },
                    onReveal = { revealed = revealed + it },
                )
            }
        }
        if (truncated) {
            item(key = "truncated") {
                Text(
                    stringResource(R.string.post_thread_truncated),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ThreadRowView(
    row: ThreadRow,
    onCollapse: (String) -> Unit,
    onExpand: (String) -> Unit,
    onReveal: (String) -> Unit,
) {
    val slim = row is ThreadRow.More || (row is ThreadRow.Reply && row.collapsed)
    Box(Modifier.threadLines(row, elbowY = if (slim) SlimRowHeight / 2 else CardElbowY)) {
        Box(Modifier.padding(start = row.level * LevelIndent)) {
            when {
                row is ThreadRow.More -> MoreReplies(row.count, onClick = { onReveal(row.parentId) })
                row is ThreadRow.Reply && row.collapsed -> CollapsedReply(row, onClick = { onExpand(row.post.id) })
                row is ThreadRow.Reply -> {
                    Column {
                        PostCard(
                            post = row.post,
                            connectFromPrev = row.placement == ReplyPlacement.Chained,
                            connectToNext = row.showsLine,
                            showReplyContext = false,
                        )
                        if (row.continues) ContinueThread(row)
                    }
                    if (row.showsLine) {
                        // The line under the avatar, with room around it for a finger.
                        Box(
                            Modifier.matchParentSize().padding(top = 12.dp + AvatarSize),
                        ) {
                            Box(
                                Modifier
                                    .padding(start = LineX - 24.dp)
                                    .width(48.dp)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                        onClickLabel = stringResource(R.string.post_collapse_thread, row.post.author.handle),
                                    ) { onCollapse(row.post.id) },
                            )
                        }
                    }
                }
            }
        }
        // The same lines further down. Not announced again: the avatar's row has the button.
        for (line in (row.guides + listOfNotNull(row.elbow)).distinct()) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .offset(x = line.level * LevelIndent + LineX - 14.dp)
                        .width(LevelIndent - 5.dp)
                        .fillMaxHeight()
                        .pointerInput(line.postId) { detectTapGestures { onCollapse(line.postId) } },
                )
            }
        }
    }
}

/** The lines of the threads this row is in, and the elbow that joins it to its parent's. */
@Composable
private fun Modifier.threadLines(row: ThreadRow, elbowY: Dp): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        val stroke = LineWidth.toPx()
        fun x(level: Int) = (level * LevelIndent + LineX).toPx()
        for (guide in row.guides) drawLine(color, Offset(x(guide.level), 0f), Offset(x(guide.level), size.height), stroke)
        row.elbow?.let { line ->
            val start = x(line.level)
            val radius = 9.dp.toPx()
            val y = elbowY.toPx()
            val path = Path().apply {
                moveTo(start, 0f)
                lineTo(start, y - radius)
                quadraticTo(start, y, start + radius, y)
            }
            drawPath(path, color, style = Stroke(stroke))
        }
        // A collapsed reply has no card to draw the line it hangs on.
        if (row is ThreadRow.Reply && row.collapsed && row.placement == ReplyPlacement.Chained) {
            drawLine(color, Offset(x(row.level), 0f), Offset(x(row.level), 8.dp.toPx()), stroke)
        }
    }
}

/** A collapsed thread in one line: whose it is, how many replies are hidden, and how it starts. */
@Composable
private fun CollapsedReply(row: ThreadRow.Reply, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.bodySmall
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.post_expand_thread, row.post.author.handle), onClick = onClick)
            .height(SlimRowHeight)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(LucideR.drawable.lucide_ic_chevrons_up_down), null, Modifier.size(16.dp), tint = muted)
        UserAvatar(row.post.author.avatarUrl, Modifier.size(20.dp))
        PaintedName(
            row.post.author.displayName,
            row.post.author.paint?.definition,
            star = row.post.author.eveStar,
            style = style,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(pluralStringResource(R.plurals.post_replies_hidden, row.replies, row.replies), style = style, color = muted, maxLines = 1)
        if (row.post.text.isNotEmpty()) {
            Text(
                "· " + row.post.text.replace('\n', ' '),
                style = style,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/** The bar below the first reply that opens the rest of them. */
@Composable
private fun MoreReplies(count: Int, onClick: () -> Unit) {
    SlimButton(
        icon = LucideR.drawable.lucide_ic_chevrons_up_down,
        text = pluralStringResource(R.plurals.post_show_more_replies, count, count),
        onClick = onClick,
        modifier = Modifier.padding(start = 12.dp),
    )
}

/** Stands in for the middle of a long chain above the post. */
@Composable
internal fun EarlierPosts(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier.fillMaxWidth().drawBehind {
            drawLine(color, Offset(LineX.toPx(), 0f), Offset(LineX.toPx(), size.height), LineWidth.toPx())
        },
    ) {
        SlimButton(
            icon = LucideR.drawable.lucide_ic_ellipsis,
            text = pluralStringResource(R.plurals.post_show_earlier, count, count),
            onClick = onClick,
            modifier = Modifier.padding(start = 56.dp),
        )
    }
}

@Composable
private fun ContinueThread(row: ThreadRow.Reply) {
    val openPost = LocalOpenPost.current ?: return
    SlimButton(
        icon = null,
        text = pluralStringResource(R.plurals.post_continue_thread, row.replies, row.replies),
        onClick = { openPost(row.post.id) },
        modifier = Modifier.padding(start = 56.dp),
    )
}

@Composable
internal fun SlimButton(icon: Int?, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier
            .heightIn(min = SlimRowHeight)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(14.dp), tint = muted)
        Text(text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = muted)
        if (icon == null) Icon(painterResource(LucideR.drawable.lucide_ic_chevron_right), null, Modifier.size(14.dp), tint = muted)
    }
}
