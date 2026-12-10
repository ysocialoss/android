package cc.ysocial.android.post.composer

import cc.ysocial.android.R
import cc.ysocial.shared.network.ApiError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComposerMessageTest {

    @Test
    fun knownErrorsGetTheirOwnMessage() {
        assertEquals(R.string.composer_error_voice_too_short, composerMessage(ApiError(400, "voice_too_short")).text)
        assertEquals(R.string.composer_error_image_rejected, composerMessage(ApiError(422, "post_image_rejected")).text)
        assertEquals(R.string.composer_error_song_gone, composerMessage(ApiError(400, "invalid_draft_song")).text)
        assertEquals(R.string.composer_error_gif_expired, composerMessage(ApiError(400, "invalid_gif_selection")).text)
    }

    @Test
    fun tooLargeDependsOnWhatWasUploaded() {
        assertEquals(R.string.composer_error_image_too_large, composerMessage(ApiError(413, "too_large", "POST /api/post-images")).text)
        assertEquals(R.string.composer_error_audio_too_large, composerMessage(ApiError(413, "too_large", "POST /api/voices/audio")).text)
        assertEquals(R.string.composer_error_voice_too_large, composerMessage(ApiError(413, "too_large", "POST /api/voices")).text)
    }

    @Test
    fun otherFailuresAreGenericWithATraceCode() {
        val error = ApiError(500, "boom")
        assertEquals(ComposerMessage(R.string.error_generic, trace = error.traceCode), composerMessage(error))
        assertEquals(R.string.error_offline, composerMessage(ApiError(0, "network_unavailable")).text)
        assertEquals(R.string.error_rate_limited, composerMessage(ApiError(429, "slow_down")).text)
        assertNull(composerMessage(IllegalStateException()).trace)
    }
}
