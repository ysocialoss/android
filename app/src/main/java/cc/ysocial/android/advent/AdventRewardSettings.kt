package cc.ysocial.android.advent

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.interactionErrorMessage
import cc.ysocial.android.settings.SettingsError
import cc.ysocial.android.settings.SettingsGroupTitle
import cc.ysocial.android.settings.SettingsSwitch
import cc.ysocial.android.ui.components.EveStarArt
import cc.ysocial.android.ui.components.EveTier
import cc.ysocial.android.ui.components.LocalEveStarSince
import cc.ysocial.shared.contract.AdventDay
import cc.ysocial.shared.contract.AdventReward

/** Which Advent rewards others see. Nothing for people who have none. */
@Composable
internal fun AdventRewardSettings(advent: AdventController, onStarChanged: () -> Unit) {
    val rewards = advent.rewards ?: return
    val since = LocalEveStarSince.current
    // A star is shown until the February after its Christmas.
    val stars = rewards.filter { it.day == AdventDay.EVE && it.year >= since }
    val badges = rewards.filter { it.day == AdventDay.BADGE }
    val effects = rewards.filter { it.day == AdventDay.FRAME || it.day == AdventDay.SNOW }.sortedWith(compareBy({ -it.day }, { it.year }))
    if (stars.isNotEmpty() || badges.isNotEmpty()) {
        SettingsGroupTitle(stringResource(R.string.badges))
        stars.forEach {
            val tier = EveTier.of(it.doorsOpened ?: 0)
            RewardSwitch(
                advent, it,
                title = stringResource(R.string.advent_show_star, stringResource(tier.label)),
                description = stringResource(R.string.advent_show_star_until, it.year + 1),
                icon = { EveStarArt(tier, Modifier.size(24.dp)) },
                onSaved = onStarChanged,
            )
        }
        badges.forEach { RewardSwitch(advent, it, stringResource(R.string.advent_show_badge), stringResource(R.string.badge_christmas, it.year.toString())) }
    }
    if (effects.isNotEmpty()) {
        SettingsGroupTitle(stringResource(R.string.profile_effects))
        effects.forEach {
            RewardSwitch(advent, it, stringResource(if (it.day == AdventDay.FRAME) R.string.advent_show_frame else R.string.advent_show_snow), stringResource(R.string.badge_christmas, it.year.toString()))
        }
    }
    advent.error?.let { SettingsError(interactionErrorMessage(it)) }
}

@Composable
private fun RewardSwitch(
    advent: AdventController,
    reward: AdventReward,
    title: String,
    description: String,
    icon: (@Composable () -> Unit)? = null,
    onSaved: () -> Unit = {},
) = SettingsSwitch(title = title, description = description, icon = icon, checked = reward.enabled, onChange = { advent.toggle(reward, it, onSaved) })
