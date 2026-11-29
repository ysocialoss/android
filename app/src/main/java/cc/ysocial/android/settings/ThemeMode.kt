package cc.ysocial.android.settings

import androidx.annotation.StringRes
import cc.ysocial.android.R

/** Same choices as the web's theme selector. */
enum class ThemeMode(@StringRes val label: Int) {
    System(R.string.theme_system),
    Light(R.string.theme_light),
    Dark(R.string.theme_dark),
}
