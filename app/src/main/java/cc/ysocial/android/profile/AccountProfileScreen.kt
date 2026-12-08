package cc.ysocial.android.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.R
import cc.ysocial.android.navigation.SignedInAccount
import cc.ysocial.android.post.PostAuthor
import cc.ysocial.android.post.toAuthor
import cc.ysocial.android.post.toPost
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.contract.ProfilePage
import cc.ysocial.shared.network.ApiError
import java.util.Date

/**
 * The signed-in account's profile, loaded from `GET /api/profiles/:handle`. Until it arrives the
 * header shows what the session already knows and the tabs show a spinner.
 */
@Composable
fun AccountProfileScreen(
    account: SignedInAccount,
    api: ProfilesApi,
    onSettingsClick: () -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    var page by remember(account.handle) { mutableStateOf<ProfilePage?>(null) }
    var error by remember(account.handle) { mutableStateOf<ApiError?>(null) }
    LaunchedEffect(account.handle, attempt) {
        error = null
        try {
            page = api.profile(account.handle)
        } catch (failure: ApiError) {
            error = failure
        }
    }

    val loaded = page
    val profile = loaded?.profile
    val failed = error?.takeIf { loaded == null }
    ProfileScreen(
        displayName = profile?.displayName ?: account.displayName,
        handle = profile?.handle ?: account.handle,
        avatarUrl = profile?.avatarUrl ?: account.avatarUrl,
        pronouns = profile?.pronouns ?: account.pronouns,
        bio = profile?.bio.orEmpty(),
        joined = profile?.let { Date(it.createdAtMillis) },
        feed = loaded?.toFeed() ?: ProfileFeed(),
        followerCount = profile?.followerCount ?: 0,
        followingCount = profile?.followingCount ?: 0,
        postCount = profile?.postCount ?: 0,
        onSettingsClick = onSettingsClick,
        loading = loaded == null && error == null,
        errorMessage = failed?.let { "${stringResource(R.string.profile_load_failed)} (${it.traceCode})" },
        onRetry = { attempt++ },
    )
}

private fun ProfilePage.toFeed(): ProfileFeed {
    val owner = PostAuthor(displayName = profile.displayName, handle = profile.handle, avatarUrl = profile.avatarUrl)
    return ProfileFeed(
        posts = posts.map { it.toPost() },
        replies = replies.map { ReplyThread(parent = it.parent?.toPost(), reply = it.post.toPost()) },
        reposts = reposts.map { post -> Repost(post = post.toPost(), by = repostedBy[post.id]?.by?.toAuthor() ?: owner) },
    )
}
