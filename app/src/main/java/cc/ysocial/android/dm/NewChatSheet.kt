package cc.ysocial.android.dm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.people.PeopleResult
import cc.ysocial.android.people.PersonRow
import cc.ysocial.android.people.rememberPeople
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.SuggestionsApi
import cc.ysocial.shared.contract.User
import com.composables.icons.lucide.R as LucideR

/** The viewer included, a group has ten people at most. */
internal const val GROUP_OTHERS_MAX = 9

/**
 * Finds people by name or handle to write to: one person opens their chat, several start a group.
 * With [adding] they're added to a group instead, up to [limit], leaving out [excluded].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun NewChatSheet(
    api: SuggestionsApi,
    selfId: String,
    busy: Boolean,
    error: String?,
    onStart: (handles: List<String>, name: String?) -> Unit,
    onDismiss: () -> Unit,
    adding: Boolean = false,
    limit: Int = GROUP_OTHERS_MAX,
    excluded: Set<String> = emptySet(),
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focus = remember { FocusRequester() }
    var query by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val chosen = remember { mutableStateListOf<User>() }
    val result = rememberPeople(api, query, selfId, limit = 20)
    val group = !adding && chosen.size > 1
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(horizontal = 16.dp).imePadding().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(if (adding) R.string.dm_add_people else R.string.new_message),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (chosen.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chosen.toList().forEach { person ->
                        InputChip(
                            selected = true,
                            onClick = { chosen.removeAll { it.id == person.id } },
                            label = { Text("@${person.handle}") },
                            trailingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.dm_remove_person), Modifier.size(14.dp)) },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(40) },
                placeholder = { Text(stringResource(R.string.people_search_placeholder)) },
                leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_search), null, Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
            if (group) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(64) },
                    label = { Text(stringResource(R.string.dm_group_name_optional)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (result) {
                    PeopleResult.Idle -> Hint(stringResource(if (adding) R.string.dm_add_hint else R.string.dm_new_hint))
                    PeopleResult.Loading -> CircularProgressIndicator(Modifier.align(Alignment.TopCenter).padding(top = 32.dp).size(24.dp), strokeWidth = 2.dp)
                    is PeopleResult.Failed -> Hint(errorMessage(result.error), failed = true)
                    is PeopleResult.Found -> {
                        val people = result.people.filter { it.id !in excluded }
                        if (people.isEmpty()) {
                            Hint(stringResource(R.string.people_search_empty, result.term))
                        } else {
                            LazyColumn {
                                items(people, key = { it.id }) { person ->
                                    val picked = chosen.any { it.id == person.id }
                                    PersonRow(
                                        person,
                                        enabled = picked || chosen.size < limit,
                                        onClick = {
                                            if (picked) chosen.removeAll { it.id == person.id } else chosen += person.toUser()
                                            if (!picked) query = ""
                                        },
                                        trailing = {
                                            if (picked) Icon(painterResource(LucideR.drawable.lucide_ic_check), stringResource(R.string.dm_person_chosen), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (chosen.size >= limit) Text(stringResource(R.string.dm_group_full), style = MaterialTheme.typography.bodySmall, color = muted)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = { onStart(chosen.map { it.handle }, name.trim().ifEmpty { null }) },
                enabled = chosen.isNotEmpty() && !busy,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Text(
                    stringResource(
                        when {
                            adding -> R.string.dm_add
                            group -> R.string.dm_start_group
                            else -> R.string.start_chat
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun Hint(text: String, failed: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
    )
}
