package cc.ysocial.android.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.annotation.RawRes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import cc.ysocial.android.R

/** Short sounds while the app is open, as loud as notifications. A silenced phone stays silent. */
object AppSounds {
    private val notification = attributes(AudioAttributes.USAGE_NOTIFICATION)

    /** For sounds in a call, as loud as the call and where it's heard. */
    val Call: AudioAttributes = attributes(AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING)
    private val ringtone = attributes(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)

    private fun attributes(usage: Int) =
        AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    fun play(context: Context, @RawRes sound: Int, attributes: AudioAttributes = notification) {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        if (attributes !== Call && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        try {
            MediaPlayer.create(context, sound, attributes, AudioManager.AUDIO_SESSION_ID_GENERATE)?.apply {
                setOnCompletionListener { it.release() }
                start()
            }
        } catch (_: RuntimeException) {
            // A sound isn't worth failing over.
        }
    }

    /** Rings until the returned function is called; only vibrates if the phone is set to that. */
    fun ring(context: Context): () -> Unit {
        val audio = context.getSystemService(AudioManager::class.java) ?: return {}
        if (audio.ringerMode == AudioManager.RINGER_MODE_SILENT) return {}
        val vibrator = context.getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }
        val player = if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) null else try {
            MediaPlayer.create(context, R.raw.ringtone, ringtone, AudioManager.AUDIO_SESSION_ID_GENERATE)?.apply {
                isLooping = true
                start()
            }
        } catch (_: RuntimeException) {
            null
        }
        val pattern = longArrayOf(0, 900, 1_100)
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0), ringtone)
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0, ringtone)
        }
        return {
            vibrator?.cancel()
            runCatching {
                player?.stop()
                player?.release()
            }
        }
    }
}
