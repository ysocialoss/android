package cc.ysocial.android.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.contract.ProfilePage
import cc.ysocial.shared.contract.ProfileTimelineTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Loads a profile tab's next page when it's scrolled to the end, like the web: the profile comes
 * with the first page of each tab and a cursor for the rest.
 */
@Stable
class ProfilePaging internal constructor(
    private val scope: CoroutineScope,
    private val api: ProfilesApi,
    private val page: () -> ProfilePage?,
    private val onPage: (ProfilePage) -> Unit,
) {
    /** The tab whose next page is loading. */
    var loading by mutableStateOf<ProfileTab?>(null)
        private set

    /** The tab whose next page couldn't be loaded; scrolling won't retry it, [load] does. */
    var failed by mutableStateOf<ProfileTab?>(null)
        private set

    fun hasMore(tab: ProfileTab): Boolean = page()?.nextCursor(tab.timeline) != null

    fun load(tab: ProfileTab) {
        val current = page() ?: return
        val cursor = current.nextCursor(tab.timeline) ?: return
        if (loading != null) return
        loading = tab
        failed = null
        scope.launch {
            try {
                val next = api.timeline(current.profile.handle, tab.timeline, cursor)
                // Dropped if the profile was reloaded (or another one opened) in the meantime.
                val latest = page()
                if (latest != null && latest.profile.id == current.profile.id && latest.nextCursor(tab.timeline) == cursor) {
                    onPage(latest.plus(tab.timeline, next))
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed = tab
            } finally {
                loading = null
            }
        }
    }
}

private val ProfileTab.timeline: ProfileTimelineTab
    get() = when (this) {
        ProfileTab.Posts -> ProfileTimelineTab.Posts
        ProfileTab.Replies -> ProfileTimelineTab.Replies
        ProfileTab.Reposts -> ProfileTimelineTab.Reposts
    }

/** Paging for the profile [key] (its handle), reading and replacing the loaded page through [page] and [onPage]. */
@Composable
fun rememberProfilePaging(key: String, api: ProfilesApi, page: () -> ProfilePage?, onPage: (ProfilePage) -> Unit): ProfilePaging {
    val scope = rememberCoroutineScope()
    val currentPage by rememberUpdatedState(page)
    val currentOnPage by rememberUpdatedState(onPage)
    return remember(key, api) { ProfilePaging(scope, api, { currentPage() }, { currentOnPage(it) }) }
}
