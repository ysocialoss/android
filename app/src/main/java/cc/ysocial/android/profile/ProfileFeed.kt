package cc.ysocial.android.profile

import cc.ysocial.android.post.Post
import cc.ysocial.android.post.PostAuthor

/** A reply on the Replies tab, shown under the post it answers ([parent] null if that's gone). */
data class ReplyThread(val parent: Post?, val reply: Post)

/** A post on the Reposts tab and who reposted it. */
data class Repost(val post: Post, val by: PostAuthor)

data class ProfileFeed(
    val posts: List<Post> = emptyList(),
    val replies: List<ReplyThread> = emptyList(),
    val reposts: List<Repost> = emptyList(),
)
