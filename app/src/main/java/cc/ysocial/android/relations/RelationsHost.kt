package cc.ysocial.android.relations

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.R
import cc.ysocial.android.post.menu.ButtonShape
import cc.ysocial.android.post.menu.DestructiveButton

/** The question before blocking and the toasts of [controller], over the app. */
@Composable
fun RelationsHost(controller: RelationsController) {
    controller.confirmingBlock?.let { person ->
        AlertDialog(
            onDismissRequest = controller::cancelBlock,
            title = { Text(stringResource(R.string.block_title, person.handle)) },
            text = { Text(stringResource(R.string.block_body)) },
            confirmButton = { DestructiveButton(stringResource(R.string.block), onClick = controller::confirmBlock) },
            dismissButton = {
                OutlinedButton(onClick = controller::cancelBlock, shape = ButtonShape) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    controller.notice?.let { notice ->
        val context = LocalContext.current
        val message = stringResource(
            when (notice.kind) {
                RelationNotice.Kind.Followed -> R.string.followed_toast
                RelationNotice.Kind.Unfollowed -> R.string.unfollowed_toast
                RelationNotice.Kind.Blocked -> R.string.blocked_toast
                RelationNotice.Kind.Unblocked -> R.string.unblocked_toast
            },
            notice.handle,
        )
        LaunchedEffect(notice) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            controller.consumeNotice()
        }
    }
}
