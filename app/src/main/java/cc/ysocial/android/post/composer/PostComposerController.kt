package cc.ysocial.android.post.composer

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import cc.ysocial.android.R
import cc.ysocial.android.dm.DmMedia
import cc.ysocial.android.dm.VoiceRecorder
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.PostAttachments
import cc.ysocial.shared.api.DraftGif
import cc.ysocial.shared.api.DraftPoll
import cc.ysocial.shared.api.FoundUser
import cc.ysocial.shared.api.GifItem
import cc.ysocial.shared.api.PostDraft
import cc.ysocial.shared.api.PostDraftInput
import cc.ysocial.shared.api.PostImagesApi
import cc.ysocial.shared.api.PostInput
import cc.ysocial.shared.api.SongSearchItem
import cc.ysocial.shared.api.TopicCount
import cc.ysocial.shared.api.VoiceChatAudience
import cc.ysocial.shared.api.VoiceDraft
import cc.ysocial.shared.api.VoicesApi
import cc.ysocial.shared.composer.ComposerInspiration
import cc.ysocial.shared.composer.ComposerSnapshot
import cc.ysocial.shared.composer.ComposerState
import cc.ysocial.shared.composer.MentionQuery
import cc.ysocial.shared.composer.PostComposer
import cc.ysocial.shared.composer.TopicQuery
import cc.ysocial.shared.contract.PollOption
import cc.ysocial.shared.contract.PostGif
import cc.ysocial.shared.contract.PostImage
import cc.ysocial.shared.contract.PostPoll
import cc.ysocial.shared.contract.PostSong
import cc.ysocial.shared.contract.PostVoice
import cc.ysocial.shared.contract.PostVoiceChat
import cc.ysocial.shared.contract.User
import cc.ysocial.shared.network.MediaUrl
import coil3.imageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import coil3.size.Size as CoilSize

private val lineBreak = Regex("\\s*[\r\n\u2028\u2029]+\\s*")
private const val CROP_QUALITY = 92

/** An image in the composer: still being checked by the server, or uploaded. [model] is what Coil shows. */
sealed interface ComposerImage {
    val key: String
    val model: Any

    data class Checking(override val key: String, override val model: Any) : ComposerImage
    data class Ready(override val key: String, val id: String, override val model: Any) : ComposerImage
}

/** The composer's voice message or audio file. */
sealed interface ComposerVoice {
    data object Idle : ComposerVoice
    data class Recording(val recorder: VoiceRecorder) : ComposerVoice

    /** Uploaded and being converted by the server; [name] is set for audio files. */
    data class Processing(val name: String?) : ComposerVoice
    /** Processed; [local] is the recording or file as picked, to play it back before it's posted. */
    class Ready(val draft: VoiceDraft, val local: ByteArray?) : ComposerVoice
}

/** The voice chat the composer is about to start: who can join, and the people invited. The text is its title. */
data class ComposerVoiceChat(
    val audience: VoiceChatAudience = VoiceChatAudience.Friends,
    val invitees: List<FoundUser> = emptyList(),
)

/** A post handed off to be sent, with what's needed to put it back if sending fails. */
class OutgoingPost(
    val input: PostInput,
    /** What the post shows while it's being sent. */
    val attachments: PostAttachments,
    internal val restore: Restorable,
    /** The saved draft this post came from, deleted once it's posted. */
    val draftId: String?,
)

/** The composer's contents, kept to put back when sending fails. */
class Restorable internal constructor(
    internal val text: String,
    internal val gif: DraftGif?,
    internal val song: PostSong?,
    internal val poll: DraftPoll?,
    internal val imageIds: List<String>,
    internal val voice: VoiceDraft?,
    internal val voiceLocal: ByteArray?,
    internal val draftId: String?,
    internal val voiceChat: ComposerVoiceChat? = null,
)

/**
 * The post composer's state and work: the text and attachments, uploads (images, voice messages,
 * audio files), drafts, and `#topic` / `@mention` suggestions. It outlives the composer being
 * closed, so nothing typed is lost; [dispose] drops what was uploaded but never posted.
 *
 * [quote] makes it write a quote of that post, [replyTo] a reply to it; drafts are only for
 * ordinary posts ([draftsEnabled]).
 */
class PostComposerController(
    private val context: Context,
    private val apis: ComposerApis,
    private val scope: CoroutineScope,
    val quote: Post? = null,
    val replyTo: Post? = null,
    val draftsEnabled: Boolean = quote == null && replyTo == null,
    /** Whether the viewer may post now (signed in and approved). */
    private val canPost: () -> Boolean = { true },
) {
    val baseUrl: String get() = apis.baseUrl
    val songsApi get() = apis.songs

    /**
     * An uploaded image for Coil. Until it's posted only its uploader may load it, so the request
     * carries the session.
     */
    fun serverImage(id: String): Any {
        val request = ImageRequest.Builder(context).data(MediaUrl.postImage(baseUrl, id))
        apis.sessionToken()?.let { token ->
            request.httpHeaders(NetworkHeaders.Builder().set("Authorization", "Bearer $token").build())
        }
        return request.build()
    }

    val gifsApi get() = apis.gifs
    val suggestionsApi get() = apis.suggestions

    var text by mutableStateOf(TextFieldValue(""))
        private set

    var gif by mutableStateOf<DraftGif?>(null)
        private set

    var song by mutableStateOf<PostSong?>(null)
        private set

    var poll by mutableStateOf<DraftPoll?>(null)
        private set

    val images = mutableStateListOf<ComposerImage>()

    /** The image being cropped. */
    var cropping by mutableStateOf<ComposerImage.Ready?>(null)
        private set

    /** Set while the composer starts a voice chat instead of writing a post. */
    var voiceChat by mutableStateOf<ComposerVoiceChat?>(null)
        private set

    /** Whether the server has voice chats turned on. */
    var voiceChatsAvailable by mutableStateOf(false)
        private set

    var imageError by mutableStateOf<ComposerMessage?>(null)
        private set

    var voice by mutableStateOf<ComposerVoice>(ComposerVoice.Idle)
        private set

    var voiceError by mutableStateOf<ComposerMessage?>(null)
        private set

    /** Something to show once, e.g. as a toast; clear it with [consumeNotice]. */
    var notice by mutableStateOf<ComposerMessage?>(null)
        private set

    /** Shown instead of a placeholder while the composer is empty. */
    var inspiration by mutableStateOf(ComposerInspiration.pick())
        private set

    var draftId by mutableStateOf<String?>(null)
        private set

    private var baseline by mutableStateOf(ComposerSnapshot.EMPTY)

    /** The viewer's saved drafts, newest first; loaded by [loadDrafts]. */
    val drafts = mutableStateListOf<PostDraft>()

    var draftsLoading by mutableStateOf(false)
        private set

    var savingDraft by mutableStateOf(false)
        private set

    private val imageQueue = ArrayDeque<Pair<String, Uri>>()
    private var imageJob: Job? = null
    private var voiceJob: Job? = null
    private var voiceJobId: String? = null
    private var voiceGeneration = 0

    val imagesBusy: Boolean get() = images.any { it is ComposerImage.Checking }
    val voiceBusy: Boolean get() = voice is ComposerVoice.Processing || voice is ComposerVoice.Recording
    val imageIds: List<String> get() = images.filterIsInstance<ComposerImage.Ready>().map { it.id }
    private val readyVoice: VoiceDraft? get() = (voice as? ComposerVoice.Ready)?.draft

    private val state: ComposerState
        get() = ComposerState(
            text = text.text,
            canPost = canPost(),
            hasGif = gif != null,
            hasSong = song != null,
            hasVoice = readyVoice != null,
            poll = poll,
            imageCount = images.count { it is ComposerImage.Ready },
            imagesBusy = imagesBusy,
            voiceBusy = voiceBusy,
        )

    val length: Int by derivedStateOf { PostComposer.length(text.text) }
    val canPublish: Boolean by derivedStateOf {
        if (voiceChat != null) canPost() && voiceChatInput() != null else PostComposer.canPublish(state)
    }
    val hasContent: Boolean by derivedStateOf { PostComposer.hasContent(state) || images.isNotEmpty() || voiceBusy }
    val canSaveDraft: Boolean by derivedStateOf { draftsEnabled && voiceChat == null && PostComposer.canSaveDraft(state) }

    /** Whether there's something that would be lost: content that isn't saved as it is. */
    val dirty: Boolean by derivedStateOf { hasContent && snapshot() != baseline }

    /** Whether more images fit. */
    val imagesFull: Boolean get() = images.size >= PostImagesApi.MAX_IMAGES

    private fun snapshot() = ComposerSnapshot(
        text = text.text,
        gifUrl = gif?.url,
        poll = poll,
        imageIds = imageIds,
        voiceToken = readyVoice?.token,
        songId = song?.id,
    )

    fun consumeNotice() {
        notice = null
    }

    // ---- Text and suggestions ----

    fun onTextChange(value: TextFieldValue) {
        // At most two blank lines in a row, like the server allows.
        val limited = PostComposer.limitBlankLines(value.text, value.selection.end)
        text = when {
            // A voice chat's title is on one line.
            voiceChat != null -> value.copy(text = value.text.replace(lineBreak, " "))
            limited.text == value.text -> value
            else -> TextFieldValue(limited.text, TextRange(limited.caret))
        }
        updateSuggestions()
    }

    /** Topics starting with the `#prefix` being typed. */
    var topicSuggestions by mutableStateOf<List<TopicCount>>(emptyList())
        private set

    /** Accounts matching the `@handle` being typed. */
    var mentionSuggestions by mutableStateOf<List<User>>(emptyList())
        private set

    private var topicsFound: Pair<String, List<TopicCount>>? = null
    private var topicPrefix: String? = null
    private var topicJob: Job? = null
    private var mentionQuery: String? = null
    private var mentionJob: Job? = null
    private var dismissedAt: Int? = null

    private fun caret() = text.selection.end.takeIf { text.selection.collapsed }

    private fun updateSuggestions() {
        val caret = caret()
        val mention = caret?.let { MentionQuery.at(text.text, it) }
        val topic = if (mention == null) caret?.let { TopicQuery.at(text.text, it) } else null
        if (dismissedAt != null && dismissedAt != (topic?.start ?: mention?.start)) dismissedAt = null

        val prefix = topic?.prefix
        if (prefix != topicPrefix) {
            topicPrefix = prefix
            topicJob?.cancel()
            if (prefix != null) {
                topicJob = scope.launch {
                    delay(120)
                    try {
                        topicsFound = prefix to apis.suggestions.topics(prefix)
                        showTopics()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        // Suggestions are optional.
                    }
                }
            }
        }
        showTopics()

        val query = mention?.query
        if (query != mentionQuery) {
            mentionQuery = query
            mentionJob?.cancel()
            mentionSuggestions = emptyList()
            if (query != null) {
                mentionJob = scope.launch {
                    delay(150)
                    try {
                        val users = apis.suggestions.mentions(query)
                        if (mentionQuery == query) mentionSuggestions = users
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        mentionSuggestions = emptyList()
                    }
                }
            }
        }
        if (query == null || dismissedAt == mention.start) mentionSuggestions = emptyList()
    }

    private fun showTopics() {
        val caret = caret()
        val topic = caret?.let { TopicQuery.at(text.text, it) }
        val prefix = topic?.prefix
        val found = topicsFound
        // Results for a shorter prefix still hold those for a longer one, while that's loading.
        val items = if (prefix != null && found != null && prefix.startsWith(found.first)) {
            found.second.filter { it.name.startsWith(prefix) }
        } else {
            emptyList()
        }
        val complete = items.size == 1 && items[0].name == prefix
        topicSuggestions = if (topic == null || complete || dismissedAt == topic.start) emptyList() else items
    }

    fun pickTopic(name: String) {
        val caret = caret() ?: return
        val query = TopicQuery.at(text.text, caret) ?: return
        val done = query.complete(text.text, name)
        onTextChange(TextFieldValue(done.text, TextRange(done.caret)))
    }

    fun pickMention(user: User) {
        val caret = caret() ?: return
        val query = MentionQuery.at(text.text, caret) ?: return
        val done = query.complete(text.text, user.handle)
        dismissedAt = query.start
        onTextChange(TextFieldValue(done.text, TextRange(done.caret)))
    }

    // ---- GIF, song and poll ----

    fun pickGif(item: GifItem) {
        gif = DraftGif(item.url, item.previewUrl, item.title, item.width, item.height, item.token)
    }

    fun removeGif() {
        gif = null
    }

    /** Picks a search result: the server returns the full song, which is then attached. */
    fun pickSong(item: SongSearchItem, onDone: (Boolean) -> Unit) {
        scope.launch {
            try {
                song = apis.songs.select(item.id)
                onDone(true)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                notice = composerMessage(failure)
                onDone(false)
            }
        }
    }

    fun removeSong() {
        song = null
    }

    fun addPoll() {
        if (poll == null) poll = PostComposer.emptyPoll()
    }

    fun updatePoll(value: DraftPoll) {
        poll = value
    }

    fun removePoll() {
        poll = null
    }

    // ---- Images ----

    /** Uploads picked images in order, up to four in all. */
    fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val room = PostImagesApi.MAX_IMAGES - images.size
        if (uris.size > room) {
            imageError = ComposerMessage(R.string.composer_error_four_images)
            if (room <= 0) return
        } else {
            imageError = null
        }
        for (uri in uris.take(room)) {
            val key = UUID.randomUUID().toString()
            images += ComposerImage.Checking(key, uri)
            imageQueue += key to uri
        }
        if (imageJob?.isActive != true) imageJob = scope.launch { uploadQueued() }
    }

    private suspend fun uploadQueued() {
        while (true) {
            val (key, uri) = imageQueue.removeFirstOrNull() ?: return
            if (images.none { it.key == key }) continue
            try {
                val file = DmMedia.read(context, uri, asPhoto = true)
                if (file.bytes.size > PostImagesApi.MAX_BYTES) {
                    throw ImageTooLarge()
                }
                val uploaded = apis.images.upload(file.bytes, file.name)
                val index = images.indexOfFirst { it.key == key }
                if (index < 0) {
                    discardImage(uploaded.id)
                } else {
                    images[index] = ComposerImage.Ready(key, uploaded.id, file.bytes)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                images.removeAll { it.key == key }
                imageError = when (failure) {
                    is ImageTooLarge, is DmMedia.TooLargeException -> ComposerMessage(R.string.composer_error_image_too_large)
                    else -> composerMessage(failure)
                }
            }
        }
    }

    private class ImageTooLarge : Exception()

    /** Opens [image] for cropping. */
    fun crop(image: ComposerImage) {
        cropping = image as? ComposerImage.Ready
    }

    fun cancelCrop() {
        cropping = null
    }

    /** [image] as a bitmap to crop, or null when it can't be read. */
    suspend fun bitmap(image: ComposerImage.Ready): Bitmap? = when (val model = image.model) {
        is ByteArray -> withContext(Dispatchers.Default) { DmMedia.decode(model) }
        is ImageRequest -> {
            val request = model.newBuilder().size(CoilSize.ORIGINAL).allowHardware(false).build()
            context.imageLoader.execute(request).image?.toBitmap()
        }
        else -> null
    }

    /** Puts [bitmap] in the place of the image being cropped, uploading it like a picked one. */
    fun saveCrop(bitmap: Bitmap) {
        val before = cropping ?: return
        cropping = null
        val index = images.indexOfFirst { it.key == before.key }
        if (index < 0) return
        imageError = null
        images[index] = ComposerImage.Checking(before.key, bitmap)
        scope.launch {
            // Where it is by now; gone when the composer was emptied meanwhile.
            fun replace(image: ComposerImage): Boolean {
                val at = images.indexOfFirst { it.key == before.key }
                if (at >= 0) images[at] = image
                return at >= 0
            }
            try {
                val bytes = withContext(Dispatchers.Default) { checkNotNull(DmMedia.encodeWebp(bitmap, CROP_QUALITY)) }
                if (bytes.size > PostImagesApi.MAX_BYTES) throw ImageTooLarge()
                val uploaded = apis.images.upload(bytes, "image.webp")
                if (!replace(ComposerImage.Ready(before.key, uploaded.id, bytes))) discardImage(uploaded.id)
                discardImage(before.id)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                if (replace(before)) {
                    imageError = if (failure is ImageTooLarge) ComposerMessage(R.string.composer_error_image_too_large) else composerMessage(failure)
                } else {
                    discardImage(before.id)
                }
            }
        }
    }

    // ---- Voice chats ----

    /** Finds out whether voice chats can be offered. */
    fun loadVoiceChats() {
        if (!draftsEnabled) return
        scope.launch {
            try {
                voiceChatsAvailable = apis.voiceChats.available()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Not offered then.
            }
        }
    }

    /** A voice chat has a title only, so nothing else may be attached. */
    val canStartVoiceChat: Boolean
        get() = gif == null && song == null && poll == null && images.isEmpty() && voice == ComposerVoice.Idle

    fun startVoiceChat() {
        if (!canStartVoiceChat) return
        voiceChat = ComposerVoiceChat()
        val title = text.text.trim().replace(lineBreak, " ")
        text = TextFieldValue(title, TextRange(title.length))
        updateSuggestions()
    }

    fun updateVoiceChat(value: ComposerVoiceChat) {
        voiceChat = value
    }

    /** Back to writing a post, keeping the title as its text. */
    fun closeVoiceChat() {
        voiceChat = null
        updateSuggestions()
    }

    private fun voiceChatInput(): PostInput? = voiceChat?.let { chat ->
        // People invited before switching to another audience aren't invited.
        val invitees = if (chat.audience == VoiceChatAudience.People) chat.invitees.map { it.id } else emptyList()
        PostComposer.voiceChatPost(text.text, chat.audience, invitees)
    }

    fun removeImage(image: ComposerImage) {
        images.removeAll { it.key == image.key }
        imageError = null
        if (image is ComposerImage.Ready) discardImage(image.id)
    }

    private fun discardImage(id: String) {
        // The server expires images that couldn't be removed.
        scope.launch { runCatching { apis.images.discard(id) } }
    }

    private fun replaceImages(ids: List<String>) {
        val keep = ids.toSet()
        imageQueue.clear()
        images.filterIsInstance<ComposerImage.Ready>().filter { it.id !in keep }.forEach { discardImage(it.id) }
        images.clear()
        images += ids.map { ComposerImage.Ready(UUID.randomUUID().toString(), it, serverImage(it)) }
        imageError = null
    }

    // ---- Voice messages and audio files ----

    /** Starts recording; false when the microphone couldn't be opened. */
    fun startRecording(): Boolean {
        if (voice != ComposerVoice.Idle) return false
        val recorder = VoiceRecorder(context, maxSeconds = (VoicesApi.MAX_VOICE_MS / 1000).toInt())
        return try {
            recorder.start()
            voiceError = null
            voice = ComposerVoice.Recording(recorder)
            true
        } catch (_: Exception) {
            voiceError = ComposerMessage(R.string.composer_error_microphone)
            false
        }
    }

    fun cancelRecording() {
        (voice as? ComposerVoice.Recording)?.recorder?.cancel()
        voice = ComposerVoice.Idle
    }

    /** Stops recording and uploads it. */
    fun finishRecording() {
        val recorder = (voice as? ComposerVoice.Recording)?.recorder ?: return
        val recording = recorder.finish()
        if (recording == null) {
            voice = ComposerVoice.Idle
            voiceError = ComposerMessage(R.string.composer_error_invalid_voice)
            return
        }
        if (recording.seconds * 1000 < VoicesApi.MIN_VOICE_MS) {
            voice = ComposerVoice.Idle
            voiceError = ComposerMessage(R.string.composer_error_voice_too_short)
            return
        }
        upload(name = null, local = recording.bytes) { jobId -> apis.voices.uploadVoice(recording.bytes, recording.mime, jobId) }
    }

    /** Uploads a picked audio file (MP3, WAV, FLAC or M4A up to 50 MB). */
    fun addAudio(uri: Uri) {
        if (voice != ComposerVoice.Idle) return
        voiceError = null
        val generation = ++voiceGeneration
        voice = ComposerVoice.Processing(name = "")
        voiceJob = scope.launch {
            val file = try {
                readAudio(uri)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: AudioProblem) {
                if (generation == voiceGeneration) {
                    voice = ComposerVoice.Idle
                    voiceError = ComposerMessage(failure.text)
                }
                return@launch
            } catch (_: Exception) {
                if (generation == voiceGeneration) {
                    voice = ComposerVoice.Idle
                    voiceError = ComposerMessage(R.string.composer_error_invalid_audio)
                }
                return@launch
            }
            if (generation != voiceGeneration) return@launch
            val name = file.name.replace(Regex("\\.(mp3|wav|wave|flac|m4a)$", RegexOption.IGNORE_CASE), "")
            upload(name, local = file.bytes) { jobId -> apis.voices.uploadAudio(file.bytes, file.mime, file.name, jobId) }
        }
    }

    private fun upload(name: String?, local: ByteArray, send: suspend (String) -> VoiceDraft) {
        val generation = ++voiceGeneration
        val jobId = UUID.randomUUID().toString()
        voiceJobId = jobId
        voice = ComposerVoice.Processing(name)
        voiceJob = scope.launch {
            try {
                val draft = send(jobId)
                if (generation != voiceGeneration) {
                    discardVoice(draft.token)
                    return@launch
                }
                voiceJobId = null
                voice = ComposerVoice.Ready(draft, local)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                if (generation != voiceGeneration) return@launch
                voiceJobId = null
                voice = ComposerVoice.Idle
                voiceError = composerMessage(failure)
            }
        }
    }

    /** Removes the voice message or audio file, or stops it being processed. */
    fun removeVoice() {
        voiceGeneration++
        when (val current = voice) {
            is ComposerVoice.Recording -> current.recorder.cancel()
            is ComposerVoice.Processing -> {
                voiceJob?.cancel()
                voiceJobId?.let { id -> scope.launch { runCatching { apis.voices.cancelJob(id) } } }
            }
            is ComposerVoice.Ready -> discardVoice(current.draft.token)
            ComposerVoice.Idle -> Unit
        }
        voiceJobId = null
        voice = ComposerVoice.Idle
        voiceError = null
    }

    private fun discardVoice(token: String) {
        scope.launch { runCatching { apis.voices.discard(token) } }
    }

    private class AudioFile(val bytes: ByteArray, val name: String, val mime: String?)

    private class AudioProblem(val text: Int) : Exception()

    private suspend fun readAudio(uri: Uri): AudioFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = "audio"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)?.let { name = it }
                if (!cursor.isNull(1)) size = cursor.getLong(1)
            }
        }
        val mime = resolver.getType(uri)
        if (!VoicesApi.isAudioUpload(name, mime)) throw AudioProblem(R.string.composer_error_invalid_audio)
        if (size > VoicesApi.MAX_AUDIO_BYTES) throw AudioProblem(R.string.composer_error_audio_too_large)
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > VoicesApi.MAX_AUDIO_BYTES) throw AudioProblem(R.string.composer_error_audio_too_large)
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        } ?: throw AudioProblem(R.string.composer_error_invalid_audio)
        AudioFile(bytes, name, mime)
    }

    // ---- Drafts ----

    fun loadDrafts() {
        if (!draftsEnabled || draftsLoading) return
        draftsLoading = true
        scope.launch {
            try {
                val loaded = apis.drafts.list()
                drafts.clear()
                drafts += loaded
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // The list stays as it was; the menu offers what it has.
            } finally {
                draftsLoading = false
            }
        }
    }

    /** Saves the composer as a draft (replacing the draft it came from) and empties it. */
    fun saveDraft(onSaved: () -> Unit = {}) {
        if (!canSaveDraft || savingDraft) return
        savingDraft = true
        val input = PostDraftInput(
            content = text.text,
            gif = gif,
            poll = poll,
            songId = song?.id,
            imageIds = imageIds,
        )
        scope.launch {
            try {
                val saved = apis.drafts.save(input, draftId)
                drafts.removeAll { it.id == saved.id }
                drafts.add(0, saved)
                reset(discardUploads = false)
                notice = ComposerMessage(R.string.composer_draft_saved)
                // Done before onSaved, which may go on to open another draft.
                savingDraft = false
                onSaved()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                notice = composerMessage(failure)
            } finally {
                savingDraft = false
            }
        }
    }

    /**
     * Opens [picked] in the composer. A changed composer is saved first, when it can be; otherwise
     * nothing happens and [notice] says why. A draft without images is deleted once it's open, since
     * it's in the composer now; one with images stays until it's posted, so they don't expire.
     */
    fun openDraft(picked: PostDraft) {
        if (savingDraft) return
        if (dirty) {
            if (!canSaveDraft) {
                notice = ComposerMessage(R.string.composer_error_post_still_open)
                return
            }
            saveDraft { openDraft(picked) }
            return
        }
        scope.launch {
            val chosen = try {
                val fresh = apis.drafts.list()
                drafts.clear()
                drafts += fresh
                fresh.firstOrNull { it.id == picked.id } ?: run {
                    notice = ComposerMessage(R.string.composer_error_draft_gone)
                    return@launch
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                picked
            }
            voiceChat = null
            replaceImages(chosen.imageIds)
            text = TextFieldValue(chosen.content, TextRange(chosen.content.length))
            gif = chosen.gif
            song = chosen.song
            poll = chosen.poll
            removeVoice()
            draftId = chosen.id
            baseline = snapshot()
            updateSuggestions()
            if (chosen.imageIds.isNotEmpty()) return@launch
            try {
                apis.drafts.delete(chosen.id)
                drafts.removeAll { it.id == chosen.id }
                draftId = null
                baseline = ComposerSnapshot.EMPTY
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                notice = composerMessage(failure)
            }
        }
    }

    fun deleteDraft(removed: PostDraft) {
        scope.launch {
            try {
                apis.drafts.delete(removed.id)
                drafts.removeAll { it.id == removed.id }
                if (removed.id == draftId) {
                    draftId = null
                    baseline = ComposerSnapshot.EMPTY
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                notice = composerMessage(failure)
            }
        }
    }

    /** Throws away what's in the composer, and the draft it came from. */
    fun discard() {
        draftId?.let { id ->
            drafts.removeAll { it.id == id }
            scope.launch { runCatching { apis.drafts.delete(id) } }
        }
        reset(discardUploads = true)
    }

    private fun reset(discardUploads: Boolean) {
        if (discardUploads) {
            replaceImages(emptyList())
            removeVoice()
        } else {
            imageQueue.clear()
            images.clear()
            voiceGeneration++
            voice = ComposerVoice.Idle
        }
        imageError = null
        voiceError = null
        voiceChat = null
        cropping = null
        text = TextFieldValue("")
        gif = null
        song = null
        poll = null
        draftId = null
        baseline = ComposerSnapshot.EMPTY
        updateSuggestions()
    }

    // ---- Publishing ----

    /**
     * Takes the post out of the composer to be sent, leaving it empty. Null when it can't be posted
     * yet. Give it back with [restore] if sending fails.
     */
    fun takeOutgoing(): OutgoingPost? {
        if (!canPublish) return null
        voiceChatInput()?.let { return takeVoiceChat(it) }
        val pollInput = poll?.let { PostComposer.pollInput(it) }
        val voiceDraft = readyVoice
        val ids = imageIds
        val content = text.text.trim()
        val input = PostInput(
            content = content,
            gifToken = gif?.token?.takeIf { it.isNotEmpty() },
            voiceToken = voiceDraft?.token,
            songId = song?.id,
            attachmentIds = ids,
            poll = pollInput,
            quotedPostId = quote?.id,
        )
        val attachments = PostAttachments(
            images = ids.map { PostImage(it) },
            gif = gif?.let { PostGif(it.url, it.title) },
            voice = voiceDraft?.let {
                PostVoice(it.url, it.durationMs, it.bytes, it.waveform, it.kind, it.name, it.bitrate)
            },
            song = song,
            poll = pollInput?.let { p -> PostPoll(p.title, p.options.map { PollOption(it) }, p.anonymous) },
        )
        val outgoing = OutgoingPost(
            input = input,
            attachments = attachments,
            restore = Restorable(text.text, gif, song, poll, ids, voiceDraft, (voice as? ComposerVoice.Ready)?.local, draftId),
            draftId = draftId,
        )
        draftId?.let { id -> drafts.removeAll { it.id == id } }
        reset(discardUploads = false)
        inspiration = ComposerInspiration.pick(inspiration)
        return outgoing
    }

    private fun takeVoiceChat(input: PostInput): OutgoingPost {
        val started = PostVoiceChat(
            audience = input.voiceChat?.audience.orEmpty(),
            hostId = "",
            participantCount = 0,
            startedAt = Instant.fromEpochMilliseconds(System.currentTimeMillis()).toString(),
        )
        val outgoing = OutgoingPost(
            input = input,
            attachments = PostAttachments(voiceChat = started),
            restore = Restorable(text.text, null, null, null, emptyList(), null, null, draftId, voiceChat),
            draftId = draftId,
        )
        draftId?.let { id -> drafts.removeAll { it.id == id } }
        reset(discardUploads = false)
        return outgoing
    }

    /** Puts a post that failed to send back, unless something new was started meanwhile. */
    fun restore(outgoing: OutgoingPost): Boolean {
        if (hasContent) return false
        val saved = outgoing.restore
        text = TextFieldValue(saved.text, TextRange(saved.text.length))
        gif = saved.gif
        song = saved.song
        poll = saved.poll
        voiceChat = saved.voiceChat
        images.clear()
        images += saved.imageIds.map { ComposerImage.Ready(UUID.randomUUID().toString(), it, serverImage(it)) }
        voice = saved.voice?.let { ComposerVoice.Ready(it, saved.voiceLocal) } ?: ComposerVoice.Idle
        draftId = saved.draftId
        updateSuggestions()
        return true
    }

    /** Deletes a posted draft. */
    fun draftPosted(id: String) {
        drafts.removeAll { it.id == id }
        scope.launch { runCatching { apis.drafts.delete(id) } }
    }

    /** Drops uploads that were never posted; call when this composer is gone for good. */
    fun dispose() {
        imageJob?.cancel()
        topicJob?.cancel()
        mentionJob?.cancel()
        imageQueue.clear()
        val ids = imageIds
        scope.launch(NonCancellable) { ids.forEach { runCatching { apis.images.discard(it) } } }
        images.clear()
        removeVoice()
    }
}
