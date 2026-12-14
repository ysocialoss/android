package cc.ysocial.android.post.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalOpenPost
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.LocalOpenTopic
import cc.ysocial.android.post.LocalPostInteractions
import cc.ysocial.android.post.PostBody
import cc.ysocial.android.post.PostTextStyle
import cc.ysocial.android.post.composer.ComposerTextField
import cc.ysocial.android.post.composer.MentionSuggestions
import cc.ysocial.android.post.composer.TopicSuggestions
import cc.ysocial.android.post.interactionErrorMessage
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.composer.PostComposer
import com.composables.icons.lucide.R as LucideR

/**
 * Editing a post's text, full screen like the composer. The web edits inside the card; on a phone
 * the keyboard would cover it. Attachments can't be changed and show below the text.
 */
@Composable
internal fun PostEditorDialog(controller: PostMenuController, editor: PostEditor, avatarUrl: String?) {
    val composer = editor.composer
    var leaving by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun close() {
        when {
            editor.saving -> Unit
            editor.changed -> leaving = true
            else -> controller.closeEditor()
        }
    }

    Dialog(
        onDismissRequest = ::close,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    IconButton(onClick = ::close, enabled = !editor.saving) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.edit_cancel))
                    }
                    Text(
                        stringResource(R.string.edit_post),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = controller::saveEdit,
                        enabled = editor.canSave,
                        shape = ButtonShape,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        if (editor.saving) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.edit_save))
                    }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row {
                        UserAvatar(url = avatarUrl, modifier = Modifier.padding(top = 4.dp).size(40.dp), hat = true)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            ComposerTextField(
                                controller = composer,
                                enabled = !editor.saving,
                                placeholder = stringResource(R.string.edit_placeholder),
                                onChange = { editor.error = null },
                                focus = focus,
                            )
                            // What the post carries, for context: tapping it must not leave the editor, or vote.
                            CompositionLocalProvider(
                                LocalOpenPost provides null,
                                LocalOpenProfile provides null,
                                LocalOpenTopic provides null,
                                LocalPostInteractions provides null,
                            ) {
                                PostBody(editor.post.copy(text = ""), PostTextStyle, Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                    if (composer.mentionSuggestions.isNotEmpty()) {
                        MentionSuggestions(composer.mentionSuggestions, composer::pickMention)
                    } else if (composer.topicSuggestions.isNotEmpty()) {
                        TopicSuggestions(composer.topicSuggestions, composer::pickTopic)
                    }
                    editor.error?.let {
                        Text(
                            interactionErrorMessage(it, R.string.error_invalid_post),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                EditorFooter(length = composer.length, needsText = !editor.hasAttachment)
            }
        }
        if (leaving) {
            AlertDialog(
                onDismissRequest = { leaving = false },
                title = { Text(stringResource(R.string.edit_leave_title)) },
                text = { Text(stringResource(R.string.edit_leave_body)) },
                confirmButton = { DestructiveButton(stringResource(R.string.discard), onClick = controller::closeEditor) },
                dismissButton = {
                    OutlinedButton(onClick = { leaving = false }, shape = ButtonShape) { Text(stringResource(R.string.edit_keep)) }
                },
            )
        }
    }
}

/** Why it can't be saved, if it's empty or too long, and how long it is. */
@Composable
private fun EditorFooter(length: Int, needsText: Boolean) {
    val over = length - PostComposer.LIMIT
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp),
    ) {
        Text(
            when {
                length == 0 && needsText -> stringResource(R.string.edit_empty)
                over > 0 -> pluralStringResource(R.plurals.edit_too_long, over, over)
                else -> ""
            },
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.edit_length, length, PostComposer.LIMIT),
            style = MaterialTheme.typography.bodySmall,
            color = if (over > 0) MaterialTheme.colorScheme.error else muted,
        )
    }
}
