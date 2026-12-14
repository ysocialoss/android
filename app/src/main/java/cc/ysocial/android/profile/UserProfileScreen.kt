package cc.ysocial.android.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.LocalPostInteractions
import cc.ysocial.android.post.PostAuthor
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.relations.LocalRelations
import cc.ysocial.android.relations.LocalShownProfile
import cc.ysocial.android.relations.RelationsController
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.contract.ConnectionList
import cc.ysocial.shared.contract.ProfilePage
import cc.ysocial.shared.network.ApiError
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.composables.icons.lucide.R as LucideR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.LocalContext
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.post.menu.PostMenuController
import cc.ysocial.android.post.menu.ReportSubject
import cc.ysocial.shared.share.ShareLinks
import cc.ysocial.android.share.copyLink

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
    /** Opens the chat with them; null when the viewer has no Messages. */
    onMessage: ((String) -> Unit)? = null,
) {
    BackHandler(onBack = onBack)
    val key = handle.lowercase()
    var attempt by remember { mutableIntStateOf(0) }
    var page by remember(key) { mutableStateOf(cache[key]) }
    var error by remember(key) { mutableStateOf<ApiError?>(null) }
    val menu = LocalPostMenu.current
    val relations = LocalRelations.current
    LaunchedEffect(key, attempt) {
        error = null
        try {
            val since = System.nanoTime()
            page = api.profile(handle).also {
                cache[key] = it
                menu?.onLoaded(it.toFeed().posts, since)
                relations?.record(it, since)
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
                relations?.record(current.profile.id, state.isFollowing, System.nanoTime())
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
    // Followed from one of their posts' menus: the counts again. Blocked or unblocked: the tabs too.
    LaunchedEffect(key, relations) {
        relations?.changes?.collect { id ->
            val shown = page
            if (id != shown?.profile?.id) return@collect
            if (relations.isBlocked(id) == shown.blocking) headerRefresh++ else attempt++
        }
    }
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
        loaded?.blocking == true -> stringResource(R.string.profile_blocking)
        loaded?.blockedBy == true -> stringResource(R.string.profile_blocked_by)
        else -> null
    }
    // Blocked either way, following isn't possible; banned accounts can't be followed either.
    val canFollow = loaded != null && !isSelf && !loaded.blocking && !loaded.blockedBy && profile?.bannedAt == null

    val person = profile?.let { PostAuthor(it.displayName, it.handle, it.avatarUrl, it.id, it.paint, it.eveStar) }
    val canBlock = person != null && relations?.canRelateTo(person) == true

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        CompositionLocalProvider(LocalShownProfile provides (profile?.handle ?: handle)) {
            ProfileScreen(
                modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
                displayName = profile?.displayName ?: handle,
                paint = profile?.paint,
                eveStar = profile?.eveStar,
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
                details = profile,
                liveOnTwitch = rememberTwitchLive(api, profile),
                loading = loaded == null && error == null,
                errorMessage = failed?.let { "${stringResource(R.string.profile_load_failed)} (${it.traceCode})" },
                onRetry = { attempt++ },
                onBack = onBack,
                paging = paging,
                topAction = if (person != null && !isSelf) {
                    { ProfileMenu(person, loaded.blocking, relations.takeIf { canBlock }, menu) }
                } else {
                    null
                },
                followsYou = loaded?.isFollowedBy == true && !isSelf,
                headerAction = if (loaded != null && canFollow) {
                    {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onMessage != null && profile != null) {
                                OutlinedButton(
                                    onClick = { onMessage(profile.handle) },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        painterResource(LucideR.drawable.lucide_ic_mail),
                                        stringResource(R.string.message_person),
                                        Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            FollowButton(
                                following = loaded.isFollowing,
                                followsYou = loaded.isFollowedBy,
                                onClick = ::toggleFollow,
                                enabled = !followBusy,
                            )
                        }
                    }
                } else if (person != null && relations != null && canBlock && loaded.blocking) {
                    {
                        OutlinedButton(onClick = { relations.unblock(person) }, modifier = Modifier.height(36.dp)) {
                            Text(stringResource(R.string.unblock))
                        }
                    }
                } else {
                    null
                },
                notice = notice,
            )
        }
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

/** "…" at the top: copy the link, report them, and block or unblock them with [relations]. */
@Composable
private fun ProfileMenu(person: PostAuthor, blocking: Boolean, relations: RelationsController?, reports: PostMenuController?) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(LucideR.drawable.lucide_ic_ellipsis), stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.copy_link)) },
                leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_link), null, Modifier.size(18.dp)) },
                onClick = {
                    open = false
                    context.copyLink(ShareLinks.profile(BuildConfig.API_URL, person.handle))
                },
            )
            if (relations == null) return@DropdownMenu
            if (reports != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.report_handle, person.handle), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(painterResource(LucideR.drawable.lucide_ic_flag), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    },
                    onClick = {
                        open = false
                        reports.startReport(ReportSubject.Person(person.id, person.handle))
                    },
                )
            }
            val color = if (blocking) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
            DropdownMenuItem(
                text = {
                    Text(stringResource(if (blocking) R.string.unblock_handle else R.string.block_handle, person.handle), color = color)
                },
                leadingIcon = {
                    Icon(
                        painterResource(if (blocking) LucideR.drawable.lucide_ic_shield_check else LucideR.drawable.lucide_ic_ban),
                        null,
                        Modifier.size(18.dp),
                        tint = color,
                    )
                },
                onClick = {
                    open = false
                    if (blocking) relations.unblock(person) else relations.askToBlock(person)
                },
            )
        }
    }
}
