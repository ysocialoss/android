package cc.ysocial.android.settings

import android.content.Intent
import android.content.pm.PackageManager
import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cc.ysocial.android.push.PushController
import cc.ysocial.android.R
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.NotificationSetting
import cc.ysocial.shared.api.NotificationSettingsApi
import cc.ysocial.shared.api.PushConfig
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.launch

private val postActivity = listOf(
    NotificationSetting.Like to R.string.notify_likes,
    NotificationSetting.Reply to R.string.notify_replies,
    NotificationSetting.Mention to R.string.notify_mentions,
    NotificationSetting.Repost to R.string.notify_reposts,
    NotificationSetting.FriendsRepost to R.string.notify_friends_reposts,
    NotificationSetting.Quote to R.string.notify_quotes,
)

private val messagesAndConnections = listOf(
    NotificationSetting.Message to R.string.notify_messages,
    NotificationSetting.MessageInvite to R.string.notify_message_invites,
    NotificationSetting.VoiceChatInvite to R.string.notify_voice_chats,
    NotificationSetting.Follow to R.string.notify_follows,
    NotificationSetting.Friend to R.string.notify_friends,
)

/** Push on this phone, message previews on every device, and each kind of notification on or off. */
@Composable
internal fun NotificationSettings(api: NotificationSettingsApi, push: PushController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var muted by remember { mutableStateOf<Set<NotificationSetting>?>(null) }
    var config by remember { mutableStateOf<PushConfig?>(null) }
    var loadError by remember { mutableStateOf<ApiError?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        loadError = null
        try {
            muted = api.muted()
            config = api.pushConfig(push.endpoint)
        } catch (failure: ApiError) {
            loadError = failure
        }
    }
    var refused by remember { mutableStateOf(false) }
    fun turnOn() = config?.publicKey?.let(push::turnOn) ?: Unit
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        if (granted) turnOn()
    }

    /** Switches at once, and back if saving fails. */
    fun save(undo: () -> Unit, action: suspend () -> Unit) {
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: ApiError) {
                undo()
                error = errorMessage(context, failure)
            }
        }
    }

    val loadedConfig = config
    val off = muted
    error?.let { SettingsError(it) }
    val failure = loadError
    if (loadedConfig == null || off == null) {
        if (failure != null) SettingsError(errorMessage(failure)) { attempt++ } else SettingsLoading()
        return
    }
    val unavailable = when {
        loadedConfig.publicKey == null -> R.string.push_unavailable
        !push.supported -> R.string.push_unsupported
        else -> null
    }
    SettingsSwitch(
        title = stringResource(R.string.push_title),
        description = stringResource(unavailable ?: R.string.push_body),
        checked = push.enabled,
        enabled = unavailable == null && !push.busy,
        onChange = { on ->
            refused = false
            when {
                !on -> push.turnOff()
                Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> turnOn()
            }
        },
    )
    push.problem?.let { SettingsError(stringResource(it)) }
    if (refused) {
        SettingsError(stringResource(R.string.push_refused))
        TextButton(
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                }
            },
            modifier = Modifier.padding(horizontal = 4.dp),
        ) { Text(stringResource(R.string.push_open_settings)) }
    }
    SettingsSwitch(
        title = stringResource(R.string.push_hide_content),
        description = stringResource(R.string.push_hide_content_body),
        checked = loadedConfig.hideContent,
        onChange = { hidden ->
            config = loadedConfig.copy(hideContent = hidden)
            save(undo = { config = config?.copy(hideContent = !hidden) }) { api.setContentHidden(hidden) }
        },
    )
    listOf(R.string.notify_group_posts to postActivity, R.string.notify_group_messages to messagesAndConnections).forEach { (title, kinds) ->
        SettingsGroupTitle(stringResource(title))
        kinds.forEach { (kind, label) ->
            SettingsSwitch(
                title = stringResource(label),
                checked = kind !in off,
                onChange = { on ->
                    muted = if (on) off - kind else off + kind
                    save(undo = { muted = muted?.let { if (on) it + kind else it - kind } }) { api.setEnabled(kind, on) }
                },
            )
        }
    }
}
