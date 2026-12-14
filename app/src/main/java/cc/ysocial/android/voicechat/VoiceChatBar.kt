package cc.ysocial.android.voicechat

import android.content.pm.PackageManager
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.core.content.ContextCompat
import cc.ysocial.android.R
import cc.ysocial.android.navigation.LocalBottomTaken
import cc.ysocial.android.ui.components.UserAvatar
import com.composables.icons.lucide.R as LucideR
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import androidx.compose.material3.HorizontalDivider

/** The voice chat the viewer is in, for posts to join and leave. Null in previews. */
val LocalVoiceChat = staticCompositionLocalOf<VoiceChatController?> { null }

private val Talking = Color(0xFF22C55E)

/**
 * Around the app: asks for the microphone before joining, and keeps a bar with the controls under
 * everything else while in a chat. [content] gets the rest of the screen, so the bar covers nothing.
 */
@Composable
fun VoiceChatHost(controller: VoiceChatController, viewerId: String?, onOpenProfile: (String) -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { controller.join() }
    val requested = controller.requested
    LaunchedEffect(requested) {
        if (requested == null) return@LaunchedEffect
        val missing = listOfNotNull(
            Manifest.permission.RECORD_AUDIO,
            // For headsets.
            Manifest.permission.BLUETOOTH_CONNECT.takeIf { Build.VERSION.SDK_INT >= 31 },
            // For the notification with the controls.
            Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 },
        ).filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) controller.join() else permissions.launch(missing.toTypedArray())
    }
    val session = controller.session
    var peopleOpen by rememberSaveable { mutableStateOf(false) }
    if (session?.status?.active != true && peopleOpen) peopleOpen = false
    var height by remember { mutableIntStateOf(0) }
    val bottom = with(LocalDensity.current) { if (session == null) 0.dp else height.toDp() }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val padding = PaddingValues(bottom = bottom)
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            CompositionLocalProvider(LocalBottomTaken provides (session != null), content = content)
        }
        if (session != null) {
            VoiceChatBar(
                session = session,
                controller = controller,
                onOpen = { peopleOpen = true },
                modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { height = it.height },
            )
        }
    }
    if (peopleOpen && session != null) {
        VoiceChatPeople(
            session = session,
            controller = controller,
            host = viewerId != null && session.target.hostId == viewerId,
            onOpenProfile = {
                peopleOpen = false
                onOpenProfile(it)
            },
            onDismiss = { peopleOpen = false },
        )
    }
    if (session != null) StreamViewer(session, controller)
}

@Composable
private fun VoiceChatBar(session: VoiceChatSession, controller: VoiceChatController, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val active = session.status.active
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainer,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = active, role = Role.Button, onClickLabel = stringResource(R.string.voice_chat_show_people), onClick = onOpen)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (session.people.isEmpty()) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
                            if (active) {
                                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(painterResource(LucideR.drawable.lucide_ic_mic), null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                            session.people.take(3).forEach { SpeakerAvatar(it, 32.dp) }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                session.target.title.ifBlank { stringResource(R.string.voice_chat) },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (session.streams.isNotEmpty()) LiveBadge()
                        }
                        Text(
                            statusLine(session),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (session.status == VoiceChatStatus.Failed) colors.error else colors.onSurfaceVariant,
                            maxLines = if (active) 1 else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (active) {
                    MicrophoneButton(session, controller)
                    DeafenButton(session, controller)
                    FilledIconButton(
                        onClick = controller::leave,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = colors.error, contentColor = colors.onError),
                        modifier = Modifier.size(40.dp),
                    ) { Icon(painterResource(LucideR.drawable.lucide_ic_phone_off), stringResource(R.string.voice_chat_leave), Modifier.size(18.dp)) }
                } else {
                    IconButton(onClick = controller::dismiss) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.close), Modifier.size(18.dp))
                    }
                }
            }
            if (active) {
                session.error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun statusLine(session: VoiceChatSession): String = when (session.status) {
    VoiceChatStatus.Connecting -> stringResource(R.string.voice_chat_connecting)
    VoiceChatStatus.Reconnecting -> stringResource(R.string.voice_chat_reconnecting)
    VoiceChatStatus.Ended -> stringResource(if (session.target.isCall) R.string.call_ended else R.string.post_voice_chat_ended)
    VoiceChatStatus.Failed -> session.error ?: stringResource(R.string.voice_chat_lost)
    VoiceChatStatus.Live -> listOfNotNull(
        pluralStringResource(if (session.target.isCall) R.plurals.call_people else R.plurals.voice_chat_people_in, session.people.size, session.people.size),
        when {
            session.deafened -> stringResource(R.string.voice_chat_you_deafened)
            session.hostMuted -> stringResource(R.string.voice_chat_you_host_muted)
            session.muted -> stringResource(R.string.voice_chat_you_muted)
            else -> null
        },
    ).joinToString(" · ")
}

@Composable
private fun MicrophoneButton(session: VoiceChatSession, controller: VoiceChatController) = ControlButton(
    icon = if (session.muted) LucideR.drawable.lucide_ic_mic_off else LucideR.drawable.lucide_ic_mic,
    label = stringResource(if (session.muted) R.string.voice_chat_unmute else R.string.voice_chat_mute),
    off = session.muted,
    onClick = controller::toggleMute,
)

@Composable
private fun DeafenButton(session: VoiceChatSession, controller: VoiceChatController) = ControlButton(
    icon = if (session.deafened) LucideR.drawable.lucide_ic_headphone_off else LucideR.drawable.lucide_ic_headphones,
    label = stringResource(if (session.deafened) R.string.voice_chat_undeafen else R.string.voice_chat_deafen),
    off = session.deafened,
    onClick = controller::toggleDeafen,
)

@Composable
private fun ControlButton(icon: Int, label: String, off: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (off) colors.error.copy(alpha = 0.15f) else colors.surfaceVariant,
            contentColor = if (off) colors.error else colors.onSurface,
        ),
        modifier = Modifier.size(40.dp),
    ) { Icon(painterResource(icon), label, Modifier.size(18.dp)) }
}

/** Someone's picture, with a green ring while they talk. Not for who's muted here: they aren't heard. */
@Composable
private fun SpeakerAvatar(person: VoiceChatPerson, size: Dp) {
    val talking = person.speaking && !person.muted && !person.mutedForMe
    val ring by animateColorAsState(if (talking) Talking else Color.Transparent, label = "talking")
    val shape = RoundedCornerShape(30)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(2.dp, ring, shape)
            .padding(3.dp)
            .alpha(if (person.deafened) 0.6f else 1f),
    ) { UserAvatar(url = person.avatarUrl, modifier = Modifier.fillMaxSize(), hat = false) }
}

/** Everyone in the chat; a tap on someone shows what can be done about them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceChatPeople(
    session: VoiceChatSession,
    controller: VoiceChatController,
    host: Boolean,
    onOpenProfile: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var ending by remember { mutableStateOf(false) }
    var goingLive by rememberSaveable { mutableStateOf(false) }
    var devicesOpen by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 24.dp)) {
            Text(
                session.target.title.ifBlank { stringResource(R.string.voice_chat) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Text(
                statusLine(session),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            )
            session.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp))
            }
            StreamCards(session, controller)
            session.people.forEach { person ->
                key(person.id) {
                    PersonRow(person, session) { open = if (open == person.id) null else person.id }
                    AnimatedVisibility(visible = open == person.id) {
                        PersonControls(person, session, controller, host, onOpenProfile)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            val live = session.status == VoiceChatStatus.Live
            if (session.sharing) {
                ControlRow(LucideR.drawable.lucide_ic_screen_share_off, stringResource(R.string.screen_share_stop), destructive = true, onClick = controller::stopSharing)
            } else {
                ControlRow(
                    icon = LucideR.drawable.lucide_ic_screen_share,
                    label = stringResource(R.string.screen_share),
                    hint = if (session.hostMuted) stringResource(R.string.screen_share_host_muted) else null,
                    enabled = live && !session.hostMuted,
                    onClick = { goingLive = true },
                )
            }
            ControlRow(
                icon = LucideR.drawable.lucide_ic_headset,
                label = stringResource(R.string.voice_devices),
                hint = controller.devices.speaker?.let { speakerName(it) },
                enabled = live,
                onClick = { devicesOpen = true },
            )
            if (host) {
                Button(
                    onClick = { ending = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                ) { Text(stringResource(R.string.voice_chat_end)) }
            }
        }
    }
    if (goingLive) GoLiveSheet(controller) { goingLive = false }
    if (devicesOpen) DevicesSheet(controller.devices) { devicesOpen = false }
    if (ending) {
        AlertDialog(
            onDismissRequest = { ending = false },
            title = { Text(stringResource(R.string.voice_chat_end_title)) },
            text = { Text(stringResource(R.string.voice_chat_end_body)) },
            confirmButton = {
                TextButton(onClick = {
                    ending = false
                    controller.end()
                }) { Text(stringResource(R.string.voice_chat_end_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { ending = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun PersonRow(person: VoiceChatPerson, session: VoiceChatSession, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val needed = kickVotesNeeded(session.people.size)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SpeakerAvatar(person, 44.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (person.local) stringResource(R.string.voice_chat_you) else person.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (person.id == session.target.hostId) {
                    Text(stringResource(R.string.voice_chat_host), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            val voted = person.kickVoters.isNotEmpty() && needed != null
            Text(
                when {
                    voted -> stringResource(R.string.voice_chat_kick_progress, person.kickVoters.size, needed)
                    !person.local && person.volume != 1f && !person.mutedForMe ->
                        stringResource(R.string.voice_chat_volume, (person.volume * 100).roundToInt())
                    else -> if (person.handle.isBlank()) "" else "@${person.handle}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (voted) colors.error else colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (person.streaming) LiveBadge()
        if (person.mutedForMe) Badge(LucideR.drawable.lucide_ic_volume_x, R.string.voice_chat_badge_muted_for_you)
        if (person.deafened) Badge(LucideR.drawable.lucide_ic_headphone_off, R.string.voice_chat_badge_deafened)
        if (person.hostMuted) {
            Badge(LucideR.drawable.lucide_ic_mic_off, R.string.voice_chat_badge_host_muted, colors.error)
        } else if (person.muted) {
            Badge(LucideR.drawable.lucide_ic_mic_off, R.string.voice_chat_badge_muted)
        }
    }
}

@Composable
private fun Badge(icon: Int, label: Int, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Icon(painterResource(icon), stringResource(label), Modifier.size(16.dp), tint = tint)

/** For oneself mute and deafen; for others their loudness here, and for the host or a vote more. */
@Composable
private fun PersonControls(
    person: VoiceChatPerson,
    session: VoiceChatSession,
    controller: VoiceChatController,
    host: Boolean,
    onOpenProfile: (String) -> Unit,
) {
    var confirmKick by remember { mutableStateOf(false) }
    val isHost = person.id == session.target.hostId
    val needed = kickVotesNeeded(session.people.size)
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        if (person.local) {
            ControlRow(
                icon = if (session.muted) LucideR.drawable.lucide_ic_mic_off else LucideR.drawable.lucide_ic_mic,
                label = stringResource(if (session.muted) R.string.voice_chat_unmute else R.string.voice_chat_mute),
                hint = if (session.hostMuted) stringResource(R.string.voice_chat_host_muted) else null,
                enabled = !(session.hostMuted && session.muted),
                onClick = controller::toggleMute,
            )
            ControlRow(
                icon = if (session.deafened) LucideR.drawable.lucide_ic_headphone_off else LucideR.drawable.lucide_ic_headphones,
                label = stringResource(if (session.deafened) R.string.voice_chat_undeafen else R.string.voice_chat_deafen),
                hint = stringResource(R.string.voice_chat_deafen_hint),
                onClick = controller::toggleDeafen,
            )
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { controller.toggleMutedForMe(person.id) }) {
                val off = person.mutedForMe || person.volume == 0f
                Icon(
                    painterResource(if (off) LucideR.drawable.lucide_ic_volume_x else LucideR.drawable.lucide_ic_volume_2),
                    stringResource(if (person.mutedForMe) R.string.voice_chat_unmute_for_me else R.string.voice_chat_mute_for_me, person.name),
                    Modifier.size(18.dp),
                    tint = if (person.mutedForMe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val label = stringResource(R.string.voice_chat_volume_for, person.name)
            Slider(
                value = if (person.mutedForMe) 0f else person.volume,
                onValueChange = { controller.setVolume(person.id, (it * 20).roundToInt() / 20f) },
                valueRange = 0f..VoiceChatController.MAX_VOLUME,
                modifier = Modifier.weight(1f).semantics { contentDescription = label },
            )
            Text(
                if (person.mutedForMe) stringResource(R.string.voice_chat_muted_short) else "${(person.volume * 100).roundToInt()}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(52.dp),
            )
        }
        if (person.handle.isNotBlank()) {
            ControlRow(LucideR.drawable.lucide_ic_user, stringResource(R.string.open_profile), onClick = { onOpenProfile(person.handle) })
        }
        if (isHost) return@Column
        if (host) {
            ControlRow(
                icon = if (person.hostMuted) LucideR.drawable.lucide_ic_mic else LucideR.drawable.lucide_ic_mic_off,
                label = stringResource(if (person.hostMuted) R.string.voice_chat_let_speak else R.string.voice_chat_mute_everyone),
                hint = stringResource(if (person.hostMuted) R.string.voice_chat_let_speak_hint else R.string.voice_chat_mute_everyone_hint),
                onClick = { controller.setHostMuted(person.id, !person.hostMuted) },
            )
            ControlRow(
                icon = LucideR.drawable.lucide_ic_user_x,
                label = if (confirmKick) stringResource(R.string.voice_chat_kick_confirm, person.name) else stringResource(R.string.voice_chat_kick),
                hint = if (confirmKick) stringResource(R.string.voice_chat_kick_confirm_hint) else null,
                destructive = true,
                onClick = { if (confirmKick) controller.remove(person.id) else confirmKick = true },
            )
        } else if (needed != null) {
            val voted = session.people.any { it.local && it.id in person.kickVoters }
            ControlRow(
                icon = LucideR.drawable.lucide_ic_gavel,
                label = stringResource(if (voted) R.string.voice_chat_vote_back else R.string.voice_chat_vote),
                hint = stringResource(R.string.voice_chat_vote_hint, person.kickVoters.size, needed),
                destructive = !voted,
                onClick = { controller.voteToKick(person.id, !voted) },
            )
        }
    }
}

@Composable
private fun ControlRow(
    icon: Int,
    label: String,
    hint: String? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = color)
        Column {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = color)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
