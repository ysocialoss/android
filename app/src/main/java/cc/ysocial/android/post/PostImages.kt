package cc.ysocial.android.post

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cc.ysocial.android.R
import cc.ysocial.shared.contract.PostGif
import cc.ysocial.shared.contract.PostImage
import cc.ysocial.shared.media.Blurhash
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import cc.ysocial.android.feed.LocalTrackPost
import cc.ysocial.shared.api.FeedEventType

internal val AttachmentShape = RoundedCornerShape(12.dp)
private val ImageShape = RoundedCornerShape(12.dp)
private val MaxImageHeight = 384.dp
internal val CompactImageHeight = 160.dp

/**
 * A post's images, each at its own shape and no taller than [maxHeight]; two to a row when there
 * are several. The blurhash shows until the image fades in. Tapping one opens them full screen.
 */
@Composable
internal fun PostImages(images: List<PostImage>, modifier: Modifier = Modifier, compact: Boolean = false) {
    val media = LocalPostMedia.current ?: return
    val maxHeight = if (compact) CompactImageHeight else MaxImageHeight
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val single = images.size == 1
    val label = { index: Int ->
        if (single) R.string.post_image to emptyArray<Any>() else R.string.post_image_of to arrayOf<Any>(index + 1, images.size)
    }
    Column(modifier.widthIn(max = 576.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        images.chunked(if (single) 1 else 2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { column, image ->
                    val index = row * 2 + column
                    val (res, args) = label(index)
                    val description = stringResource(R.string.post_open_image, stringResource(res, *args))
                    Box(Modifier.weight(1f)) {
                        PostImageTile(
                            model = media.image(image.id),
                            image = image,
                            maxHeight = maxHeight,
                            contentDescription = description,
                            onClick = { open = index },
                        )
                    }
                }
                // An odd last image keeps the column width.
                if (!single && pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    val track = LocalTrackPost.current
    LaunchedEffect(open) { if (open != null) track(FeedEventType.MediaOpen, null, null) }
    open?.let { start ->
        ImageViewer(
            images = images.map { media.image(it.id) },
            startIndex = start.coerceIn(0, images.lastIndex),
            onDismiss = { open = null },
        )
    }
}

/** One image: as wide as it is (at most [maxHeight] tall), on its blurhash until it has loaded. */
@Composable
private fun PostImageTile(model: String, image: PostImage, maxHeight: Dp, contentDescription: String, onClick: () -> Unit) {
    val ratio = image.aspectRatio
    val width = image.width
    val tap = Modifier
        .clip(ImageShape)
        .clickable(onClick = onClick)
        .semantics {
            role = Role.Button
            this.contentDescription = contentDescription
        }
    if (ratio == null || width == null) {
        // Unknown size: the image sets its own shape once it loads.
        AutoSizedImage(model, null, maxHeight, ContentScale.Fit, tap)
        return
    }
    val placeholder = rememberBlurhash(image.blurhash)
    var loaded by remember(model) { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (loaded) 1f else 0f, tween(300), label = "image")
    Box(
        Modifier
            .widthIn(max = minOf(width.dp, maxHeight * ratio))
            .fillMaxWidth()
            .aspectRatio(ratio)
            .then(tap)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (placeholder != null && alpha < 1f) {
            Image(placeholder, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onSuccess = { loaded = true },
            modifier = Modifier.fillMaxSize().alpha(alpha),
        )
    }
}

/** A GIF at its own shape, up to [maxHeight] tall. */
@Composable
internal fun GifAttachment(gif: PostGif, modifier: Modifier = Modifier, maxHeight: Dp = MaxImageHeight) {
    val media = LocalPostMedia.current ?: return
    val url = media.gif(gif.url) ?: return
    AutoSizedImage(url, gif.title, maxHeight, ContentScale.Fit, modifier.clip(ImageShape))
}

/** An image that takes its own shape once loaded: as wide as it can be, no taller than [maxHeight]. */
@Composable
internal fun AutoSizedImage(model: Any, contentDescription: String?, maxHeight: Dp, scale: ContentScale, modifier: Modifier = Modifier) {
    val painter = rememberAsyncImagePainter(model)
    val state by painter.state.collectAsState()
    val ratio = (state as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
        ?.takeIf { it.width > 0f && it.height > 0f }
        ?.let { it.width / it.height }
    Image(
        painter = painter,
        contentDescription = contentDescription,
        contentScale = scale,
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentWidth(Alignment.Start)
            .heightIn(max = maxHeight)
            .aspectRatio((ratio ?: 4f / 3f).coerceIn(0.2f, 5f))
            .then(modifier)
            .then(if (ratio == null) Modifier.background(MaterialTheme.colorScheme.surfaceVariant) else Modifier),
    )
}

/** [hash] decoded to a small image to stretch over a loading picture, or null. */
@Composable
internal fun rememberBlurhash(hash: String?): Painter? = remember(hash) {
    val pixels = hash?.let { Blurhash.decode(it, BLURHASH_SIZE, BLURHASH_SIZE) } ?: return@remember null
    BitmapPainter(Bitmap.createBitmap(pixels, BLURHASH_SIZE, BLURHASH_SIZE, Bitmap.Config.ARGB_8888).asImageBitmap())
}

private const val BLURHASH_SIZE = 32

/**
 * Images over everything, on black: swipe between them, pinch or double-tap to zoom (up to 6×).
 * At the top, the position and buttons to download, zoom and close; dots at the bottom.
 */
@Composable
internal fun ImageViewer(images: List<String>, startIndex: Int, onDismiss: () -> Unit) {
    val media = LocalPostMedia.current ?: return
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val pager = rememberPagerState(initialPage = startIndex) { images.size }
        val zoomStates = remember { mutableStateMapOf<Int, ZoomableState>() }
        val zoom = zoomStates[pager.currentPage]
        val zoomed = (zoom?.zoomFraction ?: 0f) > 0.01f
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val failed = stringResource(R.string.post_image_download_failed)
        var downloading by remember { mutableStateOf<ByteArray?>(null) }
        var busy by remember { mutableStateOf(false) }
        val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/*")) { uri ->
            val bytes = downloading
            downloading = null
            if (uri == null || bytes == null) return@rememberLauncherForActivityResult
            runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
                .onFailure { Toast.makeText(context, failed, Toast.LENGTH_SHORT).show() }
        }
        Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.95f))) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (images.size > 1) "${pager.currentPage + 1} / ${images.size}" else "",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ViewerButton(LucideR.drawable.lucide_ic_download, stringResource(R.string.post_image_download), enabled = !busy) {
                        busy = true
                        scope.launch {
                            val url = images[pager.currentPage]
                            try {
                                val file = media.download(url)
                                downloading = file.bytes
                                save.launch("ysocial-image-${url.substringAfterLast('/').take(8)}.${file.extension}")
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: Exception) {
                                Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                            } finally {
                                busy = false
                            }
                        }
                    }
                    ViewerButton(LucideR.drawable.lucide_ic_minus, stringResource(R.string.post_image_zoom_out), enabled = zoomed) {
                        scope.launch { zoom?.zoomBy(1 / ZOOM_STEP) }
                    }
                    ViewerButton(LucideR.drawable.lucide_ic_plus, stringResource(R.string.post_image_zoom_in)) {
                        scope.launch { zoom?.zoomBy(ZOOM_STEP) }
                    }
                    ViewerButton(LucideR.drawable.lucide_ic_rotate_ccw, stringResource(R.string.post_image_zoom_reset), enabled = zoomed) {
                        scope.launch { zoom?.resetZoom() }
                    }
                    ViewerButton(LucideR.drawable.lucide_ic_x, stringResource(R.string.post_image_close), onClick = onDismiss)
                }
            }
            HorizontalPager(
                state = pager,
                userScrollEnabled = !zoomed,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp),
            ) { page ->
                val state = rememberZoomableState(ZoomSpec(maxZoomFactor = MAX_ZOOM))
                LaunchedEffect(state) { zoomStates[page] = state }
                // Leaving a page puts it back to normal size.
                LaunchedEffect(pager.currentPage) { if (pager.currentPage != page) state.resetZoom(snap()) }
                val model = images[page]
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ZoomableAsyncImage(
                        model = model,
                        contentDescription = stringResource(R.string.post_image_of, page + 1, images.size),
                        state = rememberZoomableImageState(state),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (images.size > 1) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 8.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    repeat(images.size) { dot ->
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (dot == pager.currentPage) Color.White else Color.White.copy(alpha = 0.35f)),
                        )
                    }
                }
            } else {
                Spacer(Modifier.navigationBarsPadding().padding(bottom = 12.dp))
            }
        }
    }
}

@Composable
private fun ViewerButton(icon: Int, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.35f)
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = Color.White)
    }
}

private const val MAX_ZOOM = 6f
private const val ZOOM_STEP = 1.6f
