package cc.ysocial.android.post

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.ui.components.paintedSpan

/** "whz reposted" above a post on the Reposts tab, lined up with the post text. */
@Composable
internal fun RepostHeader(by: PostAuthor) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.padding(start = AvatarSize + 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(LucideR.drawable.lucide_ic_repeat_2),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        val nameStyle = paintedSpan(by.paint?.definition, by.displayName, MaterialTheme.typography.bodySmall, FontWeight.Medium)
        Text(
            text = buildAnnotatedString {
                withStyle(nameStyle) { append(by.displayName) }
                append(" ")
                append(stringResource(R.string.reposted))
            },
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
