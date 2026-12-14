package cc.ysocial.android.post

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.feed.LocalFeedPlace
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.post.menu.WhyShown
import com.composables.icons.lucide.R as LucideR

/**
 * A post in a feed with what belongs to it: a reply comes under the posts it answers (long chains
 * are shortened), and a post with a follow-up by its own author has that below it.
 */
@Composable
fun FeedPost(post: Post, modifier: Modifier = Modifier, repostedBy: PostAuthor? = null, whyShown: WhyShown? = null) {
    val menu = LocalPostMenu.current
    val above = post.above.filter { menu?.isHidden(it) != true }
    val followUp = post.selfReply?.takeIf { above.isEmpty() && menu?.isHidden(it) != true }
    val openPost = LocalOpenPost.current
    Column(modifier) {
        // Only the post itself is counted as seen.
        CompositionLocalProvider(LocalFeedPlace provides null) {
            shownAncestors(above, all = false).forEachIndexed { index, earlier ->
                if (earlier == null) {
                    EarlierPosts(hiddenAncestors(above.size), onClick = { openPost?.invoke(post.id) })
                } else {
                    PostCard(post = earlier, connectFromPrev = index > 0, connectToNext = true, showReplyContext = index == 0)
                }
            }
        }
        PostCard(
            post = post,
            repostedBy = repostedBy,
            connectFromPrev = above.isNotEmpty() && repostedBy == null,
            connectToNext = followUp != null,
            showReplyContext = above.isEmpty(),
            whyShown = whyShown,
        )
        if (followUp != null) {
            CompositionLocalProvider(LocalFeedPlace provides null) {
                PostCard(post = followUp, connectFromPrev = true, showReplyContext = false)
            }
            if (followUp.replies > 0) {
                SlimButton(
                    icon = LucideR.drawable.lucide_ic_ellipsis,
                    text = pluralStringResource(R.plurals.feed_comments_hidden, followUp.replies, followUp.replies),
                    onClick = { openPost?.invoke(followUp.id) },
                    modifier = Modifier.padding(start = 56.dp, bottom = 4.dp),
                )
            }
        }
    }
}
