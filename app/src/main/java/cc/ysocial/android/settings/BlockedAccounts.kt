package cc.ysocial.android.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.PostAuthor
import cc.ysocial.android.relations.RelationsController
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.contract.BlockedUser
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import androidx.compose.ui.semantics.contentDescription
import cc.ysocial.android.ui.components.PaintedName

/**
 * Who the viewer blocked, like the web's blocked accounts dialog. Someone unblocked here stays in
 * the list, so it can be undone.
 */
@Composable
internal fun BlockedAccounts(relations: RelationsController) {
    var users by remember { mutableStateOf<List<BlockedUser>?>(null) }
    var error by remember { mutableStateOf<ApiError?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = null
        try {
            users = relations.blockedUsers()
        } catch (failure: ApiError) {
            error = failure
        }
    }
    val openProfile = LocalOpenProfile.current
    val loaded = users
    val failure = error
    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.blocked_accounts_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        when {
            loaded == null && failure == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            loaded == null -> Column(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "${stringResource(R.string.blocked_accounts_failed)} (${failure?.traceCode})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.try_again)) }
            }
            loaded.isEmpty() -> NoBlockedAccounts()
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(loaded, key = { it.id }) { user ->
                    BlockedRow(
                        user = user,
                        blocked = relations.isBlocked(user.id),
                        onClick = openProfile?.let { open -> { open(user.handle) } },
                        onToggle = { blocked ->
                            relations.block(PostAuthor(user.displayName, user.handle, user.avatarUrl, user.id, user.paint, user.eveStar), !blocked)
                        },
                    )
                    ProfileDivider()
                }
            }
        }
    }
}

@Composable
private fun BlockedRow(user: BlockedUser, blocked: Boolean, onClick: (() -> Unit)?, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserAvatar(url = user.avatarUrl, modifier = Modifier.size(36.dp))
        Column(Modifier.weight(1f)) {
            PaintedName(
                user.displayName.ifBlank { user.handle },
                user.paint?.definition,
                star = user.eveStar,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                "@${user.handle}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(
            onClick = { onToggle(blocked) },
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(32.dp),
        ) {
            Text(
                stringResource(if (blocked) R.string.unblock else R.string.block),
                style = MaterialTheme.typography.labelMedium,
                color = if (blocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun NoBlockedAccounts() {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(LucideR.drawable.lucide_ic_ban),
            contentDescription = null,
            tint = muted,
            modifier = Modifier
                .padding(bottom = 4.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                .padding(16.dp)
                .size(24.dp),
        )
        Text(stringResource(R.string.blocked_accounts_empty), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text(
            stringResource(R.string.blocked_accounts_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
            textAlign = TextAlign.Center,
        )
    }
}
