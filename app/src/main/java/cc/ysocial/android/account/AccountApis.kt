package cc.ysocial.android.account

import cc.ysocial.shared.api.AccountApi
import cc.ysocial.shared.api.FeedApi
import cc.ysocial.shared.api.GifsApi
import cc.ysocial.shared.api.InvitesApi
import cc.ysocial.shared.api.LinkedAccountsApi
import cc.ysocial.shared.api.NotificationSettingsApi
import cc.ysocial.shared.api.PaintsApi
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.api.VoiceChatsApi
import io.ktor.client.HttpClient
import cc.ysocial.shared.api.ModerationApi

/** The API calls behind editing the profile and the account's settings. */
class AccountApis(
    client: HttpClient,
    /** The session token, for pages that need it as a cookie ([SignedInBrowser]). */
    val token: () -> String?,
) {
    val account = AccountApi(client)
    val profiles = ProfilesApi(client)
    val paints = PaintsApi(client)
    val gifs = GifsApi(client)
    val links = LinkedAccountsApi(client)
    val invites = InvitesApi(client)
    val feed = FeedApi(client)
    val notifications = NotificationSettingsApi(client)
    val voiceChats = VoiceChatsApi(client)
    val moderation = ModerationApi(client)
}
