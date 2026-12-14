package cc.ysocial.android.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.profile.ProfileTabs
import cc.ysocial.android.profile.TabSlide
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.contract.PollOption
import cc.ysocial.shared.contract.PostActivityPage
import cc.ysocial.shared.contract.PostActivityType
import cc.ysocial.shared.contract.PostActivityUser
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import cc.ysocial.android.ui.components.PaintedName

/** "Activity" in the post view's header: opens who liked, reposted, quoted and voted. */
@Composable
internal fun PostActivityButton(post: Post, api: PostsApi, modifier: Modifier = Modifier) {
    var open by remember(post.id) { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier) {
        val color = MaterialTheme.colorScheme.onSurface
        Icon(painterResource(LucideR.drawable.lucide_ic_activity), null, Modifier.size(16.dp), tint = color)
        Text(stringResource(R.string.post_activity_button), color = color, modifier = Modifier.padding(start = 6.dp))
    }
    if (open) PostActivitySheet(post, api, onDismiss = { open = false })
}

/** Null is the voters tab, which only public polls have. */
private val PostActivityType?.label: Int
    get() = when (this) {
        PostActivityType.Likes -> R.string.post_activity_likes
        PostActivityType.Reposts -> R.string.post_activity_reposts
        PostActivityType.Quotes -> R.string.post_activity_quotes
        null -> R.string.post_activity_voters
    }

private val PostActivityType?.empty: Int
    get() = when (this) {
        PostActivityType.Likes -> R.string.post_activity_no_likes
        PostActivityType.Reposts -> R.string.post_activity_no_reposts
        PostActivityType.Quotes -> R.string.post_activity_no_quotes
        null -> R.string.post_activity_no_votes
    }

/** A drawer with a swipeable tab per kind of activity, like the web's post activity dialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostActivitySheet(post: Post, api: PostsApi, onDismiss: () -> Unit) {
    val voterOptions = post.attachments.poll?.takeUnless { it.anonymous }?.options
    val tabs: List<PostActivityType?> = PostActivityType.entries + if (voterOptions != null) listOf(null) else emptyList()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pager = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    val openPost = LocalOpenPost.current
    val openProfile = LocalOpenProfile.current
    fun leaveTo(open: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            open()
        }
    }
    val openUser = { user: PostActivityUser ->
        val quote = user.quoteId
        leaveTo { if (quote != null) openPost?.invoke(quote) else openProfile?.invoke(user.handle) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            Text(
                stringResource(R.string.post_activity),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                stringResource(if (voterOptions != null) R.string.post_activity_hint_poll else R.string.post_activity_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
            )
            ProfileTabs(
                labels = tabs.map { stringResource(it.label) },
                selected = pager.currentPage,
                position = { pager.currentPage + pager.currentPageOffsetFraction },
                onSelect = { index -> scope.launch { pager.animateScrollToPage(index, animationSpec = TabSlide) } },
            )
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.Top,
                beyondViewportPageCount = 1,
            ) { page ->
                val type = tabs[page]
                if (type != null) {
                    ActivityList(load = { cursor -> api.activity(post.id, type, cursor) }, empty = type.empty, onOpen = openUser)
                } else {
                    Voters(post.id, voterOptions.orEmpty(), api, onOpen = openUser)
                }
            }
        }
    }
}

/** Who voted for what, with chips to see only the votes for some options. */
@Composable
private fun Voters(postId: String, options: List<PollOption>, api: PostsApi, onOpen: (PostActivityUser) -> Unit) {
    var selected by remember { mutableStateOf(emptySet<Int>()) }
    Column {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OptionChip(stringResource(R.string.post_activity_all_votes), selected.isEmpty()) { selected = emptySet() }
            options.forEachIndexed { index, option ->
                OptionChip(option.label, index in selected) { selected = if (index in selected) selected - index else selected + index }
            }
        }
        // A new filter is a new list, from its first page.
        key(selected) {
            ActivityList(
                load = { cursor -> api.voters(postId, selected.sorted(), cursor) },
                empty = if (selected.isEmpty()) R.string.post_activity_no_votes else R.string.post_activity_no_votes_for_options,
                onOpen = onOpen,
            )
        }
    }
}

@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp)) },
    )
}

/** People from [load], 50 at a time as the list is scrolled. */
@Composable
private fun ActivityList(load: suspend (cursor: String?) -> PostActivityPage, empty: Int, onOpen: (PostActivityUser) -> Unit) {
    val users = remember { mutableStateListOf<PostActivityUser>() }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    // The page being loaded: "" for the first, null for none.
    var request by remember { mutableStateOf<String?>("") }
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<ApiError?>(null) }
    LaunchedEffect(request, attempt) {
        val cursor = request ?: return@LaunchedEffect
        error = null
        try {
            val page = load(cursor.ifEmpty { null })
            val known = users.mapTo(HashSet()) { it.id }
            users += page.users.filter { known.add(it.id) }
            nextCursor = page.nextCursor
            request = null
        } catch (failure: ApiError) {
            error = failure
        }
    }
    val loading = request != null && error == null
    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            nextCursor?.takeIf { last >= users.size - 10 && request == null }
        }.distinctUntilChanged().collect { cursor -> if (cursor != null) request = cursor }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
    ) {
        items(users, key = { it.id }) { user ->
            ActivityRow(user, onClick = { onOpen(user) })
            ProfileDivider()
        }
        val failure = error
        when {
            failure != null -> item(key = "error") {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "${stringResource(R.string.post_activity_failed)} (${failure.traceCode})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.try_again)) }
                }
            }
            loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(if (users.isEmpty()) 40.dp else 24.dp))
                }
            }
            users.isEmpty() -> item(key = "empty") {
                Text(
                    stringResource(empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            }
        }
    }
}

@Composable
private fun ActivityRow(user: PostActivityUser, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserAvatar(user.avatarUrl, Modifier.size(36.dp))
        Column(Modifier.weight(1f)) {
            PaintedName(
                user.displayName.ifBlank { user.handle },
                user.paint?.definition,
                star = user.eveStar,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                "@${user.handle}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = user.optionLabel?.let { stringResource(R.string.post_activity_voted_for, it) }
                ?: user.quoteId?.let { stringResource(R.string.post_activity_quoted) }
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
