package cc.ysocial.android.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import cc.ysocial.android.R
import cc.ysocial.android.ui.theme.YsocialTheme
import androidx.compose.ui.semantics.role
import cc.ysocial.android.celebrations.LocalCelebrations
import cc.ysocial.android.celebrations.LogoPicker

@Composable
internal fun AppearanceSettingsContent(appearance: AppearanceSettings) {
    Column {
        SettingsGroupTitle(stringResource(R.string.theme))
        Column(modifier = Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { mode ->
                val selected = appearance.themeMode == mode
                ListItem(
                    headlineContent = { Text(text = stringResource(mode.label)) },
                    leadingContent = { RadioButton(selected = selected, onClick = null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                    modifier = Modifier.selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { appearance.updateThemeMode(mode) },
                    ),
                )
            }
        }
        ListItem(
            headlineContent = { Text(text = stringResource(R.string.oled_dark)) },
            supportingContent = { Text(text = stringResource(R.string.oled_dark_description)) },
            trailingContent = { Switch(checked = appearance.oledDark, onCheckedChange = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
            modifier = Modifier.toggleable(
                value = appearance.oledDark,
                role = Role.Switch,
                onValueChange = appearance::updateOledDark,
            ),
        )
        LocalCelebrations.current?.let { LogoPicker(it) }
    }
}

@Preview(name = "Appearance", showBackground = true)
@Composable
fun AppearancePreview() {
    // Interactive mode: the radio buttons and switch work, in memory only.
    val appearance = remember { AppearanceSettings.inMemory() }
    YsocialTheme(darkTheme = appearance.isDark(), oledBlack = appearance.oledDark) {
        SettingsSectionScreen(section = SettingsSection.Appearance, appearance = appearance, onBack = {})
    }
}

@Preview(name = "Appearance · dark OLED", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun AppearanceOledPreview() {
    val appearance = remember { AppearanceSettings.inMemory(ThemeMode.Dark, oledDark = true) }
    YsocialTheme(darkTheme = true, oledBlack = true) {
        SettingsSectionScreen(section = SettingsSection.Appearance, appearance = appearance, onBack = {})
    }
}
