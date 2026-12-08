package cc.ysocial.android.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import cc.ysocial.shared.contract.BannerCrop
import cc.ysocial.shared.network.MediaUrl
import coil3.compose.AsyncImage
import kotlin.math.roundToInt

/**
 * 3:1 banner. [url] is the profile's `bannerUrl`: an upload on the API, or a GIF (Klipy GIFs go
 * through the API's proxy, like the web). [crop] is the part of the image to show, as fractions of
 * it; without one the image is centre-cropped. The web's muted gradient shows behind it while it
 * loads, and on its own when there's no banner.
 */
@Composable
fun ProfileBanner(modifier: Modifier = Modifier, url: String? = null, crop: BannerCrop? = null) {
    val muted = MaterialTheme.colorScheme.surfaceVariant
    val resolved = bannerModel(url)
    Box(
        modifier = modifier
            .aspectRatio(3f)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(muted, muted.copy(alpha = 0.4f)))),
    ) {
        if (resolved != null) {
            AsyncImage(
                model = resolved,
                contentDescription = stringResource(R.string.banner),
                contentScale = if (crop != null) ContentScale.FillBounds else ContentScale.Crop,
                modifier = if (crop != null) Modifier.cropped(crop) else Modifier.fillMaxSize(),
            )
        }
    }
}

private fun bannerModel(url: String?): String? {
    val value = url?.trim()
    if (value.isNullOrEmpty()) return null
    return if (value.startsWith("https://", ignoreCase = true)) {
        MediaUrl.gif(BuildConfig.API_URL, value)
    } else {
        MediaUrl.resolve(BuildConfig.API_URL, value)
    }
}

/**
 * Scales the image so the [crop] rectangle fills the banner and shifts it so that rectangle is
 * what shows: the web's `width: 100/w %; left: -100·x/w %`. The banner clips the rest.
 */
private fun Modifier.cropped(crop: BannerCrop): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val cropWidth = crop.width.coerceIn(0.01, 1.0)
    val cropHeight = crop.height.coerceIn(0.01, 1.0)
    val imageWidth = (width / cropWidth).roundToInt()
    val imageHeight = (height / cropHeight).roundToInt()
    val placeable = measurable.measure(Constraints.fixed(imageWidth, imageHeight))
    layout(width, height) {
        placeable.place(
            x = -(crop.x.coerceIn(0.0, 1.0) * imageWidth).roundToInt(),
            y = -(crop.y.coerceIn(0.0, 1.0) * imageHeight).roundToInt(),
        )
    }
}
