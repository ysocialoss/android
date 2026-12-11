package cc.ysocial.android.changelog

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.shared.contract.ChangelogCategory
import cc.ysocial.shared.contract.ChangelogEntry
import cc.ysocial.shared.contract.ChangelogRelease
import com.composables.icons.lucide.R as LucideR
import java.text.DateFormat
import java.util.Date

/** The web's category pills: the same Tailwind hues, light and dark. */
private class CategoryStyle(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    val lightSurface: Color,
    val lightContent: Color,
    val darkSurface: Color,
    val darkContent: Color,
    val rule: Color,
)

private val ChangelogCategory.style: CategoryStyle
    get() = when (this) {
        ChangelogCategory.New -> CategoryStyle(
            R.string.changelog_new, LucideR.drawable.lucide_ic_sparkles,
            Color(0xFFD1FAE5), Color(0xFF065F46), Color(0xFF022C22), Color(0xFF6EE7B7), Color(0xFF10B981),
        )
        ChangelogCategory.Improved -> CategoryStyle(
            R.string.changelog_improved, LucideR.drawable.lucide_ic_arrow_up,
            Color(0xFFE0F2FE), Color(0xFF075985), Color(0xFF082F49), Color(0xFF7DD3FC), Color(0xFF0EA5E9),
        )
        ChangelogCategory.Fixed -> CategoryStyle(
            R.string.changelog_fixed, LucideR.drawable.lucide_ic_bug,
            Color(0xFFFEF3C7), Color(0xFF92400E), Color(0xFF451A03), Color(0xFFFCD34D), Color(0xFFF59E0B),
        )
        ChangelogCategory.Removed -> CategoryStyle(
            R.string.changelog_removed, LucideR.drawable.lucide_ic_trash_2,
            Color(0xFFFFE4E6), Color(0xFF9F1239), Color(0xFF4C0519), Color(0xFFFDA4AF), Color(0xFFF43F5E),
        )
        ChangelogCategory.Technical -> CategoryStyle(
            R.string.changelog_technical, LucideR.drawable.lucide_ic_wrench,
            Color(0xFFEDE9FE), Color(0xFF5B21B6), Color(0xFF2E1065), Color(0xFFC4B5FD), Color(0xFF8B5CF6),
        )
    }

private val isDark: Boolean
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** "5 December 2026", in the phone's language. */
internal fun releaseDate(millis: Long): String = DateFormat.getDateInstance(DateFormat.LONG).format(Date(millis))

/**
 * One build as a card: its version (with a "Latest" badge on the newest) and date, then its
 * entries by category, each category with its coloured pill and a rule in that colour down the side.
 */
@Composable
internal fun ReleaseCard(release: ChangelogRelease, latest: Boolean, modifier: Modifier = Modifier) {
    EntriesCard(
        label = stringResource(R.string.whats_new_version, release.tag),
        badge = if (latest) stringResource(R.string.changelog_latest) else null,
        date = releaseDate(release.createdAtMillis),
        groups = release.groups.map { it.category to it.entries },
        modifier = modifier,
    )
}

@Composable
internal fun EntriesCard(
    label: String?,
    badge: String?,
    date: String?,
    groups: List<Pair<ChangelogCategory, List<ChangelogEntry>>>,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            // Without a label, the date is the title.
            val title = label ?: date
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() },
                        )
                        if (badge != null) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.padding(start = 8.dp)) {
                                Text(
                                    badge,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (label != null && date != null) {
                        Text(date, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            groups.forEach { (category, entries) -> CategoryGroup(category, entries) }
        }
    }
}

@Composable
private fun CategoryGroup(category: ChangelogCategory, entries: List<ChangelogEntry>) {
    val style = category.style
    val dark = isDark
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (dark) style.darkSurface else style.lightSurface)
                .padding(start = 10.dp, end = 12.dp, top = 5.dp, bottom = 5.dp)
                .semantics { heading() },
        ) {
            val content = if (dark) style.darkContent else style.lightContent
            Icon(painterResource(style.icon), contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(style.label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = content)
        }
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .padding(start = 2.dp)
                    .width(2.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(style.rule.copy(alpha = 0.5f)),
            )
            Column(modifier = Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                entries.forEach { EntryItem(it) }
            }
        }
    }
}

@Composable
private fun EntryItem(entry: ChangelogEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        val points = entry.points
        // One line reads as a sentence; several as a list, which is easier to scan on a phone.
        if (points.size == 1) {
            Text(points[0], style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            points.forEach { point ->
                Row {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        point,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}
