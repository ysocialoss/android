package cc.ysocial.android.dm

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cc.ysocial.android.R
import cc.ysocial.android.ui.AppSounds
import cc.ysocial.android.ui.components.PaintedName
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.voicechat.LocalVoiceChat
import cc.ysocial.android.voicechat.VoiceChatController
import cc.ysocial.android.voicechat.VoiceChatTarget
import cc.ysocial.shared.contract.User
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.push.PushNotification

/** The calls in the viewer's chats. Null in previews. */
val LocalCalls = staticCompositionLocalOf<CallsController?> { null }

internal val CallGreen = Color(0xFF16A34A)

/** A round picture with rings spreading from it while it rings. */
@Composable
private fun RingingAvatar(user: User, size: Dp, incoming: Boolean) {
    val transition = rememberInfiniteTransition(label = "ringing")
    val wave by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1_600)), label = "wave")
    val fade by transition.animateFloat(0.45f, 0.9f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "fade")
    Box(contentAlignment = Alignment.Center) {
        if (incoming) {
            listOf(wave, (wave + 0.5f) % 1f).forEach { at ->
                Box(
                    Modifier
                        .size(size)
                        .graphicsLayer {
                            scaleX = 1f + at * 0.6f
                            scaleY = 1f + at * 0.6f
                            alpha = (1f - at) * 0.5f
                        }
                        .border(3.dp, CallGreen, RoundedCornerShape(30)),
                )
            }
        }
        UserAvatar(user.avatarUrl, Modifier.size(size).alpha(if (incoming) 1f else fade), hat = false)
    }
}

/** On top of a chat with a call the viewer isn't in: who's there, and the buttons to join or decline. */
@Composable
internal fun CallBanner(conversationId: String, title: String) {
    val calls = LocalCalls.current ?: return
    val voiceChat = LocalVoiceChat.current ?: return
    val call = calls.of(conversationId) ?: return
    val inCall = voiceChat.conversationId == conversationId
    val session = voiceChat.session
    val present = if (inCall) session?.people.orEmpty().map { it.id } else call.participants.map { it.id }
    val ringing = call.ringing.filter { it.id !in present }
    if (inCall && ringing.isEmpty() || !inCall && call.participants.isEmpty() && ringing.isEmpty()) return
    val caller = call.caller?.displayName
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.widthIn(max = 120.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!inCall) {
                            call.participants.take(3).forEach {
                                if (call.ringingMe && it.id == call.caller?.id) RingingAvatar(it, 34.dp, incoming = true) else UserAvatar(it.avatarUrl, Modifier.size(34.dp), hat = false)
                            }
                        }
                        ringing.forEach { RingingAvatar(it, 34.dp, incoming = false) }
                    }
                    Text(
                        when {
                            inCall -> stringResource(R.string.call_ringing, ringing.joinToString(", ") { it.displayName })
                            call.ringingMe && caller != null -> stringResource(R.string.call_is_calling, caller)
                            else -> pluralStringResource(R.plurals.call_people, present.size, present.size)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (!inCall) {
                    if (call.ringingMe) {
                        OutlinedButton(onClick = { calls.decline(conversationId) }) { Text(stringResource(R.string.decline)) }
                    }
                    Button(
                        onClick = {
                            calls.quiet(conversationId)
                            voiceChat.request(VoiceChatTarget.call(conversationId, title, start = false))
                        },
                        colors = ButtonDefaults.buttonColors(CallGreen, Color.White),
                    ) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_phone), null, Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.call_join))
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    }
}

/**
 * Rings when someone calls: who, and to answer or decline, over everything else. Not on Do Not
 * Disturb, then only the chat shows the call. Leaving the screen keeps the call in the chat.
 */
@Composable
fun IncomingCall(calls: CallsController, voiceChat: VoiceChatController, dm: DmController, quiet: Boolean) {
    var dismissed by remember { mutableStateOf<String?>(null) }
    val joined = voiceChat.conversationId
    val call = calls.calls.firstOrNull { it.ringingMe && it.conversationId != joined && it.id != dismissed }
    if (call == null || quiet) return
    val selfId = dm.ready?.device?.userId.orEmpty()
    val conversation = dm.conversations.find { it.id == call.conversationId }
    // Right after calling, they may not be in the call yet.
    val caller = call.caller
        ?: conversation?.peer?.takeIf { it.id == call.startedBy }
        ?: conversation?.members?.find { it.id == call.startedBy }?.toUser()
        ?: return
    val title = conversation?.let { conversationTitle(it, selfId) } ?: caller.displayName
    val context = LocalContext.current
    DisposableEffect(call.id) {
        // It may have rung as a notification until the app was opened.
        PushNotification.clear(context, call.conversationId)
        val stop = AppSounds.ring(context.applicationContext)
        onDispose { stop() }
    }
    Dialog(
        onDismissRequest = { dismissed = call.id },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        BackHandler { dismissed = call.id }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(1f))
                RingingAvatar(caller, 128.dp, incoming = true)
                Spacer(Modifier.height(56.dp))
                PaintedName(
                    caller.displayName,
                    caller.paint?.definition,
                    star = caller.eveStar,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (conversation?.isGroup == true) stringResource(R.string.call_incoming_group, title) else stringResource(R.string.call_incoming),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.weight(1.4f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    AnswerButton(LucideR.drawable.lucide_ic_phone_off, stringResource(R.string.decline), MaterialTheme.colorScheme.error) {
                        calls.decline(call.conversationId)
                    }
                    AnswerButton(LucideR.drawable.lucide_ic_phone, stringResource(R.string.accept), CallGreen) {
                        calls.quiet(call.conversationId)
                        dm.open(call.conversationId)
                        voiceChat.request(VoiceChatTarget.call(call.conversationId, title, start = false))
                    }
                }
                Spacer(Modifier.height(24.dp))
                TextButton(onClick = { dismissed = call.id }) { Text(stringResource(R.string.call_ignore)) }
            }
        }
    }
}

@Composable
private fun AnswerButton(icon: Int, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledIconButton(
            onClick = onClick,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(color, Color.White),
            modifier = Modifier.size(72.dp),
        ) { Icon(painterResource(icon), label, Modifier.size(28.dp)) }
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
