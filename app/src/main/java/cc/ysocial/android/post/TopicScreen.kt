package cc.ysocial.android.post

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.shared.api.FeedApi
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR

/** Every post and reply that uses a [topic], newest first, with how many there are. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicScreen(topic: String, feed: FeedApi, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val menu = LocalPostMenu.current
    var loaded by remember { mutableStateOf<List<Post>>(emptyList()) }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    // The page being loaded: "" for the first, null for none.
    var request by remember { mutableStateOf<String?>("") }
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<ApiError?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    // All posts ever using the topic, not just the ones loaded so far.
    var total by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(request, attempt) {
        val cursor = request ?: return@LaunchedEffect
        error = null
        try {
            val since = System.nanoTime()
            val page = feed.topic(topic, cursor.ifEmpty { null })
            val posts = page.posts.map { it.toPost() }
            menu?.onLoaded(posts, since)
            loaded = (if (cursor.isEmpty()) posts else loaded + posts).distinctBy { it.id }
            nextCursor = page.nextCursor
            request = null
        } catch (failure: ApiError) {
            error = failure
        } finally {
            refreshing = false
        }
    }
    suspend fun loadTotal() {
        // Nice to have: without it the line under the title stays empty.
        try {
            total = feed.topicPostCount(topic)
        } catch (_: ApiError) {
        }
    }
    LaunchedEffect(loaded) { loadTotal() }
    LaunchedEffect(menu) { menu?.deletions?.collect { loadTotal() } }
    val posts = loaded.filter { menu?.isHidden(it) != true }
    val loading = request != null && error == null

    val list = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val info = list.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, nextCursor, request) {
        if (nearEnd && request == null) nextCursor?.let { request = it }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.back))
                }
            }
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    refreshing = true
                    request = ""
                    attempt++
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp,
                    ),
                ) {
                    item(key = "header") {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                            Text("#$topic", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                total?.let { pluralStringResource(R.plurals.topic_posts, it, it) }.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                    items(posts, key = { it.id }) { post ->
                        PostCard(post = post)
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
                                    "${stringResource(R.string.topic_failed)} (${failure.traceCode})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.try_again)) }
                            }
                        }
                        loading && !refreshing -> item(key = "loading") {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        }
                        posts.isEmpty() && nextCursor == null && !refreshing -> item(key = "empty") {
                            Text(
                                stringResource(R.string.topic_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
