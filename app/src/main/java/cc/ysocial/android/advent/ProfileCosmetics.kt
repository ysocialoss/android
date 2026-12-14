package cc.ysocial.android.advent

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.celebrations.Snow
import cc.ysocial.android.celebrations.SnowTone
import kotlin.math.roundToInt

/** Room for the garland around a banner, which would stick out of the screen otherwise. */
val BannerFrameMargin = 28.dp
val BannerFrameTop = 20.dp

// Where the banner lies in the picture of the garland.
private const val FRAME_WIDTH = 1810f
private const val FRAME_HEIGHT = 637f
private const val FRAME_LEFT = 178f
private const val FRAME_RIGHT = 1632f
private const val FRAME_TOP = 102f

/** The garland around a banner, in a box as big as the banner. */
@Composable
fun BannerFrame(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.christmas_frame),
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier = modifier.layout { measurable, constraints ->
            val unit = constraints.maxWidth / (FRAME_RIGHT - FRAME_LEFT)
            val frame = measurable.measure(Constraints.fixed((FRAME_WIDTH * unit).roundToInt(), (FRAME_HEIGHT * unit).roundToInt()))
            layout(constraints.maxWidth, 0) { frame.place((-FRAME_LEFT * unit).roundToInt(), (-FRAME_TOP * unit).roundToInt()) }
        },
    )
}

/** Snow over the top of a profile, fading out towards its end. It doesn't take taps. */
@Composable
fun BoxScope.ProfileSnow(modifier: Modifier = Modifier) {
    Snow(
        modifier
            .matchParentSize()
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
        tone = SnowTone.Any,
        density = 1.2f,
        detail = 0.8f,
    )
}
