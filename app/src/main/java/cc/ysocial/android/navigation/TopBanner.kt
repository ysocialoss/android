package cc.ysocial.android.navigation

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Something about the account that has to be seen, across the top of the main screen. */
class TopBanner(
    @DrawableRes val icon: Int,
    val title: String,
    val body: String? = null,
    val action: String? = null,
    /** Something's wrong, rather than just worth knowing. */
    val serious: Boolean = false,
    val onAction: () -> Unit = {},
)

/** The banners one below the other, under the status bar. */
@Composable
internal fun TopBanners(banners: List<TopBanner>) {
    val colors = MaterialTheme.colorScheme
    if (banners.isEmpty()) return
    // The first one's colour runs behind the status bar.
    Surface(color = if (banners.first().serious) colors.errorContainer else colors.surfaceContainer) {
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            banners.forEachIndexed { index, banner ->
                if (index > 0) HorizontalDivider()
                Surface(color = if (banner.serious) colors.errorContainer else colors.surfaceContainer) { BannerRow(banner) }
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun BannerRow(banner: TopBanner) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = if (banner.action != null) 4.dp else 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(banner.icon), contentDescription = null, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(banner.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (banner.body != null) {
                Text(banner.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (banner.action != null) TextButton(onClick = banner.onAction) { Text(banner.action) }
    }
}
