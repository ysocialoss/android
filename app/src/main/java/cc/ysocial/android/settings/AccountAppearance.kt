package cc.ysocial.android.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.R
import cc.ysocial.android.auth.AuthState
import cc.ysocial.android.auth.SessionController
import cc.ysocial.android.auth.authErrorMessage
import androidx.compose.ui.res.painterResource
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.advent.LocalAdvent
import cc.ysocial.android.advent.AdventRewardSettings

/** The part of Appearance that's saved with the account, so it's the same on every device. */
@Composable
internal fun AccountAppearance(session: SessionController, onNavigation: () -> Unit) {
    val user = (session.state as? AuthState.Active)?.session?.user ?: return
    SettingsRow(
        title = stringResource(R.string.navigation_customize),
        description = stringResource(R.string.navigation_customize_body),
        icon = painterResource(LucideR.drawable.lucide_ic_panel_bottom),
        onClick = onNavigation,
    )
    SettingsGroupTitle(stringResource(R.string.name_paints))
    SettingsSwitch(
        title = stringResource(R.string.name_paints_off),
        checked = user.namePaintsDisabled,
        enabled = !session.busy,
        onChange = session::setNamePaintsDisabled,
    )
    SettingsSwitch(
        title = stringResource(R.string.name_paints_still),
        checked = user.namePaintAnimationsDisabled,
        enabled = !session.busy,
        onChange = session::setNamePaintAnimationsDisabled,
    )
    session.actionError?.let { SettingsError(authErrorMessage(it)) }
    LocalAdvent.current?.let { AdventRewardSettings(it, onStarChanged = session::reloadQuietly) }
}
