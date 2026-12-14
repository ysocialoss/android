package cc.ysocial.android.profile

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.contract.FollowState

/**
 * "Follow" (or "Follow back" when they follow the viewer), filled; "Following" (or "Friends"), outlined, once the
 * viewer follows them. Tapping either toggles. [compact] is the smaller size for list rows.
 */
@Composable
fun FollowButton(
    following: Boolean,
    followsYou: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val height = if (compact) 32.dp else 36.dp
    val padding = PaddingValues(horizontal = if (compact) 12.dp else 16.dp)
    val style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
    if (following) {
        OutlinedButton(onClick = onClick, enabled = enabled, contentPadding = padding, modifier = modifier.height(height)) {
            Text(stringResource(if (followsYou) R.string.friends else R.string.connections_following), style = style)
        }
    } else {
        Button(onClick = onClick, enabled = enabled, contentPadding = padding, modifier = modifier.height(height)) {
            Text(stringResource(if (followsYou) R.string.follow_back else R.string.follow), style = style)
        }
    }
}

/** Follows or unfollows [handle], as [follow] says. */
internal suspend fun ProfilesApi.setFollowing(handle: String, follow: Boolean): FollowState =
    if (follow) follow(handle) else unfollow(handle)
