package cc.ysocial.android.home

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalOpenTopic
import cc.ysocial.shared.api.FeedApi
import cc.ysocial.shared.api.TopicCount
import cc.ysocial.shared.network.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The most used topics of the last day, refreshed every minute while they're on screen. */
class TrendingTopics(private val api: FeedApi, private val scope: CoroutineScope, private val prefs: SharedPreferences) {

    /** Null until they were loaded once; the last ones are kept for the next start. */
    var topics by mutableStateOf(
        prefs.getString(KEY, null)?.split('\n')?.mapNotNull { line ->
            line.split(' ').takeIf { it.size == 2 }?.let { (name, count) -> count.toIntOrNull()?.let { TopicCount(name, it) } }
        },
    )
        private set

    var failed by mutableStateOf(false)
        private set

    private var job: Job? = null

    fun start() {
        job?.cancel()
        job = scope.launch {
            while (true) {
                try {
                    val found = api.trendingTopics()
                    topics = found
                    failed = false
                    prefs.edit { putString(KEY, found.joinToString("\n") { "${it.name} ${it.count}" }) }
                } catch (_: ApiError) {
                    failed = true
                }
                delay(REFRESH_MS)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        private const val KEY = "topics"
        private const val REFRESH_MS = 60_000L

        fun create(context: Context, api: FeedApi, scope: CoroutineScope) =
            TrendingTopics(api, scope, context.getSharedPreferences("trending_topics", Context.MODE_PRIVATE))
    }
}

/** The trending topics as a row of pills that scrolls sideways. Nothing when there aren't any. */
@Composable
internal fun TrendingStrip(trending: TrendingTopics, active: Boolean) {
    LifecycleResumeEffect(trending, active) {
        if (active) trending.start()
        onPauseOrDispose { trending.stop() }
    }
    val topics = trending.topics
    if (topics.isNullOrEmpty() && (topics != null || trending.failed)) return
    val openTopic = LocalOpenTopic.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) {
        item(key = "label") {
            Text(
                stringResource(R.string.trending),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (topics == null) {
            items(4) {
                Box(Modifier.width(80.dp).height(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh))
            }
        } else {
            items(topics, key = { it.name }) { topic ->
                val description = pluralStringResource(R.plurals.trending_topic, topic.count, topic.name, topic.count)
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.clip(CircleShape).clickable { openTopic?.invoke(topic.name) }.clearAndSetSemantics {
                        contentDescription = description
                        role = Role.Button
                    },
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(32.dp).padding(horizontal = 12.dp),
                    ) {
                        Text("#${topic.name}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            topic.count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
