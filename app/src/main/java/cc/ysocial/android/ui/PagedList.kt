package cc.ysocial.android.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.flow.filter

/** One page of a list, and the cursor of the page after it. */
class ListPage<T>(val items: List<T>, val nextCursor: String?)

/**
 * A list loaded page by page. [load] gets null for the first page. Items already in the list are
 * left out by [key], as pages can overlap when something new was added meanwhile.
 */
class PagedList<T>(private val key: (T) -> Any, private val load: suspend (cursor: String?) -> ListPage<T>) {
    var items by mutableStateOf<List<T>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<ApiError?>(null)
        private set
    private var cursor by mutableStateOf<String?>(null)
    private var started by mutableStateOf(false)

    /** Whether everything there is has been loaded. */
    val complete: Boolean get() = started && cursor == null && !loading && error == null

    /** Loads the next page, or the first. Does nothing while one is loading or when there are no more. */
    suspend fun loadMore() {
        if (loading || (started && cursor == null)) return
        loading = true
        error = null
        try {
            val page = load(cursor)
            items = (items + page.items).distinctBy(key)
            cursor = page.nextCursor
            started = true
        } catch (failure: ApiError) {
            error = failure
        } finally {
            loading = false
        }
    }
}

/** Loads [paged]'s first page, and more whenever [list] is near its end. A failed page waits for a retry. */
@Composable
fun LoadWhileScrolling(paged: PagedList<*>, list: LazyListState) {
    LaunchedEffect(paged, list) {
        snapshotFlow {
            val info = list.layoutInfo
            val nearEnd = (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 5
            nearEnd && !paged.loading && paged.error == null && !paged.complete
        }.filter { it }.collect { paged.loadMore() }
    }
}
