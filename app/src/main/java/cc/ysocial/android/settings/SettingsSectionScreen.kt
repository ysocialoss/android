package cc.ysocial.android.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.ui.text.style.TextAlign

/** One section's page. Appearance is the same for everyone; [content] shows the others, about the account. */
@Composable
fun SettingsSectionScreen(
    section: SettingsSection,
    appearance: AppearanceSettings,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(SettingsSection) -> Unit = {},
) {
    SettingsPage(title = stringResource(section.title), onBack = onBack, modifier = modifier) {
        if (section == SettingsSection.Appearance) {
            AppearanceSettingsContent(appearance)
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) { content(section) }
        }
    }
}

/** Why a section is empty: not signed in, or not approved yet. */
@Composable
internal fun SettingsClosed(text: String, onSignIn: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (onSignIn != null) Button(onClick = onSignIn) { Text(stringResource(R.string.sign_in)) }
    }
}
