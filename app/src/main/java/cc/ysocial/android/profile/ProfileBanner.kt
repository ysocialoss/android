package cc.ysocial.android.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp

/** 3:1 banner; without an image it shows the web's muted top-left to bottom-right gradient. */
@Composable
fun ProfileBanner(modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = modifier
            .aspectRatio(3f)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(muted, muted.copy(alpha = 0.4f)))),
    )
}
