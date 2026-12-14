package cc.ysocial.android.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.R
import cc.ysocial.android.auth.AuthState
import cc.ysocial.android.auth.SessionController
import cc.ysocial.android.auth.authErrorMessage

/** The part of Appearance that's saved with the account, so it's the same on every device. */
@Composable
internal fun AccountAppearance(session: SessionController) {
    val user = (session.state as? AuthState.Active)?.session?.user ?: return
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
}
