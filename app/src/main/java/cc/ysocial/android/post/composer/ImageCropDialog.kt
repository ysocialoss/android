package cc.ysocial.android.post.composer

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.role

/**
 * The web's "Crop image": pick a shape, then drag and pinch the image under it, or drag the corners
 * with "Free"; turn and mirror it. [load] gets the image, or null when it can't be opened, and
 * [onSave] the part that was kept.
 *
 * With [ratio] the shape is fixed. With [onSaveRegion] the image itself isn't cut: that gets the part
 * to keep, as fractions of the image, and turning isn't offered. The dialog stays open until the
 * caller closes it: [uploading] while the result is being sent, [error] when that failed.
 */
@Composable
internal fun ImageCropDialog(
    load: suspend () -> Bitmap?,
    onSave: (Bitmap) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.crop_image),
    ratio: Float? = null,
    saveLabel: String = stringResource(R.string.crop_save),
    onSaveRegion: ((Rect) -> Unit)? = null,
    uploading: Boolean = false,
    error: String? = null,
) {
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var cropFailed by remember { mutableStateOf(false) }
    // Turning, mirroring or saving.
    var working by remember { mutableStateOf(false) }
    val busy = working || uploading
    var saving by remember { mutableStateOf(false) }
    var aspect by remember { mutableStateOf(CropAspect.Original) }
    var view by remember { mutableStateOf(Size.Zero) }
    var crop by remember { mutableStateOf<CropFrame?>(null) }

    LaunchedEffect(Unit) {
        val loaded = load()
        if (loaded == null || loaded.width < 1 || loaded.height < 1) failed = true else bitmap = loaded
    }
    LaunchedEffect(bitmap, view) {
        val image = bitmap ?: return@LaunchedEffect
        if (view.minDimension <= 0f) return@LaunchedEffect
        val now = crop
        crop = when {
            now == null -> CropFrame.start(Size(image.width.toFloat(), image.height.toFloat()), view, ratio ?: aspect.ratioFor(image))
            now.view != view -> now.resized(view)
            else -> now
        }
    }

    fun choose(next: CropAspect) {
        val image = bitmap ?: return
        aspect = next
        // "Free" starts from the frame as it is.
        if (next != CropAspect.Free) crop = crop?.withRatio(next.ratioFor(image))
    }

    fun change(matrix: Matrix, then: (CropFrame, Bitmap) -> CropFrame) {
        val image = bitmap ?: return
        if (busy) return
        working = true
        scope.launch {
            try {
                val next = withContext(Dispatchers.Default) { Bitmap.createBitmap(image, 0, 0, image.width, image.height, matrix, true) }
                crop = crop?.let { then(it, next) }
                bitmap = next
            } catch (_: OutOfMemoryError) {
                cropFailed = true
            } finally {
                working = false
            }
        }
    }

    fun turnLeft() = change(Matrix().apply { postRotate(-90f) }) { now, next ->
        now.turnedLeft(ratio ?: if (aspect == CropAspect.Free) now.frame.height / now.frame.width else aspect.ratioFor(next))
    }

    fun flip() = change(Matrix().apply { postScale(-1f, 1f) }) { now, _ -> now.flipped() }

    fun save() {
        val image = bitmap ?: return
        val region = crop?.region ?: return
        if (busy) return
        if (onSaveRegion != null) {
            return onSaveRegion(
                Rect(region.left / image.width, region.top / image.height, region.right / image.width, region.bottom / image.height),
            )
        }
        working = true
        saving = true
        cropFailed = false
        scope.launch {
            val result = try {
                withContext(Dispatchers.Default) { image.cut(region) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                null
            }
            working = false
            saving = false
            if (result == null) cropFailed = true else onSave(result)
        }
    }

    Dialog(
        onDismissRequest = { if (!uploading) onDismiss() },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                val image = bitmap
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (image != null) {
                        val shown = remember(image) { image.asImageBitmap() }
                        CropArea(
                            image = shown,
                            crop = crop?.takeIf { it.image.width.toInt() == image.width && it.image.height.toInt() == image.height },
                            free = aspect == CropAspect.Free,
                            enabled = !busy,
                            onView = { view = it },
                            onChange = { change -> crop = crop?.let(change) },
                        )
                    } else if (!failed) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                    }
                }
                if (failed || cropFailed || error != null) {
                    Text(
                        when {
                            ratio == null -> stringResource(if (failed) R.string.crop_open_failed else R.string.crop_failed)
                            failed || cropFailed -> stringResource(R.string.picture_open_failed)
                            else -> error.orEmpty()
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (onSaveRegion == null) Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ratio != null) Spacer(Modifier.weight(1f)) else Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CropAspect.entries.forEach { choice ->
                            AspectChip(choice.label(), selected = aspect == choice, enabled = image != null && !busy) { choose(choice) }
                        }
                    }
                    IconButton(onClick = ::turnLeft, enabled = crop != null && !busy) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_rotate_ccw), stringResource(R.string.crop_rotate), Modifier.size(20.dp))
                    }
                    IconButton(onClick = ::flip, enabled = crop != null && !busy) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_flip_horizontal), stringResource(R.string.crop_flip), Modifier.size(20.dp))
                    }
                }
                val zoomLabel = stringResource(R.string.crop_zoom)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(zoomLabel, style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = (crop?.zoom ?: 1f).coerceIn(1f, MAX_CROP_ZOOM),
                        onValueChange = { zoom -> crop = crop?.zoomTo(zoom) },
                        valueRange = 1f..MAX_CROP_ZOOM,
                        enabled = crop != null && !busy,
                        modifier = Modifier.weight(1f).semantics { contentDescription = zoomLabel },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onDismiss, enabled = !saving && !uploading) { Text(stringResource(R.string.cancel)) }
                    Button(onClick = ::save, enabled = crop != null && !busy) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.padding(end = 6.dp).size(16.dp))
                        Text(
                            when {
                                uploading -> stringResource(R.string.picture_saving)
                                saving -> stringResource(R.string.cropping)
                                else -> saveLabel
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun CropAspect.ratioFor(image: Bitmap): Float = ratio ?: (image.width.toFloat() / image.height)

@Composable
private fun CropAspect.label(): String = when (this) {
    CropAspect.Original -> stringResource(R.string.crop_original)
    CropAspect.Free -> stringResource(R.string.crop_free)
    CropAspect.Square -> "1:1"
    CropAspect.Portrait -> "4:5"
    CropAspect.Wide -> "16:9"
}

@Composable
private fun AspectChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.onSurface else colors.surfaceVariant)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = if (selected) colors.surface else colors.onSurfaceVariant,
        )
    }
}

/** The image under its frame: one finger moves it, two zoom it, and with [free] the corners can be dragged. */
@Composable
private fun CropArea(
    image: ImageBitmap,
    crop: CropFrame?,
    free: Boolean,
    enabled: Boolean,
    onView: (Size) -> Unit,
    onChange: ((CropFrame) -> CropFrame) -> Unit,
) {
    val density = LocalDensity.current
    val inset = with(density) { 16.dp.toPx() }
    val reach = with(density) { 28.dp.toPx() }
    val smallest = with(density) { 72.dp.toPx() }
    val current by androidx.compose.runtime.rememberUpdatedState(crop)
    val label = stringResource(R.string.crop_area)
    Canvas(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = label }
            .onSizeChanged { onView(Size(it.width - 2 * inset, it.height - 2 * inset)) }
            .pointerInput(free, enabled) {
                if (!enabled) return@pointerInput
                val shift = Offset(inset, inset)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = current ?: return@awaitEachGesture
                    val touched = down.position - shift
                    val corner = if (free) start.frame.cornerNear(touched, reach) else null
                    if (corner != null) {
                        val (right, bottom) = corner
                        val grab = touched - start.frame.corner(right, bottom)
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            onChange { it.dragCorner(right, bottom, change.position - shift - grab, smallest) }
                        } while (change.pressed)
                        onChange { it.settled() }
                    } else {
                        do {
                            val event = awaitPointerEvent()
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val at = event.calculateCentroid(useCurrent = true)
                            if (pan != Offset.Zero || zoom != 1f) {
                                onChange { now -> now.pan(pan).let { if (zoom == 1f || at == Offset.Unspecified) it else it.zoomBy(zoom, at - shift) } }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
            },
    ) {
        val now = crop ?: return@Canvas
        drawCrop(image, now, Offset(inset, inset), free)
    }
}

private fun Rect.corner(right: Boolean, bottom: Boolean) = Offset(if (right) this.right else left, if (bottom) this.bottom else top)

private fun Rect.cornerNear(point: Offset, reach: Float): Pair<Boolean, Boolean>? =
    listOf(false to false, true to false, false to true, true to true)
        .minBy { (right, bottom) -> (corner(right, bottom) - point).getDistance() }
        .takeIf { (right, bottom) -> (corner(right, bottom) - point).getDistance() <= reach }

private fun DrawScope.drawCrop(image: ImageBitmap, crop: CropFrame, shift: Offset, free: Boolean) {
    val size = Size(crop.image.width * crop.scale, crop.image.height * crop.scale)
    val topLeft = crop.center + shift - Offset(size.width / 2, size.height / 2)
    drawImage(
        image,
        dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        filterQuality = FilterQuality.Medium,
    )
    val frame = crop.frame.translate(shift)
    clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.55f)) }
    val thin = 1.dp.toPx()
    val grid = Color.White.copy(alpha = 0.45f)
    for (third in 1..2) {
        val x = frame.left + frame.width * third / 3
        val y = frame.top + frame.height * third / 3
        drawLine(grid, Offset(x, frame.top), Offset(x, frame.bottom), thin)
        drawLine(grid, Offset(frame.left, y), Offset(frame.right, y), thin)
    }
    drawRect(Color.White, frame.topLeft, frame.size, style = Stroke(thin * 1.5f))
    if (!free) return
    val arm = 22.dp.toPx()
    val thick = 4.dp.toPx()
    for (right in listOf(false, true)) for (bottom in listOf(false, true)) {
        val at = frame.corner(right, bottom)
        drawLine(Color.White, at, at + Offset(if (right) -arm else arm, 0f), thick, StrokeCap.Round)
        drawLine(Color.White, at, at + Offset(0f, if (bottom) -arm else arm), thick, StrokeCap.Round)
    }
}

/** The part of the bitmap in [region], as its own bitmap. */
private fun Bitmap.cut(region: Rect): Bitmap {
    val left = region.left.roundToInt().coerceIn(0, width - 1)
    val top = region.top.roundToInt().coerceIn(0, height - 1)
    val wide = region.width.roundToInt().coerceIn(1, width - left)
    val high = region.height.roundToInt().coerceIn(1, height - top)
    return Bitmap.createBitmap(this, left, top, wide, high)
}
