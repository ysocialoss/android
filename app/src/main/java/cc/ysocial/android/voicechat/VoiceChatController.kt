package cc.ysocial.android.voicechat

import android.content.Context
import android.content.pm.PackageManager
import android.Manifest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import cc.ysocial.android.R
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.VoiceChatsApi
import cc.ysocial.shared.api.VoiceChatTicket
import cc.ysocial.shared.network.ApiError
import io.livekit.android.room.participant.AudioPresets
import io.livekit.android.ConnectOptions
import io.livekit.android.events.DisconnectReason
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.LiveKit
import io.livekit.android.room.participant.AudioTrackPublishDefaults
import io.livekit.android.room.participant.Participant
import io.livekit.android.room.Room
import io.livekit.android.room.track.RemoteAudioTrack
import io.livekit.android.room.track.RemoteTrackPublication
import io.livekit.android.room.track.Track
import io.livekit.android.RoomOptions
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import cc.ysocial.android.ui.AppSounds
import cc.ysocial.shared.dm.DmCallsApi
import android.content.Intent
import io.livekit.android.AudioOptions
import io.livekit.android.LiveKitOverrides
import io.livekit.android.renderer.TextureViewRenderer
import io.livekit.android.room.participant.VideoTrackPublishDefaults
import io.livekit.android.room.track.LocalVideoTrackOptions
import io.livekit.android.room.track.VideoCaptureParameter
import io.livekit.android.room.track.VideoEncoding
import io.livekit.android.room.track.VideoPreset
import io.livekit.android.room.track.VideoQuality
import io.livekit.android.room.track.VideoTrack
import io.livekit.android.room.track.screencapture.ScreenCaptureParams

/**
 * The one voice chat this phone is in. It lives with the process, not with a screen, and
 * [VoiceChatService] keeps it going while the app is in the background.
 *
 * The talking goes through LiveKit: the server gives a ticket for the chat's room, and says there
 * who hears nobody, who the host muted and who voted to remove whom.
 */
class VoiceChatController(
    private val context: Context,
    private val api: VoiceChatsApi,
    private val calls: DmCallsApi,
    private val scope: CoroutineScope,
    /** Before talking starts, to stop whatever plays. */
    private val onJoin: () -> Unit,
    /** Hung up a call in a chat, so it shows there at once. */
    private val onCallLeft: (conversationId: String) -> Unit,
) {
    private val prefs = context.getSharedPreferences("voice_chat_people", Context.MODE_PRIVATE)

    var session by mutableStateOf<VoiceChatSession?>(null)
        private set

    /** A chat the viewer asked to join, until the phone's permissions are settled. */
    var requested by mutableStateOf<VoiceChatTarget?>(null)
        private set

    private var room: Room? = null
    private var job: Job? = null
    private var deafenJob: Job? = null
    private var micBeforeDeafen = false
    private var watchingJob: Job? = null
    private var streamLostJob: Job? = null

    val devices = VoiceDevices(context)

    var streamVolume by mutableStateOf(StreamVolume(prefs.getFloat("streams:level", 1f), prefs.getBoolean("streams:muted", false)))
        private set

    val shareQuality: ScreenShareQuality get() = ScreenShareQuality.of(prefs.getString("share:quality", null))

    /** Whether the screen with everyone is open, which shows small previews of shared screens. */
    var previewing = false
        set(value) {
            if (field == value) return
            field = value
            room?.let(::subscribe)
        }

    fun isIn(postId: String): Boolean = session?.let { !it.target.isCall && it.target.postId == postId && it.status.active } == true

    /** The chat whose call the viewer is in. */
    val conversationId: String? get() = session?.takeIf { it.status.active }?.target?.conversationId

    /** Joins [target] once the microphone was asked for; see [VoiceChatHost]. */
    fun request(target: VoiceChatTarget) {
        if (session?.let { it.status.active && it.target.sameAs(target) } != true) requested = target
    }

    /** Joins the requested chat, leaving the one before. Without a microphone one can still listen. */
    fun join() {
        val target = requested ?: return
        requested = null
        leave()
        onJoin()
        session = VoiceChatSession(target, VoiceChatStatus.Connecting)
        VoiceChatService.start(context)
        job = scope.launch { stay(target) }
    }

    fun leave() {
        val before = session
        if (before?.status == VoiceChatStatus.Live) AppSounds.play(context, R.raw.call_leave, AppSounds.Call)
        job?.cancel()
        job = null
        drop()
        if (before?.status?.active == true) before.target.conversationId?.let(::hungUp)
        session = null
        VoiceChatService.stop(context)
    }

    /** The server notices by itself too, but only after a while. */
    private fun hungUp(conversationId: String) {
        onCallLeft(conversationId)
        scope.launch {
            try {
                calls.left(conversationId)
            } catch (_: ApiError) {
                // It will notice.
            }
        }
    }

    /** Closes the notice of a chat that ended or failed. */
    fun dismiss() {
        if (session?.status?.active == false) session = null
    }

    fun toggleMute() {
        val room = room ?: return
        val now = session ?: return
        if (now.muted && now.hostMuted) return change { it.copy(error = context.getString(R.string.voice_chat_host_muted)) }
        scope.launch {
            // Talking means hearing again, like in any voice app.
            if (now.muted && now.deafened) deafen(false)
            setMicrophone(room, now.muted)
        }
    }

    fun toggleDeafen() {
        val now = session ?: return
        scope.launch { deafen(!now.deafened) }
    }

    fun setVolume(personId: String, volume: Float) {
        val next = volume.coerceIn(0f, MAX_VOLUME)
        prefs.edit {
            if (next == 1f) remove("volume:$personId") else putFloat("volume:$personId", next)
            if (next > 0) remove("muted:$personId")
        }
        heard()
    }

    fun toggleMutedForMe(personId: String) {
        prefs.edit { if (mutedForMe(personId)) remove("muted:$personId") else putBoolean("muted:$personId", true) }
        heard()
    }

    fun changeStreamVolume(volume: StreamVolume) {
        streamVolume = volume
        prefs.edit {
            putFloat("streams:level", volume.level)
            putBoolean("streams:muted", volume.muted)
        }
        heard()
    }

    /** Watches someone's screen, or nobody's anymore. */
    fun watch(ownerId: String?) {
        if (session?.watching == ownerId) return
        streamLostJob?.cancel()
        change { it.copy(watching = ownerId) }
        room?.let(::subscribe)
        heard()
        sendWatching()
    }

    /** Shows the others this screen, as allowed by the system's own question ([permission]). */
    fun share(permission: Intent, quality: ScreenShareQuality) {
        val room = room ?: return
        prefs.edit { putString("share:quality", quality.name) }
        scope.launch {
            val screen = context.resources.displayMetrics
            val (long, short) = captureSize(screen.widthPixels, screen.heightPixels, quality)
            room.screenShareTrackCaptureDefaults =
                LocalVideoTrackOptions(isScreencast = true, captureParams = VideoCaptureParameter(long, short, quality.fps))
            room.screenShareTrackPublishDefaults = VideoTrackPublishDefaults(
                videoEncoding = VideoEncoding(quality.bitrate, quality.fps),
                simulcast = quality.hasPreview,
                simulcastLayers = listOf(PreviewLayer),
            )
            val shared = try {
                room.localParticipant.setScreenShareEnabled(
                    true,
                    ScreenCaptureParams(permission, VoiceChatService.SHARE_NOTIFICATION, VoiceChatService.shareNotification(context)) {
                        scope.launch { sync() }
                    },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            change { it.copy(error = if (shared) null else context.getString(R.string.screen_share_failed)) }
            sync()
        }
    }

    fun stopSharing() {
        val room = room ?: return
        scope.launch {
            runCatching { room.localParticipant.setScreenShareEnabled(false) }
            sync()
        }
    }

    /** Gets a view ready to draw shared screens. */
    fun prepare(view: TextureViewRenderer): Boolean = room?.let { runCatching { it.initVideoRenderer(view) }.isSuccess } == true

    /** For the host. */
    fun end() = act {
        api.end(it)
        leave()
    }

    /** For the host: they can't come back. */
    fun remove(personId: String) = act { api.remove(it, personId) }

    /** For the host: for everyone. */
    fun setHostMuted(personId: String, muted: Boolean) = act { api.setMuted(it, personId, muted) }

    fun voteToKick(personId: String, vote: Boolean) = act { api.voteToKick(it, personId, vote) }

    private fun act(action: suspend (postId: String) -> Unit) {
        val postId = session?.target?.postId?.ifEmpty { null } ?: return
        scope.launch {
            try {
                action(postId)
            } catch (failure: ApiError) {
                change { it.copy(error = errorMessage(context, failure)) }
            }
        }
    }

    private enum class Gone { Ended, Removed, ElsewhereToo, Lost }

    /** Is in the chat until it's over, coming back with a new ticket when the connection is lost. */
    private suspend fun stay(target: VoiceChatTarget) {
        var lost = 0
        while (true) {
            val gone = try {
                connect(target) { lost = 0 }
            } catch (failure: ApiError) {
                drop()
                when {
                    failure.status == 410 -> return finish(VoiceChatStatus.Ended, null)
                    lost == 0 || failure.status in setOf(401, 403, 404) ->
                        return finish(VoiceChatStatus.Failed, errorMessage(context, failure))
                    else -> Gone.Lost
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // LiveKit's own: it didn't get through.
                drop()
                if (lost == 0) return finish(VoiceChatStatus.Failed, context.getString(R.string.voice_chat_connect_failed))
                Gone.Lost
            }
            drop()
            when (gone) {
                Gone.Ended -> return finish(VoiceChatStatus.Ended, null)
                Gone.Removed -> return finish(VoiceChatStatus.Failed, context.getString(R.string.voice_chat_removed))
                Gone.ElsewhereToo -> return finish(VoiceChatStatus.Failed, context.getString(R.string.voice_chat_elsewhere))
                Gone.Lost -> if (++lost > MAX_RETURNS) return finish(VoiceChatStatus.Failed, context.getString(R.string.voice_chat_lost))
            }
            change { it.copy(status = VoiceChatStatus.Reconnecting, people = emptyList()) }
            delay(minOf(1000L shl (lost - 1), 15_000L))
        }
    }

    /** Connects and returns why it ended. [onLive] once it's through. */
    private suspend fun connect(target: VoiceChatTarget, onLive: () -> Unit): Gone = coroutineScope {
        // Only the first time starts a call: coming back to one that ended meanwhile doesn't ring again.
        val first = session?.status == VoiceChatStatus.Connecting
        val ticket = ticket { if (target.conversationId == null) api.join(target.postId) else calls.join(target.conversationId, target.start && first) }
        val next = LiveKit.create(
            context,
            RoomOptions(audioTrackPublishDefaults = AudioTrackPublishDefaults(audioBitrate = AudioPresets.SPEECH.maxBitrate)),
            LiveKitOverrides(audioOptions = AudioOptions(audioDeviceModule = devices.createModule())),
        )
        room = next
        devices.attach(next)
        val gone = CompletableDeferred<Gone>()
        val events = launch(start = CoroutineStart.UNDISPATCHED) {
            next.events.collect { event -> onEvent(next, event, gone) }
        }
        try {
            // Nothing is heard before it's subscribed to: shared screens only are when someone looks.
            next.connect(ticket.url, ticket.token, ConnectOptions(autoSubscribe = false))
            subscribe(next)
            change { it.copy(status = VoiceChatStatus.Live) }
            onLive()
            if (session?.watching != null) sendWatching()
            if (first) AppSounds.play(context, R.raw.call_join, AppSounds.Call)
            val now = session
            if (now?.deafened == true) sendDeafened() else if (next.localParticipant.permissions?.canPublish != false) setMicrophone(next, true)
            sync()
            gone.await()
        } finally {
            events.cancel()
        }
    }

    /** Asks for a ticket, again when the server is only busy. */
    private suspend fun ticket(join: suspend () -> VoiceChatTicket): VoiceChatTicket {
        var wait = 500L
        repeat(TICKET_RETRIES) {
            try {
                return join()
            } catch (failure: ApiError) {
                if (failure.status != 0 && failure.status !in busyStatuses || failure.code == "dm_call_nobody") throw failure
            }
            delay(wait)
            wait *= 2
        }
        return join()
    }

    private suspend fun onEvent(from: Room, event: RoomEvent, gone: CompletableDeferred<Gone>) {
        if (from !== room) return
        when (event) {
            is RoomEvent.Disconnected -> {
                gone.complete(
                    when (event.reason) {
                        DisconnectReason.ROOM_DELETED, DisconnectReason.ROOM_CLOSED -> Gone.Ended
                        DisconnectReason.PARTICIPANT_REMOVED -> Gone.Removed
                        DisconnectReason.DUPLICATE_IDENTITY -> Gone.ElsewhereToo
                        else -> Gone.Lost
                    },
                )
            }
            is RoomEvent.Reconnecting -> change { it.copy(status = VoiceChatStatus.Reconnecting) }
            is RoomEvent.Reconnected -> {
                change { it.copy(status = VoiceChatStatus.Live) }
                subscribe(from)
                // Coming back makes a new participant, without what the server said about this one.
                if (session?.deafened == true) sendDeafened()
                if (session?.watching != null) sendWatching()
                sync()
            }
            is RoomEvent.TrackUnpublished -> {
                // Also how a change of quality looks, so sync() waits a moment.
                subscribe(from)
                sync()
            }
            is RoomEvent.TrackPublished -> {
                subscribe(from)
                sync()
            }
            is RoomEvent.ParticipantConnected -> {
                if (session?.status == VoiceChatStatus.Live) AppSounds.play(context, R.raw.call_join, AppSounds.Call)
                subscribe(from)
                sync()
            }
            is RoomEvent.ParticipantDisconnected -> {
                if (session?.status == VoiceChatStatus.Live) AppSounds.play(context, R.raw.call_leave, AppSounds.Call)
                sync()
            }
            is RoomEvent.TrackSubscribed -> heard()
            is RoomEvent.ParticipantPermissionsChanged -> {
                // The host muted us. Undoing that leaves the microphone off until we choose to talk again.
                if (event.participant === from.localParticipant && event.newPermissions?.canPublish == false) setMicrophone(from, false)
                sync()
            }
            else -> sync()
        }
    }

    private fun subscribe(room: Room) {
        val watching = session?.watching
        var previews = 0
        for (participant in room.remoteParticipants.values) {
            val watched = participant.identity?.value == watching
            for (publication in participant.trackPublications.values) {
                if (publication !is RemoteTrackPublication) continue
                val wanted = when (publication.source) {
                    Track.Source.MICROPHONE -> true
                    Track.Source.SCREEN_SHARE -> watched || previewing && previews++ < MAX_PREVIEWS
                    Track.Source.SCREEN_SHARE_AUDIO -> watched
                    else -> false
                }
                if (publication.isDesired != wanted) publication.setSubscribed(wanted)
                if (wanted && publication.source == Track.Source.SCREEN_SHARE) {
                    publication.setVideoQuality(if (watched) VideoQuality.HIGH else VideoQuality.LOW)
                }
            }
        }
    }

    private suspend fun setMicrophone(room: Room, on: Boolean) {
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val failed = when {
            on && !allowed -> R.string.voice_chat_microphone_blocked
            else -> try {
                room.localParticipant.setMicrophoneEnabled(on)
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                R.string.voice_chat_microphone_failed
            }
        }
        // Listening still works without a microphone.
        change { it.copy(error = failed?.let(context::getString)) }
        sync()
    }

    private suspend fun deafen(next: Boolean) {
        val room = room ?: return
        val now = session ?: return
        if (now.deafened == next) return
        change { it.copy(deafened = next) }
        heard()
        if (next) {
            micBeforeDeafen = !now.muted
            if (micBeforeDeafen) setMicrophone(room, false)
        } else if (micBeforeDeafen && !now.hostMuted) {
            setMicrophone(room, true)
        }
        sendDeafened()
    }

    /** Tells the others whether we hear them; the newest wins. */
    private fun sendDeafened() {
        val now = session ?: return
        deafenJob?.cancel()
        deafenJob = scope.launch {
            repeat(3) { attempt ->
                try {
                    val chat = now.target.conversationId
                    return@launch if (chat == null) api.setDeafened(now.target.postId, now.deafened) else calls.setDeafened(chat, now.deafened)
                } catch (_: ApiError) {
                    delay(1000L * (attempt + 1))
                }
            }
        }
    }

    /** Tells the others whose screen we watch; the newest wins. */
    private fun sendWatching() {
        val now = session ?: return
        watchingJob?.cancel()
        watchingJob = scope.launch {
            repeat(3) { attempt ->
                try {
                    val chat = now.target.conversationId
                    val ids = listOfNotNull(now.watching)
                    return@launch if (chat == null) api.setWatching(now.target.postId, ids) else calls.setWatching(chat, ids)
                } catch (_: ApiError) {
                    delay(1000L * (attempt + 1))
                }
            }
        }
    }

    private fun mutedForMe(id: String) = prefs.getBoolean("muted:$id", false)

    /** Sets how loud everyone is, then shows it. */
    private fun heard() {
        val silent = session?.deafened == true
        for ((identity, participant) in room?.remoteParticipants.orEmpty()) {
            val volume = if (silent || mutedForMe(identity.value)) 0f else prefs.getFloat("volume:${identity.value}", 1f)
            for (publication in participant.trackPublications.values) {
                val level = if (publication.source == Track.Source.SCREEN_SHARE_AUDIO) volume * streamVolume.heard else volume
                (publication.track as? RemoteAudioTrack)?.setVolume(level.toDouble())
            }
        }
        sync()
    }

    /** Reads everyone's state from the room. */
    private fun sync() {
        val room = room ?: return
        val local = room.localParticipant
        val now = session ?: return
        val everyone = listOf<Participant>(local) + room.remoteParticipants.values
        val present = everyone.mapNotNullTo(HashSet()) { it.identity?.value }
        val people = everyone.mapNotNull { participant ->
            val id = participant.identity?.value ?: return@mapNotNull null
            val (handle, avatarUrl) = parsePersonMetadata(participant.metadata)
            VoiceChatPerson(
                id = id,
                name = participant.name?.ifBlank { null } ?: handle.ifBlank { context.getString(R.string.voice_chat_someone) },
                handle = handle,
                avatarUrl = avatarUrl,
                local = participant === local,
                speaking = participant.isSpeaking,
                muted = !participant.isMicrophoneEnabled,
                deafened = if (participant === local) now.deafened else participant.attributes["deafened"] == "1",
                hostMuted = participant.attributes["hostMuted"] == "1",
                kickVoters = parseVoters(participant.attributes["kickVotes"]).filter { it in present },
                volume = prefs.getFloat("volume:$id", 1f),
                mutedForMe = mutedForMe(id),
                streaming = participant.getTrackPublication(Track.Source.SCREEN_SHARE) != null,
            )
        }
        val streams = everyone.mapNotNull { participant ->
            val publication = participant.getTrackPublication(Track.Source.SCREEN_SHARE) ?: return@mapNotNull null
            val owner = people.find { it.id == participant.identity?.value } ?: return@mapNotNull null
            VoiceChatStream(
                ownerId = owner.id,
                ownerName = owner.name,
                local = owner.local,
                hasAudio = participant.getTrackPublication(Track.Source.SCREEN_SHARE_AUDIO) != null,
                watchers = room.remoteParticipants.values
                    .filter { owner.id in parseWatching(it.attributes["watching"]) }
                    .mapNotNull { watcher -> people.find { it.id == watcher.identity?.value }?.name },
                track = publication.track as? VideoTrack,
            )
        }
        if (now.watching == null || streams.any { it.ownerId == now.watching }) {
            streamLostJob?.cancel()
            streamLostJob = null
        } else if (streamLostJob?.isActive != true) {
            streamLostJob = scope.launch {
                delay(STREAM_RETURNS_MS)
                watch(null)
            }
        }
        change {
            it.copy(
                streams = streams,
                sharing = local.getTrackPublication(Track.Source.SCREEN_SHARE) != null,
                people = people,
                muted = !local.isMicrophoneEnabled,
                hostMuted = local.attributes["hostMuted"] == "1" || local.permissions?.canPublish == false,
            )
        }
    }

    private fun change(update: (VoiceChatSession) -> VoiceChatSession) {
        session = session?.let(update)
    }

    /** Ends the connection, if there is one. */
    private fun drop() {
        deafenJob?.cancel()
        watchingJob?.cancel()
        val before = room ?: return
        room = null
        before.disconnect()
        before.release()
        devices.detach()
    }

    private fun finish(status: VoiceChatStatus, error: String?) {
        session?.takeIf { it.status.active }?.target?.conversationId?.let(onCallLeft)
        change { VoiceChatSession(it.target, status, error = error) }
        VoiceChatService.stop(context)
    }

    companion object {
        const val MAX_VOLUME = 4f
        private const val MAX_PREVIEWS = 6

        /** How long a watched screen may be gone, as when its quality is changed or the connection is. */
        private const val STREAM_RETURNS_MS = 5_000L

        /** What those get who only see the preview. */
        private val PreviewLayer = object : VideoPreset {
            override val capture = VideoCaptureParameter(640, 360, 3)
            override val encoding = VideoEncoding(200_000, 3)
        }
        private const val MAX_RETURNS = 6
        private const val TICKET_RETRIES = 3
        private val busyStatuses = setOf(408, 409, 425, 429, 500, 502, 503, 504)
    }
}
