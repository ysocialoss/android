package cc.ysocial.android.post.menu

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.interactionErrorMessage
import cc.ysocial.shared.contract.LegalCategory
import cc.ysocial.shared.contract.ReportInput
import cc.ysocial.shared.contract.ReportReason
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.launch
import androidx.compose.ui.res.pluralStringResource

/** The web's report dialog as a sheet: the reason, details, and for illegal content the law it breaks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportSheet(controller: PostMenuController, report: Report) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val illegal = report.reason == ReportReason.Illegal
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val scroll = rememberScrollState()
    // These reasons need more than a tap: show the fields that are still to fill in below.
    LaunchedEffect(report.reason) {
        if (illegal || report.reason == ReportReason.Other) scroll.animateScrollTo(scroll.maxValue)
    }
    ModalBottomSheet(onDismissRequest = controller::closeReport, sheetState = sheetState) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(reportTitle(report.subject), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.report_intro), style = MaterialTheme.typography.bodyMedium, color = muted)
            }
            Column(Modifier.selectableGroup()) {
                ReportReason.entries.forEach { reason ->
                    ReasonRow(reason, selected = report.reason == reason, enabled = !report.sending) { report.reason = reason }
                }
            }
            (report.subject as? ReportSubject.Message)?.let { subject ->
                Column {
                    Text(stringResource(R.string.report_message_note), style = MaterialTheme.typography.bodySmall, color = muted)
                    if (subject.before.isNotEmpty()) {
                        CheckRow(
                            pluralStringResource(R.plurals.report_message_context, subject.before.size, subject.before.size),
                            report.withContext,
                            enabled = !report.sending,
                        ) { report.withContext = it }
                    }
                }
            }
            if (illegal) {
                LegalGroundField(report.legalGround, enabled = !report.sending) { report.legalGround = it }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldLabel(
                    stringResource(if (illegal) R.string.report_why_illegal else R.string.report_details),
                    optional = !illegal && report.reason != ReportReason.Other,
                )
                OutlinedTextField(
                    value = report.details,
                    onValueChange = { report.details = it.take(ReportInput.DETAILS_MAX) },
                    enabled = !report.sending,
                    placeholder = {
                        Text(
                            if (illegal) stringResource(R.string.report_illegal_placeholder, ReportInput.ILLEGAL_DETAILS_MIN)
                            else stringResource(R.string.report_details_placeholder),
                        )
                    },
                    minLines = 3,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (illegal) {
                CheckRow(stringResource(R.string.report_good_faith), report.goodFaith, enabled = !report.sending) { report.goodFaith = it }
            }
        }
        // Always in reach, below the part that scrolls.
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            report.error?.let {
                Text(interactionErrorMessage(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (controller.report === report) controller.closeReport()
                        }
                    },
                    enabled = !report.sending,
                    shape = ButtonShape,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.cancel)) }
                DestructiveButton(
                    stringResource(if (report.sending) R.string.report_sending else R.string.report_send),
                    onClick = controller::sendReport,
                    enabled = report.canSend,
                    icon = LucideR.drawable.lucide_ic_flag,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun reportTitle(subject: ReportSubject): String = when (subject) {
    is ReportSubject.OfPost -> reportTitle(subject.post)
    is ReportSubject.Person -> stringResource(R.string.report_handle, subject.handle)
    is ReportSubject.Message -> stringResource(R.string.report_message)
}

@Composable
private fun ReasonRow(reason: ReportReason, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val (label, hint) = reason.text
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected, onClick = null)
        Column {
            Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FieldLabel(text: String, optional: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        if (optional) {
            Text(
                stringResource(R.string.report_optional),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Which law it breaks; "Not sure" (null) is fine. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LegalGroundField(value: LegalCategory?, enabled: Boolean, onChange: (LegalCategory?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(stringResource(R.string.report_legal_ground), optional = true)
        ExposedDropdownMenuBox(expanded = open, onExpandedChange = { if (enabled) open = it }) {
            OutlinedTextField(
                value = stringResource(value.label),
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
            )
            ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                (listOf(null) + LegalCategory.entries).forEach { category ->
                    DropdownMenuItem(
                        text = { Text(stringResource(category.label), style = MaterialTheme.typography.bodyMedium) },
                        onClick = {
                            onChange(category)
                            open = false
                        },
                    )
                }
            }
        }
    }
}

/** A reason's name and what it covers. */
internal val ReportReason.text: Pair<Int, Int>
    get() = when (this) {
        ReportReason.Spam -> R.string.report_spam to R.string.report_spam_hint
        ReportReason.Harassment -> R.string.report_harassment to R.string.report_harassment_hint
        ReportReason.Hate -> R.string.report_hate to R.string.report_hate_hint
        ReportReason.Violence -> R.string.report_violence to R.string.report_violence_hint
        ReportReason.Sexual -> R.string.report_sexual to R.string.report_sexual_hint
        ReportReason.SelfHarm -> R.string.report_self_harm to R.string.report_self_harm_hint
        ReportReason.Misinformation -> R.string.report_misinformation to R.string.report_misinformation_hint
        ReportReason.Impersonation -> R.string.report_impersonation to R.string.report_impersonation_hint
        ReportReason.AiGenerated -> R.string.report_ai_generated to R.string.report_ai_generated_hint
        ReportReason.Illegal -> R.string.report_illegal to R.string.report_illegal_hint
        ReportReason.Other -> R.string.report_other to R.string.report_other_hint
    }

@get:StringRes
internal val LegalCategory?.label: Int
    get() = when (this) {
        null -> R.string.legal_not_sure
        LegalCategory.ChildSexualAbuse -> R.string.legal_child_sexual_abuse
        LegalCategory.Terrorism -> R.string.legal_terrorism
        LegalCategory.Threats -> R.string.legal_threats
        LegalCategory.Incitement -> R.string.legal_incitement
        LegalCategory.InsultDefamation -> R.string.legal_insult_defamation
        LegalCategory.UnconstitutionalSymbols -> R.string.legal_unconstitutional_symbols
        LegalCategory.PrivacyViolation -> R.string.legal_privacy_violation
        LegalCategory.IntellectualProperty -> R.string.legal_intellectual_property
        LegalCategory.Fraud -> R.string.legal_fraud
        LegalCategory.YouthProtection -> R.string.legal_youth_protection
        LegalCategory.Other -> R.string.legal_other
    }
