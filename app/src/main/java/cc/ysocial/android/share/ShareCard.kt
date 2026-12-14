package cc.ysocial.android.share

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalPostMedia
import cc.ysocial.android.post.Post
import cc.ysocial.shared.contract.PostPoll
import cc.ysocial.shared.contract.PostSong
import cc.ysocial.shared.contract.PostVoice
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/*
 * A post as an image, like the web's share-card.css. The card is always laid out at its real size
 * in pixels ([ShareFormat]) and scaled down to show it, so what's saved is what was seen.
 *
 * Inside it, 1.dp and 1.sp are a hundredth of the card's width (the web's `cqw`), whatever the
 * phone's screen and font size.
 */

@OptIn(ExperimentalTextApi::class)
private fun variable(font: Int, weight: Int, style: FontStyle = FontStyle.Normal) =
    Font(font, FontWeight(weight), style, variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

private val TextFont = FontFamily(listOf(400, 500, 550, 600, 650, 700, 750).map { variable(R.font.inter, it) })
private val DisplayFont = FontFamily(
    listOf(700, 800, 900).map { variable(R.font.source_sans_3, it) } + variable(R.font.source_sans_3_italic, 450, FontStyle.Italic),
)

private fun text(size: Float, weight: Int = 400, leading: Float = 1.3f, font: FontFamily = TextFont, tracking: Float = 0f) = TextStyle(
    fontFamily = font,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = leading.em,
    letterSpacing = if (tracking == 0f) TextUnit.Unspecified else tracking.em,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** What the post carries decides how much room its text gets. */
internal enum class ShareKind { Text, Media, Song, Poll, Voice, Quote, Live }

internal fun shareKind(post: Post): ShareKind = with(post.attachments) {
    when {
        images.isNotEmpty() || gif != null -> ShareKind.Media
        song != null -> ShareKind.Song
        poll != null -> ShareKind.Poll
        voice != null -> ShareKind.Voice
        quote?.post != null -> ShareKind.Quote
        voiceChat != null -> ShareKind.Live
        else -> ShareKind.Text
    }
}

/** Whether a card of this style and format has a line with the date, likes and replies. */
internal fun hasMeta(post: Post, style: ShareStyle, format: ShareFormat): Boolean =
    style != ShareStyle.Poster && !(format == ShareFormat.Square && shareKind(post) != ShareKind.Text)

/** One way to lay out the post; from roomy to tight until it fits. */
private data class Fit(
    val size: ShareTextSize,
    /** Leaves out the date and counts, and tightens what's attached. */
    val compact: Boolean,
    val lines: Int,
    /** The images' height; null for the full one. */
    val media: Float? = null,
)

private class CardScope(
    val post: Post,
    val style: ShareStyle,
    val palette: SharePalette,
    val format: ShareFormat,
    val stats: Boolean,
    val likes: Int,
    val replies: Int,
) {
    val kind = shareKind(post)
    val square = format == ShareFormat.Square
    val pad = if (square) 7f else 8f
    val gap = if (style == ShareStyle.Sticker) 5f else if (square) 3f else 4f
    val cardPad = when (style) {
        ShareStyle.Card, ShareStyle.Aurora, ShareStyle.Echo -> 6f
        ShareStyle.Sticker -> 5.6f
        else -> 0f
    }
    val name = post.author.displayName.trim().ifEmpty { post.author.handle }
    val maxLines = when {
        kind == ShareKind.Text -> when (format) {
            ShareFormat.Story -> 12
            ShareFormat.Portrait -> 9
            ShareFormat.Square -> 7
        }
        square -> 3
        format == ShareFormat.Portrait -> 4
        else -> 12
    }

    /** How high the images are when there's room. */
    val mediaHeight: Float
        get() {
            val width = 100 - 2 * pad - 2 * if (style == ShareStyle.Bubble) 6f else cardPad
            val images = post.attachments.images
            return when (images.size.coerceAtMost(4)) {
                0 -> minOf(width, if (square) 46f else 62f)
                1 -> minOf(width / (images[0].aspectRatio ?: (4f / 3f)), if (square) 46f else 62f)
                2 -> if (square) 46f else 50f
                3 -> if (square) 46f else 52f
                else -> if (square) 46f else 60f
            }
        }

    /** From the size the text's length asks for: first leaves things out, then goes down a size, then drops lines. */
    fun fits(): List<Fit> {
        val first = shareTextSize(post.text.length, kind != ShareKind.Text)
        val smaller = ShareTextSize.entries.drop(first.ordinal)
        return listOf(Fit(first, false, maxLines)) +
            smaller.map { Fit(it, true, maxLines) } +
            (maxLines - 1 downTo 2).map { Fit(ShareTextSize.S, true, it) }
    }
}

/**
 * The card of [post], [format] big and scaled to the width it's given. [onCompact] tells whether
 * the likes and replies had to make room for the post.
 */
@Composable
internal fun ShareCard(
    post: Post,
    style: ShareStyle,
    palette: SharePalette,
    format: ShareFormat,
    stats: Boolean,
    likes: Int,
    replies: Int,
    modifier: Modifier = Modifier,
    onCompact: (Boolean) -> Unit = {},
) {
    val scope = remember(post, style, palette, format, stats, likes, replies) { CardScope(post, style, palette, format, stats, likes, replies) }
    CompositionLocalProvider(LocalDensity provides Density(format.width / 100f, 1f)) {
        Box(
            Modifier
                .clearAndSetSemantics {}
                .layout { measurable, constraints ->
                    val width = constraints.maxWidth
                    val scale = width.toFloat() / format.width
                    val placeable = measurable.measure(Constraints.fixed(format.width, format.height))
                    layout(width, (format.height * scale).roundToInt()) {
                        placeable.placeWithLayer(0, 0) {
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                            scaleX = scale
                            scaleY = scale
                        }
                    }
                }
                // The caller records the card here, at its real size.
                .then(modifier)
                .clipToBounds()
                .background(palette.bg)
                .drawBehind(palette.backdrop),
        ) {
            with(scope) {
                Pattern()
                Frame(onCompact)
            }
        }
    }
}

/** Head, post and foot: the post in the middle of what the others leave, made to fit there. */
@Composable
private fun CardScope.Frame(onCompact: (Boolean) -> Unit) {
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val pad = this@Frame.pad.dp.roundToPx()
        val gap = this@Frame.gap.dp.roundToPx()
        val width = constraints.maxWidth - 2 * pad
        val line = Constraints.fixedWidth(width)
        val head = subcompose("head") { Head() }.map { it.measure(line) }
        val foot = subcompose("foot") { Foot() }.map { it.measure(line) }
        val headHeight = head.sumOf { it.height }.let { if (it > 0) it + gap else 0 }
        val footHeight = foot.sumOf { it.height } + gap
        val room = constraints.maxHeight - 2 * pad - headHeight - footHeight

        fun measure(fit: Fit) = subcompose(fit) { PostContent(fit) }.first().measure(line)
        lateinit var chosen: Fit
        lateinit var placed: Placeable
        for (fit in fits()) {
            chosen = fit
            placed = measure(fit)
            if (placed.height <= room) break
            // Images give way before the text does.
            val over = (placed.height - room) / density
            if (kind == ShareKind.Media && mediaHeight - over >= MIN_MEDIA) {
                placed = measure(fit.copy(media = mediaHeight - over - 0.1f))
                break
            }
        }
        if (stats) onCompact(chosen.compact)
        layout(constraints.maxWidth, constraints.maxHeight) {
            head.forEach { it.place(pad, pad) }
            placed.place(pad, pad + headHeight + (room - placed.height).coerceAtLeast(0) / 2)
            foot.forEach { it.place(pad, constraints.maxHeight - pad - it.height) }
        }
    }
}

private const val MIN_MEDIA = 16f

@Composable
private fun CardScope.Head() {
    when (style) {
        ShareStyle.Sticker -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { HatSticker(if (square) 18f else 28f) }
        ShareStyle.Bubble -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Spacer(Modifier.size(7.dp, (7 * HAT_HEIGHT / HAT_WIDTH).dp).drawBehind { drawHat(palette.mark, size.width) })
            Text(stringResource(R.string.share_image_from), style = text(3.4f, 550), color = palette.muted)
        }
        else -> Unit
    }
}

@Composable
private fun CardScope.Foot() {
    val address = "ysocial.cc/@${post.author.handle}"
    when (style) {
        ShareStyle.Sticker -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Wordmark(if (square) 6.5f else 9f, Color.White, Modifier.graphicsLayer { rotationZ = 3f })
        }
        ShareStyle.Card, ShareStyle.Aurora, ShareStyle.Echo -> Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.4.dp),
        ) {
            Wordmark(6f, palette.mark)
            OneLine(address, text(3.1f, 500), palette.muted)
        }
        else -> Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.Start),
        ) {
            if (style != ShareStyle.Bubble) {
                Wordmark(6f, palette.mark)
                Spacer(Modifier.weight(1f))
            }
            OneLine(address, text(3.1f, 500), if (style == ShareStyle.Poster) palette.fg.copy(alpha = 0.7f) else palette.muted)
        }
    }
}

@Composable
private fun Wordmark(height: Float, color: Color, modifier: Modifier = Modifier) {
    Image(
        painterResource(R.drawable.wordmark),
        null,
        modifier.height(height.dp).aspectRatio(427f / 161f),
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(color),
    )
}

@Composable
private fun OneLine(value: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Text(value, modifier, color = color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The author, the text and what's attached, in the order and on the card of the style. */
@Composable
private fun CardScope.PostContent(fit: Fit) {
    val meta: @Composable (Modifier) -> Unit = { if (stats && !fit.compact && hasMeta(post, style, format)) Meta(it) }
    val body: @Composable () -> Unit = {
        if (post.text.isNotBlank()) PostText(fit)
        Attachment(fit)
    }
    when (style) {
        ShareStyle.Clean -> Column(verticalArrangement = Arrangement.spacedBy(3.6.dp)) {
            body()
            Author()
            meta(Modifier)
        }
        ShareStyle.Poster -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Author()
            body()
        }
        ShareStyle.Quote -> Box {
            // The font's own line is 1.42 times its size, so it's set that much higher than on the web.
            QuoteMark(Modifier.offset((-2).dp, (-20.2).dp))
            Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(3.6.dp)) {
                body()
                Author()
                meta(Modifier)
            }
        }
        ShareStyle.Bubble -> Column(verticalArrangement = Arrangement.spacedBy(2.4.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(palette.card, RoundedCornerShape(6.dp, 6.dp, 6.dp, 1.6.dp))
                    .padding(horizontal = 6.dp, vertical = 5.4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) { body() }
            Author(Modifier.padding(start = 1.dp))
            meta(Modifier.padding(start = 1.dp))
        }
        ShareStyle.Card, ShareStyle.Aurora, ShareStyle.Sticker, ShareStyle.Echo -> PostCard {
            Author()
            body()
            meta(Modifier)
        }
    }
}

/** A rounded card with a shadow around it; nothing of the shadow shows through a see-through card. */
@Composable
private fun CardScope.PostCard(content: @Composable () -> Unit) {
    val sticker = style == ShareStyle.Sticker
    val shape = RoundedCornerShape(CARD_RADIUS.dp)
    // Stickers have a white rim, which the shadow falls from.
    val rim = if (sticker) 1.8.dp else 0.dp
    val shadow = if (sticker) Shadow(5.2.dp, palette.shadow, offset = DpOffset(0.dp, 2.6.dp))
    else Shadow(8.6.dp, palette.shadow, offset = DpOffset(0.dp, 3.dp))
    Box(Modifier.graphicsLayer { if (sticker) rotationZ = -2.2f }) {
        Spacer(Modifier.matchParentSize().outside(shape).dropShadow(shape, shadow))
        if (sticker) {
            Spacer(
                Modifier.matchParentSize().drawBehind {
                    val edge = rim.toPx()
                    drawRoundRect(
                        Color.White,
                        topLeft = Offset(-edge, -edge),
                        size = Size(size.width + 2 * edge, size.height + 2 * edge),
                        cornerRadius = CornerRadius(CARD_RADIUS.dp.toPx() + edge),
                    )
                },
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(palette.card, shape)
                .then(if (palette.edge.alpha > 0f) Modifier.border(0.25.dp, palette.edge, shape) else Modifier)
                .padding(cardPad.dp),
            verticalArrangement = Arrangement.spacedBy(3.6.dp),
        ) { content() }
    }
}

private const val CARD_RADIUS = 4.48f
private const val RADIUS = 3.2f

/** Draws only what's outside [shape]. */
private fun Modifier.outside(shape: Shape): Modifier = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    onDrawWithContent { clipPath(path, ClipOp.Difference) { this@onDrawWithContent.drawContent() } }
}

@Composable
private fun CardScope.Author(modifier: Modifier = Modifier) {
    val onCard = style != ShareStyle.Bubble
    val muted = when {
        style == ShareStyle.Poster -> palette.fg.copy(alpha = 0.7f)
        onCard -> palette.cardMuted
        else -> palette.muted
    }
    val fg = if (onCard) palette.cardFg else palette.fg
    val handle = "@" + post.author.handle
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.8.dp)) {
        if (style == ShareStyle.Quote) {
            Spacer(Modifier.size(2.6.dp, 0.45.dp).background(fg, RoundedCornerShape(0.2.dp)))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                OneLine(name, text(4f, 650, 1.15f, tracking = -0.01f), fg, Modifier.weight(1f, fill = false).alignByBaseline())
                OneLine(handle, text(3.4f, leading = 1.15f), muted, Modifier.alignByBaseline())
            }
        } else {
            Avatar(name, LocalPostMedia.current?.resolve(post.author.avatarUrl), if (style == ShareStyle.Bubble) 8f else 10f)
            Column {
                OneLine(name, text(4f, 650, 1.15f, tracking = -0.01f), fg)
                OneLine(handle, text(3.4f, leading = 1.15f), muted)
            }
        }
    }
}

/** The picture at [url], over the name's first letter. */
@Composable
private fun CardScope.Avatar(name: String, url: String?, size: Float) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(palette.accent), contentAlignment = Alignment.Center) {
        Text(name.take(if (name.firstOrNull()?.isHighSurrogate() == true) 2 else 1), style = text(2.6f, 700), color = palette.onAccent)
        if (url != null) Picture(url, Modifier.fillMaxSize())
    }
}

/** An image that can also be drawn into a file: not kept in graphics memory. */
@Composable
private fun Picture(url: String, modifier: Modifier) {
    val context = LocalContext.current
    val request = remember(url) { ImageRequest.Builder(context).data(url).allowHardware(false).build() }
    AsyncImage(request, null, modifier, contentScale = ContentScale.Crop)
}

private val tag = Regex("[#@]\\w+")

@Composable
private fun CardScope.PostText(fit: Fit) {
    val size = if (square) fit.size.squareSize else fit.size.size
    val style = when (style) {
        ShareStyle.Poster -> text(size * 1.45f, 800, 0.98f, DisplayFont, -0.025f).copy(lineBreak = LineBreak.Heading)
        ShareStyle.Quote -> text(size * 1.12f, 450, 1.18f, DisplayFont, -0.01f).copy(fontStyle = FontStyle.Italic)
        ShareStyle.Clean -> text(size, 500, 1.28f, tracking = -0.01f)
        ShareStyle.Aurora -> text(size * 0.9f, 500, 1.28f, tracking = -0.01f)
        ShareStyle.Echo -> text(size * 0.88f, 500, 1.28f, tracking = -0.01f)
        ShareStyle.Card, ShareStyle.Sticker, ShareStyle.Bubble -> text(size * 0.86f, 500, 1.28f, tracking = -0.01f)
    }
    val content = remember(post.text, palette) {
        buildAnnotatedString {
            val text = post.text.trim()
            var at = 0
            for (match in tag.findAll(text)) {
                append(text, at, match.range.first)
                withStyle(SpanStyle(color = palette.link)) { append(match.value) }
                at = match.range.last + 1
            }
            append(text, at, text.length)
        }
    }
    FadingText(content, style, palette.cardFg, fit.lines)
}

/** At most [lines] lines; when there's more, the last one fades out. */
@Composable
private fun FadingText(value: androidx.compose.ui.text.AnnotatedString, style: TextStyle, color: Color, lines: Int) {
    var result by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        value,
        style = style,
        color = color,
        maxLines = lines,
        overflow = TextOverflow.Clip,
        onTextLayout = { result = it },
        modifier = Modifier
            .graphicsLayer { compositingStrategy = if (result?.hasVisualOverflow == true) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
            .drawWithContent {
                drawContent()
                val layout = result?.takeIf { it.hasVisualOverflow } ?: return@drawWithContent
                val top = layout.getLineTop(layout.lineCount - 1)
                drawRect(
                    Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = top, endY = size.height),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, size.height - top),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardScope.Meta(modifier: Modifier) {
    val onCard = style != ShareStyle.Bubble
    val muted = if (onCard) palette.cardMuted else palette.muted
    val strong = SpanStyle(fontWeight = FontWeight(650), color = if (onCard) palette.cardFg else palette.fg)
    val date = remember(post.createdAt) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(post.createdAt)) }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(date, style = text(3.2f), color = muted)
        listOf(likes to R.string.share_image_likes, replies to R.string.share_image_replies).forEach { (count, label) ->
            val word = stringResource(label)
            Text(
                buildAnnotatedString {
                    withStyle(strong) { append(shareCount(count)) }
                    append(" $word")
                },
                style = text(3.2f),
                color = muted,
            )
        }
    }
}

@Composable
private fun CardScope.Attachment(fit: Fit) {
    val attachments = post.attachments
    when (kind) {
        ShareKind.Text -> Unit
        ShareKind.Media -> Media(fit.media ?: mediaHeight)
        ShareKind.Song -> attachments.song?.let { Song(it, tight = square || fit.compact) }
        ShareKind.Poll -> attachments.poll?.let { Poll(it, fit.compact) }
        ShareKind.Voice -> attachments.voice?.let { Voice(it) }
        ShareKind.Quote -> attachments.quote?.post?.let { quoted ->
            Column(
                Modifier.fillMaxWidth().background(palette.surface, RoundedCornerShape(RADIUS.dp)).padding(3.4.dp),
                verticalArrangement = Arrangement.spacedBy(1.6.dp),
            ) {
                val who = quoted.author.displayName.ifBlank { quoted.author.handle }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (style != ShareStyle.Quote) Avatar(who, LocalPostMedia.current?.resolve(quoted.author.avatarUrl), 6.4f)
                    Column {
                        OneLine(who, text(3.2f, 650, 1.15f, tracking = -0.01f), palette.cardFg)
                        OneLine("@" + quoted.author.handle, text(3f, leading = 1.15f), palette.cardMuted)
                    }
                }
                if (quoted.content.isNotBlank()) {
                    FadingText(androidx.compose.ui.text.AnnotatedString(quoted.content), text(3.8f, leading = 1.35f), palette.cardFg, 4)
                }
            }
        }
        ShareKind.Live -> attachments.voiceChat?.let { chat ->
            val pad = if (square) 3.4f else 4.4f
            Column(
                Modifier.fillMaxWidth().background(palette.surface, RoundedCornerShape((RADIUS * 1.2f).dp)).padding(pad.dp),
                verticalArrangement = Arrangement.spacedBy((if (square) 1.6f else 2.4f).dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.6.dp)) {
                    Spacer(Modifier.size(1.8.dp).background(Color(0xFFEF4444), CircleShape))
                    Text(stringResource(if (chat.isLive) R.string.share_image_live else R.string.voice_chat), style = text(3.2f, 650), color = palette.cardFg)
                }
                Text(
                    pluralStringResource(R.plurals.share_image_people, chat.participantCount, chat.participantCount),
                    style = text(3.2f),
                    color = palette.cardMuted,
                    modifier = Modifier.padding(start = 3.4.dp),
                )
            }
        }
    }
}

/** Up to four images side by side, or a GIF's first frame with its badge. */
@Composable
private fun CardScope.Media(height: Float) {
    val media = LocalPostMedia.current ?: return
    val gif = post.attachments.gif.takeIf { post.attachments.images.isEmpty() }
    val urls = if (gif != null) listOfNotNull(media.gif(gif.url)) else post.attachments.images.take(4).map { media.image(it.id) }
    val gap = Arrangement.spacedBy(1.2.dp)
    Box(Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(RADIUS.dp))) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = gap) {
            when (urls.size) {
                0 -> Unit
                1, 2 -> urls.forEach { Picture(it, Modifier.weight(1f).fillMaxHeight()) }
                3 -> {
                    Picture(urls[0], Modifier.weight(2f).fillMaxHeight())
                    Column(Modifier.weight(1f), verticalArrangement = gap) { urls.drop(1).forEach { Picture(it, Modifier.weight(1f).fillMaxWidth()) } }
                }
                else -> listOf(0, 1).forEach { column ->
                    Column(Modifier.weight(1f), verticalArrangement = gap) {
                        listOf(column, column + 2).forEach { Picture(urls[it], Modifier.weight(1f).fillMaxWidth()) }
                    }
                }
            }
        }
        if (gif != null) {
            Text(
                "GIF",
                style = text(2.8f, 700, 1f),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(2.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(1.2.dp))
                    .padding(horizontal = 1.6.dp, vertical = 0.6.dp),
            )
        }
    }
}

/** The cover with its record sticking out, and the player's bar; next to each other when [tight]. */
@Composable
private fun CardScope.Song(song: PostSong, tight: Boolean) {
    val cover = LocalPostMedia.current?.songCover(song.coverMd5, 500)
    val disc: @Composable (Float) -> Unit = { size ->
        Box(Modifier.size(size.dp)) {
            Spacer(Modifier.offset((size * 0.34f).dp, (size * 0.03f).dp).size((size * 0.94f).dp).drawBehind { drawRecord(palette.accent) })
            Box(
                Modifier
                    .fillMaxSize()
                    .dropShadow(RoundedCornerShape((RADIUS * 0.6f).dp), Shadow(4.dp, Color.Black.copy(alpha = 0.3f), offset = DpOffset(0.dp, 1.5.dp)))
                    .clip(RoundedCornerShape((RADIUS * 0.6f).dp))
                    .background(Color(0xFF222222)),
            ) { if (cover != null) Picture(cover, Modifier.fillMaxSize()) }
        }
    }
    val track: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(0.6.dp)) {
            Text(song.title, style = text(6f, 700, 1.05f, DisplayFont, -0.01f), color = palette.cardFg, maxLines = 2, overflow = TextOverflow.Ellipsis)
            OneLine(song.artist, text(3.8f), palette.cardMuted)
        }
    }
    val progress: @Composable () -> Unit = {
        val time = text(2.8f).copy(fontFeatureSettings = "tnum")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(shareDuration(song.duration * SONG_PROGRESS), style = time, color = palette.cardMuted)
            Bar(SONG_PROGRESS.toFloat(), palette.cardFg, 1f, Modifier.weight(1f))
            Text(shareDuration(song.duration.toDouble()), style = time, color = palette.cardMuted)
        }
    }
    if (tight) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            disc(30f)
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom)) {
                track()
                progress()
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(3.4.dp)) {
            disc(46f)
            track()
            progress()
        }
    }
}

private const val SONG_PROGRESS = 0.35

private fun DrawScope.drawRecord(label: Color) {
    val radius = size.minDimension / 2
    drawCircle(Color(0xFF111111), radius)
    var groove = radius * 0.24f
    while (groove < radius * 0.97f) {
        drawCircle(Color(0xFF232323), groove, style = Stroke(radius * 0.012f))
        groove += radius * 0.031f
    }
    drawCircle(Color(0xFF111111), radius * 0.16f)
    drawCircle(label, radius * 0.127f)
}

@Composable
private fun CardScope.Bar(share: Float, color: Color, height: Float, modifier: Modifier = Modifier) {
    val rest = palette.surface
    Spacer(
        modifier.height(height.dp).clip(CircleShape).drawBehind {
            drawRect(rest)
            drawRect(color, size = Size(size.width * share, size.height))
        },
    )
}

@Composable
private fun CardScope.Poll(poll: PostPoll, compact: Boolean) {
    val top = poll.options.maxOfOrNull { it.votes } ?: 0
    val gap = if (compact) 1.2f else if (square) 1.6f else 2.4f
    Column(verticalArrangement = Arrangement.spacedBy(gap.dp)) {
        poll.options.forEach { option ->
            val share = (poll.share(option) * 100).roundToInt()
            val first = option.votes == top
            val label = text(if (square) 3.3f else 3.7f, if (first) 750 else 550)
            Column(verticalArrangement = Arrangement.spacedBy((if (square) 0.8f else 1.2f).dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(option.label, Modifier.weight(1f), style = label, color = palette.cardFg)
                    Text("$share%", style = label.copy(fontFeatureSettings = "tnum"), color = palette.cardFg)
                }
                Bar(share / 100f, if (first) palette.accent else palette.cardFg.copy(alpha = 0.4f), 1.4f, Modifier.fillMaxWidth())
            }
        }
        if (!compact) {
            Text(pluralStringResource(R.plurals.share_image_votes, poll.totalVotes, poll.totalVotes), style = text(3f), color = palette.cardMuted)
        }
    }
}

@Composable
private fun CardScope.Voice(voice: PostVoice) {
    Row(
        Modifier.fillMaxWidth().background(palette.surface, RoundedCornerShape((RADIUS * 1.2f).dp)).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Spacer(
            Modifier.size(12.dp).drawBehind {
                drawCircle(palette.accent)
                val side = size.width * 0.38f
                val left = (size.width - side) / 2 + size.width * 0.05f
                val high = (size.height - side) / 2
                val play = Path().apply {
                    moveTo(left, high)
                    lineTo(left + side, high + side / 2)
                    lineTo(left, high + side)
                    close()
                }
                drawPath(play, palette.onAccent)
            },
        )
        val wave = remember(voice) { shareWave(voice.waveform.orEmpty()) }
        Spacer(
            Modifier.weight(1f).height(10.dp).drawBehind {
                val gap = 0.7.dp.toPx()
                val wide = (size.width - gap * (wave.size - 1)) / wave.size
                wave.forEachIndexed { index, level ->
                    val high = size.height * level / 100
                    drawRoundRect(
                        palette.cardFg.copy(alpha = palette.cardFg.alpha * if (index < 14) 0.85f else 0.3f),
                        topLeft = Offset(index * (wide + gap), (size.height - high) / 2),
                        size = Size(wide, high),
                        cornerRadius = CornerRadius(wide / 2),
                    )
                }
            },
        )
        Text(shareDuration(voice.durationMs / 1000.0), style = text(3.2f, 600).copy(fontFeatureSettings = "tnum"), color = palette.cardMuted)
    }
}

/** The big opening quote mark behind the start of the text. */
@Composable
private fun CardScope.QuoteMark(modifier: Modifier) {
    Box(modifier.layout { measurable, _ ->
        // Doesn't add to the post's height.
        val mark = measurable.measure(Constraints())
        layout(0, 0) { mark.place(0, 0) }
    }) { Text("“", style = text(48f, 800, 1f, DisplayFont), color = palette.accent) }
}

/** What's behind the frame: a big hat, many small ones, or the author's name in outlines. */
@Composable
private fun CardScope.Pattern() {
    when (style) {
        ShareStyle.Poster -> Spacer(
            Modifier.fillMaxSize().drawBehind {
                val wide = 64.dp.toPx()
                val high = wide * HAT_HEIGHT / HAT_WIDTH
                val at = Offset(size.width + 10.dp.toPx() - wide, size.height - 14.dp.toPx() - high)
                withTransform({
                    translate(at.x, at.y)
                    rotate(-12f, Offset(wide / 2, high / 2))
                }) { drawHat(palette.fg.copy(alpha = 0.12f), wide) }
            },
        )
        ShareStyle.Sticker -> Spacer(
            Modifier.fillMaxSize().drawBehind {
                val wide = 13.dp.toPx()
                val high = wide * HAT_HEIGHT / HAT_WIDTH
                rotate(-16f) {
                    var y = -0.3f * size.height
                    while (y < 1.3f * size.height) {
                        var x = -0.3f * size.width
                        while (x < 1.3f * size.width) {
                            withTransform({ translate(x, y) }) { drawHat(palette.pattern, wide) }
                            x += wide
                        }
                        y += high * 1.01f
                    }
                }
            },
        )
        ShareStyle.Echo -> EchoName()
        else -> Unit
    }
}

@Composable
private fun CardScope.EchoName() {
    val measurer = rememberTextMeasurer()
    val style = text(22f, 900, 0.92f, DisplayFont, -0.03f)
    val line = remember(name, measurer) { measurer.measure(echoLine(name), style, softWrap = false, maxLines = 1) }
    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val stroke = Stroke(0.35.dp.toPx(), join = StrokeJoin.Round)
            val high = 22.dp.toPx() * 0.92f
            val top = (size.height - 7 * high) / 2
            val second = 30.dp.toPx()
            rotate(-10f) {
                repeat(7) { index ->
                    val even = index % 2 == 1
                    val at = Offset(-0.4f * size.width - if (even) second else 0f, top + index * high)
                    if (even && palette.patternFill.alpha > 0f) drawText(line, palette.patternFill, at, drawStyle = Fill)
                    drawText(line, palette.pattern, at, drawStyle = stroke)
                }
            }
        },
    )
}

private const val HAT_WIDTH = 108.63f
private const val HAT_HEIGHT = 66.45f

/** ysocial's hat, at (116, 8) in its file. */
private const val HAT =
    "M159.991 16.7194C163.28 14.5433 165.276 7.54759 173.147 8.02311C184.614 8.36945 193.23 20.5303 198.432 35.8014C213.01 34.2276 " +
        "223.125 35.6151 224.515 40.8024C226.453 48.0399 203.667 59.3192 173.568 67.3815C143.469 75.4475 118.097 77.0721 116.155 69.8346" +
        "V69.8385C114.764 64.6513 122.832 58.3927 136.241 52.4674C133.11 36.6397 134.492 21.7983 144.251 15.7643C150.829 11.4161 156.057 " +
        "16.4816 159.991 16.7194Z"

/** The gap between the hat's crown and brim. */
private const val HAT_BAND =
    "M197.806 35.0339C189.146 41.2338 147.003 52.5245 136.401 51.487L137.738 58.8835L138.518 59.0299C146.703 60.438 158.671 58.4469 " +
        "170.334 55.32C182.372 52.0924 194.087 47.6616 200.344 42.1071L197.806 35.0339Z"

private val hatOutline: Path by lazy { PathParser().parsePathString(HAT).toPath().apply { translate(Offset(-116f, -8f)) } }
private val hat: Path by lazy {
    val band = PathParser().parsePathString(HAT_BAND).toPath().apply { translate(Offset(-116f, -8f)) }
    Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, hatOutline, band)
}

private fun DrawScope.drawHat(color: Color, width: Float) {
    val scale = width / HAT_WIDTH
    withTransform({ scale(scale, scale, Offset.Zero) }) { drawPath(hat, color) }
}

/** The hat as a thick white sticker, [width] wide. */
@Composable
private fun CardScope.HatSticker(width: Float) {
    Spacer(
        Modifier
            .size(width.dp, (width * 73.45f / 115.63f).dp)
            .graphicsLayer { rotationZ = 10f }
            .drawBehind {
                val unit = size.width / 115.63f
                val step = 0.3.dp.toPx() / unit
                val rim = Stroke(7f, join = StrokeJoin.Round)
                withTransform({
                    scale(unit, unit, Offset.Zero)
                    translate(3.5f, 3.5f)
                }) {
                    drawIntoCanvas { canvas ->
                        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.Black.copy(alpha = 0.25f).toArgb()
                            style = android.graphics.Paint.Style.FILL_AND_STROKE
                            strokeWidth = 7f
                            maskFilter = BlurMaskFilter(1.8.dp.toPx() / unit, BlurMaskFilter.Blur.NORMAL)
                        }
                        canvas.nativeCanvas.save()
                        canvas.nativeCanvas.translate(0f, 1.6.dp.toPx() / unit + 5 * step)
                        canvas.nativeCanvas.drawPath(hatOutline.asAndroidPath(), paint)
                        canvas.nativeCanvas.restore()
                    }
                    for (layer in 5 downTo 0) {
                        val color = when (layer) {
                            5 -> Color(0xFFC9C9C4)
                            0 -> Color.White
                            else -> Color(0xFFE6E6E3)
                        }
                        withTransform({ translate(0f, layer * step) }) {
                            drawPath(hatOutline, color)
                            drawPath(hatOutline, color, style = rim)
                        }
                    }
                    drawPath(hat, palette.mark)
                }
            },
    )
}
