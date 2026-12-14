package cc.ysocial.android.voicechat

import io.livekit.android.room.track.VideoTrack
import kotlin.math.max
import kotlin.math.min

/** How sharp and smooth a shared screen is; better ones need more of the connection. */
enum class ScreenShareQuality(val label: String, val width: Int, val height: Int, val fps: Int, val bitrate: Int) {
    Sharpest("1080p30", 1920, 1080, 30, 6_000_000),
    Smooth("720p60", 1280, 720, 60, 5_000_000),
    Normal("720p30", 1280, 720, 30, 3_000_000),
    Light("480p", 854, 480, 30, 1_500_000),
    DataSaver("360p", 640, 360, 15, 600_000);

    /** Whether there's something smaller to send for those who only see the preview. */
    val hasPreview: Boolean get() = height > 360

    companion object {
        fun of(name: String?) = entries.find { it.name == name } ?: Normal
    }
}

/** A screen someone shares in the chat. [track] is there once this phone gets the picture. */
data class VoiceChatStream(
    val ownerId: String,
    val ownerName: String,
    val local: Boolean,
    val hasAudio: Boolean,
    /** Who watches it, without the viewer. */
    val watchers: List<String>,
    val track: VideoTrack?,
)

/** How loud shared screens are here, from 0 to 1. */
data class StreamVolume(val level: Float = 1f, val muted: Boolean = false) {
    val heard: Float get() = if (muted) 0f else level
}

/** The size that shows all of [width] x [height] within the [quality], as longest and shortest side. */
internal fun captureSize(width: Int, height: Int, quality: ScreenShareQuality): Pair<Int, Int> {
    val long = max(width, height)
    val short = min(width, height)
    if (short <= 0) return quality.width to quality.height
    val scale = minOf(1f, quality.width.toFloat() / long, quality.height.toFloat() / short)
    // Encoders want even numbers.
    return (long * scale).toInt() / 2 * 2 to (short * scale).toInt() / 2 * 2
}

internal fun parseWatching(value: String?): List<String> =
    value.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
