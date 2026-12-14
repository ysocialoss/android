package cc.ysocial.android.celebrations

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import cc.ysocial.android.R

/** The viewer's own picture, [url] as its full URL. It wears a hat wherever it's shown. */
data class OwnPicture(val userId: String, val url: String?) {
    fun isOf(userId: String?, url: String?): Boolean = if (userId != null) userId == this.userId else url != null && url == this.url
}

val LocalOwnPicture = staticCompositionLocalOf<OwnPicture?> { null }

/**
 * A hat on a profile picture: Santa's until Christmas, a party hat on the anniversary. It sticks out
 * of the picture, so this goes before anything that clips it.
 */
@Composable
fun Modifier.festiveHat(): Modifier {
    val today = LocalCelebrations.current?.today ?: return this
    val party = today.anniversary
    if (!party && !today.christmasSeason) return this
    val hat = painterResource(if (party) R.drawable.party_hat else R.drawable.santa_hat)
    val left = party && today.hatSide == "left"
    return drawWithContent {
        drawContent()
        val width = size.width * if (party) 0.63f else 0.85f
        val height = width * hat.intrinsicSize.height / hat.intrinsicSize.width
        val at = when {
            left -> Offset(size.width * -0.31f, size.height * -0.72f)
            party -> Offset(size.width * 0.68f, size.height * -0.72f)
            else -> Offset(size.width * 0.5f, size.height * -0.44f)
        }
        translate(at.x, at.y) {
            rotate(if (left) -28f else if (party) 28f else 10f, pivot = Offset(width / 2, height / 2)) {
                with(hat) { draw(Size(width, height)) }
            }
        }
    }
}
