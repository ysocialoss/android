package cc.ysocial.android.home

import cc.ysocial.android.post.Post

/** The feeds on Home: everyone's latest posts, and those of the people the viewer follows. */
class HomeFeeds(
    val latest: HomeFeedController,
    val following: HomeFeedController,
    private val position: FollowingPosition,
) {
    private var viewerId: String? = null

    /**
     * Loads everything again for another viewer. [viewerId] is null for those who can't follow
     * anyone: signed out, or on the waitlist. Following continues where they stopped reading.
     */
    fun viewerChanged(viewerId: String?) {
        this.viewerId = viewerId
        latest.refresh()
        following.clear()
        if (viewerId != null) following.refresh(from = position.read(viewerId))
    }

    fun mergeHead() = each { mergeHead() }

    fun addOwnPost(post: Post) = each { addOwnPost(post) }

    fun onNewPost(parentId: String?, reposted: Boolean) = each { onNewPost(parentId, reposted) }

    fun onChanged(ids: List<String>) = each { onChanged(ids) }

    /** Following was scrolled: [item] is at the top of the screen, or null at the very top. */
    fun savePosition(item: FeedItem?, offset: Int) {
        val viewer = viewerId ?: return
        position.write(viewer, item?.let { FeedPosition(it.post.id, offset, following.seenHead) })
    }

    private inline fun each(action: HomeFeedController.() -> Unit) {
        latest.action()
        if (viewerId != null) following.action()
    }
}
