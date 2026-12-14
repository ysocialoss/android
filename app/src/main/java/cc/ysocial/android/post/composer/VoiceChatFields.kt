package cc.ysocial.android.post.composer

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.people.PeopleResult
import cc.ysocial.android.people.PersonRow
import cc.ysocial.android.people.rememberPeople
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.FoundUser
import cc.ysocial.shared.api.VoiceChatAudience
import cc.ysocial.shared.composer.PostComposer
import com.composables.icons.lucide.R as LucideR

/** Instead of the post, what a voice chat needs: a title, who can join, and the people invited. */
@Composable
internal fun VoiceChatFields(
    controller: PostComposerController,
    chat: ComposerVoiceChat,
    viewerId: String?,
    onTitleChange: () -> Unit,
    onOpen: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(LucideR.drawable.lucide_ic_audio_lines), null, Modifier.size(18.dp), tint = muted)
            Text(
                stringResource(R.string.voice_chat),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            IconButton(onClick = controller::closeVoiceChat) {
                Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.voice_chat_close), Modifier.size(18.dp), tint = muted)
            }
        }
        val titleLabel = stringResource(R.string.voice_chat_title)
        val titleStyle = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Normal)
        Box {
            if (controller.text.text.isEmpty()) Text(titleLabel, style = titleStyle, color = muted)
            BasicTextField(
                value = controller.text,
                onValueChange = {
                    controller.onTextChange(it)
                    onTitleChange()
                },
                textStyle = titleStyle,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = titleLabel },
            )
        }
        AudienceSwitch(chat.audience, onChange = { controller.updateVoiceChat(chat.copy(audience = it)) })
        AnimatedContent(chat.audience, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "audience") { audience ->
            when (audience) {
                VoiceChatAudience.People -> Hint(stringResource(R.string.voice_chat_people_hint))
                VoiceChatAudience.Friends -> Hint(stringResource(R.string.voice_chat_friends_hint))
                VoiceChatAudience.Everyone -> EveryoneWarning()
            }
        }
        if (chat.audience == VoiceChatAudience.People) {
            Invitees(controller, chat, viewerId)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.voice_chat_browser),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onOpen, enabled = controller.canPublish) { Text(stringResource(R.string.voice_chat_open)) }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
}

/** The web's amber note: strangers can hear a public voice chat. */
@Composable
private fun EveryoneWarning() {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val amber = if (dark) Color(0xFFFFB900) else Color(0xFFE17100)
    val text = if (dark) Color(0xFFFFFBEB) else Color(0xFF461901)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (dark) Color(0xE6461901) else Color(0xF2FFFBEB))
            .border(1.dp, amber.copy(alpha = if (dark) 0.3f else 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(LucideR.drawable.lucide_ic_triangle_alert), null, Modifier.size(16.dp), tint = amber)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(stringResource(R.string.voice_chat_everyone_lead)) }
                append(" ")
                withStyle(SpanStyle(color = text.copy(alpha = 0.8f))) { append(stringResource(R.string.voice_chat_everyone_hint)) }
            },
            style = MaterialTheme.typography.bodySmall,
            color = text,
        )
    }
}

@Composable
private fun AudienceSwitch(audience: VoiceChatAudience, onChange: (VoiceChatAudience) -> Unit) {
    val label = stringResource(R.string.voice_chat_who)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp)
            .selectableGroup()
            .semantics { contentDescription = label },
    ) {
        Segment(LucideR.drawable.lucide_ic_users, stringResource(R.string.voice_chat_people), audience == VoiceChatAudience.People, Modifier.weight(1f)) {
            onChange(VoiceChatAudience.People)
        }
        Segment(LucideR.drawable.lucide_ic_user_round_check, stringResource(R.string.voice_chat_friends), audience == VoiceChatAudience.Friends, Modifier.weight(1f)) {
            onChange(VoiceChatAudience.Friends)
        }
        Segment(LucideR.drawable.lucide_ic_globe, stringResource(R.string.voice_chat_everyone), audience == VoiceChatAudience.Everyone, Modifier.weight(1f)) {
            onChange(VoiceChatAudience.Everyone)
        }
    }
}

@Composable
private fun Segment(@DrawableRes icon: Int, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(15.dp), tint = color)
        Text(label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
    }
}

/** The people invited, as chips, and a search to add more. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Invitees(controller: PostComposerController, chat: ComposerVoiceChat, viewerId: String?) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var query by rememberSaveable { mutableStateOf("") }
    val full = chat.invitees.size >= PostComposer.VOICE_CHAT_INVITE_MAX

    fun toggle(person: FoundUser) {
        val invited = chat.invitees.any { it.id == person.id }
        if (!invited && full) return
        controller.updateVoiceChat(chat.copy(invitees = if (invited) chat.invitees.filter { it.id != person.id } else chat.invitees + person))
        query = ""
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (chat.invitees.isNotEmpty()) {
            Row(verticalAlignment = Alignment.Top) {
                FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    chat.invitees.forEach { person -> InviteeChip(person, onRemove = { toggle(person) }) }
                }
                Text(
                    "${chat.invitees.size}/${PostComposer.VOICE_CHAT_INVITE_MAX}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = muted,
                    modifier = Modifier.padding(start = 8.dp, top = 7.dp),
                )
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(40) },
            enabled = !full,
            placeholder = { Text(stringResource(if (full) R.string.voice_chat_invite_full else R.string.voice_chat_invite)) },
            leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_search), null, Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth(),
        )
        val result = rememberPeople(controller.suggestionsApi, query, viewerId, limit = 6)
        when (result) {
            is PeopleResult.Found -> if (result.people.isEmpty()) {
                Hint(stringResource(R.string.people_search_empty, result.term))
            } else {
                Column {
                    result.people.forEach { person ->
                        val invited = chat.invitees.any { it.id == person.id }
                        PersonRow(person, onClick = { toggle(person) }, showBio = false) {
                            if (invited) Text(stringResource(R.string.voice_chat_invited), style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                    }
                }
            }
            is PeopleResult.Failed -> MessageText(composerMessage(result.error))
            else -> Unit
        }
    }
}

@Composable
private fun InviteeChip(person: FoundUser, onRemove: () -> Unit) {
    val name = person.displayName.ifBlank { person.handle }
    val remove = stringResource(R.string.voice_chat_uninvite, name)
    Row(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClickLabel = remove, onClick = onRemove)
            .height(32.dp)
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        UserAvatar(person.avatarUrl, Modifier.size(24.dp), CircleShape)
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 128.dp),
        )
        Icon(painterResource(LucideR.drawable.lucide_ic_x), null, Modifier.size(13.dp))
    }
}
