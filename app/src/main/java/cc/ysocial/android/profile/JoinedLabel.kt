package cc.ysocial.android.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "Joined November 2026" with a calendar icon, small and muted like the web profile. */
@Composable
fun JoinedLabel(joined: Date, modifier: Modifier = Modifier) {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    val month = remember(joined, locale) {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMMyyyy")
        SimpleDateFormat(pattern, locale).format(joined)
    }
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(LucideR.drawable.lucide_ic_calendar_days),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(R.string.joined, month),
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}
