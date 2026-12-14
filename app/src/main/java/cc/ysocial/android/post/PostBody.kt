package cc.ysocial.android.post

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ysocial.android.voicechat.VoiceChatTarget

/** Post text at the feed's size, with relaxed line spacing. */
internal val PostTextStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 22.sp)

/** The open post's text: a size up, same spacing. */
internal val FocusedPostTextStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 26.sp)

/**
 * A post's text and attachments, in this order: text, voice, GIF, song, images, quote,
 * voice chat, poll. Emoji-only text without media is shown large.
 */
@Composable
internal fun PostBody(post: Post, textStyle: TextStyle, modifier: Modifier = Modifier) {
    val attachments = post.attachments
    Column(modifier) {
        if (post.text.isNotEmpty()) {
            val translations = LocalPostTranslations.current
            val translation = translations?.state(post)
            val translated = (translation as? TranslationState.Done)?.takeIf { it.shown }?.translation?.text
            PostTextView(
                postId = post.id,
                content = translated ?: post.text,
                mentions = post.mentions,
                topics = post.topics,
                style = textStyle,
                version = post.editedAt,
                jumbo = !attachments.hasMedia,
                // The server's link previews are for the original text.
                loadDetails = !post.pending && translated == null,
            )
            if (translation != null) {
                TranslationLine(translation, onShowOriginal = { translations.toggle(post) }, modifier = Modifier.padding(top = 4.dp))
            }
        }
        val gap = Modifier.padding(top = 8.dp)
        val wideGap = Modifier.padding(top = 12.dp)
        attachments.voice?.let { VoiceAttachment(it, pending = post.pending, modifier = gap) }
        attachments.gif?.let { GifAttachment(it, gap) }
        attachments.song?.let { SongCard(it, gap) }
        if (attachments.images.isNotEmpty()) PostImages(attachments.images, gap)
        attachments.quote?.let { QuotedPostCard(it, gap) }
        attachments.voiceChat?.let { VoiceChatCard(it, wideGap, VoiceChatTarget(post.id, post.text, it.hostId).takeUnless { post.pending }) }
        attachments.poll?.let { loaded ->
            val interactions = LocalPostInteractions.current
            val vote = interactions?.takeUnless { post.pending }?.let { { option: Int -> it.vote(post, option) } }
            PollCard(interactions?.poll(post) ?: loaded, wideGap, onVote = vote)
        }
    }
}
