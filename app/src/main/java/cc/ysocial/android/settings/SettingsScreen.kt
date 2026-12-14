package cc.ysocial.android.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.ui.theme.YsocialTheme
import cc.ysocial.android.share.SiteLinksSetting

/** The list of settings sections, with the build and source-code labels at the bottom. */
@Composable
fun SettingsScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSectionClick: (SettingsSection) -> Unit = {},
    onSignOut: (() -> Unit)? = null,
) {
    SettingsPage(title = stringResource(R.string.settings), onBack = onClose, modifier = modifier) {
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SettingsSection.entries.forEach { section ->
                SettingsRow(
                    title = stringResource(section.title),
                    icon = painterResource(section.icon),
                    onClick = { onSectionClick(section) },
                )
            }
            SiteLinksSetting()
            if (onSignOut != null) {
                SettingsRow(
                    title = stringResource(R.string.sign_out),
                    icon = painterResource(LucideR.drawable.lucide_ic_log_out),
                    onClick = onSignOut,
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BuildLabel()
            SourceCodeLabel()
        }
    }
}

@Preview(name = "Settings", showBackground = true)
@Composable
fun SettingsScreenPreview() {
    YsocialTheme {
        SettingsScreen(onClose = {})
    }
}

@Preview(name = "Settings · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun SettingsScreenDarkPreview() {
    YsocialTheme(darkTheme = true) {
        SettingsScreen(onClose = {})
    }
}
