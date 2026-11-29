package cc.ysocial.android.profile

import androidx.annotation.StringRes
import cc.ysocial.android.R

enum class ProfileTab(@StringRes val label: Int, @StringRes val empty: Int) {
    Posts(R.string.tab_posts, R.string.no_posts),
    Replies(R.string.tab_replies, R.string.no_replies),
    Reposts(R.string.tab_reposts, R.string.no_reposts),
}
