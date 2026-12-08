package cc.ysocial.android.post

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Plays audio attached to posts (voice messages, audio files, song previews) by streaming it from
 * its URL. One thing plays at a time: starting another stops the first. State is observable from
 * Compose, keyed by the URL being played.
 */
class PostAudioPlayer(private val context: Context, private val scope: CoroutineScope) {

    /** The URL that is playing, paused, or getting ready to play; null when nothing is. */
    var current by mutableStateOf<String?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    /** Buffering before the first sound. */
    var preparing by mutableStateOf(false)
        private set
    /** The last URL that failed to play, until it's tried again. */
    var failed by mutableStateOf<String?>(null)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set

    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private var noisyRegistered = false

    // Unplugged headphones or a disconnected speaker: pause rather than play out loud.
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }

    /** How far [url] has played, from 0 to 1; 0 when it isn't the current one. */
    fun progress(url: String): Float =
        if (url == current && durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /** Plays [url], or pauses / resumes it if it's the current one. [speech] picks the audio type. */
    fun toggle(url: String, speech: Boolean) {
        val active = player
        when {
            url != current || active == null -> start(url, speech)
            preparing -> stop()
            playing -> pause()
            else -> resume()
        }
    }

    /** Plays [url] from [fraction] (0 to 1) of the way in, stopping whatever else plays. */
    fun play(url: String, speech: Boolean, fraction: Float) = start(url, speech, fraction.coerceIn(0f, 1f))

    /** Jumps to [fraction] (0 to 1) of [url], if it's the current one and ready. */
    fun seek(url: String, fraction: Float) {
        val active = player ?: return
        if (url != current || preparing || durationMs <= 0) return
        val target = (durationMs * fraction.coerceIn(0f, 1f)).toLong()
        active.seekTo(target.toInt())
        positionMs = target
    }

    fun pause() {
        val active = player ?: return
        if (!playing) return
        active.pause()
        playing = false
        ticker?.cancel()
        unregisterNoisy()
    }

    /** Stops and forgets what was playing. */
    fun stop() {
        ticker?.cancel()
        unregisterNoisy()
        player?.release()
        player = null
        current = null
        playing = false
        preparing = false
        positionMs = 0
        durationMs = 0
    }

    private fun start(url: String, speech: Boolean, startFraction: Float = 0f) {
        stop()
        current = url
        failed = null
        preparing = true
        val created = MediaPlayer()
        player = created
        try {
            created.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(if (speech) AudioAttributes.CONTENT_TYPE_SPEECH else AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            created.setDataSource(url)
            created.setOnPreparedListener {
                if (player !== it) return@setOnPreparedListener
                preparing = false
                durationMs = it.duration.toLong().coerceAtLeast(0)
                if (startFraction > 0f && durationMs > 0) {
                    positionMs = (durationMs * startFraction).toLong()
                    it.seekTo(positionMs.toInt())
                }
                resume()
            }
            created.setOnCompletionListener {
                if (player !== it) return@setOnCompletionListener
                stop()
            }
            created.setOnErrorListener { mp, _, _ ->
                if (player === mp) {
                    stop()
                    failed = url
                }
                true
            }
            created.prepareAsync()
        } catch (_: Exception) {
            stop()
            failed = url
        }
    }

    private fun resume() {
        val active = player ?: return
        active.start()
        playing = true
        registerNoisy()
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                positionMs = active.currentPosition.toLong()
                delay(100)
            }
        }
    }

    private fun registerNoisy() {
        if (noisyRegistered) return
        ContextCompat.registerReceiver(
            context,
            noisy,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        noisyRegistered = true
    }

    private fun unregisterNoisy() {
        if (!noisyRegistered) return
        context.unregisterReceiver(noisy)
        noisyRegistered = false
    }
}
