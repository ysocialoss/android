package cc.ysocial.android.post.menu

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.R
import cc.ysocial.android.post.AvatarSize
import cc.ysocial.android.post.LocalPostTranslations
import cc.ysocial.android.post.Post
import cc.ysocial.android.post.TranslationState
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.launch
import cc.ysocial.android.post.PostAuthor
import cc.ysocial.android.relations.RelationsController

/** The "…" at the end of a post's name line. Takes up no more height than the line. */
@Composable
internal fun PostMenuButton(
    post: Post,
    modifier: Modifier = Modifier,
    canPin: Boolean = false,
    whyShown: WhyShown? = null,
) {
    val menu = LocalPostMenu.current ?: return
    if (!menu.available(post)) return
    Box(modifier.size(width = 28.dp, height = 20.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .requiredSize(32.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button) { menu.open(post, canPin, whyShown) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(LucideR.drawable.lucide_ic_ellipsis),
                stringResource(R.string.post_options),
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Pinned" above the pinned post on a profile, lined up with the post text like a repost's header. */
@Composable
internal fun PinnedHeader() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.padding(start = AvatarSize + 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(painterResource(LucideR.drawable.lucide_ic_pin), null, Modifier.size(14.dp), tint = color)
        Text(stringResource(R.string.post_pinned), style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/** The open menu, editor, report or question of [controller], over the app. */
@Composable
fun PostMenuHost(controller: PostMenuController, avatarUrl: String?) {
    val context = LocalContext.current
    controller.menu?.let { PostMenuSheet(controller, it) }
    controller.confirmingDelete?.let {
        DeletePostDialog(onConfirm = controller::confirmDelete, onDismiss = controller::cancelDelete)
    }
    controller.explaining?.let { WhyShownDialog(it, onDismiss = controller::closeExplanation) }
    controller.editor?.let { PostEditorDialog(controller, it, avatarUrl) }
    controller.report?.let { ReportSheet(controller, it) }
    controller.reportResult?.let { result ->
        val reference = result.reference
        val message = when {
            result.alreadyReported -> stringResource(R.string.report_already)
            reference != null -> stringResource(R.string.report_received_reference, reference.take(8))
            else -> stringResource(R.string.report_received)
        }
        LaunchedEffect(result) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            controller.consumeReportResult()
        }
    }
}

/**
 * The web's drawer: on the viewer's own posts edit, pin, save and delete; on others' save,
 * in a feed why it's there, follow, block and report. A choice closes the sheet first, then runs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostMenuSheet(controller: PostMenuController, target: MenuTarget) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val post = controller.current(target.post)
    val mine = controller.isMine(post)
    // As of opening it; the server has the last word on an edit started too late.
    val editable = remember(target) { controller.canEdit(post) }

    fun choose(action: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            // Tapped twice, or already closed: only the first choice counts.
            if (controller.menu === target) {
                controller.closeMenu()
                action()
            }
        }
    }

    ModalBottomSheet(onDismissRequest = controller::closeMenu, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            if (editable) {
                MenuRow(LucideR.drawable.lucide_ic_pencil, stringResource(R.string.edit_post)) {
                    choose { controller.edit(post) }
                }
            }
            if (target.canPin) {
                MenuRow(
                    if (post.pinned) LucideR.drawable.lucide_ic_pin_off else LucideR.drawable.lucide_ic_pin,
                    stringResource(if (post.pinned) R.string.unpin_post else R.string.pin_post),
                    enabled = !controller.isPinning(post),
                ) { choose { controller.togglePinned(post) } }
            }
            MenuRow(
                if (post.saved) R.drawable.ic_bookmark_off else LucideR.drawable.lucide_ic_bookmark,
                stringResource(if (post.saved) R.string.unsave_post else R.string.save_post),
                enabled = !controller.isSaving(post),
            ) { choose { controller.toggleSaved(post) } }
            val translations = LocalPostTranslations.current
            if (translations != null && translations.canTranslate(post)) {
                val translation = translations.state(post)
                val label = when {
                    translation is TranslationState.Loading -> R.string.translating
                    translation is TranslationState.Done && translation.shown -> R.string.show_original
                    else -> R.string.translate
                }
                MenuRow(
                    LucideR.drawable.lucide_ic_languages,
                    stringResource(label),
                    enabled = translation !is TranslationState.Loading,
                ) { choose { translations.toggle(post) } }
            }
            target.whyShown?.let { why ->
                MenuRow(LucideR.drawable.lucide_ic_info, stringResource(R.string.why_shown)) {
                    choose { controller.explain(why) }
                }
            }
            val relations = controller.relations
            val canRelate = relations.canRelateTo(post.author)
            if (canRelate) FollowRow(relations, post.author) { choose { relations.toggleFollow(post.author) } }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            if (mine) {
                MenuRow(LucideR.drawable.lucide_ic_trash_2, stringResource(R.string.delete_post), destructive = true) {
                    choose { controller.askToDelete(post) }
                }
            } else {
                if (canRelate) {
                    MenuRow(LucideR.drawable.lucide_ic_ban, stringResource(R.string.block_handle, post.author.handle), destructive = true) {
                        choose { relations.askToBlock(post.author) }
                    }
                }
                MenuRow(LucideR.drawable.lucide_ic_flag, reportTitle(post), destructive = true) {
                    choose { controller.startReport(post) }
                }
            }
        }
    }
}

/** Posts don't say whether their author is followed: a grey bar until that's loaded, nothing if it can't be. */
@Composable
private fun FollowRow(relations: RelationsController, author: PostAuthor, onClick: () -> Unit) {
    var failed by remember(author.id) { mutableStateOf(false) }
    LaunchedEffect(author.id) { failed = !relations.load(author) }
    val relation = relations.relation(author)
    when {
        relation != null -> MenuRow(
            if (relation.following) LucideR.drawable.lucide_ic_user_check else LucideR.drawable.lucide_ic_user_plus,
            stringResource(if (relation.following) R.string.unfollow_handle else R.string.follow_handle, author.handle),
            enabled = !relation.sending,
            onClick = onClick,
        )
        !failed -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.height(48.dp).padding(horizontal = 10.dp),
        ) {
            val grey = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            Box(Modifier.size(20.dp).background(grey, CircleShape))
            Box(Modifier.size(width = 144.dp, height = 16.dp).background(grey, RoundedCornerShape(4.dp)))
        }
    }
}

@Composable
internal fun MenuRow(
    @DrawableRes icon: Int,
    label: String,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val color = (if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        .let { if (enabled) it else it.copy(alpha = 0.5f) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = color)
        Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = color)
    }
}

@Composable
private fun DeletePostDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_post_title)) },
        text = { Text(stringResource(R.string.delete_post_body)) },
        confirmButton = { DestructiveButton(stringResource(R.string.delete_post), onClick = onConfirm) },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = ButtonShape) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** The web's answer for its Latest feed, the one the home tab shows. */
@Composable
private fun WhyShownDialog(why: WhyShown, onDismiss: () -> Unit) {
    val reposter = why.repostedBy
    val repost = when {
        reposter == null -> null
        why.otherReposters > 0 -> stringResource(R.string.why_shown_repost_more, reposter, why.otherReposters)
        else -> stringResource(R.string.why_shown_repost, reposter)
    }
    val linkLabel = stringResource(R.string.why_shown_link)
    val learnMore = stringResource(R.string.why_shown_learn_more, linkLabel)
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.why_shown)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(listOfNotNull(stringResource(R.string.why_shown_latest), repost).joinToString(" "))
                Text(
                    buildAnnotatedString {
                        append(learnMore)
                        val start = learnMore.indexOf(linkLabel)
                        val link = LinkAnnotation.Clickable(
                            tag = "feed",
                            styles = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)),
                        ) {
                            runCatching { uriHandler.openUri(FEED_EXPLANATION_URL) }
                            onDismiss()
                        }
                        addLink(link, start, start + linkLabel.length)
                    },
                )
            }
        },
        confirmButton = { OutlinedButton(onClick = onDismiss, shape = ButtonShape) { Text(stringResource(R.string.close)) } },
    )
}

private const val FEED_EXPLANATION_URL = "${BuildConfig.API_URL}/legal/feed?lang=en"

internal val ButtonShape = RoundedCornerShape(10.dp)

/** The web's destructive button: red on a faint red. */
@Composable
internal fun DestructiveButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val red = MaterialTheme.colorScheme.error
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = red.copy(alpha = 0.15f),
            contentColor = red,
            disabledContainerColor = red.copy(alpha = 0.08f),
            disabledContentColor = red.copy(alpha = 0.5f),
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = modifier,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.padding(end = 6.dp).size(16.dp))
        Text(label)
    }
}

/** "Report post", "Report reply" or "Report quote". */
@Composable
internal fun reportTitle(post: Post): String = stringResource(
    when {
        post.parentId != null -> R.string.report_reply
        post.attachments.quote != null -> R.string.report_quote
        else -> R.string.report_post
    },
)
