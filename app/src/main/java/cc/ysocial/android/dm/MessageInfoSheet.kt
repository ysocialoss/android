package cc.ysocial.android.dm

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.PaintedName
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.contract.User
import cc.ysocial.shared.dm.ConversationContext
import cc.ysocial.shared.dm.DmMessage
import com.composables.icons.lucide.R as LucideR
import kotlin.time.Instant

/** Who has read one of the viewer's messages, and who hasn't yet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageInfoSheet(message: DmMessage, context: ConversationContext, receiptsOn: Boolean, onDismiss: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val readers = message.readBy.filter { it.userId != context.self.id }.sortedBy { it.readAt }
    // People who joined later never got it.
    val waiting = context.others.filter { person ->
        person.joinedSequence.toLong() < message.sequenceNumber && readers.none { it.userId == person.id }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Text(stringResource(R.string.dm_info), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.dm_info_sent, messageTime(message.createdAtMillis)),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            )
            if (!receiptsOn) {
                Text(stringResource(R.string.dm_info_off), style = MaterialTheme.typography.bodyMedium, color = muted)
                return@Column
            }
            if (readers.isNotEmpty()) {
                Section(stringResource(R.string.dm_info_read), LucideR.drawable.lucide_ic_check_check)
                readers.forEach { reader ->
                    context.userOf(reader.userId)?.let { PersonLine(it, messageTime(Instant.parse(reader.readAt).toEpochMilliseconds())) }
                }
            }
            if (waiting.isNotEmpty()) {
                Section(stringResource(R.string.dm_info_unread), LucideR.drawable.lucide_ic_check)
                waiting.forEach { PersonLine(it.toUser(), null) }
                Text(stringResource(R.string.dm_info_note), style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun Section(title: String, icon: Int) {
    Row(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PersonLine(person: User, time: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(person.avatarUrl, Modifier.size(36.dp))
        Spacer(Modifier.width(12.dp))
        PaintedName(
            person.displayName,
            person.paint?.definition,
            star = person.eveStar,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (time != null) Text(time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
