package cc.ysocial.android.voicechat

import android.app.Activity
import android.media.AudioDeviceInfo
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import com.twilio.audioswitch.AudioDevice
import io.livekit.android.renderer.TextureViewRenderer
import livekit.org.webrtc.RendererCommon
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import me.saket.telephoto.zoomable.ZoomSpec

private val LiveRed = Color(0xFFDC2626)

/** Draws a shared screen at its own shape, as large as fits. */
@Composable
private fun StreamPicture(stream: VoiceChatStream, controller: VoiceChatController, modifier: Modifier = Modifier) {
    val track = stream.track ?: return
    key(track) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                TextureViewRenderer(context).apply {
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                    if (controller.prepare(this)) track.addRenderer(this)
                }
            },
            onRelease = {
                runCatching { track.removeRenderer(it) }
                it.release()
            },
        )
    }
}

@Composable
internal fun LiveBadge(modifier: Modifier = Modifier) = Text(
    stringResource(R.string.stream_live),
    style = MaterialTheme.typography.labelSmall,
    fontWeight = FontWeight.Bold,
    color = Color.White,
    modifier = modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 6.dp, vertical = 2.dp),
)

@Composable
private fun watchedBy(stream: VoiceChatStream): String? = when {
    stream.watchers.isNotEmpty() -> stringResource(R.string.stream_watched_by, stream.watchers.joinToString())
    stream.local -> stringResource(R.string.stream_nobody_watching)
    else -> null
}

/** Every shared screen: a small preview with a button to watch it, or to stop sharing one's own. */
@Composable
internal fun StreamCards(session: VoiceChatSession, controller: VoiceChatController) {
    DisposableEffect(controller) {
        controller.previewing = true
        onDispose { controller.previewing = false }
    }
    if (session.streams.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        session.streams.forEach { stream ->
            key(stream.ownerId) {
                val shape = RoundedCornerShape(12.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    // A picture of one's own screen would show itself forever.
                    if (!stream.local) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .background(Color.Black)
                                .clickable(role = Role.Button) { controller.watch(stream.ownerId) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (stream.track == null) {
                                CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                            } else if (session.watching != stream.ownerId) {
                                StreamPicture(stream, controller)
                            }
                            LiveBadge(Modifier.align(Alignment.TopStart).padding(8.dp))
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (stream.local) LiveBadge()
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (stream.local) stringResource(R.string.screen_share_on) else stringResource(R.string.stream_of, stream.ownerName),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            watchedBy(stream)?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (stream.local) {
                            TextButton(onClick = controller::stopSharing) {
                                Text(stringResource(R.string.screen_share_stop), color = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            Button(onClick = { controller.watch(stream.ownerId) }) { Text(stringResource(R.string.stream_watch)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The shared screen the viewer watches, over everything: pinch or double-tap to zoom (up to 8x),
 * and a tap hides or shows the name, the volume and the way out.
 */
@Composable
internal fun StreamViewer(session: VoiceChatSession, controller: VoiceChatController) {
    val ownerId = session.watching ?: return
    val stream = session.streams.find { it.ownerId == ownerId }
    Dialog(
        onDismissRequest = { controller.watch(null) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        var controls by remember { mutableStateOf(true) }
        val zoom = rememberZoomableState(ZoomSpec(maxZoomFactor = 8f))
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.fillMaxSize().zoomable(zoom, onClick = { controls = !controls }), contentAlignment = Alignment.Center) {
                if (stream != null) StreamPicture(stream, controller)
            }
            if (stream?.track == null) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.dp)
                    Text(stringResource(R.string.stream_waiting), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
                }
            }
            val shade = Color.Black.copy(alpha = 0.6f)
            AnimatedVisibility(controls, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
                Row(
                    Modifier.fillMaxWidth().background(shade).statusBarsPadding().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LiveBadge()
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.stream_of, stream?.ownerName ?: session.people.find { it.id == ownerId }?.name.orEmpty()),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        stream?.let { watchedBy(it) }?.let {
                            Text(it, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(onClick = { controller.watch(null) }) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.stream_stop_watching), Modifier.size(20.dp), tint = Color.White)
                    }
                }
            }
            AnimatedVisibility(controls && stream != null, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxWidth().background(shade).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp), Alignment.Center) {
                    if (stream?.hasAudio == true) {
                        StreamVolumeRow(controller)
                    } else {
                        Text(
                            stringResource(R.string.stream_no_audio),
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamVolumeRow(controller: VoiceChatController) {
    val volume = controller.streamVolume
    Row(Modifier.widthIn(max = 480.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { controller.changeStreamVolume(volume.copy(muted = !volume.muted)) }) {
            Icon(
                painterResource(if (volume.heard == 0f) LucideR.drawable.lucide_ic_volume_x else LucideR.drawable.lucide_ic_volume_2),
                stringResource(if (volume.muted) R.string.stream_unmute else R.string.stream_mute),
                Modifier.size(20.dp),
                tint = Color.White,
            )
        }
        val label = stringResource(R.string.stream_volume)
        Slider(
            value = volume.heard,
            onValueChange = { controller.changeStreamVolume(StreamVolume(it)) },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
            modifier = Modifier.weight(1f).padding(end = 12.dp).semantics { contentDescription = label },
        )
    }
}

/** Asks how good the picture should be, then the system asks whether it may be shared at all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoLiveSheet(controller: VoiceChatController, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var quality by remember { mutableStateOf(controller.shareQuality) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            controller.share(data, quality)
            onDismiss()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.screen_share), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.screen_share_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.screen_share_quality), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScreenShareQuality.entries.forEach { option ->
                    FilterChip(
                        selected = option == quality,
                        onClick = { quality = option },
                        label = { Text(option.label) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.surface,
                        ),
                    )
                }
            }
            Button(
                onClick = { permission.launch(context.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) { Text(stringResource(R.string.screen_share_go_live)) }
        }
    }
}

/** Picks the microphone and the speaker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevicesSheet(devices: VoiceDevices, onDismiss: () -> Unit) {
    // Read again whenever the speakers change: a headset brings both.
    val microphones = remember(devices.speakers) { devices.microphones() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 24.dp)) {
            DeviceHeading(R.string.voice_devices_speaker)
            devices.speakers.forEach { device ->
                DeviceRow(speakerIcon(device), speakerName(device), devices.speaker == device) { devices.choose(device) }
            }
            DeviceHeading(R.string.voice_devices_microphone)
            DeviceRow(LucideR.drawable.lucide_ic_wand_sparkles, stringResource(R.string.voice_devices_auto), devices.microphone == null) { devices.choose(null as AudioDeviceInfo?) }
            microphones.forEach { device ->
                DeviceRow(
                    if (device.type == AudioDeviceInfo.TYPE_BUILTIN_MIC) LucideR.drawable.lucide_ic_smartphone else LucideR.drawable.lucide_ic_headphones,
                    microphoneName(device),
                    devices.microphone?.id == device.id,
                ) { devices.choose(device) }
            }
        }
    }
}

@Composable
private fun DeviceHeading(label: Int) = Text(
    stringResource(label),
    style = MaterialTheme.typography.titleSmall,
    fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
)

@Composable
private fun DeviceRow(icon: Int, label: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = chosen }
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (chosen) Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.size(18.dp))
    }
}

private fun speakerIcon(device: AudioDevice): Int = when (device) {
    is AudioDevice.BluetoothHeadset -> LucideR.drawable.lucide_ic_bluetooth
    is AudioDevice.WiredHeadset -> LucideR.drawable.lucide_ic_headphones
    is AudioDevice.Speakerphone -> LucideR.drawable.lucide_ic_volume_2
    is AudioDevice.Earpiece -> LucideR.drawable.lucide_ic_smartphone
}

@Composable
internal fun speakerName(device: AudioDevice): String = when (device) {
    is AudioDevice.BluetoothHeadset -> device.name
    is AudioDevice.WiredHeadset -> stringResource(R.string.voice_devices_wired)
    is AudioDevice.Speakerphone -> stringResource(R.string.voice_devices_loud)
    is AudioDevice.Earpiece -> stringResource(R.string.voice_devices_earpiece)
}

@Composable
private fun microphoneName(device: AudioDeviceInfo): String = when (device.type) {
    AudioDeviceInfo.TYPE_BUILTIN_MIC -> stringResource(R.string.voice_devices_phone_mic)
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> stringResource(R.string.voice_devices_wired)
    else -> device.productName.toString()
}
