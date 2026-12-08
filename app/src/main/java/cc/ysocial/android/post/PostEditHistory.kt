package cc.ysocial.android.post

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.shared.contract.PostVersion
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CancellationException

/** The small history icon on an edited post; tapping it shows every version of the text. */
@Composable
internal fun EditedButton(postId: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val description = stringResource(R.string.post_edited_show_history)
    Box(
        modifier
            .size(20.dp)
            .clip(CircleShape)
            .clickable { open = true }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(LucideR.drawable.lucide_ic_history), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) EditHistoryDialog(postId, onDismiss = { open = false })
}

/** Every version of a post's text, newest (the current one) first. */
@Composable
private fun EditHistoryDialog(postId: String, onDismiss: () -> Unit) {
    val media = LocalPostMedia.current ?: return
    var versions by remember(postId) { mutableStateOf<List<PostVersion>?>(null) }
    var failed by rememberSaveable(postId) { mutableStateOf(false) }
    LaunchedEffect(postId) {
        try {
            versions = media.edits(postId).versions
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.post_edit_history)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.post_close)) } },
        text = {
            val list = versions
            when {
                failed -> Text(stringResource(R.string.post_edit_history_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                list == null -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(2) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SkeletonLine(Modifier.width(96.dp).height(12.dp))
                            SkeletonLine(Modifier.fillMaxWidth().height(16.dp))
                            SkeletonLine(Modifier.fillMaxWidth(0.66f).height(16.dp))
                        }
                    }
                }
                else -> LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    itemsIndexed(list) { index, version -> VersionCard(version, current = index == 0) }
                }
            }
        },
    )
}

@Composable
private fun VersionCard(version: PostVersion, current: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(12.dp),
    ) {
        Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                timeAgo(version.atMillis),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (current) {
                Text(
                    stringResource(R.string.post_edit_current),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        if (version.content.isEmpty()) {
            Text(stringResource(R.string.post_edit_no_caption), style = PostTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(version.content, style = PostTextStyle)
        }
    }
}

@Composable
private fun SkeletonLine(modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
}
