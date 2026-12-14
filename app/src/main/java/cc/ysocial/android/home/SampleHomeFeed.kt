package cc.ysocial.android.home

import cc.ysocial.android.post.HOUR
import cc.ysocial.android.post.MINUTE
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.PostAuthor
import cc.ysocial.android.profile.SampleProfileFeed

/** A post in the home feed, and who reposted it if that's why it's there. */
data class FeedItem(
    val post: Post,
    val repostedBy: PostAuthor? = null,
    /** How many more people than [repostedBy] reposted it. */
    val otherReposters: Int = 0,
)

/**
 * Placeholder home feed until it's loaded from the API: the sample profile's posts plus a few
 * more, newest first.
 */
val SampleHomeFeed: List<FeedItem> = run {
    val now = System.currentTimeMillis()
    val profile = SampleProfileFeed
    val extra = listOf(
        FeedItem(
            Post("h1", PostAuthor("moh", "moth"), "the floating nav on mobile goes crazy", now - 12 * MINUTE, likes = 9, replies = 2),
        ),
        FeedItem(
            Post("h2", PostAuthor("azy", "azyybb"), "who's up rn", now - 3 * HOUR, likes = 4, replies = 6),
        ),
    )
    val fromProfile = profile.posts.map { FeedItem(it) } +
        profile.replies.mapNotNull { thread -> thread.parent?.let { FeedItem(it) } } +
        profile.reposts.mapIndexed { index, repost ->
            // Show one of them as a repost, like the web's feed does.
            if (index == 0) FeedItem(repost.post, repostedBy = repost.by) else FeedItem(repost.post.copy(reposted = false))
        }
    (extra + fromProfile).sortedByDescending { it.post.createdAt }
}
