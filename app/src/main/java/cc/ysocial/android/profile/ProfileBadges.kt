package cc.ysocial.android.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import cc.ysocial.shared.contract.Profile
import cc.ysocial.shared.contract.ProfileBadge
import cc.ysocial.shared.network.MediaUrl
import coil3.compose.AsyncImage
import java.text.NumberFormat
import cc.ysocial.shared.contract.AdventCosmetic
import cc.ysocial.shared.contract.AdventDay

/** A badge as it's shown: [model] is its picture, [tinted] for plain icons in the text's colour. */
internal data class ShownBadge(val label: String, val description: String, val model: String, val tinted: Boolean = false, val count: String? = null)

/** The rare ones first, then how much they contributed, then the rest. */
@Composable
internal fun shownBadges(profile: Profile, cosmetics: List<AdventCosmetic> = profile.cosmetics): List<ShownBadge> {
    val contributions = profile.github?.contributionCount ?: 0
    val contributor = if (contributions > 0) {
        val count = NumberFormat.getIntegerInstance().format(contributions)
        ShownBadge(
            stringResource(R.string.badge_contributor, count),
            pluralStringResource(R.plurals.badge_contributions, contributions, count),
            badgeAsset("contributor-count"),
            count = count,
        )
    } else {
        null
    }
    val years = cosmetics.filter { it.day == AdventDay.BADGE }.map { it.year }.sorted()
    val christmas = if (years.isEmpty()) null else ShownBadge(stringResource(R.string.badge_christmas, years.joinToString(", ")), "", badgeAsset("christmas"))
    return remember(profile.badges, contributor, christmas) {
        val (rare, others) = profile.badges.partition { it.rare }
        rare.map { it.shown() } + listOfNotNull(contributor) + others.map { it.shown() } + listOfNotNull(christmas)
    }
}

private fun badgeAsset(name: String) = "file:///android_asset/badges/$name.svg"

private fun ProfileBadge.shown(): ShownBadge {
    val asset = when (key) {
        ProfileBadge.Key.Moderator -> "moderator"
        ProfileBadge.Key.Developer -> "developer"
        ProfileBadge.Key.Og -> "og"
        ProfileBadge.Key.BugHunter -> "bug-hunter"
        ProfileBadge.Key.CommunityContributor -> "community-contributor"
        ProfileBadge.Key.EventWinner -> "event-winner"
        ProfileBadge.Key.Custom -> null
    }
    return ShownBadge(
        label,
        tooltip.takeIf { it != label }.orEmpty(),
        asset?.let(::badgeAsset) ?: MediaUrl.resolve(BuildConfig.API_URL, "/api/profiles/badge-icons/${icon ?: "badge"}").orEmpty(),
        tinted = asset == null,
    )
}

private const val MAX_SHOWN = 5
private val TrayShape = RoundedCornerShape(12.dp)

/** Small pictures in a tray; a tap explains all of them. */
@Composable
internal fun BadgeTray(badges: List<ShownBadge>, modifier: Modifier = Modifier) {
    if (badges.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val shown = if (badges.size <= MAX_SHOWN + 1) badges else badges.take(MAX_SHOWN)
    val label = stringResource(R.string.badges) + ": " + badges.joinToString(", ") { it.label }
    Row(
        modifier
            .clip(TrayShape)
            .background(colors.surfaceVariant.copy(alpha = 0.6f))
            .border(1.dp, colors.onSurface.copy(alpha = 0.1f), TrayShape)
            .clickable(role = Role.Button) { open = true }
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        shown.forEach { BadgeFace(it, 22.dp) }
        if (badges.size > shown.size) {
            Text(
                "+${badges.size - shown.size}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
    if (open) BadgeSheet(badges) { open = false }
}

@Composable
private fun BadgeFace(badge: ShownBadge, size: Dp, withCount: Boolean = true) {
    Row(
        Modifier.defaultMinSize(minWidth = size + 4.dp).height(size + 4.dp).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
    ) {
        AsyncImage(
            model = badge.model,
            contentDescription = null,
            colorFilter = if (badge.tinted) ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant) else null,
            modifier = Modifier.size(if (badge.tinted) size * 0.8f else size),
        )
        if (withCount && badge.count != null) Text(badge.count, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BadgeSheet(badges: List<ShownBadge>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.badges), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            badges.forEach { badge ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box { BadgeFace(badge, 32.dp, withCount = false) }
                    Column {
                        Text(badge.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        if (badge.description.isNotEmpty()) {
                            Text(badge.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
