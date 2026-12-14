package cc.ysocial.android.post

import cc.ysocial.shared.contract.PostGif
import cc.ysocial.shared.contract.PostImage
import cc.ysocial.shared.contract.PostMention
import cc.ysocial.shared.contract.PostPoll
import cc.ysocial.shared.contract.PostQuote
import cc.ysocial.shared.contract.PostSong
import cc.ysocial.shared.contract.PostVoice
import cc.ysocial.shared.contract.PostVoiceChat
import cc.ysocial.shared.contract.ReplyTo
import cc.ysocial.shared.contract.EveStar
import cc.ysocial.shared.contract.Paint

data class PostAuthor(
    val displayName: String,
    val handle: String,
    val avatarUrl: String? = null,
    /** The account's id; empty in samples. */
    val id: String = "",
    val paint: Paint? = null,
    val eveStar: EveStar? = null,
)

data class Post(
    val id: String,
    val author: PostAuthor,
    /** May be empty when the post has an attachment. */
    val text: String,
    val createdAt: Long,
    val likes: Int = 0,
    val replies: Int = 0,
    val reposts: Int = 0,
    /** Whether the viewer had already liked / reposted it when it was loaded. */
    val liked: Boolean = false,
    val reposted: Boolean = false,
    /** Whether the viewer had saved it when it was loaded. */
    val saved: Boolean = false,
    /** Whether its author had pinned it to their profile when it was loaded. */
    val pinned: Boolean = false,
    /** The post this one replies to. */
    val parentId: String? = null,
    /** Who [parentId] is by, when it's visible. */
    val replyTo: ReplyTo? = null,
    /** When the text was last edited, or null if never. */
    val editedAt: Long? = null,
    /** Until when the author can still edit the text. */
    val editExpiresAt: Long? = null,
    val mentions: List<PostMention> = emptyList(),
    /** The `#topics` the server counted, lowercase. */
    val topics: List<String> = emptyList(),
    val attachments: PostAttachments = PostAttachments(),
    /** The viewer's own post, shown before the server has it; its id is local. */
    val pending: Boolean = false,
    /** In lists of topics and search results: the posts above this reply, the first one first. */
    val above: List<Post> = emptyList(),
    /** In feeds: the author's own first reply to it. */
    val selfReply: Post? = null,
)

/** What a post carries besides its text. A post has at most one of [gif], [voice], [song] and [poll]. */
data class PostAttachments(
    val images: List<PostImage> = emptyList(),
    val gif: PostGif? = null,
    val voice: PostVoice? = null,
    val song: PostSong? = null,
    val poll: PostPoll? = null,
    /** Set on quote posts; its post is null when the quoted post is gone. */
    val quote: PostQuote? = null,
    /** Set when the post is a voice chat, whose title is the post's text. */
    val voiceChat: PostVoiceChat? = null,
) {
    /** Whether there's media, which keeps emoji-only text at normal size. */
    val hasMedia: Boolean get() = images.isNotEmpty() || gif != null || voice != null || song != null
}
