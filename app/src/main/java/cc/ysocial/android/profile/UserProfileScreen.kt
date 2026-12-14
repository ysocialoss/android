package cc.ysocial.android.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.LocalPostInteractions
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.contract.ConnectionList
import cc.ysocial.shared.contract.ProfilePage
import cc.ysocial.shared.network.ApiError
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Someone's profile, opened from a post, a mention or a followers list, over the tabs. Like the
 * account's own profile, but with a back button and a follow button; followers and following open
 * in a drawer. [viewerHandle] is the signed-in account, whose own profile gets no follow button.
 * Loaded pages are kept in [cache], so going back to a profile shows it at once while it reloads.
 */
@Composable
fun UserProfileScreen(
    handle: String,
    api: ProfilesApi,
    onBack: () -> Unit,
    viewerHandle: String?,
    cache: MutableMap<String, ProfilePage> = remember { HashMap() },
) {
    BackHandler(onBack = onBack)
    val key = handle.lowercase()
    var attempt by remember { mutableIntStateOf(0) }
    var page by remember(key) { mutableStateOf(cache[key]) }
    var error by remember(key) { mutableStateOf<ApiError?>(null) }
    val menu = LocalPostMenu.current
    LaunchedEffect(key, attempt) {
        error = null
        try {
            val since = System.nanoTime()
            page = api.profile(handle).also {
                cache[key] = it
                menu?.onLoaded(it.toFeed().posts, since)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: ApiError) {
            error = failure
        }
    }

    val interactions = LocalPostInteractions.current
    val scope = rememberCoroutineScope()
    var followBusy by remember(key) { mutableStateOf(false) }
    fun toggleFollow() {
        val current = page ?: return
        if (interactions?.signedOut == true) {
            interactions.promptForAccess()
            return
        }
        val next = !current.isFollowing
        // Flip at once; the response has the real count.
        page = current.copy(
            isFollowing = next,
            profile = current.profile.copy(followerCount = (current.profile.followerCount + if (next) 1 else -1).coerceAtLeast(0)),
        )
        followBusy = true
        scope.launch {
            try {
                val state = api.setFollowing(current.profile.handle, next)
                page = page?.let {
                    it.copy(
                        isFollowing = state.isFollowing,
                        isFollowedBy = state.isFollowedBy,
                        profile = it.profile.copy(followerCount = state.followerCount),
                    )
                }?.also { cache[key] = it }
            } catch (failure: ApiError) {
                page = current
                interactions?.onError?.invoke(failure)
            } finally {
                followBusy = false
            }
        }
    }

    // Following from the followers drawer, or deleting a post, changes only the counts: refresh those, keeping the
    // tabs and any further pages already loaded.
    var headerRefresh by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key, menu) { menu?.deletions?.collect { headerRefresh++ } }
    LaunchedEffect(key, headerRefresh) {
        if (headerRefresh == 0) return@LaunchedEffect
        try {
            val fresh = api.profile(handle)
            page = (page?.withHeaderOf(fresh) ?: fresh).also { cache[key] = it }
        } catch (_: ApiError) {
            // The counts stay as they were; the next visit reloads them.
        }
    }

    val paging = rememberProfilePaging(key, api, page = { page }) { next ->
        page = next
        cache[key] = next
    }

    var sheet by rememberSaveable(key) { mutableStateOf<ConnectionList?>(null) }
    val loaded = page
    val profile = loaded?.profile
    val isSelf = viewerHandle != null && viewerHandle.equals(profile?.handle ?: handle, ignoreCase = true)
    val notFound = error?.takeIf { loaded == null && it.code == "profile_not_found" }
    val failed = error?.takeIf { loaded == null && notFound == null }
    val notice = when {
        notFound != null -> stringResource(R.string.profile_not_found)
        profile?.bannedAt != null -> stringResource(R.string.profile_banned)
        loaded?.blocking == true -> stringResource(R.string.profile_blocking)
        loaded?.blockedBy == true -> stringResource(R.string.profile_blocked_by)
        else -> null
    }
    // Blocked either way, following isn't possible; banned accounts can't be followed either.
    val canFollow = loaded != null && !isSelf && !loaded.blocking && !loaded.blockedBy && profile?.bannedAt == null

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        ProfileScreen(
            modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
            displayName = profile?.displayName ?: handle,
            handle = profile?.handle ?: handle,
            avatarUrl = profile?.avatarUrl,
            bannerUrl = profile?.bannerUrl,
            bannerCrop = profile?.bannerCrop,
            pronouns = profile?.pronouns.orEmpty(),
            bio = profile?.bio.orEmpty(),
            joined = profile?.let { Date(it.createdAtMillis) },
            feed = loaded?.toFeed() ?: ProfileFeed(),
            followerCount = profile?.followerCount,
            followingCount = profile?.followingCount,
            postCount = profile?.postCount,
            onFollowersClick = { sheet = ConnectionList.Followers },
            onFollowingClick = { sheet = ConnectionList.Following },
            loading = loaded == null && error == null,
            errorMessage = failed?.let { "${stringResource(R.string.profile_load_failed)} (${it.traceCode})" },
            onRetry = { attempt++ },
            onBack = onBack,
            paging = paging,
            followsYou = loaded?.isFollowedBy == true && !isSelf,
            headerAction = if (loaded != null && canFollow) {
                {
                    FollowButton(
                        following = loaded.isFollowing,
                        followsYou = loaded.isFollowedBy,
                        onClick = ::toggleFollow,
                        enabled = !followBusy,
                    )
                }
            } else {
                null
            },
            notice = notice,
        )
    }

    sheet?.let { list ->
        ConnectionsSheet(
            handle = profile?.handle ?: handle,
            initial = list,
            api = api,
            onDismiss = { sheet = null },
            onOpenProfile = LocalOpenProfile.current,
            // Following them from their own list changes the counts here.
            onFollowChanged = { headerRefresh++ },
        )
    }
}
