package cc.ysocial.android.profile

import cc.ysocial.android.post.DAY
import cc.ysocial.android.post.HOUR
import cc.ysocial.android.post.MINUTE
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.PostAuthor

/** Placeholder content until the profile is loaded from the API. */
val SampleProfileFeed: ProfileFeed = run {
    val now = System.currentTimeMillis()
    val whz = PostAuthor("whz", "whz")
    val moth = PostAuthor("moh", "moth")
    val azyybb = PostAuthor("azy", "azyybb")
    val ysocial = PostAuthor("ysocial", "ysocial")
    ProfileFeed(
        posts = listOf(
            Post("p1", whz, "what do i even write here??? 😭 🙏 ✅", now - 2 * HOUR, likes = 12, replies = 3, reposts = 1),
        ),
        replies = listOf(
            ReplyThread(
                parent = Post("r1p", moth, "What's everyone working on this weekend?", now - DAY - 3 * HOUR, likes = 8, replies = 5),
                reply = Post("r1", whz, "Building the ysocial Android app!", now - DAY, likes = 4, replies = 1),
            ),
            ReplyThread(
                parent = Post("r2p", azyybb, "Hot take: I hate monorepos.", now - 3 * DAY, likes = 21, replies = 9, reposts = 2),
                reply = Post("r2", whz, "fuh no i love monorepos", now - 3 * DAY + 40 * MINUTE, likes = 6),
            ),
        ),
        reposts = listOf(
            Repost(Post("s1", ysocial, "ysocial is one month old! Thanks for being here.", now - 5 * HOUR, likes = 340, replies = 41, reposts = 58, reposted = true), whz),
            Repost(Post("s2", moth, "I drew the first original meme on ysocial.", now - 2 * DAY, likes = 27, replies = 4, reposts = 3, reposted = true), whz),
            Repost(Post("s3", azyybb, "Reminder to drink some MONSTER today.", now - 6 * DAY, likes = 102, replies = 7, reposts = 19, reposted = true), whz),
        ),
    )
}
