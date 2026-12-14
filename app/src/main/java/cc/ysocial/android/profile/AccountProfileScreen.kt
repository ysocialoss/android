package cc.ysocial.android.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.R
import cc.ysocial.android.navigation.SignedInAccount
import cc.ysocial.android.post.PostAuthor
import cc.ysocial.android.post.toAuthor
import cc.ysocial.android.post.toPost
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.relations.LocalRelations
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.contract.ConnectionList
import cc.ysocial.shared.contract.ProfilePage
import cc.ysocial.shared.network.ApiError
import java.util.Date

/**
 * The signed-in account's profile, loaded from `GET /api/profiles/:handle`. Until it arrives the
 * header shows what the session already knows and the tabs show a spinner. The last page is kept
 * in [cache], so coming back to the tab (which the pager disposes) shows it at once while it reloads.
 */
@Composable
fun AccountProfileScreen(
    account: SignedInAccount,
    api: ProfilesApi,
    onSettingsClick: () -> Unit,
    onChangelogClick: () -> Unit = {},
    onSavedPostsClick: () -> Unit = {},
    onEditProfileClick: () -> Unit = {},
    /** Changes when the profile was edited, to load it again. */
    edits: Int = 0,
    cache: MutableMap<String, ProfilePage> = remember { HashMap() },
) {
    var attempt by remember { mutableIntStateOf(0) }
    var page by remember(account.handle) { mutableStateOf(cache[account.handle]) }
    var error by remember(account.handle) { mutableStateOf<ApiError?>(null) }
    val menu = LocalPostMenu.current
    LaunchedEffect(account.handle, attempt, edits) {
        error = null
        try {
            val since = System.nanoTime()
            page = api.profile(account.handle).also {
                cache[account.handle] = it
                menu?.onLoaded(it.toFeed().posts, since)
            }
        } catch (failure: ApiError) {
            error = failure
        }
    }

    // Following from the followers drawer, or deleting a post, changes only the counts: refresh those, keeping the
    // tabs and any further pages already loaded.
    var headerRefresh by remember(account.handle) { mutableIntStateOf(0) }
    LaunchedEffect(account.handle, menu) { menu?.deletions?.collect { headerRefresh++ } }
    val relations = LocalRelations.current
    LaunchedEffect(account.handle, relations) { relations?.changes?.collect { headerRefresh++ } }
    LaunchedEffect(account.handle, headerRefresh) {
        if (headerRefresh == 0) return@LaunchedEffect
        try {
            val fresh = api.profile(account.handle)
            page = (page?.withHeaderOf(fresh) ?: fresh).also { cache[account.handle] = it }
        } catch (_: ApiError) {
            // The counts stay as they were; the next visit reloads them.
        }
    }

    val paging = rememberProfilePaging(account.handle, api, page = { page }) { next ->
        page = next
        cache[account.handle] = next
    }

    var sheet by rememberSaveable(account.handle) { mutableStateOf<ConnectionList?>(null) }
    val loaded = page
    val profile = loaded?.profile
    val failed = error?.takeIf { loaded == null }
    ProfileScreen(
        displayName = profile?.displayName ?: account.displayName,
        paint = profile?.paint,
        eveStar = profile?.eveStar,
        handle = profile?.handle ?: account.handle,
        avatarUrl = profile?.avatarUrl ?: account.avatarUrl,
        bannerUrl = profile?.bannerUrl,
        bannerCrop = profile?.bannerCrop,
        pronouns = profile?.pronouns ?: account.pronouns,
        bio = profile?.bio.orEmpty(),
        joined = profile?.let { Date(it.createdAtMillis) },
        feed = loaded?.toFeed() ?: ProfileFeed(),
        followerCount = profile?.followerCount,
        followingCount = profile?.followingCount,
        postCount = profile?.postCount,
        onFollowersClick = { sheet = ConnectionList.Followers },
        onFollowingClick = { sheet = ConnectionList.Following },
        onSettingsClick = onSettingsClick,
        onChangelogClick = onChangelogClick,
        onSavedPostsClick = onSavedPostsClick,
        onEditProfileClick = onEditProfileClick,
        details = profile,
        liveOnTwitch = rememberTwitchLive(api, profile),
        loading = loaded == null && error == null,
        errorMessage = failed?.let { "${stringResource(R.string.profile_load_failed)} (${it.traceCode})" },
        onRetry = { attempt++ },
        paging = paging,
    )
    sheet?.let { list ->
        ConnectionsSheet(
            handle = account.handle,
            initial = list,
            api = api,
            onDismiss = { sheet = null },
            onOpenProfile = LocalOpenProfile.current,
            // Following or unfollowing from the drawer changes the following count.
            onFollowChanged = { headerRefresh++ },
        )
    }
}

internal fun ProfilePage.toFeed(): ProfileFeed {
    val owner = PostAuthor(displayName = profile.displayName, handle = profile.handle, avatarUrl = profile.avatarUrl, id = profile.id, paint = profile.paint, eveStar = profile.eveStar)
    return ProfileFeed(
        // The pinned post may be older than the first page, or also be on it.
        posts = (listOfNotNull(pinnedPost) + posts).distinctBy { it.id }.map { it.toPost() },
        replies = replies.map { ReplyThread(parent = it.parent?.toPost(), reply = it.post.toPost()) },
        reposts = reposts.map { post -> Repost(post = post.toPost(), by = repostedBy[post.id]?.by?.toAuthor() ?: owner) },
    )
}
