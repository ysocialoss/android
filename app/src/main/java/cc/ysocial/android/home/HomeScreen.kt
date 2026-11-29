package cc.ysocial.android.home

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import cc.ysocial.android.R
import cc.ysocial.android.navigation.LocalFloatingNavPadding
import cc.ysocial.android.post.PostCard
import cc.ysocial.android.ui.components.ProfileDivider
import cc.ysocial.android.ui.theme.YsocialTheme
import com.composables.icons.lucide.R as LucideR

// The web's mobile header is 4rem tall (min-h-16); compact, it shrinks like the nav (80%).
private val HeaderHeight = 64.dp
private val CompactHeaderHeight = 48.dp
private val NavEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** The home feed: post cards, newest first, under a header with the ysocial wordmark. */
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    feed: List<FeedItem> = SampleHomeFeed,
    /** True after scrolling down, same as the floating nav. */
    compact: Boolean = false,
    onMenuClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = HeaderHeight, bottom = LocalFloatingNavPadding.current),
        ) {
            items(feed, key = { "${it.post.id}-${it.repostedBy?.handle}" }) { item ->
                PostCard(post = item.post, repostedBy = item.repostedBy)
                ProfileDivider()
            }
        }
        HomeHeader(
            compact = compact,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

/**
 * Full-width header in the background colour: menu on the left, wordmark centred, search on the
 * right. After scrolling down it gets shorter and its content scales to 80%, like the nav.
 */
@Composable
private fun HomeHeader(
    compact: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = tween<Float>(durationMillis = 500, easing = NavEasing)
    val progress by animateFloatAsState(if (compact) 1f else 0f, spec, label = "HomeHeaderCompact")
    val height = lerp(HeaderHeight, CompactHeaderHeight, progress)
    val scale = 1f - 0.2f * progress
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        val contentScale = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        IconButton(onClick = onMenuClick, modifier = Modifier.align(Alignment.CenterStart).then(contentScale)) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_menu),
                contentDescription = stringResource(R.string.menu),
            )
        }
        Image(
            painter = painterResource(R.drawable.wordmark),
            contentDescription = stringResource(R.string.app_name),
            modifier = contentScale,
        )
        IconButton(onClick = onSearchClick, modifier = Modifier.align(Alignment.CenterEnd).then(contentScale)) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_search),
                contentDescription = stringResource(R.string.search),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun HomeScreenPreview() {
    YsocialTheme {
        HomeScreen()
    }
}
