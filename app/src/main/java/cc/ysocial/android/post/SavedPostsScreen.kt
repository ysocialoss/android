package cc.ysocial.android.post

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.navigation.LocalFloatingNavPadding

/** The viewer's saved posts, sliding in over the app. */
@Composable
fun SavedPostsOverlay(visible: Boolean, api: PostsApi, onClose: () -> Unit) {
    AnimatedVisibility(visible = visible, enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
        SavedPostsScreen(api = api, onBack = onClose)
    }
}

/** Last saved first. Without [onBack] it's a tab of its own. A post leaves the list as soon as it's unsaved or deleted, or its author blocked. */
@Composable
internal fun SavedPostsScreen(api: PostsApi, onBack: (() -> Unit)?) {
    if (onBack != null) BackHandler(onBack = onBack)
    val menu = LocalPostMenu.current
    val loaded = remember { mutableStateListOf<Post>() }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    // The page being loaded: "" for the first, null for none.
    var request by remember { mutableStateOf<String?>("") }
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<ApiError?>(null) }
    LaunchedEffect(request, attempt) {
        val cursor = request ?: return@LaunchedEffect
        error = null
        try {
            val since = System.nanoTime()
            val page = api.saved(cursor.ifEmpty { null })
            val posts = page.posts.map { it.toPost() }
            menu?.onLoaded(posts, since)
            val known = loaded.mapTo(HashSet()) { it.id }
            loaded += posts.filter { it.id !in known }
            nextCursor = page.nextCursor
            request = null
        } catch (failure: ApiError) {
            error = failure
        }
    }
    val loading = request != null && error == null
    val posts = loaded.filter { menu == null || (menu.current(it).saved && !menu.isHidden(it)) }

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.back))
                    }
                }
                Column(Modifier.padding(start = if (onBack != null) 4.dp else 12.dp, top = if (onBack != null) 0.dp else 8.dp)) {
                    Text(stringResource(R.string.saved_posts), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.saved_posts_private),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    bottom = maxOf(
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp,
                        LocalFloatingNavPadding.current,
                    ),
                ),
            ) {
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
                                "${stringResource(R.string.saved_posts_failed)} (${failure.traceCode})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.try_again)) }
                        }
                    }
                    loading -> item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                    posts.isEmpty() && nextCursor == null -> item(key = "empty") { NoSavedPosts() }
                }
            }
        }
    }
}

@Composable
private fun NoSavedPosts() {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(LucideR.drawable.lucide_ic_bookmark),
            contentDescription = null,
            tint = muted,
            modifier = Modifier
                .padding(bottom = 4.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                .padding(16.dp)
                .size(24.dp),
        )
        Text(stringResource(R.string.saved_posts_empty), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text(
            stringResource(R.string.saved_posts_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 256.dp),
        )
    }
}
