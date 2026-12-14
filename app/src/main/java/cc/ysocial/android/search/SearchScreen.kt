package cc.ysocial.android.search

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import cc.ysocial.android.post.LocalOpenPost
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.LocalOpenTopic
import cc.ysocial.android.profile.ProfileTabs
import cc.ysocial.android.profile.TabSlide
import cc.ysocial.android.R
import cc.ysocial.shared.api.SearchApi
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width

/** The web's search tabs, in the same order. */
enum class SearchTab(@StringRes val label: Int) {
    All(R.string.search_tab_all),
    Posts(R.string.search_tab_posts),
    People(R.string.search_tab_people),
    Topics(R.string.search_tab_topics),
}

/** Search, sliding in over the app. What's found opens on top of it. */
@Composable
fun SearchOverlay(visible: Boolean, api: SearchApi, recent: RecentSearches, onClose: () -> Unit) {
    AnimatedVisibility(visible = visible, enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
        SearchScreen(api = api, recent = recent, onBack = onClose)
    }
}

/**
 * People, posts and topics for what's typed, a moment after typing stops. The filters narrow posts,
 * and find them without any text too. Before that: recent searches. Without [onBack] it's a tab of its own.
 */
@Composable
internal fun SearchScreen(api: SearchApi, recent: RecentSearches, onBack: (() -> Unit)?) {
    if (onBack != null) BackHandler(onBack = onBack)
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var query by rememberSaveable { mutableStateOf("") }
    var chosenTab by rememberSaveable { mutableStateOf(SearchTab.All) }
    var filters by rememberSaveable(stateSaver = SearchFilters.Saver) { mutableStateOf(SearchFilters()) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (onBack != null && field.text.isEmpty()) focus.requestFocus() }
    LaunchedEffect(field.text) {
        if (field.text.trim() == query) return@LaunchedEffect
        delay(DEBOUNCE_MS)
        query = field.text.trim()
    }
    val textSearchable = SearchApi.isSearchable(query)
    val searching = textSearchable || filters.narrowsPosts
    val tab = if (textSearchable) chosenTab else SearchTab.All
    val showsPosts = tab == SearchTab.All || tab == SearchTab.Posts

    fun searchFor(text: String) {
        field = TextFieldValue(text, TextRange(text.length))
        query = text.trim()
        recent.remember(text)
        focusManager.clearFocus()
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.back))
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                SearchField(
                    value = field,
                    onValueChange = { if (it.text.length <= SearchApi.MAX_LENGTH) field = it },
                    onSearch = { searchFor(field.text) },
                    onClear = {
                        field = TextFieldValue()
                        query = ""
                        chosenTab = SearchTab.All
                        focus.requestFocus()
                    },
                    filterCount = filters.count,
                    onFilters = if (showsPosts) ({ filtersOpen = true }) else null,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
            }
            if (showsPosts) SearchFilterChips(filters) { filters = it }
            if (textSearchable) {
                ProfileTabs(
                    labels = SearchTab.entries.map { stringResource(it.label) },
                    selected = tab.ordinal,
                    position = animateFloatAsState(tab.ordinal.toFloat(), TabSlide, label = "tab").let { state -> { state.value } },
                    onSelect = { chosenTab = SearchTab.entries[it] },
                )
            }
            // What was found is worth remembering once something of it is opened.
            val openPost = LocalOpenPost.current
            val openProfile = LocalOpenProfile.current
            val openTopic = LocalOpenTopic.current
            CompositionLocalProvider(
                LocalOpenPost provides openPost?.let { open -> { recent.remember(query); open(it) } },
                LocalOpenProfile provides openProfile?.let { open -> { recent.remember(query); open(it) } },
                LocalOpenTopic provides openTopic?.let { open -> { recent.remember(query); open(it) } },
            ) {
                when {
                    !searching -> SearchStart(typed = query.isNotEmpty(), recent = recent, onPick = ::searchFor)
                    showsPosts -> key(tab, query, filters) {
                        PostResults(
                            api = api,
                            query = query.takeIf { textSearchable },
                            filters = filters,
                            withPreview = tab == SearchTab.All && textSearchable,
                            topicsFirst = query.startsWith("#"),
                            onSeeAllPeople = { chosenTab = SearchTab.People },
                            onSeeAllTopics = { chosenTab = SearchTab.Topics },
                        )
                    }
                    tab == SearchTab.People -> key(query) { PeopleResults(api, query) }
                    else -> key(query) { TopicResults(api, query) }
                }
            }
        }
    }
    if (filtersOpen) SearchFilterSheet(filters = filters, onChange = { filters = it }, onDismiss = { filtersOpen = false })
}

private const val DEBOUNCE_MS = 250L

@Composable
private fun SearchField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    filterCount: Int,
    onFilters: (() -> Unit)?,
    modifier: Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.search_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(painterResource(LucideR.drawable.lucide_ic_search), null, Modifier.size(18.dp)) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (value.text.isNotEmpty()) {
                    IconButton(onClick = onClear, modifier = Modifier.size(40.dp)) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.search_clear), Modifier.size(18.dp))
                    }
                }
                if (onFilters != null) {
                    IconButton(onClick = onFilters, modifier = Modifier.size(44.dp)) {
                        BadgedBox(badge = { if (filterCount > 0) Badge { Text("$filterCount") } }) {
                            Icon(
                                painterResource(LucideR.drawable.lucide_ic_sliders_horizontal),
                                stringResource(R.string.search_filters),
                                Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Search,
        ),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = modifier,
    )
}

/** What can be searched for, and the last searches. */
@Composable
private fun SearchStart(typed: Boolean, recent: RecentSearches, onPick: (String) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp)) {
        Text(
            stringResource(if (typed) R.string.search_keep_typing else R.string.search_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        if (recent.searches.isEmpty()) return@Column
        Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.search_recent),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = recent::clear) { Text(stringResource(R.string.search_clear_all)) }
        }
        recent.searches.forEach { query ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { onPick(query) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(LucideR.drawable.lucide_ic_clock), null, Modifier.padding(start = 4.dp, end = 12.dp).size(18.dp), tint = muted)
                Text(query, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { recent.forget(query) }) {
                    Icon(
                        painterResource(LucideR.drawable.lucide_ic_x),
                        stringResource(R.string.search_forget, query),
                        Modifier.size(16.dp),
                        tint = muted,
                    )
                }
            }
        }
    }
}
