package cc.ysocial.android.search

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.shared.api.AccountApi
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.delay

/** The web's filter popover as a sheet. Changes apply at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchFilterSheet(filters: SearchFilters, onChange: (SearchFilters) -> Unit, onDismiss: () -> Unit) {
    val latest by rememberUpdatedState(filters)
    val change by rememberUpdatedState(onChange)
    var user by remember { mutableStateOf(filters.user) }
    var picking by remember { mutableStateOf<PickedDay?>(null) }
    val typed = SearchFilters.normalizeUser(user)
    val invalid = typed.isNotEmpty() && !AccountApi.isHandle(typed)
    LaunchedEffect(typed) {
        if (typed == latest.user || (typed.isNotEmpty() && !AccountApi.isHandle(typed))) return@LaunchedEffect
        delay(if (typed.isEmpty()) 0 else 500)
        change(latest.copy(user = typed))
    }
    val close = {
        // Closed before the pause after typing was over.
        if (!invalid && typed != filters.user) onChange(filters.copy(user = typed))
        onDismiss()
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.search_filters), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DayField(stringResource(R.string.search_from), filters.from, { picking = PickedDay.From }, { onChange(filters.copy(from = null)) }, Modifier.weight(1f))
                DayField(stringResource(R.string.search_to), filters.to, { picking = PickedDay.To }, { onChange(filters.copy(to = null)) }, Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.search_from_user), style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it.take(40) },
                    placeholder = { Text(stringResource(R.string.search_user_placeholder)) },
                    isError = invalid,
                    supportingText = if (invalid) {
                        { Text(stringResource(R.string.search_user_invalid)) }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.search_sort), style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(false to R.string.search_newest, true to R.string.search_oldest).forEachIndexed { index, (oldest, label) ->
                        SegmentedButton(
                            selected = filters.oldestFirst == oldest,
                            onClick = { onChange(filters.copy(oldestFirst = oldest)) },
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                        ) { Text(stringResource(label)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    onClick = {
                        user = ""
                        onChange(SearchFilters())
                    },
                    enabled = filters.count > 0 || user.isNotEmpty(),
                ) { Text(stringResource(R.string.search_reset)) }
                Button(onClick = close, enabled = !invalid) { Text(stringResource(R.string.search_done)) }
            }
        }
    }
    picking?.let { which ->
        val state = rememberDatePickerState(
            initialSelectedDateMillis = if (which == PickedDay.From) filters.from else filters.to,
            selectableDates = object : SelectableDates {
                // Not before the start, not after the end.
                override fun isSelectableDate(utcTimeMillis: Long) =
                    if (which == PickedDay.From) filters.to == null || utcTimeMillis <= filters.to
                    else filters.from == null || utcTimeMillis >= filters.from
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val day = state.selectedDateMillis
                        onChange(if (which == PickedDay.From) filters.copy(from = day) else filters.copy(to = day))
                        picking = null
                    },
                    enabled = state.selectedDateMillis != null,
                ) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
}

private enum class PickedDay { From, To }

@Composable
private fun DayField(label: String, day: Long?, onPick: () -> Unit, onClear: () -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onPick)
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                day?.let(SearchFilters::formatDay) ?: stringResource(R.string.search_any_day),
                style = MaterialTheme.typography.bodyMedium,
                color = if (day == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (day != null) {
                IconButton(onClick = onClear) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.search_clear_day, label), Modifier.size(16.dp))
                }
            }
        }
    }
}

/** The active filters, each with a button to take it off. */
@Composable
internal fun SearchFilterChips(filters: SearchFilters, onChange: (SearchFilters) -> Unit) {
    if (filters.count == 0) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        filters.from?.let { Chip(stringResource(R.string.search_chip_from, SearchFilters.formatDay(it))) { onChange(filters.copy(from = null)) } }
        filters.to?.let { Chip(stringResource(R.string.search_chip_to, SearchFilters.formatDay(it))) { onChange(filters.copy(to = null)) } }
        if (filters.user.isNotEmpty()) Chip("@${filters.user}") { onChange(filters.copy(user = "")) }
        if (filters.oldestFirst) Chip(stringResource(R.string.search_oldest)) { onChange(filters.copy(oldestFirst = false)) }
    }
}

@Composable
private fun Chip(label: String, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        trailingIcon = {
            Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.search_remove_filter, label), Modifier.size(14.dp))
        },
    )
}
