package cc.ysocial.android.ui.components

import android.content.Context
import android.graphics.Paint
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import androidx.compose.foundation.background

private class EmojiEntry(val emoji: String, val names: List<String>, val keywords: List<String>) {
    val label: String get() = names.first().replace('_', ' ')
}

private class EmojiGroup(val category: EmojiCategory, val entries: List<EmojiEntry>)

private enum class EmojiCategory(val id: Int, val emoji: String, @StringRes val label: Int) {
    Smileys(0, "😀", R.string.emoji_smileys),
    People(1, "👋", R.string.emoji_people),
    Animals(3, "🐻", R.string.emoji_animals),
    Food(4, "🍎", R.string.emoji_food),
    Travel(5, "🚗", R.string.emoji_travel),
    Activities(6, "⚽", R.string.emoji_activities),
    Objects(7, "💡", R.string.emoji_objects),
    Symbols(8, "💟", R.string.emoji_symbols),
    Flags(9, "🏁", R.string.emoji_flags),
}

private var loaded: List<EmojiGroup>? = null

/** Every emoji this phone's font can draw. */
private suspend fun emoji(context: Context): List<EmojiGroup> = loaded ?: withContext(Dispatchers.IO) {
    val paint = Paint()
    val groups = JSONArray(context.assets.open("emoji.json").bufferedReader().use { it.readText() })
    fun JSONArray.strings() = List(length()) { getString(it) }
    List(groups.length()) { groups.getJSONArray(it) }.mapNotNull { group ->
        val category = EmojiCategory.entries.find { it.id == group.getInt(0) } ?: return@mapNotNull null
        val rows = group.getJSONArray(1)
        EmojiGroup(
            category,
            List(rows.length()) { rows.getJSONArray(it) }
                .map { EmojiEntry(it.getString(0), it.getJSONArray(1).strings(), it.getJSONArray(2).strings()) }
                .filter { paint.hasGlyph(it.emoji) },
        )
    }
}.also { loaded = it }

/** Emoji whose name starts with [term] first, then those with it anywhere in their names or keywords. */
private fun List<EmojiGroup>.search(term: String): List<EmojiEntry> = flatMap { it.entries }.mapNotNull { entry ->
    val rank = when {
        entry.names.any { it == term } -> 0
        entry.names.any { it.startsWith(term) } -> 1
        entry.keywords.any { it.startsWith(term) } -> 2
        entry.names.any { term in it } -> 3
        else -> return@mapNotNull null
    }
    rank to entry
}.sortedBy { it.first }.take(120).map { it.second }

/** All emoji, by category or by name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiPickerSheet(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val groups by produceState(loaded) { value = emoji(context) }
    var query by rememberSaveable { mutableStateOf("") }
    val term = query.trim().trim(':').lowercase().replace(' ', '_')
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(0.75f).padding(horizontal = 12.dp).imePadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(40) },
                placeholder = { Text(stringResource(R.string.emoji_search)) },
                leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_search), null, Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
            val all = groups
            if (all == null) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                }
                return@Column
            }
            val found = remember(all, term) { if (term.isEmpty()) null else all.search(term) }
            if (found == null) {
                val starts = remember(all) { all.runningFold(0) { at, group -> at + group.entries.size + 1 } }
                val current by remember(starts) { derivedStateOf { starts.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceIn(all.indices) } }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    all.forEachIndexed { index, group ->
                        val label = stringResource(group.category.label)
                        EmojiCell(
                            group.category.emoji,
                            label,
                            size = 18,
                            selected = index == current,
                            modifier = Modifier.weight(1f),
                        ) { scope.launch { grid.scrollToItem(starts[index]) } }
                    }
                }
            }
            if (found?.isEmpty() == true) {
                Text(
                    stringResource(R.string.emoji_none),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
            LazyVerticalGrid(
                GridCells.Adaptive(44.dp),
                state = if (found == null) grid else rememberLazyGridState(),
                contentPadding = PaddingValues(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                if (found != null) {
                    items(found, key = { it.emoji }) { EmojiCell(it.emoji, it.label) { onPick(it.emoji) } }
                } else {
                    all.forEach { group ->
                        item(key = group.category, span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                stringResource(group.category.label),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp),
                            )
                        }
                        items(group.entries, key = { it.emoji }) { EmojiCell(it.emoji, it.label) { onPick(it.emoji) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmojiCell(emoji: String, label: String, modifier: Modifier = Modifier, size: Int = 26, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (selected) Modifier.background(MaterialTheme.colorScheme.surfaceVariant) else Modifier,
            )
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                this.selected = selected
                onClick {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) { Text(emoji, fontSize = size.sp) }
}
