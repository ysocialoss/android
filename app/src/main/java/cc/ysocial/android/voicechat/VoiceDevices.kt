package cc.ysocial.android.voicechat

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.twilio.audioswitch.AudioDevice
import io.livekit.android.room.Room
import livekit.org.webrtc.audio.JavaAudioDeviceModule

/**
 * Which microphone and speaker voice chats use. Without a choice the phone decides: a headset when
 * there's one, the loudspeaker otherwise. A choice lasts until the app is closed.
 */
class VoiceDevices(context: Context) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private var module: JavaAudioDeviceModule? = null
    private var room: Room? = null
    private var wantedSpeaker: Class<out AudioDevice>? = null

    var speakers by mutableStateOf<List<AudioDevice>>(emptyList())
        private set
    var speaker by mutableStateOf<AudioDevice?>(null)
        private set

    /** The chosen microphone, null for the phone's choice. */
    var microphone by mutableStateOf<AudioDeviceInfo?>(null)
        private set

    private val changed = { available: List<AudioDevice>, selected: AudioDevice? ->
        speakers = available
        speaker = selected
        val wanted = wantedSpeaker
        // A headset that was chosen and comes back is used again.
        if (wanted != null && selected?.javaClass != wanted) available.find { it.javaClass == wanted }?.let { room?.audioSwitchHandler?.selectDevice(it) }
    }

    /** What LiveKit records and plays with; made here because only that lets one choose a microphone. */
    fun createModule(): JavaAudioDeviceModule {
        val hardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        return JavaAudioDeviceModule.builder(app)
            .setUseHardwareAcousticEchoCanceler(hardware)
            .setUseHardwareNoiseSuppressor(hardware)
            .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .createAudioDeviceModule()
            .also { module = it }
    }

    fun attach(room: Room) {
        this.room = room
        room.audioSwitchHandler?.registerAudioDeviceChangeListener(changed)
        microphone?.let { chosen -> choose(microphones().find { it.sameAs(chosen) }) }
    }

    /** After the room was released. */
    fun detach() {
        room?.audioSwitchHandler?.unregisterAudioDeviceChangeListener(changed)
        room = null
        module?.release()
        module = null
        speakers = emptyList()
        speaker = null
    }

    fun choose(device: AudioDevice) {
        wantedSpeaker = device.javaClass
        room?.audioSwitchHandler?.selectDevice(device)
        speaker = device
    }

    fun choose(device: AudioDeviceInfo?) {
        microphone = device
        module?.setPreferredInputDevice(device)
    }

    /** The microphones one can tell apart: a phone has several that only the phone chooses from. */
    fun microphones(): List<AudioDeviceInfo> =
        audio.getDevices(AudioManager.GET_DEVICES_INPUTS).filter { it.type in inputTypes }.distinctBy { it.type to it.productName.toString() }

    companion object {
        private val inputTypes = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_MIC,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
        )

        internal fun AudioDeviceInfo.sameAs(other: AudioDeviceInfo) = type == other.type && productName.toString() == other.productName.toString()
    }
}
