package cc.ysocial.android.advent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ysocial.android.profile.ProfileBanner
import cc.ysocial.android.ui.components.EveStarArt
import cc.ysocial.android.ui.components.EveTier
import cc.ysocial.android.ui.components.PaintedName
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.contract.AdventDay
import cc.ysocial.shared.contract.SessionUser
import coil3.compose.AsyncImage

private val CardShape = RoundedCornerShape(24.dp)

/** What the reward behind a big door does to the viewer's profile. */
@Composable
internal fun RewardPreview(day: Int, viewer: SessionUser, modifier: Modifier = Modifier) {
    when (day) {
        AdventDay.BADGE -> BadgePreview(viewer, modifier)
        // The garland is wider than the banner.
        AdventDay.FRAME -> Box(modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 24.dp, bottom = 8.dp)) {
            ProfileBanner(Modifier.fillMaxWidth(), viewer.bannerUrl, viewer.bannerCrop)
            BannerFrame(Modifier.fillMaxWidth())
        }
        else -> SnowPreview(viewer, modifier)
    }
}

@Composable
private fun SnowPreview(viewer: SessionUser, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().clip(CardShape).background(colors.surface).border(1.dp, colors.onSurface.copy(alpha = 0.1f), CardShape)) {
        Column {
            ProfileBanner(Modifier.fillMaxWidth(), viewer.bannerUrl, viewer.bannerCrop)
            Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(top = 8.dp).background(colors.surface, RoundedCornerShape(30)).padding(4.dp)) {
                    UserAvatar(viewer.avatarUrl, Modifier.size(64.dp), hat = true)
                }
                Column(Modifier.padding(top = 8.dp)) {
                    PaintedName(viewer.displayName.ifBlank { viewer.handle }, viewer.paint?.definition, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("@${viewer.handle}", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
        ProfileSnow()
    }
}

/** Darker towards the edges, like a photo of something small. */
private fun Modifier.vignette(strength: Float) = drawWithContent {
    drawContent()
    drawRect(Brush.radialGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = strength), center = center, radius = size.maxDimension * 0.62f))
}

/** The badge where it sits on the profile, from close up. */
@Composable
private fun BadgePreview(viewer: SessionUser, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().height(260.dp).clip(CardShape).background(colors.background).border(1.dp, colors.onSurface.copy(alpha = 0.1f), CardShape).vignette(0.4f)) {
        Column(
            Modifier
                .align(Alignment.Center)
                .wrapContentSize(unbounded = true)
                .graphicsLayer {
                    rotationX = 14f
                    rotationY = -22f
                    cameraDistance = 14f
                },
        ) {
            PaintedName(viewer.displayName.ifBlank { viewer.handle }, viewer.paint?.definition, style = TextStyle(fontSize = 34.sp), fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("@${viewer.handle}", fontSize = 22.sp, lineHeight = 30.sp, color = colors.onSurfaceVariant)
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(top = 10.dp)) {
                Box(
                    Modifier.size(128.dp).background(Brush.radialGradient(listOf(Color(0x80F6CD6E), Color.Transparent))),
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceVariant)
                        .border(1.5.dp, colors.onSurface.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
                        .padding(10.dp),
                ) { AsyncImage("file:///android_asset/badges/christmas.svg", null, Modifier.size(56.dp)) }
            }
        }
    }
}

/** The viewer's name with their star, from close up. */
@Composable
internal fun StarPreview(viewer: SessionUser, tier: EveTier, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().height(230.dp).clip(CardShape).background(colors.surface).border(1.dp, colors.onSurface.copy(alpha = 0.1f), CardShape).vignette(0.35f)) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                rotationX = 9f
                rotationY = -15f
                rotationZ = -2f
                scaleX = 1.12f
                scaleY = 1.12f
                cameraDistance = 14f
            },
        ) {
            ProfileBanner(Modifier.fillMaxWidth().graphicsLayer { alpha = 0.9f }, viewer.bannerUrl, viewer.bannerCrop)
            Column(Modifier.padding(start = 44.dp, top = 64.dp)) {
                Box(Modifier.background(colors.surface, RoundedCornerShape(30)).padding(5.dp)) { UserAvatar(viewer.avatarUrl, Modifier.size(64.dp), hat = true) }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaintedName(
                        viewer.displayName.ifBlank { viewer.handle },
                        viewer.paint?.definition,
                        style = TextStyle(fontSize = 32.sp),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    EveStarArt(tier, Modifier.size(42.dp))
                }
                Text("@${viewer.handle}", fontSize = 16.sp, color = colors.onSurfaceVariant)
            }
        }
    }
}
