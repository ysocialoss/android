package cc.ysocial.android.celebrations

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R

/**
 * A logo for a special day. [wordmark] is drawn at the scale of the usual one, which is
 * [WORDMARK_WIDTH] by [WORDMARK_HEIGHT]; what's added to it sticks out at the top or the right.
 */
enum class Branding(
    val id: String,
    @StringRes val label: Int,
    @StringRes val occasion: Int,
    @DrawableRes internal val wordmark: Int,
    internal val width: Int,
    internal val height: Int,
    val icon: LauncherIcon,
    /** What the day is about. */
    val url: String? = null,
) {
    WorldCancerDay(
        "world-cancer-day", R.string.branding_world_cancer_day, R.string.branding_world_cancer_day_when,
        R.drawable.wordmark_world_cancer_day, 538, 161, LauncherIcon.WorldCancerDay, "https://www.worldcancerday.org/",
    ),
    EarthDay(
        "earth-day", R.string.branding_earth_day, R.string.branding_earth_day_when,
        R.drawable.wordmark_earth_day, 427, 191, LauncherIcon.EarthDay, "https://www.earthday.org/",
    ),
    BlackHistoryMonth(
        "black-history-month", R.string.branding_black_history_month, R.string.branding_black_history_month_when,
        R.drawable.wordmark_black_history_month, 427, 161, LauncherIcon.BlackHistoryMonth, "https://www.blackhistorymonth.gov/",
    ),
    PrideMonth(
        "pride-month", R.string.branding_pride_month, R.string.branding_pride_month_when,
        R.drawable.wordmark_pride_month, 427, 161, LauncherIcon.PrideMonth, "https://www.loc.gov/lgbt-pride-month/",
    ),
    ChristmasEve(
        "christmas-eve", R.string.branding_christmas_eve, R.string.branding_christmas_eve_when,
        R.drawable.wordmark_christmas_eve, 427, 193, LauncherIcon.Christmas,
    ),
    Anniversary(
        "anniversary", R.string.branding_anniversary, R.string.branding_anniversary_when,
        R.drawable.wordmark_anniversary, 427, 185, LauncherIcon.Anniversary,
    ),
    ;

    companion object {
        /** Those people can keep all year. */
        val choices = listOf(WorldCancerDay, EarthDay, BlackHistoryMonth, PrideMonth)

        fun of(id: String?): Branding? = entries.firstOrNull { it.id == id }
    }
}

private const val WORDMARK_WIDTH = 427f
private const val WORDMARK_HEIGHT = 161f

/** The name of the app, dressed up for [branding]. Takes the same space with and without one. */
@Composable
fun Wordmark(branding: Branding?, modifier: Modifier = Modifier, width: Dp = 112.dp) {
    val name = stringResource(R.string.app_name)
    val unit = width / WORDMARK_WIDTH
    Box(
        modifier.size(width, unit * WORDMARK_HEIGHT).semantics { contentDescription = name },
        contentAlignment = Alignment.BottomStart,
    ) {
        Image(
            painter = painterResource(branding?.wordmark ?: R.drawable.wordmark),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .wrapContentSize(Alignment.BottomStart, unbounded = true)
                .requiredSize(unit * (branding?.width ?: WORDMARK_WIDTH.toInt()), unit * (branding?.height ?: WORDMARK_HEIGHT.toInt())),
        )
    }
}
