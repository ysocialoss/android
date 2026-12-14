package cc.ysocial.android.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.annotation.RawRes

/** Short sounds while the app is open, as loud as notifications. A silenced phone stays silent. */
object AppSounds {
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun play(context: Context, @RawRes sound: Int) {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        try {
            MediaPlayer.create(context, sound, attributes, AudioManager.AUDIO_SESSION_ID_GENERATE)?.apply {
                setOnCompletionListener { it.release() }
                start()
            }
        } catch (_: RuntimeException) {
            // A sound isn't worth failing over.
        }
    }
}
