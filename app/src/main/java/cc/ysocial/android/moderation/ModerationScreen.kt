package cc.ysocial.android.moderation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import cc.ysocial.android.auth.formatMoment
import cc.ysocial.android.auth.LegalText
import cc.ysocial.android.post.menu.label
import cc.ysocial.android.post.menu.text
import cc.ysocial.android.R
import cc.ysocial.android.settings.SettingsError
import cc.ysocial.android.settings.SettingsLoading
import cc.ysocial.android.settings.SettingsPage
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.ModerationApi
import cc.ysocial.shared.contract.ModerationDecision
import cc.ysocial.shared.contract.ModerationNotices
import cc.ysocial.shared.contract.ReportUpdate
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import java.text.DateFormat
import java.util.Date
import kotlin.time.Instant
import kotlinx.coroutines.launch

/** What the moderators decided about the viewer, with a way to appeal, and what became of their reports. */
@Composable
fun ModerationOverlay(visible: Boolean, api: ModerationApi, onSeen: () -> Unit, onClose: () -> Unit) {
    AnimatedVisibility(visible = visible, enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
        BackHandler(onBack = onClose)
        SettingsPage(title = stringResource(R.string.moderation_notices), onBack = onClose) { Notices(api, onSeen) }
    }
}

@Composable
private fun Notices(api: ModerationApi, onSeen: () -> Unit) {
    var notices by remember { mutableStateOf<ModerationNotices?>(null) }
    var error by remember { mutableStateOf<ApiError?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = null
        try {
            val loaded = api.notices()
            notices = loaded
            if (loaded.unseen > 0) api.markSeen()
            onSeen()
        } catch (failure: ApiError) {
            error = failure
        }
    }
    val loaded = notices
    if (loaded == null) {
        error?.let { SettingsError(errorMessage(it)) { attempt++ } } ?: SettingsLoading()
        return
    }
    LazyColumn(
        Modifier.fillMaxHeight().imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { LegalText(R.string.moderation_intro, Modifier.padding(bottom = 4.dp), MaterialTheme.typography.bodyMedium) }
        if (loaded.decisions.isEmpty() && loaded.reportUpdates.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painterResource(LucideR.drawable.lucide_ic_shield_check),
                        null,
                        Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(stringResource(R.string.moderation_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(loaded.decisions, key = { it.id }) { decision -> Decision(decision, api) { attempt++ } }
        if (loaded.reportUpdates.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.moderation_reports),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(loaded.reportUpdates, key = { it.id }) { Report(it) }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) = Column(
    Modifier
        .fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) { content() }

@Composable
private fun Decision(decision: ModerationDecision, api: ModerationApi, onAppealed: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card {
        Column {
            Text(stringResource(actionText(decision.action)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val date = formatMoment(decision.createdAt)
            Text(
                if (decision.reversedAt != null) stringResource(R.string.moderation_reversed, date) else date,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        if (decision.excerpt.isNotBlank()) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(2.dp).fillMaxHeight().background(colors.outlineVariant))
                Text(
                    decision.excerpt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
        Fact(R.string.moderation_why, groundText(decision))
        Fact(R.string.moderation_facts, decision.facts)
        Fact(
            R.string.moderation_how,
            stringResource(
                when {
                    decision.automatedDetection && decision.automatedDecision -> R.string.moderation_how_automatic
                    decision.automatedDetection -> R.string.moderation_how_detected
                    decision.fromReport && decision.automatedDecision -> R.string.moderation_how_report_automatic
                    decision.fromReport -> R.string.moderation_how_report
                    decision.automatedDecision -> R.string.moderation_how_team_automatic
                    else -> R.string.moderation_how_team
                },
            ),
        )
        val appeal = decision.appeal
        if (appeal != null) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHighest).padding(12.dp)) {
                Text(
                    stringResource(
                        when (appeal.status) {
                            "open" -> R.string.appeal_open
                            "reversed" -> R.string.appeal_accepted
                            else -> R.string.appeal_rejected
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                appeal.staffNote?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
            }
        } else if (decision.appealable) {
            Appeal(decision, api, onAppealed)
        }
        Text(stringResource(R.string.moderation_rights), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun Appeal(decision: ModerationDecision, api: ModerationApi, onAppealed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var writing by rememberSaveable(decision.id) { mutableStateOf(false) }
    var text by rememberSaveable(decision.id) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    if (!writing) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { writing = true }) { Text(stringResource(R.string.appeal)) }
            Text(
                stringResource(R.string.appeal_until, formatDay(decision.appealDeadline)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it.take(ModerationDecision.APPEAL_LENGTH.last) },
        label = { Text(stringResource(R.string.appeal_question)) },
        enabled = !busy,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
    )
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        api.appeal(decision.id, text)
                        onAppealed()
                    } catch (failure: ApiError) {
                        error = errorMessage(context, failure)
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy && text.trim().length in ModerationDecision.APPEAL_LENGTH,
        ) { Text(stringResource(R.string.appeal_send)) }
        TextButton(onClick = { writing = false }, enabled = !busy) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
private fun Report(update: ReportUpdate) = Card {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val target = when (update.targetType) {
            "user" -> stringResource(R.string.moderation_report_profile, update.targetHandle)
            "message" -> stringResource(R.string.moderation_report_message)
            else -> stringResource(R.string.moderation_report_post, update.targetHandle)
        }
        val reason = update.reportReason?.let { stringResource(it.text.first) } ?: update.reason
        Text("$target · $reason", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text(
            stringResource(
                when {
                    update.status == "dismissed" -> R.string.moderation_report_dismissed
                    update.actionTaken -> R.string.moderation_report_acted
                    else -> R.string.moderation_report_reviewed
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Fact(label: Int, value: String) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun actionText(action: String): Int = when (action) {
    "remove_post" -> R.string.moderation_remove_post
    "hide_post" -> R.string.moderation_hide_post
    "remove_media" -> R.string.moderation_remove_media
    "edit_post" -> R.string.moderation_edit_post
    "clear_profile" -> R.string.moderation_clear_profile
    "edit_profile" -> R.string.moderation_edit_profile
    "ban" -> R.string.moderation_ban
    "remove_account" -> R.string.moderation_remove_account
    "remove_message" -> R.string.moderation_remove_message
    else -> R.string.moderation_other
}

@Composable
private fun groundText(decision: ModerationDecision): String {
    if (decision.groundType != "terms") {
        return stringResource(R.string.moderation_illegal, decision.legalCategory?.let { stringResource(it.label) } ?: decision.groundRef)
    }
    val clause = when (decision.groundRef) {
        "3.1" -> R.string.clause_age
        "5.1" -> R.string.clause_illegal
        "5.2" -> R.string.clause_harassment
        "5.3" -> R.string.clause_hate
        "5.4" -> R.string.clause_violence
        "5.5" -> R.string.clause_sexual
        "5.6" -> R.string.clause_self_harm
        "5.7" -> R.string.clause_spam
        "5.8" -> R.string.clause_misleading
        "5.9" -> R.string.clause_impersonation
        "5.10" -> R.string.clause_privacy
        "5.11" -> R.string.clause_property
        "5.12" -> R.string.clause_ai
        "6.2" -> R.string.clause_evasion
        else -> null
    }
    return if (clause == null) {
        stringResource(R.string.moderation_terms, decision.groundRef)
    } else {
        stringResource(R.string.moderation_terms_clause, decision.groundRef, stringResource(clause))
    }
}

private fun formatDay(iso: String): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(Instant.parse(iso).toEpochMilliseconds()))
