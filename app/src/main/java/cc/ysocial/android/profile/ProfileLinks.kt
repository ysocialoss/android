package cc.ysocial.android.profile

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import cc.ysocial.android.settings.look
import cc.ysocial.android.share.openInBrowser
import cc.ysocial.shared.api.ConnectionProvider
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.contract.Profile
import cc.ysocial.shared.network.ApiError
import cc.ysocial.shared.network.MediaUrl
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import java.text.DateFormat
import java.time.Instant
import java.util.Date
import kotlinx.coroutines.delay

/** Their accounts elsewhere and their websites; a tap opens one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileLinks(profile: Profile, modifier: Modifier = Modifier) {
    val github = profile.github?.takeIf { it.login.isNotEmpty() }
    if (github == null && profile.connections.isEmpty() && profile.domains.isEmpty()) return
    val context = LocalContext.current
    val text = MaterialTheme.colorScheme.onSurface
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (github != null) {
            LinkChip(github.login, stringResource(R.string.provider_github), { openInBrowser(context, "https://github.com/${github.login}") }) {
                Icon(painterResource(LucideR.drawable.lucide_ic_github), null, Modifier.size(16.dp), tint = text)
            }
        }
        profile.connections.forEach { connection ->
            val look = connection.provider.look
            LinkChip(connection.displayName.ifBlank { connection.username }, stringResource(look.label), { openInBrowser(context, connection.profileUrl) }) {
                Icon(painterResource(look.icon), null, Modifier.size(16.dp), tint = look.color ?: text)
            }
        }
        profile.domains.forEach { domain ->
            LinkChip(domain, stringResource(R.string.profile_website), { openInBrowser(context, "https://$domain") }) {
                var iconless by remember(domain) { mutableStateOf(false) }
                if (iconless) Icon(painterResource(LucideR.drawable.lucide_ic_globe), null, Modifier.size(16.dp), tint = text)
                else AsyncImage(
                    model = MediaUrl.resolve(BuildConfig.API_URL, "/api/domains/icon/$domain"),
                    contentDescription = null,
                    onError = { iconless = true },
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun LinkChip(name: String, place: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(CircleShape)
            .border(1.dp, colors.outlineVariant, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = place }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon()
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
    }
}

/** The Twitch login of [profile] while they're live there; asked again every minute. */
@Composable
internal fun rememberTwitchLive(api: ProfilesApi, profile: Profile?): String? {
    val handle = profile?.handle?.takeIf { profile.connections.any { it.provider == ConnectionProvider.Twitch } }
    var login by remember(handle) { mutableStateOf<String?>(null) }
    LaunchedEffect(handle) {
        while (handle != null) {
            try {
                login = api.twitchLive(listOf(handle)).let { live -> live[handle] ?: live.values.firstOrNull() }
            } catch (_: ApiError) {
                // As it was; the next round asks again.
            }
            delay(60_000)
        }
    }
    return login
}

/** Next to the name while they're live; opens their channel. */
@Composable
internal fun LiveOnTwitch(login: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(
        modifier
            .clip(CircleShape)
            .clickable(role = Role.Button) { openInBrowser(context, "https://www.twitch.tv/$login") }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val purple = Color(0xFF9146FF)
        Icon(painterResource(LucideR.drawable.lucide_ic_tv), stringResource(R.string.twitch_live), Modifier.size(18.dp), tint = purple)
        Text(stringResource(R.string.twitch_live_short), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = purple)
    }
}

/** Instead of the posts of a banned account: why, when, and who did it. */
@Composable
internal fun BanDetails(profile: Profile, onOpenProfile: ((String) -> Unit)?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, colors.error.copy(alpha = 0.3f), MaterialTheme.shapes.medium)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(LucideR.drawable.lucide_ic_ban), null, Modifier.size(18.dp), tint = colors.error)
            Text(stringResource(R.string.profile_banned), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        profile.banReason?.takeIf { it.isNotBlank() }?.let { BanDetail(stringResource(R.string.ban_reason), it) }
        val at = profile.bannedAt?.let { runCatching { Date.from(Instant.parse(it)) }.getOrNull() }
        if (at != null) {
            BanDetail(stringResource(R.string.ban_when), DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(at))
        }
        val handle = profile.bannedByProfileHandle
        BanDetail(
            stringResource(R.string.ban_by),
            profile.bannedBy ?: stringResource(R.string.moderation_team),
            onClick = if (handle != null && onOpenProfile != null) ({ onOpenProfile(handle) }) else null,
        )
    }
}

@Composable
internal fun BanDetail(label: String, value: String, onClick: (() -> Unit)? = null) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (onClick != null) FontWeight.Medium else null,
            textDecoration = if (onClick != null) TextDecoration.Underline else null,
            modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        )
    }
}
