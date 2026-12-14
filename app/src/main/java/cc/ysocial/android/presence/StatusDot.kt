package cc.ysocial.android.presence

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.PresenceStatus

@get:StringRes
val PresenceStatus.label: Int
    get() = when (this) {
        PresenceStatus.Online -> R.string.status_online
        PresenceStatus.Idle -> R.string.status_idle
        PresenceStatus.DoNotDisturb -> R.string.status_dnd
        PresenceStatus.Offline -> R.string.status_offline
    }

/** A full dot, a moon, a "no entry" sign or a ring, so it's not only the colour that tells them apart. */
@Composable
fun StatusIndicator(status: PresenceStatus, modifier: Modifier = Modifier) {
    val offline = if (isSystemInDarkTheme()) Color(0xFF71717A) else Color(0xFFA1A1AA)
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val unit = size.minDimension / 10
        val center = Offset(5 * unit, 5 * unit)
        when (status) {
            PresenceStatus.Online -> drawCircle(Color(0xFF22C55E), 5 * unit, center)
            PresenceStatus.Idle -> {
                drawCircle(Color(0xFFFCD34D), 5 * unit, center)
                drawCircle(Color.Black, 3.5f * unit, Offset(7.6f * unit, 2.6f * unit), blendMode = BlendMode.Clear)
            }
            PresenceStatus.DoNotDisturb -> {
                drawCircle(Color(0xFFB9484A), 5 * unit, center)
                drawRoundRect(
                    Color.Black,
                    Offset(1.9f * unit, 3.9f * unit),
                    Size(6.2f * unit, 2.2f * unit),
                    CornerRadius(1.1f * unit),
                    blendMode = BlendMode.Clear,
                )
            }
            PresenceStatus.Offline -> drawCircle(offline, 3.7f * unit, center, style = Stroke(2.6f * unit))
        }
    }
}

/** A profile picture of [size] with the person's status at its corner, on [background]. */
@Composable
fun StatusAvatar(
    url: String?,
    userId: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.background,
) {
    Box(modifier.size(size)) {
        UserAvatar(url, Modifier.fillMaxSize())
        if (userId != null) StatusBadge(userId, size, background)
    }
}

/** The status of [userId] at the corner of a picture of [avatar]. Nothing while it isn't known. */
@Composable
fun BoxScope.StatusBadge(userId: String, avatar: Dp, background: Color = MaterialTheme.colorScheme.background) {
    val presence = LocalPresence.current ?: return
    DisposableEffect(presence, userId) {
        presence.watch(userId)
        onDispose { presence.unwatch(userId) }
    }
    val status = presence.statusOf(userId) ?: return
    val label = stringResource(status.label)
    val size = (avatar * 0.36f).coerceAtLeast(12.dp)
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .offset(x = avatar * 0.06f, y = avatar * 0.06f)
            .size(size)
            .background(background, CircleShape)
            .padding(size * 0.15f)
            .semantics { contentDescription = label },
    ) { StatusIndicator(status, Modifier.fillMaxSize()) }
}
