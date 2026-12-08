package cc.ysocial.android.dm

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.timeAgo
import cc.ysocial.shared.dm.DeviceState
import cc.ysocial.shared.dm.DirectoryDevice
import cc.ysocial.shared.dm.DmCrypto
import cc.ysocial.shared.dm.RecoveryKey
import com.composables.icons.lucide.R as LucideR
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Starts making a recovery key: the file is generated, the user picks where to save it, and
 * only once it's written is the key registered (and the previous one retired).
 */
@Composable
fun rememberRecoverySaver(dm: DmController): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val key = dm.pendingRecovery ?: return@rememberLauncherForActivityResult
        if (uri == null) {
            dm.cancelRecovery()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val written = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(key.file.encodeToByteArray()) } ?: error("not written")
                }
            }.isSuccess
            if (written) dm.activateRecovery() else {
                dm.cancelRecovery()
                dm.notice = context.getString(R.string.dm_recovery_not_saved)
            }
        }
    }
    return { dm.prepareRecovery { launcher.launch(RecoveryKey.FILE_NAME) } }
}

/** "Use recovery key": approves this phone with a saved key file. */
@Composable
fun RecoveryRestoreButton(dm: DmController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        // A key file is about 5 KB; don't read anything large.
                        val bytes = input.readNBytesCompat(20_001)
                        if (bytes.size > 20_000) null else bytes.decodeToString()
                    }
                }
            }.getOrNull()
            if (text == null) error = context.getString(R.string.dm_not_a_recovery_file) else {
                error = null
                dm.restoreRecovery(text)
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.dm_have_recovery_key), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.dm_have_recovery_key_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = { launcher.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }, enabled = !dm.busy) {
            Icon(painterResource(LucideR.drawable.lucide_ic_upload), null)
            Spacer(Modifier.padding(4.dp))
            Text(stringResource(R.string.dm_use_recovery_key))
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/** Starting over when every verified device is lost, behind a warning. */
@Composable
fun ResetIdentitySection(dm: DmController) {
    var open by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TextButton(onClick = { open = !open }) { Text(stringResource(R.string.dm_lost_devices)) }
        if (open) {
            Text(
                stringResource(R.string.dm_reset_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { confirm = true },
                enabled = !dm.busy,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(stringResource(R.string.dm_reset_identity)) }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.dm_reset_identity)) },
            text = { Text(stringResource(R.string.dm_reset_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    open = false
                    dm.resetIdentity()
                }) { Text(stringResource(R.string.dm_reset), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Messages settings: preferences, this account's chat devices, the recovery key, the security code. */
@Composable
fun DmSettingsScreen(dm: DmController, ready: DeviceState.Ready, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val saveRecovery = rememberRecoverySaver(dm)
    val preferences = dm.preferences
    var renaming by remember { mutableStateOf<DirectoryDevice?>(null) }
    var removing by remember { mutableStateOf<DirectoryDevice?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var approving by remember { mutableStateOf<cc.ysocial.shared.dm.ApprovalRequest?>(null) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.back)) }
                Text(stringResource(R.string.dm_settings_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                (dm.actionError ?: dm.notice)?.let {
                    Text(
                        it,
                        color = if (dm.actionError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }

                SectionTitle(stringResource(R.string.dm_preferences))
                ToggleRow(
                    title = stringResource(R.string.dm_allow_messages),
                    body = stringResource(R.string.dm_allow_messages_body),
                    checked = preferences?.enabled ?: true,
                    enabled = preferences != null && !dm.busy,
                    onChange = dm::setMessaging,
                )
                ToggleRow(
                    title = stringResource(R.string.dm_read_receipts),
                    body = stringResource(R.string.dm_read_receipts_body),
                    checked = preferences?.readReceipts ?: true,
                    enabled = preferences != null && !dm.busy,
                    onChange = dm::setReadReceipts,
                )

                if (ready.requests.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.dm_verification_requests))
                    ready.requests.forEach { request ->
                        ListItem(
                            headlineContent = { Text(request.device.label ?: stringResource(R.string.unnamed_device)) },
                            supportingContent = { Text(stringResource(R.string.dm_waiting_for_approval)) },
                            leadingContent = { Icon(painterResource(deviceIcon(request.device.kind)), null) },
                            trailingContent = { TextButton(onClick = { approving = request }) { Text(stringResource(R.string.approve)) } },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }

                SectionTitle(stringResource(R.string.dm_verified_devices))
                ready.verified.forEach { device ->
                    val current = device.id == ready.device.id
                    ListItem(
                        headlineContent = { Text(device.label ?: stringResource(R.string.unnamed_device)) },
                        supportingContent = {
                            Text(
                                listOfNotNull(
                                    if (current) stringResource(R.string.dm_this_phone) else null,
                                    if (device.root) stringResource(R.string.dm_first_device) else null,
                                    device.createdAt?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }?.let { timeAgo(it) },
                                ).joinToString(" · "),
                            )
                        },
                        leadingContent = { Icon(painterResource(deviceIcon(device.kind)), null) },
                        trailingContent = {
                            Box {
                                IconButton(onClick = { menuFor = device.id }) {
                                    Icon(painterResource(LucideR.drawable.lucide_ic_ellipsis_vertical), stringResource(R.string.dm_device_options))
                                }
                                DropdownMenu(expanded = menuFor == device.id, onDismissRequest = { menuFor = null }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.dm_rename)) }, onClick = {
                                        menuFor = null
                                        renaming = device
                                    })
                                    if (!current) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.dm_remove), color = MaterialTheme.colorScheme.error) }, onClick = {
                                            menuFor = null
                                            removing = device
                                        })
                                    }
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
                if (dm.backfilling) {
                    Text(
                        stringResource(R.string.dm_sharing_history),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }

                SectionTitle(stringResource(R.string.dm_recovery_key))
                val recovery = ready.recovery
                Text(
                    stringResource(if (recovery == null) R.string.dm_recovery_missing else R.string.dm_recovery_present),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = saveRecovery, enabled = !dm.busy) {
                        Text(stringResource(if (recovery == null) R.string.dm_create_recovery else R.string.dm_replace_recovery))
                    }
                    if (recovery != null) {
                        OutlinedButton(onClick = { removing = recovery }, enabled = !dm.busy) { Text(stringResource(R.string.dm_remove)) }
                    }
                }

                SectionTitle(stringResource(R.string.dm_your_security_code))
                Text(
                    stringResource(R.string.dm_your_security_code_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                ready.devices.firstOrNull { it.root }?.let { root ->
                    Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { CodeBlock(DmCrypto.formatCode(DmCrypto.fingerprint(root))) }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    renaming?.let { device ->
        TextDialog(
            title = stringResource(R.string.dm_rename_device),
            label = stringResource(R.string.dm_device_name),
            initial = device.label.orEmpty(),
            maxLength = 60,
            allowEmpty = false,
            onConfirm = {
                renaming = null
                dm.renameDevice(device, it)
            },
            onDismiss = { renaming = null },
        )
    }
    removing?.let { device ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.dm_remove_device_title, device.label ?: stringResource(R.string.unnamed_device))) },
            text = { Text(stringResource(if (device.recovery) R.string.dm_remove_recovery_body else R.string.dm_remove_device_body)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    dm.revokeDevice(device)
                }) { Text(stringResource(R.string.dm_remove), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    approving?.let { request ->
        AlertDialog(
            onDismissRequest = { approving = null },
            title = { Text(stringResource(R.string.device_request_title, request.device.label ?: stringResource(R.string.unnamed_device))) },
            text = { Text(stringResource(R.string.device_request_body, DmCrypto.formatCode(request.code))) },
            confirmButton = {
                TextButton(onClick = {
                    dm.approve(request)
                    approving = null
                }) { Text(stringResource(R.string.approve)) }
            },
            dismissButton = { TextButton(onClick = { approving = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ToggleRow(title: String, body: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(body) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
    )
}

fun deviceIcon(kind: String?): Int = when (kind) {
    "phone" -> LucideR.drawable.lucide_ic_smartphone
    "tablet" -> LucideR.drawable.lucide_ic_tablet
    "laptop" -> LucideR.drawable.lucide_ic_laptop
    else -> LucideR.drawable.lucide_ic_monitor
}
