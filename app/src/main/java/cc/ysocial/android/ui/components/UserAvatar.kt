package cc.ysocial.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import cc.ysocial.android.BuildConfig
import cc.ysocial.shared.network.MediaUrl
import coil3.compose.AsyncImage
import cc.ysocial.android.celebrations.LocalOwnPicture
import cc.ysocial.android.celebrations.festiveHat

/**
 * A user's profile picture in the web's 30% rounded square. [url] is the API's `avatarUrl`; the
 * default avatar shows while it loads, and stays when there's none or it can't be loaded.
 *
 * The viewer's own wears a hat in December, recognised by [userId] or else by its picture; with
 * [hat] anyone's does, or nobody's.
 */
@Composable
fun UserAvatar(url: String?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(30), hat: Boolean? = null, userId: String? = null) {
    val resolved = MediaUrl.resolve(BuildConfig.API_URL, url)
    val wearsHat = hat ?: LocalOwnPicture.current?.isOf(userId, resolved) ?: false
    Box(modifier = (if (wearsHat) modifier.festiveHat() else modifier).clip(shape)) {
        DefaultAvatar(modifier = Modifier.fillMaxSize())
        if (resolved != null) {
            AsyncImage(
                model = resolved,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
