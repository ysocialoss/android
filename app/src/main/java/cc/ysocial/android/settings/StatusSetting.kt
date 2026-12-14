package cc.ysocial.android.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.presence.LocalPresence
import cc.ysocial.android.presence.StatusIndicator
import cc.ysocial.android.presence.StatusSheet
import cc.ysocial.android.presence.label
import com.composables.icons.lucide.R as LucideR

/** The status friends see, and a sheet to change it. */
@Composable
internal fun StatusSetting() {
    val presence = LocalPresence.current ?: return
    var picking by rememberSaveable { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.status)) },
        supportingContent = { Text(stringResource(presence.chosen.label)) },
        leadingContent = { Box(Modifier.size(24.dp), Alignment.Center) { StatusIndicator(presence.chosen, Modifier.size(14.dp)) } },
        trailingContent = { Icon(painterResource(LucideR.drawable.lucide_ic_chevron_right), null) },
        modifier = Modifier.clickable { picking = true },
    )
    if (picking) StatusSheet(presence) { picking = false }
}
