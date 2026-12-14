package cc.ysocial.android.post.composer

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import cc.ysocial.android.R
import cc.ysocial.android.dm.GifSearchSheet
import cc.ysocial.android.dm.RecordingBar
import cc.ysocial.android.post.LocalPostMedia
import cc.ysocial.android.post.SongCard
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.PostImagesApi
import cc.ysocial.shared.composer.ComposerInspiration
import cc.ysocial.shared.network.ApiError
import cc.ysocial.shared.network.MediaUrl
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR

/**
 * The post composer, full screen: text with `#topic` and `@mention` suggestions, up to four
 * images, a GIF, a song, a voice message or audio file, a poll, and drafts, like the web composer.
 * With [PostComposerController.quote] it writes a quote of that post; with
 * [PostComposerController.replyTo] a reply, shown under the post it answers.
 *
 * [onDismiss] closes it; the controller keeps what's in it. Closing a composer with unsaved work
 * asks to save it as a draft or discard it first, when drafts are on. [onPublish] gets the post to
 * send; the caller closes the composer then. [postError] is why the last post failed.
 */
@Composable
fun PostComposerDialog(
    controller: PostComposerController,
    avatarUrl: String?,
    /** The viewer's id, left out when inviting people to a voice chat. */
    viewerId: String? = null,
    postError: ApiError?,
    onClearPostError: () -> Unit,
    onDismiss: () -> Unit,
    onPublish: (OutgoingPost) -> Unit,
) {
    val context = LocalContext.current
    val quote = controller.quote
    val replyTo = controller.replyTo
    var leaving by rememberSaveable { mutableStateOf(false) }
    var gifPicker by rememberSaveable { mutableStateOf(false) }
    var songPicker by rememberSaveable { mutableStateOf(false) }
    var draftsOpen by rememberSaveable { mutableStateOf(false) }
    var attachMenu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        controller.loadDrafts()
        controller.loadVoiceChats()
    }

    controller.notice?.let { notice ->
        val text = messageText(notice)
        LaunchedEffect(notice) {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            controller.consumeNotice()
        }
    }

    fun close() {
        if (controller.draftsEnabled && controller.dirty) leaving = true else onDismiss()
    }

    fun publish() {
        controller.takeOutgoing()?.let(onPublish)
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(PostImagesApi.MAX_IMAGES),
    ) { controller.addImages(it) }
    val singlePhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { controller.addImages(listOf(it)) }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(controller::addAudio)
    }
    val micNeeded = stringResource(R.string.composer_microphone_needed)
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) controller.startRecording() else Toast.makeText(context, micNeeded, Toast.LENGTH_LONG).show()
    }

    fun pickImages() {
        val room = PostImagesApi.MAX_IMAGES - controller.images.size
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        // The multiple picker needs room for at least two.
        if (room >= 2) photoPicker.launch(request) else if (room == 1) singlePhotoPicker.launch(request)
    }

    fun record() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) controller.startRecording() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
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
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    IconButton(onClick = ::close) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.composer_close))
                    }
                    Text(
                        stringResource(
                            when {
                                quote != null -> R.string.composer_quote_title
                                replyTo != null -> R.string.composer_reply_title
                                else -> R.string.new_post
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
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
                    // The post being answered, above the reply, as the conversation reads.
                    replyTo?.let { ComposerReplyContext(it) }
                    val voiceChat = controller.voiceChat
                    if (voiceChat != null) {
                        VoiceChatFields(
                            controller = controller,
                            chat = voiceChat,
                            viewerId = viewerId,
                            onTitleChange = { if (postError != null) onClearPostError() },
                            onOpen = ::publish,
                        )
                        postError?.let { MessageText(composerMessage(it)) }
                        return@Column
                    }
                    Row {
                        UserAvatar(url = avatarUrl, modifier = Modifier.padding(top = 4.dp).size(40.dp), hat = true)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            ComposerTextField(
                                controller = controller,
                                enabled = controller.voice !is ComposerVoice.Recording,
                                placeholder = when {
                                    quote != null -> stringResource(R.string.composer_quote_placeholder)
                                    replyTo != null -> stringResource(R.string.reply_to, replyTo.author.handle)
                                    else -> null
                                },
                                onChange = { if (postError != null) onClearPostError() },
                                focus = focus,
                            )
                            // Right under the text, the icons lined up with it (less an icon button's 12dp inset).
                            ComposerActions(
                                controller = controller,
                                attachMenu = attachMenu,
                                onAttachMenu = { attachMenu = it },
                                onPickImages = ::pickImages,
                                onPickAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                onGif = { gifPicker = true },
                                onSong = { songPicker = true },
                                onRecord = ::record,
                                modifier = Modifier.offset(x = (-12).dp),
                            )
                        }
                    }
                    if (controller.mentionSuggestions.isNotEmpty()) {
                        MentionSuggestions(controller.mentionSuggestions, controller::pickMention)
                    } else if (controller.topicSuggestions.isNotEmpty()) {
                        TopicSuggestions(controller.topicSuggestions, controller::pickTopic)
                    }
                    postError?.let { MessageText(composerMessage(it)) }
                    ComposerAttachments(controller)
                    quote?.let { ComposerQuotePreview(it) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                val recording = controller.voice as? ComposerVoice.Recording
                if (recording != null) {
                    RecordingBar(
                        recorder = recording.recorder,
                        onCancel = controller::cancelRecording,
                        onSend = controller::finishRecording,
                    )
                } else if (controller.voiceChat == null) {
                    ComposerBottomBar(
                        controller = controller,
                        onDrafts = { draftsOpen = true },
                        onPublish = ::publish,
                    )
                }
            }
        }
        if (gifPicker) {
            GifSearchSheet(
                gifs = controller.gifsApi,
                baseUrl = controller.baseUrl,
                onPick = {
                    controller.pickGif(it)
                    gifPicker = false
                },
                onDismiss = { gifPicker = false },
            )
        }
        if (songPicker) SongPickerSheet(controller, onDismiss = { songPicker = false })
        if (draftsOpen) DraftsSheet(controller, onDismiss = { draftsOpen = false })
        controller.cropping?.let { image ->
            ImageCropDialog(load = { controller.bitmap(image) }, onSave = controller::saveCrop, onDismiss = controller::cancelCrop)
        }
        if (leaving) {
            LeaveDialog(
                controller = controller,
                onStay = { leaving = false },
                onSave = {
                    controller.saveDraft {
                        leaving = false
                        onDismiss()
                    }
                },
                onDiscard = {
                    controller.discard()
                    leaving = false
                    onDismiss()
                },
            )
        }
    }
}

/** The text field, one line high and growing with each new one; an inspiring quote stands in for the placeholder. */
@Composable
internal fun ComposerTextField(
    controller: PostComposerController,
    enabled: Boolean,
    placeholder: String?,
    onChange: () -> Unit,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, lineHeight = 24.sp)
    Box(modifier.padding(top = 10.dp).animateContentSize()) {
        if (controller.text.text.isEmpty()) {
            Text(
                placeholder ?: ComposerInspiration.label(controller.inspiration),
                style = style,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().basicMarquee(initialDelayMillis = 1500, velocity = 20.dp),
            )
        }
        BasicTextField(
            value = controller.text,
            onValueChange = {
                controller.onTextChange(it)
                onChange()
            },
            enabled = enabled,
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
}

/** What's attached: GIF, song, images, poll and voice message, each with a way to remove it. */
@Composable
private fun ComposerAttachments(controller: PostComposerController) {
    controller.gif?.let { gif ->
        Box {
            AsyncImage(
                model = MediaUrl.gif(controller.baseUrl, gif.previewUrl) ?: MediaUrl.gif(controller.baseUrl, gif.url),
                contentDescription = gif.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.heightIn(max = 160.dp).clip(RoundedCornerShape(12.dp)),
            )
            RemoveButton(stringResource(R.string.composer_remove_gif), Modifier.align(Alignment.TopEnd).padding(4.dp), controller::removeGif)
        }
    }
    controller.song?.let { song ->
        // A preview of the song stops once it's removed, swapped or the composer closes.
        val media = LocalPostMedia.current
        DisposableEffect(song.id, media) {
            onDispose {
                media?.let { if (it.audio.current == it.songPreview(song.id)) it.audio.stop() }
            }
        }
        Box {
            SongCard(song, Modifier.padding(top = 6.dp, end = 6.dp))
            RemoveButton(stringResource(R.string.composer_remove_song), Modifier.align(Alignment.TopEnd), controller::removeSong)
        }
    }
    if (controller.images.isNotEmpty()) ComposerImages(controller.images, controller::removeImage, controller::crop)
    controller.imageError?.let { MessageText(it) }
    controller.poll?.let { poll ->
        PollFields(poll, controller::updatePoll, controller::removePoll, enabled = true)
    }
    when (val voice = controller.voice) {
        is ComposerVoice.Processing -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                when {
                    voice.name == null -> stringResource(R.string.composer_processing_voice)
                    voice.name.isEmpty() -> stringResource(R.string.composer_processing_audio_file)
                    else -> stringResource(R.string.composer_processing_audio, voice.name)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = controller::removeVoice) {
                Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.composer_remove_voice), Modifier.size(16.dp))
            }
        }
        is ComposerVoice.Ready -> Box {
            ComposerVoicePreview(voice.draft, voice.local, Modifier.padding(top = 6.dp, end = 6.dp))
            RemoveButton(stringResource(R.string.composer_remove_voice), Modifier.align(Alignment.TopEnd), controller::removeVoice)
        }
        else -> Unit
    }
    controller.voiceError?.let { MessageText(it) }
}

/** What can be added to the post, under the text: images or an audio file, GIF, song, voice and poll. */
@Composable
private fun ComposerActions(
    controller: PostComposerController,
    attachMenu: Boolean,
    onAttachMenu: (Boolean) -> Unit,
    onPickImages: () -> Unit,
    onPickAudio: () -> Unit,
    onGif: () -> Unit,
    onSong: () -> Unit,
    onRecord: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val voiceIdle = controller.voice == ComposerVoice.Idle
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Box {
            IconButton(
                onClick = { onAttachMenu(true) },
                enabled = !controller.imagesBusy && !(controller.imagesFull && !voiceIdle),
            ) {
                Icon(painterResource(LucideR.drawable.lucide_ic_plus), stringResource(R.string.composer_attach), tint = muted)
            }
            DropdownMenu(expanded = attachMenu, onDismissRequest = { onAttachMenu(false) }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.composer_attach_images)) },
                    leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_image), null, Modifier.size(18.dp)) },
                    enabled = !controller.imagesFull && !controller.imagesBusy,
                    onClick = {
                        onAttachMenu(false)
                        onPickImages()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.composer_attach_audio)) },
                    leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_music), null, Modifier.size(18.dp)) },
                    enabled = voiceIdle,
                    onClick = {
                        onAttachMenu(false)
                        onPickAudio()
                    },
                )
                if (controller.voiceChatsAvailable) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.voice_chat_start)) },
                        leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_audio_lines), null, Modifier.size(18.dp)) },
                        enabled = controller.canStartVoiceChat,
                        onClick = {
                            onAttachMenu(false)
                            controller.startVoiceChat()
                        },
                    )
                }
            }
        }
        val gifLabel = stringResource(if (controller.gif != null) R.string.composer_change_gif else R.string.composer_add_gif)
        IconButton(onClick = onGif) {
            Text(
                "GIF",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                fontWeight = FontWeight.Bold,
                color = muted,
                modifier = Modifier.semantics { contentDescription = gifLabel },
            )
        }
        IconButton(onClick = onSong) {
            Icon(
                painterResource(LucideR.drawable.lucide_ic_disc_3),
                stringResource(if (controller.song != null) R.string.composer_change_song else R.string.composer_add_song),
                tint = muted,
            )
        }
        if (voiceIdle) {
            IconButton(onClick = onRecord) {
                Icon(painterResource(LucideR.drawable.lucide_ic_mic), stringResource(R.string.composer_record), tint = muted)
            }
        }
        if (controller.poll == null) {
            IconButton(onClick = controller::addPoll) {
                Icon(painterResource(LucideR.drawable.lucide_ic_chart_no_axes_column), stringResource(R.string.composer_add_poll), tint = muted)
            }
        }
    }
}

/** Kept at the bottom: the drafts, saving one, the limit ring and posting. */
@Composable
private fun ComposerBottomBar(controller: PostComposerController, onDrafts: () -> Unit, onPublish: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        if (controller.draftsEnabled) {
            IconButton(onClick = onDrafts, enabled = !controller.savingDraft) {
                val count = controller.drafts.size
                BadgedBox(badge = { if (count > 0) Badge { Text(count.toString()) } }) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_file_text), stringResource(R.string.composer_drafts), tint = muted)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        LimitRing(controller.length)
        if (controller.draftsEnabled) {
            val voice = (controller.voice as? ComposerVoice.Ready)?.draft
            IconButton(onClick = { controller.saveDraft() }, enabled = controller.canSaveDraft && !controller.savingDraft) {
                Icon(
                    painterResource(LucideR.drawable.lucide_ic_save),
                    stringResource(
                        when {
                            voice == null -> R.string.composer_save_draft
                            voice.isAudioFile -> R.string.composer_audio_not_draftable
                            else -> R.string.composer_voice_not_draftable
                        },
                    ),
                    tint = muted,
                )
            }
        }
        FilledIconButton(onClick = onPublish, enabled = controller.canPublish, modifier = Modifier.padding(end = 4.dp)) {
            Icon(
                painterResource(LucideR.drawable.lucide_ic_arrow_up),
                stringResource(
                    when {
                        controller.quote != null -> R.string.composer_publish_quote
                        controller.replyTo != null -> R.string.composer_publish_reply
                        else -> R.string.composer_publish
                    },
                ),
            )
        }
    }
}

/** Asks what to do with unsaved work before the composer closes, like the web's leave guard. */
@Composable
private fun LeaveDialog(controller: PostComposerController, onStay: () -> Unit, onSave: () -> Unit, onDiscard: () -> Unit) {
    val voice = (controller.voice as? ComposerVoice.Ready)?.draft
    val saving = controller.savingDraft
    AlertDialog(
        onDismissRequest = { if (!saving) onStay() },
        title = { Text(stringResource(R.string.composer_leave_title)) },
        text = {
            Text(
                stringResource(
                    when {
                        controller.voiceChat != null -> R.string.voice_chat_leave_body
                        controller.canSaveDraft || voice == null -> R.string.composer_leave_body
                        voice.isAudioFile -> R.string.composer_leave_body_audio
                        else -> R.string.composer_leave_body_voice
                    },
                ),
            )
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onStay, enabled = !saving) { Text(stringResource(R.string.composer_keep_writing)) }
                TextButton(onClick = onSave, enabled = controller.canSaveDraft && !saving) {
                    Text(stringResource(R.string.composer_save_as_draft))
                }
                TextButton(onClick = onDiscard, enabled = !saving) {
                    Text(stringResource(R.string.composer_discard), color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}
