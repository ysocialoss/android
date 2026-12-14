package cc.ysocial.android.celebrations

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.settings.SettingsGroupTitle

/** The logos to choose from, as they look. */
@Composable
fun LogoPicker(celebrations: CelebrationsController) {
    val today = celebrations.automatic
    val options = buildList {
        add(
            LogoOption(
                BrandingChoice.Automatic,
                today,
                stringResource(R.string.branding_automatic),
                if (today != null) stringResource(R.string.branding_today, stringResource(today.label)) else stringResource(R.string.branding_automatic_when),
            ),
        )
        add(LogoOption(BrandingChoice.Main, null, stringResource(R.string.branding_main), stringResource(R.string.branding_main_when)))
        Branding.choices.forEach {
            add(LogoOption(BrandingChoice.Always(it), it, stringResource(it.label), stringResource(it.occasion)))
        }
    }
    SettingsGroupTitle(stringResource(R.string.branding))
    Column(
        Modifier.padding(horizontal = 16.dp).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { option ->
                    LogoCard(option, celebrations.choice == option.choice, Modifier.weight(1f)) { celebrations.choose(option.choice) }
                }
            }
        }
        Text(
            stringResource(R.string.branding_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

private class LogoOption(val choice: BrandingChoice, val branding: Branding?, val label: String, val detail: String)

@Composable
private fun LogoCard(option: LogoOption, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .clip(shape)
            .background(colors.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Box(
            Modifier.fillMaxWidth().height(72.dp).background(colors.surfaceVariant.copy(alpha = 0.6f)).padding(top = 8.dp),
            contentAlignment = Alignment.Center,
        ) { Wordmark(option.branding, width = 88.dp) }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(option.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(option.detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
