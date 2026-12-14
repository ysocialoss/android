package cc.ysocial.android.search

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import cc.ysocial.shared.api.SearchApi
import org.json.JSONArray

/** The last few searches on this phone, newest first. Like the web, at most [MAX]. */
class RecentSearches(private val preferences: SharedPreferences?) {

    var searches by mutableStateOf(read())
        private set

    /** Puts [query] on top, unless it's too short to have found anything. */
    fun remember(query: String) {
        val text = query.trim().replace(Regex("\\s+"), " ")
        if (!SearchApi.isSearchable(text)) return
        write((listOf(text) + searches.filterNot { it.equals(text, ignoreCase = true) }).take(MAX))
    }

    fun forget(query: String) = write(searches - query)

    fun clear() = write(emptyList())

    private fun read(): List<String> = runCatching {
        val stored = JSONArray(preferences?.getString(KEY, null) ?: "[]")
        List(stored.length()) { stored.getString(it) }.take(MAX)
    }.getOrDefault(emptyList())

    private fun write(next: List<String>) {
        searches = next
        preferences?.edit()?.putString(KEY, JSONArray(next).toString())?.apply()
    }

    companion object {
        private const val KEY = "searches"
        private const val MAX = 8

        fun create(context: Context) =
            RecentSearches(context.getSharedPreferences("recent-searches", Context.MODE_PRIVATE))
    }
}
