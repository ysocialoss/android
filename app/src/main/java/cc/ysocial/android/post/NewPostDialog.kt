package cc.ysocial.android.post

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.UserAvatar

/**
 * Writes a new top-level post, opened from the nav's plus button. [text] is the draft, kept by
 * the caller so closing the dialog doesn't lose it. [onPost] sends it; the caller closes the
 * dialog right away and shows the post as pending, and brings the text back here with
 * [PostInteractions.postError] if it fails. Tapping outside doesn't close it, so a draft isn't
 * dropped by accident.
 */
@Composable
fun NewPostDialog(
    interactions: PostInteractions,
    avatarUrl: String?,
    text: String,
    onTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onPost: () -> Unit,
) {
    val error = interactions.postError
    val trimmed = text.trim()
    val length = trimmed.codePointCount(0, trimmed.length)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .imePadding(),
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    Text(stringResource(R.string.new_post), style = MaterialTheme.typography.titleMedium)
                    Button(
                        onClick = onPost,
                        enabled = length in 1..MAX_REPLY_LENGTH,
                        modifier = Modifier.padding(end = 4.dp),
                    ) { Text(stringResource(R.string.post_action)) }
                }
                Row(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp)) {
                    UserAvatar(url = avatarUrl, modifier = Modifier.padding(top = 8.dp).size(40.dp))
                    TextField(
                        value = text,
                        onValueChange = {
                            onTextChange(it)
                            if (error != null) interactions.clearPostError()
                        },
                        placeholder = { Text(stringResource(R.string.post_placeholder)) },
                        isError = length > MAX_REPLY_LENGTH || error != null,
                        supportingText = when {
                            error != null -> ({ Text(interactionErrorMessage(error, R.string.error_invalid_post)) })
                            length > MAX_REPLY_LENGTH - 200 -> ({ Text("$length / $MAX_REPLY_LENGTH") })
                            else -> null
                        },
                        minLines = 4,
                        maxLines = 12,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            errorContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            errorIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 120.dp)
                            .focusRequester(focus),
                    )
                }
            }
        }
    }
}
