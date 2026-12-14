package cc.ysocial.android.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalPostInteractions
import cc.ysocial.android.relations.LocalRelations
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.contract.ConnectionList
import cc.ysocial.shared.contract.ConnectionUser
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import cc.ysocial.android.ui.components.PaintedName

/**
 * A drawer with [handle]'s followers and who they follow, on two swipeable tabs like the web's
 * connections dialog, opened on [initial]. Each list loads 50 at a time as it's scrolled. Tapping
 * someone closes the drawer and calls [onOpenProfile]; [onFollowChanged] is called after the
 * viewer follows or unfollows someone from it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionsSheet(
    handle: String,
    initial: ConnectionList,
    api: ProfilesApi,
    onDismiss: () -> Unit,
    onOpenProfile: ((String) -> Unit)?,
    onFollowChanged: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lists = ConnectionList.entries
    val pager = rememberPagerState(initialPage = lists.indexOf(initial), pageCount = { lists.size })
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            ProfileTabs(
                labels = lists.map { stringResource(it.label) },
                selected = pager.currentPage,
                position = { pager.currentPage + pager.currentPageOffsetFraction },
                onSelect = { index -> scope.launch { pager.animateScrollToPage(index, animationSpec = TabSlide) } },
            )
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.Top,
                beyondViewportPageCount = 1,
                key = { lists[it] },
            ) { page ->
                ConnectionPage(
                    handle = handle,
                    list = lists[page],
                    api = api,
                    onOpenProfile = onOpenProfile?.let { open ->
                        { target: String ->
                            scope.launch { sheetState.hide() }.invokeOnCompletion {
                                onDismiss()
                                open(target)
                            }
                        }
                    },
                    onFollowChanged = onFollowChanged,
                )
            }
        }
    }
}

private val ConnectionList.label: Int
    get() = when (this) {
        ConnectionList.Followers -> R.string.connections_followers
        ConnectionList.Following -> R.string.connections_following
    }

private val ConnectionList.empty: Int
    get() = when (this) {
        ConnectionList.Followers -> R.string.no_followers
        ConnectionList.Following -> R.string.no_following
    }

@Composable
private fun ConnectionPage(
    handle: String,
    list: ConnectionList,
    api: ProfilesApi,
    onOpenProfile: ((String) -> Unit)?,
    onFollowChanged: () -> Unit,
) {
    val users = remember(handle, list) { mutableStateListOf<ConnectionUser>() }
    var nextCursor by remember(handle, list) { mutableStateOf<String?>(null) }
    // Bumped to load the page after the last one ("" for the first), or to retry.
    var request by remember(handle, list) { mutableStateOf<String?>("") }
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember(handle, list) { mutableStateOf<ApiError?>(null) }
    LaunchedEffect(handle, list, request, attempt) {
        val cursor = request ?: return@LaunchedEffect
        error = null
        try {
            val page = api.connections(handle, list, cursor.ifEmpty { null })
            if (cursor.isEmpty()) users.clear()
            val known = users.mapTo(HashSet()) { it.id }
            users += page.users.filter { it.id !in known }
            nextCursor = page.nextCursor
            request = null
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: ApiError) {
            error = failure
        }
    }
    val loading = request != null && error == null

    val listState = rememberLazyListState()
    // Near the end of what's loaded, ask for the next page. Re-checked after each page, so one that
    // doesn't fill the drawer is followed by the next.
    LaunchedEffect(listState, handle, list) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            nextCursor?.takeIf { last >= users.size - 10 && request == null && error == null }
        }.distinctUntilChanged().collect { cursor -> if (cursor != null) request = cursor }
    }

    val interactions = LocalPostInteractions.current
    val scope = rememberCoroutineScope()
    val relations = LocalRelations.current
    val busy = remember(handle, list) { mutableStateListOf<String>() }
    fun toggleFollow(user: ConnectionUser) {
        if (interactions?.signedOut == true) {
            interactions.promptForAccess()
            return
        }
        val next = !user.isFollowing
        fun update(following: Boolean) {
            val index = users.indexOfFirst { it.id == user.id }
            if (index >= 0) users[index] = users[index].copy(isFollowing = following)
        }
        update(next)
        busy += user.id
        scope.launch {
            try {
                val following = api.setFollowing(user.handle, next).isFollowing
                update(following)
                relations?.record(user.id, following, System.nanoTime())
                onFollowChanged()
            } catch (failure: ApiError) {
                update(!next)
                interactions?.onError?.invoke(failure)
            } finally {
                busy -= user.id
            }
        }
    }

    when {
        users.isEmpty() && loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        users.isEmpty() && error != null -> ConnectionsError(error!!, onRetry = { attempt++ })
        users.isEmpty() -> Text(
            text = stringResource(list.empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            items(users, key = { it.id }) { user ->
                ConnectionRow(
                    user = user,
                    busy = user.id in busy,
                    onClick = onOpenProfile?.let { open -> { open(user.handle) } },
                    onToggleFollow = { toggleFollow(user) },
                )
                ProfileDivider()
            }
            if (loading || error != null) {
                item(key = "more") {
                    val failure = error
                    if (failure != null) {
                        ConnectionsError(failure, onRetry = { attempt++ })
                    } else {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionRow(
    user: ConnectionUser,
    busy: Boolean,
    onClick: (() -> Unit)?,
    onToggleFollow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserAvatar(url = user.avatarUrl, modifier = Modifier.size(36.dp))
        Column(modifier = Modifier.weight(1f)) {
            PaintedName(
                user.displayName.ifBlank { user.handle },
                user.paint?.definition,
                star = user.eveStar,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = "@${user.handle}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val bio = user.bio
            if (!bio.isNullOrBlank()) {
                Text(
                    text = bio,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (user.isSelf) {
            Text(
                text = stringResource(R.string.you),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FollowButton(
                following = user.isFollowing,
                followsYou = false,
                onClick = onToggleFollow,
                enabled = !busy,
                compact = true,
            )
        }
    }
}

@Composable
private fun ConnectionsError(error: ApiError, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${stringResource(R.string.connections_load_failed)} (${error.traceCode})",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
    }
}
