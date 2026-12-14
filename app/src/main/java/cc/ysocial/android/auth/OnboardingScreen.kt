package cc.ysocial.android.auth

import android.content.pm.PackageManager
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cc.ysocial.android.profile.edit.HandleStatus
import cc.ysocial.android.profile.edit.rememberHandleStatus
import cc.ysocial.android.R
import cc.ysocial.shared.api.AccountApi
import com.composables.icons.lucide.R as LucideR
import androidx.compose.ui.semantics.selected

/** What someone new chose while signing up. */
data class SignUp(
    val handle: String,
    val displayName: String,
    val pronouns: String,
    /** A feed that learns what they like, or the latest posts. */
    val personalize: Boolean,
    val notify: Boolean,
)

private val pronounPresets = listOf("she/her", "he/him", "they/them", "any")
private const val STEPS = 3
private const val PRONOUNS_LIMIT = 80

/** First sign-in, in three steps: the handle, a bit about them, and how their feed should work. */
@Composable
fun OnboardingScreen(
    suggestedHandle: String,
    suggestedDisplayName: String,
    account: AccountApi,
    invitedBy: String?,
    /** Whether this phone can get notifications. */
    canNotify: Boolean,
    busy: Boolean,
    error: AuthError?,
    onSubmit: (SignUp) -> Unit,
    onSignOut: () -> Unit,
    onDiscard: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var handle by rememberSaveable { mutableStateOf(suggestedHandle.lowercase()) }
    var displayName by rememberSaveable { mutableStateOf(suggestedDisplayName) }
    var preset by rememberSaveable { mutableStateOf<String?>(null) }
    var customPronouns by rememberSaveable { mutableStateOf<String?>(null) }
    var notify by rememberSaveable { mutableStateOf(false) }
    var discarding by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = step > 0 && !busy) { step-- }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(STEPS) { at ->
                        Box(
                            Modifier
                                .height(6.dp)
                                .width(if (at == step) 24.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (at <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                        )
                    }
                }
                Row {
                    TextButton(onClick = { discarding = true }, enabled = !busy) { Text(stringResource(R.string.onboarding_discard)) }
                    TextButton(onClick = onSignOut, enabled = !busy) { Text(stringResource(R.string.sign_out)) }
                }
            }
            AnimatedContent(step, Modifier.weight(1f), label = "step") { shown ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (shown) {
                        0 -> HandleStep(
                            handle = handle,
                            onHandle = { handle = it },
                            displayName = displayName,
                            onDisplayName = { displayName = it },
                            account = account,
                            invitedBy = invitedBy,
                            onNext = { step = 1 },
                        )
                        1 -> AboutStep(
                            preset = preset,
                            onPreset = {
                                preset = it
                                customPronouns = null
                            },
                            custom = customPronouns,
                            onCustom = {
                                preset = null
                                customPronouns = it
                            },
                            canNotify = canNotify,
                            notify = notify,
                            onNotify = { notify = it },
                            onNext = { step = 2 },
                        )
                        else -> FeedStep(busy = busy, error = error) { personalize ->
                            onSubmit(SignUp(handle, displayName.trim(), (customPronouns ?: preset).orEmpty().trim(), personalize, notify))
                        }
                    }
                }
            }
        }
    }
    if (discarding) {
        AlertDialog(
            onDismissRequest = { if (!busy) discarding = false },
            title = { Text(stringResource(R.string.onboarding_discard_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.onboarding_discard_body))
                    ErrorText(error)
                }
            },
            confirmButton = {
                TextButton(onClick = onDiscard, enabled = !busy) {
                    Text(stringResource(R.string.onboarding_discard), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { discarding = false }, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Heading(title: Int, body: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HandleStep(
    handle: String,
    onHandle: (String) -> Unit,
    displayName: String,
    onDisplayName: (String) -> Unit,
    account: AccountApi,
    invitedBy: String?,
    onNext: () -> Unit,
) {
    val status = rememberHandleStatus(account, handle, current = "")
    if (invitedBy != null) {
        Text(
            stringResource(R.string.onboarding_invited_by, invitedBy),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
    Heading(R.string.onboarding_handle_title, R.string.onboarding_handle_body)
    val good = MaterialTheme.colorScheme.primary
    OutlinedTextField(
        value = handle,
        onValueChange = { onHandle(it.trim().lowercase().take(32)) },
        label = { Text(stringResource(R.string.handle)) },
        prefix = { Text("@") },
        trailingIcon = {
            when (status) {
                HandleStatus.Available -> Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.size(18.dp), tint = good)
                HandleStatus.Checking -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                HandleStatus.Taken -> Icon(painterResource(LucideR.drawable.lucide_ic_x), null, Modifier.size(18.dp))
                else -> Unit
            }
        },
        supportingText = {
            Text(
                stringResource(
                    when (status) {
                        HandleStatus.Available -> R.string.onboarding_handle_free
                        HandleStatus.Taken -> R.string.onboarding_handle_taken
                        HandleStatus.Checking -> R.string.onboarding_handle_checking
                        else -> R.string.handle_rules
                    },
                ),
                color = if (status == HandleStatus.Available) good else Color.Unspecified,
            )
        },
        isError = status == HandleStatus.Taken || status == HandleStatus.Invalid && handle.isNotEmpty(),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = displayName,
        onValueChange = { onDisplayName(it.take(80)) },
        label = { Text(stringResource(R.string.display_name)) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
    // Not being able to ask doesn't keep anyone from going on: the server checks in the end.
    Next(enabled = status == HandleStatus.Available || status == HandleStatus.Unknown, onClick = onNext)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutStep(
    preset: String?,
    onPreset: (String?) -> Unit,
    custom: String?,
    onCustom: (String) -> Unit,
    canNotify: Boolean,
    notify: Boolean,
    onNotify: (Boolean) -> Unit,
    onNext: () -> Unit,
) {
    Heading(R.string.onboarding_you_title, R.string.onboarding_you_body)
    Text(stringResource(R.string.profile_pronouns), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PronounChip(stringResource(R.string.onboarding_pronouns_skip), preset == null && custom == null) { onPreset(null) }
        pronounPresets.forEach { PronounChip(it, preset == it) { onPreset(it) } }
        PronounChip(stringResource(R.string.onboarding_pronouns_other), custom != null) { onCustom(custom.orEmpty()) }
    }
    if (custom != null) {
        OutlinedTextField(
            value = custom,
            onValueChange = { onCustom(it.take(PRONOUNS_LIMIT)) },
            placeholder = { Text(stringResource(R.string.profile_pronouns_placeholder)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (canNotify) NotifyRow(notify, onNotify)
    Next(enabled = true, onClick = onNext)
}

@Composable
private fun PronounChip(label: String, selected: Boolean, onClick: () -> Unit) = FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(label) },
    shape = CircleShape,
    colors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.onSurface,
        selectedLabelColor = MaterialTheme.colorScheme.surface,
    ),
)

/** Asks the phone for permission as soon as it's switched on. */
@Composable
private fun NotifyRow(notify: Boolean, onNotify: (Boolean) -> Unit) {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        onNotify(granted)
    }
    fun change(on: Boolean) {
        refused = false
        val missing = on && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (missing) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else onNotify(on)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(role = Role.Switch) { change(!notify) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(LucideR.drawable.lucide_ic_bell), null, Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.onboarding_notify), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                stringResource(if (refused) R.string.onboarding_notify_refused else R.string.onboarding_notify_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = notify, onCheckedChange = null)
    }
}

@Composable
private fun FeedStep(busy: Boolean, error: AuthError?, onSubmit: (personalize: Boolean) -> Unit) {
    var picked by rememberSaveable { mutableStateOf<Boolean?>(null) }
    Heading(R.string.feed_choice_title, R.string.feed_choice_body)
    FeedDataLists()
    FeedChoices(picked, enabled = !busy) { picked = it }
    LegalText(R.string.onboarding_legal)
    ErrorText(error)
    Button(onClick = { picked?.let(onSubmit) }, enabled = picked != null && !busy, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.onboarding_finish))
    }
}

@Composable
private fun Next(enabled: Boolean, onClick: () -> Unit) = Button(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp),
) { Text(stringResource(R.string.continue_label)) }

/** The two kinds of feed, as cards to pick from. */
@Composable
internal fun FeedChoices(picked: Boolean?, enabled: Boolean, onPick: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FeedChoice(LucideR.drawable.lucide_ic_sliders_horizontal, R.string.feed_choice_tuned, R.string.feed_choice_tuned_body, picked == true, enabled) { onPick(true) }
        FeedChoice(LucideR.drawable.lucide_ic_clock, R.string.feed_choice_simple, R.string.feed_choice_simple_body, picked == false, enabled) { onPick(false) }
    }
}

@Composable
private fun FeedChoice(icon: Int, title: Int, body: Int, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        if (selected) Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.size(20.dp), tint = colors.primary)
    }
}

/** What a tuned feed uses, and what's never done with it. */
@Composable
internal fun FeedDataLists() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FeedDataList(
            R.string.feed_data_used,
            LucideR.drawable.lucide_ic_eye,
            LucideR.drawable.lucide_ic_check,
            listOf(R.string.feed_data_used_seen, R.string.feed_data_used_actions, R.string.feed_data_used_device),
        )
        FeedDataList(
            R.string.feed_data_never,
            LucideR.drawable.lucide_ic_shield_check,
            LucideR.drawable.lucide_ic_x,
            listOf(R.string.feed_data_never_track, R.string.feed_data_never_sell, R.string.feed_data_never_keep),
        )
    }
}

@Composable
private fun FeedDataList(title: Int, icon: Int, mark: Int, items: List<Int>) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(icon), null, Modifier.size(18.dp))
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Start)
        }
        items.forEach {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(mark), null, Modifier.size(14.dp))
                Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
