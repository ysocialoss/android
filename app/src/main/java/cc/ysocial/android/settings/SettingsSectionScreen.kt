package cc.ysocial.android.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalPostInteractions
import cc.ysocial.android.relations.LocalRelations
import cc.ysocial.android.ui.theme.YsocialTheme

/** One section's page. Appearance and, signed in, the blocked accounts are built so far; the rest say so. */
@Composable
fun SettingsSectionScreen(
    section: SettingsSection,
    appearance: AppearanceSettings,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPage(title = stringResource(section.title), onBack = onBack, modifier = modifier) {
        val relations = LocalRelations.current
        val canBlock = LocalPostInteractions.current?.canReply == true
        when {
            section == SettingsSection.Appearance -> AppearanceSettingsContent(appearance)
            section == SettingsSection.Privacy && relations != null && canBlock -> BlockedAccounts(relations)
            else -> Box(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.not_implemented),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Preview(name = "Section placeholder", showBackground = true)
@Composable
fun SettingsPlaceholderPreview() {
    YsocialTheme {
        SettingsSectionScreen(
            section = SettingsSection.Account,
            appearance = remember { AppearanceSettings.inMemory() },
            onBack = {},
        )
    }
}
