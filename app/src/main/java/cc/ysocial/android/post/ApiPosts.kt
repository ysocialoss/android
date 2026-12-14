package cc.ysocial.android.post

import cc.ysocial.shared.contract.User
import cc.ysocial.shared.contract.Post as ApiPost

/** The shared API's post, as the post components show it. */
fun ApiPost.toPost(): Post = Post(
    id = id,
    author = author.toAuthor(),
    text = content,
    createdAt = createdAtMillis,
    likes = likes,
    replies = replies,
    reposts = reposts,
    liked = liked,
    reposted = reposted,
    saved = saved,
    pinned = pinned,
    parentId = parentId,
    replyTo = replyTo,
    editedAt = editedAtMillis,
    editExpiresAt = editExpiresAtMillis,
    mentions = mentions,
    topics = topics,
    attachments = PostAttachments(
        images = images,
        gif = gif,
        voice = voice,
        song = song,
        poll = poll,
        quote = quote,
        voiceChat = voiceChat,
    ),
    above = ancestors.map { it.toPost() },
    selfReply = selfReply?.toPost(),
)

fun User.toAuthor() = PostAuthor(displayName = displayName, handle = handle, avatarUrl = avatarUrl, id = id, paint = paint, eveStar = eveStar)
