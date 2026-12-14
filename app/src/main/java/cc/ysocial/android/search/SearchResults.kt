package cc.ysocial.android.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.dm.SectionTitle
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.LocalOpenTopic
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.toPost
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.android.ui.ListPage
import cc.ysocial.android.ui.LoadWhileScrolling
import cc.ysocial.android.ui.PagedList
import cc.ysocial.shared.api.SearchApi
import cc.ysocial.shared.api.SearchOverview
import cc.ysocial.shared.api.SearchUser
import cc.ysocial.shared.api.TopicCount
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import cc.ysocial.android.post.FeedPost
import cc.ysocial.android.ui.components.PaintedName
import cc.ysocial.android.navigation.LocalFloatingNavPadding

/** Posts matching [query] and [filters], under the best few people and topics in the All tab. */
@Composable
internal fun PostResults(
    api: SearchApi,
    query: String?,
    filters: SearchFilters,
    withPreview: Boolean,
    topicsFirst: Boolean,
    onSeeAllPeople: () -> Unit,
    onSeeAllTopics: () -> Unit,
) {
    val menu = LocalPostMenu.current
    val posts = remember {
        PagedList<Post>(key = { it.id }) { cursor ->
            val since = System.nanoTime()
            val page = api.posts(query, filters.forApi(), cursor)
            ListPage(page.posts.map { it.toPost() }.also { menu?.onLoaded(it, since) }, page.nextCursor)
        }
    }
    var found by remember { mutableStateOf<SearchOverview?>(null) }
    var foundError by remember { mutableStateOf<ApiError?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        if (!withPreview || query == null) return@LaunchedEffect
        foundError = null
        try {
            found = api.overview(query)
        } catch (failure: ApiError) {
            foundError = failure
        }
    }
    val list = rememberLazyListState()
    LoadWhileScrolling(posts, list)
    val shown = posts.items.filter { menu?.isHidden(it) != true }
    val openProfile = LocalOpenProfile.current
    val openTopic = LocalOpenTopic.current
    ResultList(list) {
        fun people() {
            val users = found?.users.orEmpty()
            if (users.isEmpty()) return
            item(key = "people") { SectionTitle(stringResource(R.string.search_tab_people), onSeeAllPeople.takeIf { found?.moreUsers == true }) }
            items(users, key = { "user-${it.id}" }) { SearchUserRow(it) { openProfile?.invoke(it.handle) } }
        }
        fun topics() {
            val names = found?.topics.orEmpty()
            if (names.isEmpty()) return
            item(key = "topics") { SectionTitle(stringResource(R.string.search_tab_topics), onSeeAllTopics.takeIf { found?.moreTopics == true }) }
            items(names, key = { "topic-${it.name}" }) { SearchTopicRow(it) { openTopic?.invoke(it.name) } }
        }
        if (topicsFirst) { topics(); people() } else { people(); topics() }
        foundError?.let { item(key = "found-error") { Failure(stringResource(R.string.search_people_failed), it) { attempt++ } } }
        if (withPreview && (shown.isNotEmpty() || posts.complete)) {
            item(key = "posts") { SectionTitle(stringResource(R.string.search_tab_posts), null) }
        }
        items(shown, key = { "post-${it.id}" }) { post ->
            Column {
                FeedPost(post = post)
                ProfileDivider()
            }
        }
        pageStatus(posts, empty = shown.isEmpty()) { stringResource(R.string.search_no_posts) }
    }
}

@Composable
internal fun PeopleResults(api: SearchApi, query: String) {
    val people = remember { PagedList<SearchUser>(key = { it.id }) { api.users(query, it).run { ListPage(users, nextCursor) } } }
    val list = rememberLazyListState()
    LoadWhileScrolling(people, list)
    val open = LocalOpenProfile.current
    ResultList(list) {
        items(people.items, key = { it.id }) { SearchUserRow(it) { open?.invoke(it.handle) } }
        pageStatus(people, empty = people.items.isEmpty()) { stringResource(R.string.search_no_people) }
    }
}

@Composable
internal fun TopicResults(api: SearchApi, query: String) {
    val topics = remember { PagedList<TopicCount>(key = { it.name }) { api.topics(query, it).run { ListPage(topics, nextCursor) } } }
    val list = rememberLazyListState()
    LoadWhileScrolling(topics, list)
    val open = LocalOpenTopic.current
    ResultList(list) {
        items(topics.items, key = { it.name }) { SearchTopicRow(it) { open?.invoke(it.name) } }
        pageStatus(topics, empty = topics.items.isEmpty()) { stringResource(R.string.search_no_topics) }
    }
}

/** Scrolling it puts the keyboard away, which would cover half of what was found. */
@Composable
private fun ResultList(state: LazyListState, content: LazyListScope.() -> Unit) {
    val focus = LocalFocusManager.current
    LaunchedEffect(state) { snapshotFlow { state.isScrollInProgress }.filter { it }.collect { focus.clearFocus() } }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(top = 8.dp, bottom = maxOf(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp, LocalFloatingNavPadding.current)),
        content = content,
    )
}

private fun LazyListScope.pageStatus(paged: PagedList<*>, empty: Boolean, emptyText: @Composable () -> String) {
    val error = paged.error
    when {
        error != null -> item(key = "error") {
            val scope = rememberCoroutineScope()
            Failure(null, error) { scope.launch { paged.loadMore() } }
        }
        !paged.complete -> item(key = "loading") {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp))
            }
        }
        empty -> item(key = "empty") {
            Text(
                emptyText(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            )
        }
    }
}

@Composable
private fun Failure(title: String?, error: ApiError, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            title?.let { "$it (${error.traceCode})" } ?: errorMessage(error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
        OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
    }
}

@Composable
private fun SectionTitle(text: String, onSeeAll: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (onSeeAll != null) TextButton(onClick = onSeeAll) { Text(stringResource(R.string.search_see_all)) }
    }
}

@Composable
private fun SearchUserRow(user: SearchUser, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserAvatar(user.avatarUrl, Modifier.size(40.dp))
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
                "@${user.handle} · ${pluralStringResource(R.plurals.search_followers, user.followerCount, user.followerCount)}",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (user.bio.isNotBlank()) {
                Text(
                    user.bio.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun SearchTopicRow(topic: TopicCount, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(LucideR.drawable.lucide_ic_hash), null, Modifier.size(18.dp), tint = muted)
        }
        Column(Modifier.weight(1f)) {
            Text("#${topic.name}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(pluralStringResource(R.plurals.topic_posts, topic.count, topic.count), style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}
