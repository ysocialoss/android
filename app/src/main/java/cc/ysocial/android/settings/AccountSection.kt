package cc.ysocial.android.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.account.AccountApis
import cc.ysocial.android.dm.DmController
import cc.ysocial.android.navigation.SignedInAccount
import cc.ysocial.android.push.PushController
import cc.ysocial.android.R
import cc.ysocial.shared.contract.Profile
import cc.ysocial.shared.network.ApiError
import cc.ysocial.android.auth.SessionController

/**
 * A section of the settings that's about the signed-in account. Waiting for approval, an account
 * can only change its profile, delete itself and get its data, as on the web.
 */
@Composable
fun AccountSection(
    section: SettingsSection,
    session: SessionController,
    account: SignedInAccount?,
    approved: Boolean,
    apis: AccountApis,
    cached: Profile?,
    /** Changes when the profile was edited, to load it again. */
    edits: Int,
    dm: DmController,
    push: PushController,
    onSignIn: () -> Unit,
    onEditProfile: () -> Unit,
    onProfileChanged: () -> Unit,
    onBlockedAccounts: () -> Unit,
    onModeration: () -> Unit,
    onNavigation: () -> Unit,
    onDeleted: () -> Unit,
) {
    val waiting = !approved && (section == SettingsSection.Connections || section == SettingsSection.Notifications)
    when {
        section == SettingsSection.Appearance -> AccountAppearance(session, onNavigation)
        account == null -> SettingsClosed(stringResource(R.string.settings_sign_in), onSignIn)
        waiting -> SettingsClosed(stringResource(R.string.settings_waitlist))
        section == SettingsSection.Account -> {
            var profile by remember(account.handle) { mutableStateOf(cached) }
            LaunchedEffect(account.handle, edits) {
                try {
                    profile = apis.profiles.card(account.handle).profile
                } catch (_: ApiError) {
                    // What the session knows is shown instead.
                }
            }
            if (approved) StatusSetting()
            AccountSettings(apis, account, profile, approved, onEditProfile, onDeleted)
        }
        section == SettingsSection.Connections -> ConnectionsSettings(apis, Modifier.padding(horizontal = 16.dp), onProfileChanged)
        section == SettingsSection.Notifications -> NotificationSettings(apis.notifications, push)
        section == SettingsSection.Privacy -> PrivacySettings(apis, dm, approved, onBlockedAccounts, onModeration)
    }
}
