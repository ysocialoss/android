package cc.ysocial.android.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import kotlinx.coroutines.launch

/** The shortcuts that aren't in the bar, from its "…" button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HiddenTabsSheet(
    tabs: List<BottomNavTab>,
    open: BottomNavTab?,
    badges: (BottomNavTab) -> Int,
    onSelect: (BottomNavTab) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp).navigationBarsPadding()) {
            Text(
                stringResource(R.string.nav_hidden),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
            )
            tabs.forEach { tab ->
                val unread = badges(tab)
                NavigationDrawerItem(
                    label = { Text(stringResource(tab.label)) },
                    icon = { Icon(painterResource(tab.icon), null, Modifier.size(20.dp)) },
                    badge = if (unread > 0) ({ Badge { Text(if (unread > 99) "99+" else "$unread") } }) else null,
                    selected = tab == open,
                    onClick = {
                        onSelect(tab)
                        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = NavigationDrawerItemDefaults.colors(
                        unselectedContainerColor = Color.Transparent,
                        selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                )
            }
        }
    }
}
