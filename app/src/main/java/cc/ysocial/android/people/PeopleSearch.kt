package cc.ysocial.android.people

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.composer.composerMessage
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.api.FoundUser
import cc.ysocial.shared.api.SuggestionsApi
import cc.ysocial.shared.contract.User
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import cc.ysocial.android.ui.components.PaintedName

/** What searching for people by name has come to. */
sealed interface PeopleResult {
    /** Nothing typed yet. */
    data object Idle : PeopleResult
    data object Loading : PeopleResult
    data class Found(val term: String, val people: List<FoundUser>) : PeopleResult
    data class Failed(val error: Exception) : PeopleResult
}

/**
 * People whose name or handle matches [query], a moment after typing stops. Leaves out [selfId] and
 * keeps showing the last results while the next ones load.
 */
@Composable
fun rememberPeople(api: SuggestionsApi, query: String, selfId: String?, limit: Int): PeopleResult {
    val term = query.trim().removePrefix("@")
    var result by remember { mutableStateOf<PeopleResult>(PeopleResult.Idle) }
    LaunchedEffect(term, selfId) {
        if (term.isEmpty()) {
            result = PeopleResult.Idle
            return@LaunchedEffect
        }
        if (result !is PeopleResult.Found) result = PeopleResult.Loading
        delay(180)
        result = try {
            PeopleResult.Found(term, api.people(term).filter { it.id != selfId }.take(limit))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            PeopleResult.Failed(failure)
        }
    }
    // Right after clearing the field, before the effect runs.
    return if (term.isEmpty()) PeopleResult.Idle else result
}

/** Someone found: their picture, name, handle and what they say about themselves. */
@Composable
fun PersonRow(
    person: FoundUser,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showBio: Boolean = true,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        UserAvatar(person.avatarUrl, Modifier.size(40.dp))
        Column(Modifier.weight(1f)) {
            PaintedName(
                person.displayName.ifBlank { person.handle },
                person.paint?.definition,
                star = person.eveStar,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            val bio = person.bio?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
            Text(
                "@" + person.handle + if (showBio && bio.isNotEmpty()) " · $bio" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

/** Picks someone by name or handle. [onPick] gets them once the sheet has slid away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeoplePickerSheet(title: String, api: SuggestionsApi, selfId: String?, onPick: (User) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var query by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf(false) }
    val result = rememberPeople(api, query, selfId, limit = 20)

    fun pick(person: FoundUser) {
        if (picked) return
        picked = true
        scope.launch { sheetState.hide() }.invokeOnCompletion { onPick(person.toUser()) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).padding(horizontal = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.people_search_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(40) },
                placeholder = { Text(stringResource(R.string.people_search_placeholder)) },
                leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_search), null, Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
            when (result) {
                PeopleResult.Idle -> Note(stringResource(R.string.people_search_start))
                PeopleResult.Loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                }
                is PeopleResult.Failed -> Note(stringResource(composerMessage(result.error).text), error = true)
                is PeopleResult.Found -> if (result.people.isEmpty()) {
                    Note(stringResource(R.string.people_search_empty, result.term))
                } else {
                    LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                        items(result.people, key = { it.id }) { PersonRow(it, onClick = { pick(it) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
    )
}
