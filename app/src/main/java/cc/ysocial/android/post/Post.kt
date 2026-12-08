package cc.ysocial.android.post



data class PostAuthor(val displayName: String, val handle: String, val avatarUrl: String? = null)

data class Post(
    val id: String,
    val author: PostAuthor,
    val text: String,
    val createdAt: Long,
    val likes: Int = 0,
    val replies: Int = 0,
    val reposts: Int = 0,
    /** Whether the viewer had already liked / reposted it when it was loaded. */
    val liked: Boolean = false,
    val reposted: Boolean = false,
    /** The post this one replies to. */
    val parentId: String? = null,
    /** The viewer's own post, shown before the server has it; its id is local. */
    val pending: Boolean = false,
)
