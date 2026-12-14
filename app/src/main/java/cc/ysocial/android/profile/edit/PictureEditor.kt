package cc.ysocial.android.profile.edit

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import coil3.size.Size
import androidx.core.graphics.scale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.dm.DmMedia
import cc.ysocial.android.dm.GifSearchSheet
import cc.ysocial.android.post.composer.ImageCropDialog
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.AccountApi
import cc.ysocial.shared.api.GifItem
import cc.ysocial.shared.api.GifsApi
import cc.ysocial.shared.api.RecentAvatar
import cc.ysocial.shared.contract.BannerCrop
import cc.ysocial.shared.network.ApiError
import cc.ysocial.shared.network.decode
import cc.ysocial.shared.network.MediaUrl
import coil3.imageLoader
import coil3.request.allowHardware
import coil3.request.ImageRequest
import coil3.toBitmap
import com.composables.icons.lucide.R as LucideR
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A picked picture as it is in the file, to crop and then upload. */
private class PickedPicture(val bytes: ByteArray, val type: String)

private val pictureTypes = setOf("image/jpeg", "image/png", "image/webp", "image/avif", "image/gif")

/** Reads [uri] if it's a picture of at most [limit] bytes, or returns null. */
private suspend fun readPicture(context: Context, uri: Uri, limit: Int): PickedPicture? = withContext(Dispatchers.IO) {
    val type = context.contentResolver.getType(uri)
    if (type !in pictureTypes) return@withContext null
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                if (out.size() > limit) return@use null
            }
            PickedPicture(out.toByteArray(), type!!)
        }
    }.getOrNull()
}

/** The web's "Change profile picture": pick one and crop it to a square, or use a recent one again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AvatarEditor(api: AccountApi, onChanged: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recent by remember { mutableStateOf<List<RecentAvatar>>(emptyList()) }
    var picked by remember { mutableStateOf<PickedPicture?>(null) }
    // The recent picture being used or deleted, or "" while a new one is uploaded.
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            recent = api.recentAvatars()
        } catch (_: ApiError) {
            // Nice to have: picking a new one still works.
        }
    }

    fun run(id: String, action: suspend () -> Unit) {
        if (busy != null) return
        busy = id
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: ApiError) {
                error = errorMessage(context, failure)
            } finally {
                busy = null
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            error = null
            picked = readPicture(context, uri, MAX_PICKED_BYTES)
            if (picked == null) error = context.getString(R.string.picture_open_failed)
        }
    }
    ModalBottomSheet(onDismissRequest = { if (busy == null) onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.avatar_change), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            PickArea(stringResource(R.string.avatar_pick), stringResource(R.string.avatar_types), Modifier.fillMaxWidth().height(132.dp)) {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            if (picked == null) error?.let { ErrorText(it) }
            if (recent.isNotEmpty()) {
                Text(stringResource(R.string.avatar_recent), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                recent.chunked(RECENT_COLUMNS).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { avatar ->
                            RecentPicture(
                                avatar = avatar,
                                enabled = busy == null,
                                loading = busy == avatar.id,
                                onUse = { run(avatar.id) { onChanged(api.useRecentAvatar(avatar.id)) } },
                                onDelete = {
                                    run(avatar.id) {
                                        api.deleteRecentAvatar(avatar.id)
                                        recent = recent - avatar
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(RECENT_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    picked?.let { picture ->
        ImageCropDialog(
            load = { withContext(Dispatchers.Default) { DmMedia.decode(picture.bytes) } },
            title = stringResource(R.string.avatar_change),
            ratio = 1f,
            saveLabel = stringResource(R.string.avatar_set),
            uploading = busy == "",
            error = error,
            onSave = { cropped -> run("") { onChanged(api.uploadAvatar(withContext(Dispatchers.Default) { cropped.toAvatarPng() })) } },
            onDismiss = {
                picked = null
                error = null
            },
        )
    }
}

private const val RECENT_COLUMNS = 5
private const val AVATAR_SIZE = 512

/** What the phone reads of a picked picture; the avatar itself is sent much smaller. */
private const val MAX_PICKED_BYTES = 40 * 1024 * 1024

private fun Bitmap.toAvatarPng(): ByteArray {
    val small = if (width > AVATAR_SIZE) scale(AVATAR_SIZE, AVATAR_SIZE) else this
    return ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

@Composable
private fun RecentPicture(
    avatar: RecentAvatar,
    enabled: Boolean,
    loading: Boolean,
    onUse: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
) {
    val use = stringResource(R.string.avatar_use_recent)
    Box(modifier.aspectRatio(1f)) {
        UserAvatar(
            avatar.avatarUrl,
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(30))
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = use, onClick = onUse)
                .semantics { contentDescription = use }
                .alpha(if (enabled || loading) 1f else 0.6f),
        )
        if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp), strokeWidth = 2.dp)
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 8.dp, y = (-8).dp)
                .size(32.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(LucideR.drawable.lucide_ic_x),
                stringResource(R.string.avatar_delete_recent),
                tint = MaterialTheme.colorScheme.onError,
                modifier = Modifier.background(MaterialTheme.colorScheme.error, CircleShape).padding(4.dp).size(12.dp),
            )
        }
    }
}

private sealed interface BannerChoice {
    class Upload(val picture: PickedPicture) : BannerChoice
    class Gif(val item: GifItem) : BannerChoice
}

/** The web's "Profile banner": an image or GIF from the phone, or a GIF found on Klipy, cropped to 3:1. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BannerEditor(
    api: AccountApi,
    gifs: GifsApi,
    current: String?,
    onChanged: (String?, BannerCrop?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choice by remember { mutableStateOf<BannerChoice?>(null) }
    var gifsOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: ApiError) {
                error = errorMessage(context, failure)
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            error = null
            val picture = readPicture(context, uri, AccountApi.MAX_BANNER_BYTES)
            if (picture == null) error = context.getString(R.string.banner_too_large) else choice = BannerChoice.Upload(picture)
        }
    }
    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.banner), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            PickArea(stringResource(R.string.banner_pick), stringResource(R.string.banner_types), Modifier.fillMaxWidth().aspectRatio(3f)) {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            OutlinedButton(onClick = { gifsOpen = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.banner_gif))
            }
            if (current != null) {
                TextButton(
                    onClick = {
                        run {
                            api.removeBanner()
                            onChanged(null, null)
                        }
                    },
                    enabled = !busy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_trash_2), null, Modifier.padding(end = 8.dp).size(16.dp))
                    Text(stringResource(R.string.banner_remove))
                }
            }
            if (choice == null) error?.let { ErrorText(it) }
        }
    }
    if (gifsOpen) {
        GifSearchSheet(
            gifs = gifs,
            baseUrl = BuildConfig.API_URL,
            onPick = {
                gifsOpen = false
                choice = BannerChoice.Gif(it)
            },
            onDismiss = { gifsOpen = false },
        )
    }
    choice?.let { chosen ->
        ImageCropDialog(
            load = {
                when (chosen) {
                    is BannerChoice.Upload -> withContext(Dispatchers.Default) { DmMedia.decode(chosen.picture.bytes) }
                    is BannerChoice.Gif -> {
                        val request = ImageRequest.Builder(context).data(MediaUrl.gif(BuildConfig.API_URL, chosen.item.url))
                            .size(Size.ORIGINAL).allowHardware(false).build()
                        context.imageLoader.execute(request).image?.toBitmap()
                    }
                }
            },
            title = stringResource(R.string.banner),
            ratio = 3f,
            onSave = {},
            onSaveRegion = { region ->
                val crop = region.toBannerCrop()
                run {
                    val url = when (chosen) {
                        is BannerChoice.Upload -> api.uploadBanner(chosen.picture.bytes, chosen.picture.type, crop)
                        is BannerChoice.Gif -> api.setBannerGif(chosen.item.token, crop)
                    }
                    onChanged(url, crop)
                }
            },
            uploading = busy,
            error = error,
            onDismiss = {
                choice = null
                error = null
            },
        )
    }
}

/** As the server wants it: inside the image, whatever the rounding. */
internal fun Rect.toBannerCrop(): BannerCrop {
    val x = left.toDouble().coerceIn(0.0, 0.99)
    val y = top.toDouble().coerceIn(0.0, 0.99)
    return BannerCrop(x, y, (right - x).coerceIn(0.001, 1 - x), (bottom - y).coerceIn(0.001, 1 - y))
}

@Composable
private fun PickArea(text: String, hint: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.4f))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(LucideR.drawable.lucide_ic_image_plus), null, tint = colors.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun ErrorText(message: String, modifier: Modifier = Modifier) =
    Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = modifier)
