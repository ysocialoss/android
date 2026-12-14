package cc.ysocial.android.post.composer

import androidx.annotation.StringRes
import cc.ysocial.android.R
import cc.ysocial.shared.api.DraftsApi
import cc.ysocial.shared.api.GifsApi
import cc.ysocial.shared.api.PostImagesApi
import cc.ysocial.shared.api.SongsApi
import cc.ysocial.shared.api.SuggestionsApi
import cc.ysocial.shared.api.VoiceChatsApi
import cc.ysocial.shared.api.VoicesApi
import cc.ysocial.shared.network.ApiError
import io.ktor.client.HttpClient

/** The APIs the post composer uses besides posting itself. */
class ComposerApis(
    val baseUrl: String,
    val images: PostImagesApi,
    val voices: VoicesApi,
    val drafts: DraftsApi,
    val songs: SongsApi,
    val gifs: GifsApi,
    val suggestions: SuggestionsApi,
    val voiceChats: VoiceChatsApi,
    /** The session token, for media only the signed-in uploader may load (unposted images). */
    val sessionToken: () -> String? = { null },
) {
    constructor(baseUrl: String, client: HttpClient, sessionToken: () -> String?) : this(
        baseUrl = baseUrl,
        images = PostImagesApi(client),
        voices = VoicesApi(client),
        drafts = DraftsApi(client),
        songs = SongsApi(client),
        gifs = GifsApi(client),
        suggestions = SuggestionsApi(client),
        voiceChats = VoiceChatsApi(client),
        sessionToken = sessionToken,
    )
}

/** Something to tell the user: a string resource, with a trace code for API failures. */
data class ComposerMessage(
    @StringRes val text: Int,
    val args: List<Any> = emptyList(),
    val trace: String? = null,
)

/** Why [failure] happened, in the words the web client uses for the same errors. */
fun composerMessage(failure: Throwable): ComposerMessage {
    val error = failure as? ApiError ?: return ComposerMessage(R.string.error_generic)
    val endpoint = error.endpoint.orEmpty()
    val text = when {
        error.code == "approval_required" -> R.string.error_approval_required
        error.code == "account_banned" -> R.string.error_account_banned
        error.code == "post_not_found" -> R.string.error_post_not_found
        error.code == "invalid_content" -> R.string.error_invalid_post
        error.code == "voice_too_short" -> R.string.composer_error_voice_too_short
        error.code == "voice_too_long" -> R.string.composer_error_voice_too_long
        error.code == "audio_too_short" -> R.string.composer_error_audio_too_short
        error.code == "audio_too_long" -> R.string.composer_error_audio_too_long
        error.code == "invalid_audio" || error.code == "audio_format_required" -> R.string.composer_error_invalid_audio
        error.code == "invalid_voice" || error.code == "voice_audio_required" -> R.string.composer_error_invalid_voice
        error.code == "voice_job_not_found" -> R.string.composer_error_voice_expired
        error.code == "invalid_voice_selection" -> R.string.composer_error_voice_used
        error.code == "voice_processing_unavailable" -> R.string.composer_error_voice_unavailable
        error.code == "invalid_post_image" -> R.string.composer_error_invalid_image
        error.code == "post_image_rejected" -> R.string.composer_error_image_rejected
        error.code == "post_image_check_unavailable" || error.code == "post_image_busy" -> R.string.composer_error_image_check
        error.code == "post_image_draft_limit" -> R.string.composer_error_image_limit
        error.code == "invalid_post_image_selection" -> R.string.composer_error_image_expired
        error.code == "post_draft_limit" -> R.string.composer_error_draft_limit
        error.code == "invalid_draft_attachment" -> R.string.composer_error_draft_image_expired
        error.code == "draft_not_found" -> R.string.composer_error_draft_gone
        error.code == "upload_rejected" -> R.string.composer_error_upload_rejected
        error.code == "voice_chats_unavailable" -> R.string.voice_chat_error_unavailable
        error.code == "voice_chat_already_live" -> R.string.voice_chat_error_live
        error.code == "invalid_voice_chat_invitees" -> R.string.voice_chat_error_invitees
        error.code == "invalid_gif_selection" -> R.string.composer_error_gif_expired
        error.code == "gif_search_limit" -> R.string.composer_error_gif_limit
        error.code == "song_search_limit" -> R.string.composer_error_song_limit
        error.code == "song_service_busy" -> R.string.composer_error_song_busy
        error.code == "song_service_unavailable" -> R.string.composer_error_song_unavailable
        error.code == "song_not_found" || error.code == "invalid_song_selection" || error.code == "invalid_draft_song" ->
            R.string.composer_error_song_gone
        error.status == 413 && "/api/post-images" in endpoint -> R.string.composer_error_image_too_large
        error.status == 413 && "/api/voices/audio" in endpoint -> R.string.composer_error_audio_too_large
        error.status == 413 && "/api/voices" in endpoint -> R.string.composer_error_voice_too_large
        error.status == 429 -> R.string.error_rate_limited
        error.status == 0 -> R.string.error_offline
        else -> R.string.error_generic
    }
    return ComposerMessage(text, trace = error.traceCode)
}
