package cc.ysocial.android.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.ysocial.android.account.AccountApis
import cc.ysocial.android.BuildConfig
import cc.ysocial.android.dm.DmController
import cc.ysocial.android.R
import cc.ysocial.android.relations.RelationsController
import cc.ysocial.android.share.openInBrowser
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.AccountApi
import cc.ysocial.shared.api.DataExport
import cc.ysocial.shared.api.FeedApi
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Read receipts, blocked accounts, chat devices, what the feed learns from, and the viewer's data.
 * Until the account is [approved] there's only the data.
 */
@Composable
internal fun PrivacySettings(
    apis: AccountApis,
    dm: DmController,
    approved: Boolean,
    onBlockedAccounts: () -> Unit,
    onModeration: () -> Unit,
) {
    val context = LocalContext.current
    if (approved) {
        LaunchedEffect(Unit) { dm.loadPreferences() }
        val preferences = dm.preferences
        SettingsSwitch(
            title = stringResource(R.string.dm_read_receipts),
            description = stringResource(R.string.privacy_read_receipts_body),
            checked = preferences?.readReceipts ?: true,
            enabled = preferences != null && !dm.busy,
            onChange = dm::setReadReceipts,
        )
        dm.actionError?.let { SettingsError(it) }
        SettingsRow(
            title = stringResource(R.string.blocked_accounts),
            description = stringResource(R.string.privacy_blocked_body),
            icon = painterResource(LucideR.drawable.lucide_ic_ban),
            onClick = onBlockedAccounts,
        )
        SettingsRow(
            title = stringResource(R.string.privacy_devices),
            description = stringResource(R.string.privacy_devices_body),
            icon = painterResource(LucideR.drawable.lucide_ic_monitor_smartphone),
            onClick = {
                // Nothing to manage before this phone has its own keys; the Messages tab sets that up.
                if (dm.ready != null) dm.openSettings() else Toast.makeText(context, R.string.privacy_devices_first, Toast.LENGTH_LONG).show()
            },
        )
        FeedActivitySettings(apis.feed)
    }
    YourData(apis.account, onModeration)
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun FeedActivitySettings(api: FeedApi) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var personalized by remember { mutableStateOf<Boolean?>(null) }
    var loadError by remember { mutableStateOf<ApiError?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        loadError = null
        try {
            personalized = api.personalized()
        } catch (failure: ApiError) {
            loadError = failure
        }
    }

    fun act(undo: () -> Unit = {}, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: ApiError) {
                undo()
                error = errorMessage(context, failure)
            } finally {
                busy = false
            }
        }
    }

    SettingsGroupTitle(stringResource(R.string.feed_activity))
    SettingsNote(stringResource(R.string.feed_activity_body))
    TextButton(
        onClick = { openInBrowser(context, "${BuildConfig.API_URL.trimEnd('/')}/legal/feed") },
        modifier = Modifier.padding(horizontal = 4.dp),
    ) { Text(stringResource(R.string.feed_activity_how)) }
    loadError?.let { failure -> SettingsError(errorMessage(failure)) { attempt++ } }
    error?.let { SettingsError(it) }
    SettingsSwitch(
        title = stringResource(R.string.feed_activity_use),
        description = stringResource(R.string.feed_activity_use_body),
        checked = personalized == true,
        enabled = personalized != null && !busy,
        onChange = { on ->
            personalized = on
            act(undo = { personalized = !on }) { personalized = api.setPersonalized(on) }
        },
    )
    OutlinedButton(
        onClick = { clearing = true },
        enabled = !busy,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    ) { Text(stringResource(R.string.feed_activity_clear)) }
    if (clearing) {
        ConfirmDialog(
            title = stringResource(R.string.feed_activity_clear_title),
            text = stringResource(R.string.feed_activity_clear_body),
            confirm = stringResource(R.string.feed_activity_clear),
            onConfirm = {
                clearing = false
                act {
                    api.clearActivity()
                    Toast.makeText(context, R.string.feed_activity_cleared, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { clearing = false },
        )
    }
}

@Composable
private fun YourData(api: AccountApi, onModeration: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var export by remember { mutableStateOf<DataExport?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val data = export
        export = null
        if (uri == null || data == null) return@rememberLauncherForActivityResult
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(data.bytes) } }.isSuccess
            }
            if (written) {
                Toast.makeText(context, R.string.your_data_saved, Toast.LENGTH_SHORT).show()
            } else {
                error = context.getString(R.string.your_data_not_saved)
            }
        }
    }
    SettingsGroupTitle(stringResource(R.string.your_data))
    SettingsNote(stringResource(R.string.your_data_body))
    Button(
        onClick = {
            busy = true
            error = null
            scope.launch {
                try {
                    val data = api.exportData()
                    export = data
                    save.launch(data.fileName)
                } catch (failure: ApiError) {
                    error = errorMessage(context, failure)
                } finally {
                    busy = false
                }
            }
        },
        enabled = !busy,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    ) { Text(stringResource(if (busy) R.string.your_data_preparing else R.string.your_data_download)) }
    error?.let { SettingsError(it) }
    SettingsRow(
        title = stringResource(R.string.moderation_notices),
        description = stringResource(R.string.moderation_notices_body),
        icon = painterResource(LucideR.drawable.lucide_ic_gavel),
        onClick = onModeration,
    )
}

/** [BlockedAccounts] as a page of its own. */
@Composable
fun BlockedAccountsOverlay(visible: Boolean, relations: RelationsController, onClose: () -> Unit) {
    AnimatedVisibility(visible = visible, enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
        BackHandler(onBack = onClose)
        SettingsPage(title = stringResource(R.string.blocked_accounts), onBack = onClose) { BlockedAccounts(relations) }
    }
}
