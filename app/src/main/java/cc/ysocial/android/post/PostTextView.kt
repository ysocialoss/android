package cc.ysocial.android.post

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.ui.theme.ExtraColors
import cc.ysocial.shared.contract.PostMention
import cc.ysocial.shared.text.Emoji
import cc.ysocial.shared.text.LinkTarget
import cc.ysocial.shared.text.PostBlock
import cc.ysocial.shared.text.PostInline
import cc.ysocial.shared.text.PostText
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.feed.LocalTrackPost
import cc.ysocial.shared.api.FeedEventType
import cc.ysocial.android.ui.components.rememberNameSpans
import cc.ysocial.shared.contract.PaintDefinition

/**
 * A post's text: Markdown, links as chips with the site's icon and page title, highlighted
 * @mentions and #topics, and spoilers that show on tap. With [collapsible], text longer than six
 * lines is cut off with a "Read more". Under the text comes a card for the first link to a post
 * or website.
 */
@Composable
internal fun PostTextView(
    postId: String,
    content: String,
    mentions: List<PostMention>,
    topics: List<String>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    version: Long? = null,
    collapsible: Boolean = true,
    /** Big text for emoji-only posts. */
    jumbo: Boolean = false,
    /** Load link titles and cards; off for posts that aren't on the server yet. */
    loadDetails: Boolean = true,
) {
    val media = LocalPostMedia.current
    val ownHosts = media?.ownHosts.orEmpty()
    val blocks = remember(content, mentions, topics, ownHosts) { PostText.parse(content, mentions, topics, ownHosts) }
    val links = remember(content, ownHosts) { PostText.links(content, ownHosts) }
    val embed = remember(links) { PostText.firstEmbed(links) }
    val wantsSites = loadDetails && media != null && links.any { it.target == LinkTarget.External && PostText.isWebsite(it.href) }
    val linkedIds = remember(links) { links.mapNotNull { (it.target as? LinkTarget.Post)?.postId }.distinct() }
    if (media != null && loadDetails) {
        LaunchedEffect(postId, version, wantsSites) { if (wantsSites) media.loadLinkDetails(postId, version) }
        LaunchedEffect(linkedIds) { linkedIds.forEach { media.loadLinkedPost(it) } }
    }
    val details = if (wantsSites) media?.linkDetails(postId, version) else null
    val sitesLoading = wantsSites && details == null

    val size = when {
        !jumbo -> null
        else -> Emoji.onlyCount(content).takeIf { it in 1..Emoji.JUMBO_MAX }?.let { if (it <= Emoji.JUMBO_LARGEST_MAX) 48.sp else 30.sp }
    }
    val textStyle = if (size != null) style.copy(fontSize = size, lineHeight = size * 1.25f) else style
    val revealed = rememberSaveable(postId, content, saver = revealedSaver) { mutableListOf<String>().toMutableStateList() }
    val summary = rememberPostSummary()

    Column(modifier = modifier) {
        Collapsible(enabled = collapsible && size == null, lineHeight = textStyle.lineHeight) {
            Column {
                val context = TextContext(postId, textStyle, details, sitesLoading, revealed, summary, rememberNameSpans(textStyle, FontWeight.SemiBold))
                blocks.forEachIndexed { index, block -> Block(block, "$index", context) }
            }
        }
        if (loadDetails && media != null && embed != null) LinkEmbed(postId, embed, details, sitesLoading)
    }
}

/**
 * A chat message's text: Markdown, @mentions and spoilers like a post's, in the bubble's own colour
 * ([tint]) and with links written out.
 */
@Composable
internal fun MessageTextView(messageId: String, content: String, mentions: List<PostMention>, style: TextStyle, tint: Color) {
    val ownHosts = LocalPostMedia.current?.ownHosts.orEmpty()
    val blocks = remember(content, mentions, ownHosts) { PostText.parse(content, mentions, emptyList(), ownHosts) }
    val revealed = rememberSaveable(messageId, content, saver = revealedSaver) { mutableListOf<String>().toMutableStateList() }
    val textStyle = style.copy(color = tint)
    val context = TextContext(messageId, textStyle, null, false, revealed, rememberPostSummary(), rememberNameSpans(textStyle, FontWeight.SemiBold), tint)
    Column { blocks.forEachIndexed { index, block -> Block(block, "$index", context) } }
}

/** What every block of one post's text shares. */
private class TextContext(
    val postId: String,
    val style: TextStyle,
    val details: LinkDetails?,
    val sitesLoading: Boolean,
    /** The spoilers that were tapped, by block path and position in the block. */
    val revealed: SnapshotStateList<String>,
    val summary: (cc.ysocial.shared.contract.Post) -> String,
    val nameSpans: (PaintDefinition?, String) -> SpanStyle,
    /** In a chat bubble: the colour for everything in the text. */
    val tint: Color? = null,
)

private val revealedSaver = androidx.compose.runtime.saveable.listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { it.toMutableStateList() },
)

@Composable
private fun Block(block: PostBlock, path: String, context: TextContext) {
    val muted = context.tint ?: MaterialTheme.colorScheme.onSurfaceVariant
    when (block) {
        is PostBlock.Paragraph -> InlineText(block.inlines, path, context, context.style)
        is PostBlock.Heading -> InlineText(
            block.inlines,
            path,
            context,
            context.style.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = context.style.fontSize * headingScale(block.level),
                lineHeight = context.style.fontSize * headingScale(block.level) * 1.375f,
            ),
        )
        is PostBlock.CodeBlock -> Text(
            block.text,
            style = context.style.copy(fontFamily = FontFamily.Monospace, fontSize = context.style.fontSize * 0.85f, lineHeight = context.style.fontSize * 1.2f),
            softWrap = false,
            modifier = Modifier
                .padding(vertical = 6.dp)
                .then(if (context.tint == null) Modifier.fillMaxWidth() else Modifier)
                .clip(RoundedCornerShape(8.dp))
                .background(context.tint?.copy(alpha = 0.12f) ?: MaterialTheme.colorScheme.surfaceVariant)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
        is PostBlock.Quote -> {
            val bar = (context.tint ?: ExtraColors.current.mention).copy(alpha = 0.5f)
            Column(
                Modifier
                    .padding(vertical = 4.dp)
                    .drawBehind { drawRect(bar, size = Size(2.dp.toPx(), size.height)) }
                    .padding(start = 12.dp)
                    .graphicsLayer { alpha = 0.8f },
            ) {
                block.blocks.forEachIndexed { index, inner -> Block(inner, "$path.$index", context) }
            }
        }
        is PostBlock.ListBlock -> Column(Modifier.padding(vertical = 2.dp)) {
            block.items.forEachIndexed { index, item ->
                Row {
                    Text(
                        if (block.ordered) "${block.start + index}." else "•",
                        style = context.style,
                        color = muted,
                        modifier = Modifier.width(24.dp).padding(start = 4.dp),
                    )
                    InlineText(item, "$path.$index", context, context.style)
                }
            }
        }
    }
}

private fun headingScale(level: Int) = when (level) {
    1 -> 1.35f
    2 -> 1.18f
    else -> 1.06f
}

/** Text with rounded highlights behind mentions, link chips, code and spoilers. */
@Composable
private fun InlineText(inlines: List<PostInline>, path: String, context: TextContext, style: TextStyle) {
    val colors = ExtraColors.current
    val scheme = MaterialTheme.colorScheme
    val media = LocalPostMedia.current
    val openProfile = LocalOpenProfile.current
    val openTopic = LocalOpenTopic.current
    val track = LocalTrackPost.current
    val inlineContent = HashMap<String, InlineTextContent>()
    val iconSize = (style.fontSize.value * 0.86f).sp
    val tint = context.tint
    var spoilers = 0
    var icons = 0
    val text = buildAnnotatedString {
        fun highlight(kind: String, block: () -> Unit) {
            pushStringAnnotation(HIGHLIGHT, kind)
            block()
            pop()
        }

        fun icon(content: @Composable () -> Unit) {
            val id = "icon${icons++}"
            inlineContent[id] = InlineTextContent(Placeholder(iconSize, iconSize, PlaceholderVerticalAlign.TextCenter)) { content() }
            appendInlineContent(id, " ")
        }

        fun add(inline: PostInline) {
            when (inline) {
                is PostInline.Text -> append(inline.text)
                is PostInline.Strong -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { inline.children.forEach(::add) }
                is PostInline.Em -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline.children.forEach(::add) }
                is PostInline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = tint?.copy(alpha = 0.75f) ?: scheme.onSurfaceVariant)) {
                    inline.children.forEach(::add)
                }
                is PostInline.Code -> highlight(CODE) {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 0.88.em)) { append(" ${inline.text} ") }
                }
                is PostInline.Mention -> highlight(MENTION) {
                    val style = SpanStyle(color = tint ?: colors.mention, fontWeight = if (tint == null) FontWeight.Medium else FontWeight.SemiBold)
                    if (openProfile != null) {
                        withLink(LinkAnnotation.Clickable("mention:${inline.handle}", TextLinkStyles(style)) { openProfile(inline.handle) }) {
                            withStyle(style) { append(inline.text) }
                        }
                    } else {
                        withStyle(style) { append(inline.text) }
                    }
                }
                is PostInline.Topic -> {
                    val style = SpanStyle(color = colors.topic)
                    if (openTopic != null) {
                        // With its own style, so it isn't underlined like a plain link.
                        withLink(LinkAnnotation.Clickable("topic:${inline.topic}", TextLinkStyles(style)) { openTopic(inline.topic) }) {
                            append(inline.text)
                        }
                    } else {
                        withStyle(style) { append(inline.text) }
                    }
                }
                is PostInline.Spoiler -> {
                    val index = "$path:${spoilers++}"
                    if (index in context.revealed) {
                        highlight(SPOILER_SHOWN) { inline.children.forEach(::add) }
                    } else {
                        highlight(SPOILER) {
                            withLink(LinkAnnotation.Clickable("spoiler$index") {
                                track(FeedEventType.Spoiler, null, null)
                                context.revealed += index
                            }) {
                                withStyle(SpanStyle(color = Color.Transparent)) { inline.children.forEach(::add) }
                            }
                        }
                    }
                }
                is PostInline.Link -> if (tint != null) {
                    withLink(LinkAnnotation.Url(inline.href, TextLinkStyles(SpanStyle(color = tint, textDecoration = TextDecoration.Underline)))) {
                        append(inline.text)
                    }
                } else highlight(if (context.sitesLoading && inline.target == LinkTarget.External) CHIP_LOADING else CHIP) {
                    withLink(LinkAnnotation.Url(inline.href)) {
                        withStyle(SpanStyle(color = colors.linkChip, fontWeight = FontWeight.Medium, fontSize = 0.86.em)) {
                            append(' ')
                            chipLabel(inline, context, media, ::icon)
                            append(' ')
                        }
                    }
                }
            }
        }
        inlines.forEach(::add)
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val fills = mapOf(
        MENTION to colors.mentionSurface,
        CHIP to colors.linkChipSurface,
        CHIP_LOADING to scheme.surfaceVariant,
        CODE to scheme.surfaceVariant,
        SPOILER to scheme.onSurfaceVariant.copy(alpha = 0.35f),
        SPOILER_SHOWN to scheme.surfaceVariant,
    ).mapValues { (kind, color) -> tint?.copy(alpha = if (kind == SPOILER) 0.85f else 0.16f) ?: color }
    val density = LocalDensity.current
    Text(
        text = text,
        style = style,
        inlineContent = inlineContent,
        onTextLayout = { layout = it },
        modifier = Modifier.drawBehind {
            val result = layout ?: return@drawBehind
            val radius = CornerRadius(5.dp.toPx())
            val fontPx = with(density) { style.fontSize.toPx() }
            for (range in text.getStringAnnotations(HIGHLIGHT, 0, text.length)) {
                val color = fills[range.item] ?: continue
                highlightRects(result, range.start, range.end, fontPx).forEach { (topLeft, rectSize) ->
                    drawRoundRect(color, topLeft, rectSize, radius)
                }
            }
        },
    )
}

/** What a link chip says: the page's title with its icon, or the linked post's author and text. */
private fun AnnotatedString.Builder.chipLabel(
    link: PostInline.Link,
    context: TextContext,
    media: PostMedia?,
    icon: (@Composable () -> Unit) -> Unit,
) {
    when (val target = link.target) {
        is LinkTarget.Post -> {
            val linked = (media?.linkedPost(target.postId) as? LinkedPost.Found)?.post
            if (linked == null) {
                icon { ChipIcon(LucideR.drawable.lucide_ic_link_2) }
                append(shorten(link.text))
            } else {
                icon { UserAvatar(linked.author.avatarUrl, Modifier.size(16.dp)) }
                val name = linked.author.displayName.ifBlank { "@${linked.author.handle}" }
                withStyle(context.nameSpans(linked.author.paint?.definition, name)) { append(name) }
                append(" / ")
                append(shorten(context.summary(linked)))
            }
        }
        LinkTarget.Owned, is LinkTarget.Event -> {
            icon { ChipIcon(LucideR.drawable.lucide_ic_link_2) }
            append(shorten(link.text))
        }
        LinkTarget.External -> {
            val about = context.details?.about(link.href)
            val iconUrl = about?.iconKey?.let { media?.linkPreviewIcon(context.postId, it) }
            icon { SiteIcon(iconUrl) }
            append(shorten(about?.title ?: link.text))
        }
    }
}

/** A post's text as one line, or what it carries when it has none. */
@Composable
internal fun rememberPostSummary(): (cc.ysocial.shared.contract.Post) -> String {
    val image = stringResource(R.string.post_summary_image)
    val fallback = stringResource(R.string.post_summary_post)
    val songBy = stringResource(R.string.post_song_by)
    return remember(image, fallback, songBy) {
        { post ->
            post.content.trim().replace(Regex("\\s+"), " ").ifEmpty {
                post.poll?.title ?: post.gif?.title ?: post.song?.let { songBy.format(it.title, it.artist) }
                    ?: if (post.imageIds.isNotEmpty()) image else fallback
            }
        }
    }
}

private fun shorten(text: String) = if (text.length > CHIP_MAX) text.take(CHIP_MAX - 1).trimEnd() + "…" else text

@Composable
private fun ChipIcon(icon: Int) {
    Icon(painterResource(icon), contentDescription = null, tint = ExtraColors.current.linkChip, modifier = Modifier.size(12.dp))
}

/** A site's icon, or a globe while there's none. */
@Composable
internal fun SiteIcon(url: String?, modifier: Modifier = Modifier.size(14.dp)) {
    var failed by remember(url) { mutableStateOf(false) }
    if (url != null && !failed) {
        AsyncImage(
            model = url,
            contentDescription = null,
            onError = { failed = true },
            modifier = modifier.clip(RoundedCornerShape(2.dp)),
        )
    } else {
        Icon(
            painterResource(LucideR.drawable.lucide_ic_globe),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
    }
}

/** The boxes, one per line, behind characters [start] until [end], sized to the font rather than the line. */
private fun highlightRects(layout: TextLayoutResult, start: Int, end: Int, fontPx: Float): List<Pair<Offset, Size>> {
    if (start >= end) return emptyList()
    val firstLine = layout.getLineForOffset(start)
    val lastLine = layout.getLineForOffset(end - 1)
    return (firstLine..lastLine).mapNotNull { line ->
        val from = maxOf(start, layout.getLineStart(line))
        val to = minOf(end, layout.getLineEnd(line, visibleEnd = true))
        if (from >= to) return@mapNotNull null
        val left = layout.getHorizontalPosition(from, usePrimaryDirection = true)
        val right = layout.getHorizontalPosition(to, usePrimaryDirection = true)
        val baseline = layout.getLineBaseline(line)
        val top = baseline - fontPx * 1.02f
        val bottom = baseline + fontPx * 0.3f
        Offset(minOf(left, right) - 2f, top) to Size(kotlin.math.abs(right - left) + 4f, bottom - top)
    }
}

/**
 * [content] cut off after [MAX_LINES] lines of [lineHeight], fading out, with "Read more" to show
 * the rest. Shorter content shows whole.
 */
@Composable
private fun Collapsible(enabled: Boolean, lineHeight: TextUnit, content: @Composable () -> Unit) {
    if (!enabled || !lineHeight.isSp) {
        content()
        return
    }
    val limit = with(LocalDensity.current) { (lineHeight * MAX_LINES).toPx() }.toInt()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val track = LocalTrackPost.current
    var overflows by remember { mutableStateOf(false) }
    val fadePx = with(LocalDensity.current) { lineHeight.toPx() }
    Column {
        Layout(
            content = content,
            modifier = Modifier
                .animateContentSize()
                .clipToBounds()
                .then(
                    if (overflows && !expanded) {
                        Modifier
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fadePx, endY = size.height),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                    } else {
                        Modifier
                    },
                ),
        ) { measurables, constraints ->
            val placeable = measurables.single().measure(constraints.copy(maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
            overflows = placeable.height > limit + 1
            val height = if (overflows && !expanded) limit else placeable.height
            layout(placeable.width, height) { placeable.place(0, 0) }
        }
        if (overflows) {
            Text(
                stringResource(if (expanded) R.string.post_read_less else R.string.post_read_more),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = ExtraColors.current.mention,
                modifier = Modifier.padding(top = 4.dp).clickable {
                    if (!expanded) track(FeedEventType.Expand, null, null)
                    expanded = !expanded
                },
            )
        }
    }
}

/** The card under the text: a linked post or website, with a placeholder while it loads. */
@Composable
private fun LinkEmbed(postId: String, link: PostInline.Link, details: LinkDetails?, sitesLoading: Boolean) {
    val media = LocalPostMedia.current ?: return
    when (val target = link.target) {
        is LinkTarget.Post -> when (val linked = media.linkedPost(target.postId)) {
            null -> EmbedSkeleton(website = false)
            else -> PostEmbedCard(link.href, (linked as? LinkedPost.Found)?.post)
        }
        LinkTarget.External -> when {
            sitesLoading -> EmbedSkeleton(website = true)
            else -> details?.card(link.href)?.let { WebsiteCard(postId, it) }
        }
        else -> Unit
    }
}

internal val EmbedMaxWidth: Dp = 400.dp
private const val MAX_LINES = 6
private const val CHIP_MAX = 60
private const val HIGHLIGHT = "highlight"
private const val MENTION = "mention"
private const val CHIP = "chip"
private const val CHIP_LOADING = "chipLoading"
private const val CODE = "code"
private const val SPOILER = "spoiler"
private const val SPOILER_SHOWN = "spoilerShown"
