package cc.ysocial.android.share

import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalPostInteractions
import cc.ysocial.android.post.Post
import com.composables.icons.lucide.R as LucideR
import kotlin.math.absoluteValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ImageAction { Download, Copy, Share }

/**
 * The web's "Share as image": swipe through the styles, pick colours and a format, then save, copy
 * or share the picture.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareImageDialog(post: Post, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val styles = ShareStyle.entries
    // Goes round and round: starts in the middle of many turns, at the first style.
    val pager = rememberPagerState(initialPage = styles.size * TURNS / 2) { styles.size * TURNS }
    val page = pager.currentPage
    val style = styles[page % styles.size]
    // The picked colours belong to one page; every other shows its first.
    var picked by remember { mutableStateOf(-1 to 0) }
    val paletteIndex = if (picked.first == page) picked.second else 0
    var format by remember { mutableStateOf(ShareFormat.Portrait) }
    var stats by remember { mutableStateOf(true) }
    var compact by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<ImageAction?>(null) }
    // Not state: only read when the picture is made.
    val layers = remember { HashMap<Int, GraphicsLayer>() }
    val interactions = LocalPostInteractions.current
    val counts = interactions?.state(post)
    val fileName = "ysocial-${post.author.handle}-${style.id}.png"
    var waiting by remember { mutableStateOf<Bitmap?>(null) }

    suspend fun picture(): Bitmap {
        val layer = checkNotNull(layers[pager.currentPage]) { "The card isn't shown." }
        val image = layer.toImageBitmap().asAndroidBitmap()
        // Some phones keep it in graphics memory, which can't be written to a file everywhere.
        return withContext(Dispatchers.Default) {
            if (Build.VERSION.SDK_INT >= 26 && image.config == Bitmap.Config.HARDWARE) image.copy(Bitmap.Config.ARGB_8888, false) else image
        }
    }

    val failed = stringResource(R.string.share_image_failed)
    val saved = stringResource(R.string.share_image_saved)
    val copied = stringResource(R.string.share_image_copied)
    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    fun run(action: ImageAction, work: suspend () -> Unit) {
        if (busy != null) return
        busy = action
        scope.launch {
            try {
                work()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                toast(failed)
            } finally {
                busy = null
            }
        }
    }

    // Before Android 10 the photos need a permission, so the user picks where the file goes.
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val image = waiting
        waiting = null
        if (uri != null && image != null) run(ImageAction.Download) {
            ShareFiles.write(context, image, uri)
            toast(saved)
        }
    }

    fun download() = run(ImageAction.Download) {
        val image = picture()
        if (Build.VERSION.SDK_INT >= 29) {
            ShareFiles.saveToPhotos(context, image, fileName)
            toast(saved)
        } else {
            waiting = image
            place.launch(fileName)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp)) {
                    IconButton(onClick = onDismiss) { Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.close)) }
                    Text(stringResource(R.string.share_image_title), style = MaterialTheme.typography.titleMedium)
                }
                val previewLabel = stringResource(R.string.share_image_preview)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val width = min(maxWidth * 0.66f, (maxHeight - 16.dp) * format.width / format.height)
                    val side = (maxWidth - width) / 2
                    HorizontalPager(
                        state = pager,
                        pageSize = PageSize.Fixed(width),
                        contentPadding = PaddingValues(horizontal = side),
                        pageSpacing = width * -0.04f,
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { contentDescription = previewLabel }
                            // Both sides fade out, as on the web.
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    Brush.horizontalGradient(0f to Color.Transparent, 0.1f to Color.Black, 0.9f to Color.Black, 1f to Color.Transparent),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    ) { index ->
                        val entry = styles[index % styles.size]
                        val center = index == page
                        val layer = rememberGraphicsLayer()
                        SideEffect { layers[index] = layer }
                        androidx.compose.runtime.DisposableEffect(index) { onDispose { layers.remove(index) } }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .zIndex(if (center) 1f else 0f)
                                .graphicsLayer {
                                    val distance = ((pager.currentPage - index) + pager.currentPageOffsetFraction).absoluteValue.coerceAtMost(1f)
                                    scaleX = 1f - distance * 0.14f
                                    scaleY = scaleX
                                    alpha = 1f - distance * 0.45f
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .width(width)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(
                                        enabled = !center,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { scope.launch { pager.animateScrollToPage(index) } },
                            ) {
                                ShareCard(
                                    post = post,
                                    style = entry,
                                    palette = entry.palettes[if (picked.first == index) picked.second else 0],
                                    format = format,
                                    stats = stats,
                                    likes = counts?.likes ?: post.likes,
                                    replies = counts?.replies ?: post.replies,
                                    onCompact = { if (index == pager.currentPage) compact = it },
                                    modifier = Modifier.drawWithContent {
                                        layer.record { this@drawWithContent.drawContent() }
                                        drawLayer(layer)
                                    },
                                )
                            }
                        }
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val styleLabel = stringResource(R.string.share_image_style)
                    FlowRow(
                        Modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = styleLabel },
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        styles.forEachIndexed { index, entry ->
                            Chip(stringResource(entry.label), selected = entry == style) {
                                // The nearest page with that style, either way round.
                                val ahead = (index - page % styles.size + styles.size) % styles.size
                                val step = if (ahead > styles.size / 2) ahead - styles.size else ahead
                                scope.launch { pager.animateScrollToPage(page + step) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val colorsLabel = stringResource(R.string.share_image_colors)
                        Row(Modifier.weight(1f).selectableGroup().semantics { contentDescription = colorsLabel }) {
                            style.palettes.forEachIndexed { index, palette ->
                                Swatch(palette, selected = index == paletteIndex) { picked = page to index }
                            }
                        }
                        val formatLabel = stringResource(R.string.share_image_format)
                        Row(Modifier.selectableGroup().semantics { contentDescription = formatLabel }) {
                            ShareFormat.entries.forEach { entry -> FormatButton(stringResource(entry.label), entry == format) { format = entry } }
                        }
                    }
                    if (hasMeta(post, style, format) && !(stats && compact)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .toggleable(value = stats, role = Role.Switch) { stats = it }
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.share_image_stats), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = stats, onCheckedChange = null)
                        }
                    } else {
                        // Keeps the buttons where they are while swiping.
                        Box(Modifier.heightIn(min = 48.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val tight = PaddingValues(horizontal = 14.dp)
                        Button(onClick = ::download, enabled = busy == null, contentPadding = tight, modifier = Modifier.weight(1f)) {
                            ActionLabel(LucideR.drawable.lucide_ic_download, R.string.share_image_download, busy == ImageAction.Download)
                        }
                        OutlinedButton(
                            onClick = {
                                run(ImageAction.Copy) {
                                    ShareFiles.copy(context, picture(), fileName)
                                    // Android 13 and later say so themselves.
                                    if (Build.VERSION.SDK_INT < 33) toast(copied)
                                }
                            },
                            enabled = busy == null,
                            contentPadding = tight,
                        ) { ActionLabel(LucideR.drawable.lucide_ic_copy, R.string.share_image_copy, busy == ImageAction.Copy) }
                        OutlinedButton(
                            onClick = { run(ImageAction.Share) { ShareFiles.share(context, picture(), fileName) } },
                            enabled = busy == null,
                            contentPadding = tight,
                        ) { ActionLabel(LucideR.drawable.lucide_ic_share_2, R.string.share, busy == ImageAction.Share) }
                    }
                }
            }
        }
    }
}

private const val TURNS = 200

@Composable
private fun ActionLabel(@DrawableRes icon: Int, label: Int, busy: Boolean) {
    Box(Modifier.padding(end = 8.dp).size(16.dp)) {
        if (busy) CircularProgressIndicator(Modifier.fillMaxSize(), color = LocalContentColor.current, strokeWidth = 2.dp)
        else Icon(painterResource(icon), null, Modifier.fillMaxSize())
    }
    Text(stringResource(label), maxLines = 1)
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) colors.surface else colors.onSurface,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) colors.onSurface else colors.surfaceVariant)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun Swatch(palette: SharePalette, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = palette.name },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(36.dp).border(2.dp, colors.onSurface, CircleShape))
        Box(Modifier.size(28.dp).background(palette.swatch, CircleShape).border(1.dp, colors.outlineVariant, CircleShape))
    }
}

@Composable
private fun FormatButton(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) colors.onSurface else colors.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.surfaceVariant else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp),
    )
}
