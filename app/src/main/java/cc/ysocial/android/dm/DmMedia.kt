package cc.ysocial.android.dm

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reading what the user picks to send, and recording and playing voice messages. */
object DmMedia {
    private const val MAX_EDGE = 2560
    private const val QUALITY = 85

    class TooLargeException : IllegalArgumentException("Files can be up to 25 MB.")

    /**
     * Reads a picked file. Still photos are re-encoded to WebP (longest edge 2560), like the web
     * client: smaller, and without location or other metadata. GIFs and animations are kept.
     */
    suspend fun read(context: Context, uri: Uri, asPhoto: Boolean): PreparedFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = "file"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)?.let { name = it }
                if (!cursor.isNull(1)) size = cursor.getLong(1)
            }
        }
        if (size > ThreadController.FILE_LIMIT) throw TooLargeException()
        val mime = resolver.getType(uri)?.lowercase() ?: "application/octet-stream"
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > ThreadController.FILE_LIMIT) throw TooLargeException()
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        } ?: throw IllegalArgumentException("That file couldn't be opened.")
        val still = mime.startsWith("image/") && mime != "image/gif" && mime != "image/svg+xml"
        if (asPhoto && still) reencode(bytes, name)?.let { return@withContext it }
        val bounds = if (mime.startsWith("image/")) dimensions(bytes) else null
        PreparedFile(bytes, name, mime, bounds?.first, bounds?.second)
    }

    /** A cropped photo, ready to send. Frees [bitmap]. */
    suspend fun cropped(bitmap: Bitmap, name: String): PreparedFile? = withContext(Dispatchers.Default) {
        try {
            encodeWebp(bitmap, QUALITY)?.let { PreparedFile(it, "${name.substringBeforeLast('.').ifBlank { "photo" }}.webp", "image/webp", bitmap.width, bitmap.height) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun dimensions(bytes: ByteArray): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
    }

    @Suppress("DEPRECATION")
    fun encodeWebp(bitmap: Bitmap, quality: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        return if (bitmap.compress(format, quality, out)) out.toByteArray() else null
    }

    private fun reencode(bytes: ByteArray, name: String): PreparedFile? {
        val bitmap = decode(bytes) ?: return null
        try {
            val webp = encodeWebp(bitmap, QUALITY) ?: return null
            val base = name.substringBeforeLast('.').ifBlank { "photo" }
            return PreparedFile(webp, "$base.webp", "image/webp", bitmap.width, bitmap.height)
        } finally {
            bitmap.recycle()
        }
    }

    /** Decodes at most [MAX_EDGE] on the longest side, upright (Android 9+ applies EXIF rotation). */
    fun decode(bytes: ByteArray): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_EDGE) {
                    val scale = MAX_EDGE.toFloat() / longest
                    decoder.setTargetSize((info.size.width * scale).roundToInt(), (info.size.height * scale).roundToInt())
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_EDGE) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            decoded?.let {
                val longest = max(it.width, it.height)
                if (longest <= MAX_EDGE) it else {
                    val scale = MAX_EDGE.toFloat() / longest
                    Bitmap.createScaledBitmap(it, (it.width * scale).roundToInt(), (it.height * scale).roundToInt(), true)
                        .also { scaled -> if (scaled !== it) it.recycle() }
                }
            }
        }
    } catch (_: Exception) {
        null
    }

    /** Plays decrypted audio straight from memory. */
    class BytesSource(private val bytes: ByteArray) : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= bytes.size) return -1
            val count = minOf(size, bytes.size - position.toInt())
            System.arraycopy(bytes, position.toInt(), buffer, offset, count)
            return count
        }

        override fun getSize(): Long = bytes.size.toLong()

        override fun close() = Unit
    }

    fun player(bytes: ByteArray): MediaPlayer = MediaPlayer().apply {
        setDataSource(BytesSource(bytes))
        prepare()
    }
}

/**
 * Records a voice message as AAC in MP4 (`audio/mp4`, which browsers play too), sampling the
 * level for the waveform. Up to [maxSeconds] ([MAX_SECONDS] for messages). The recording sits in the app's private cache
 * only until it's read back.
 */
class VoiceRecorder(private val context: Context, val maxSeconds: Int = MAX_SECONDS) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var started = 0L
    private val levels = ArrayList<Double>()

    val elapsedSeconds: Int get() = if (recorder == null) 0 else ((System.currentTimeMillis() - started) / 1000).toInt()

    fun start() {
        val output = File.createTempFile("voice", ".m4a", context.cacheDir)
        val media = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            media.setAudioSource(MediaRecorder.AudioSource.MIC)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioChannels(1)
            media.setAudioSamplingRate(44_100)
            media.setAudioEncodingBitRate(32_000)
            // A little past the limit: the UI stops at maxSeconds, before the recorder would.
            media.setMaxDuration((maxSeconds + 5) * 1000)
            media.setOutputFile(output.absolutePath)
            media.prepare()
            media.start()
        } catch (error: Exception) {
            media.release()
            output.delete()
            throw error
        }
        recorder = media
        file = output
        started = System.currentTimeMillis()
        levels.clear()
    }

    /** Call about every 100 ms while recording; returns the level, 0..1. */
    fun sample(): Double {
        val amplitude = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: Exception) {
            0
        }
        val level = (amplitude / 32_767.0).coerceIn(0.0, 1.0)
        levels += level
        return level
    }

    /** Stops and returns the recording, or null if it's too short or failed. */
    fun finish(): PreparedVoice? {
        val media = recorder ?: return null
        val output = file
        val seconds = max(1.0, ((System.currentTimeMillis() - started) / 1000.0).roundToInt().toDouble())
        recorder = null
        file = null
        val stopped = try {
            media.stop()
            true
        } catch (_: Exception) {
            false
        } finally {
            media.release()
        }
        try {
            if (!stopped || output == null || output.length() == 0L) return null
            return PreparedVoice(output.readBytes(), "audio/mp4", seconds, wave())
        } finally {
            output?.delete()
        }
    }

    fun cancel() {
        recorder?.let {
            try {
                it.stop()
            } catch (_: Exception) {
                // Nothing recorded yet.
            }
            it.release()
        }
        recorder = null
        file?.delete()
        file = null
    }

    /** 40 bars scaled to the loudest, rounded to two decimals, like the web client. */
    private fun wave(): List<Double> {
        val buckets = 40
        if (levels.isEmpty()) return emptyList()
        val bars = List(buckets) { bucket ->
            val from = (bucket * levels.size) / buckets
            val to = max(from + 1, ((bucket + 1) * levels.size) / buckets).coerceAtMost(levels.size)
            if (from >= levels.size) 0.0 else levels.subList(from, to).max()
        }
        val peak = max(0.05, bars.max())
        return bars.map { (it / peak * 100).roundToInt() / 100.0 }
    }

    companion object {
        const val MAX_SECONDS = 180
    }
}
