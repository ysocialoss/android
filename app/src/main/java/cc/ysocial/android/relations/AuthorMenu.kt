package cc.ysocial.android.relations

import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.PostAuthor
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tapping a post's author: someone the viewer doesn't follow yet gets a small menu, Follow or
 * Profile ([AuthorMenu], placed where it should open); anyone else's profile opens right away.
 */
@Stable
class AuthorTap internal constructor(
    internal val author: PostAuthor,
    internal val relations: RelationsController?,
    private val scope: CoroutineScope,
    internal val openProfile: () -> Unit,
) {
    internal var menuOpen by mutableStateOf(false)
    private var deciding: Job? = null

    fun tap() {
        if (relations == null || !relations.canRelateTo(author) || relations.isBlocked(author.id)) return openProfile()
        val known = relations.relation(author)
        if (known != null) return decide(known.following)
        if (deciding?.isActive == true) return
        deciding = scope.launch {
            // Null when it takes too long: the menu opens anyway and fills in Follow once it's known.
            val loaded = withTimeoutOrNull(DECIDE_MS) { relations.load(author) }
            if (loaded == false) openProfile() else decide(relations.relation(author)?.following == true)
        }
    }

    private fun decide(following: Boolean) {
        if (following) openProfile() else menuOpen = true
    }

    private companion object {
        const val DECIDE_MS = 600L
    }
}

/** Null where profiles can't be opened, e.g. in previews. */
@Composable
fun rememberAuthorTap(author: PostAuthor): AuthorTap? {
    val openProfile = LocalOpenProfile.current ?: return null
    val relations = LocalRelations.current
    val scope = rememberCoroutineScope()
    // On their own profile there's nothing to choose: following them is at the top.
    val here = LocalShownProfile.current.equals(author.handle, ignoreCase = true)
    return remember(author, relations, openProfile, here) {
        AuthorTap(author, relations.takeIf { !here }, scope) { openProfile(author.handle) }
    }
}

/** The menu [tap] opens, next to whatever it's placed in. */
@Composable
fun AuthorMenu(tap: AuthorTap) {
    val relations = tap.relations ?: return
    val close = { tap.menuOpen = false }
    if (tap.menuOpen) LaunchedEffect(tap) { relations.load(tap.author) }
    DropdownMenu(expanded = tap.menuOpen, onDismissRequest = close) {
        val relation = relations.relation(tap.author)
        val following = relation?.following == true
        DropdownMenuItem(
            // Followed elsewhere in the meantime: then this undoes it.
            text = { Text(stringResource(if (following) R.string.unfollow else R.string.follow)) },
            leadingIcon = { MenuIcon(if (following) LucideR.drawable.lucide_ic_user_check else LucideR.drawable.lucide_ic_user_plus) },
            enabled = relation != null && !relation.sending,
            onClick = {
                close()
                relations.toggleFollow(tap.author)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.open_profile)) },
            leadingIcon = { MenuIcon(LucideR.drawable.lucide_ic_user_round) },
            onClick = {
                close()
                tap.openProfile()
            },
        )
    }
}

@Composable
private fun MenuIcon(icon: Int) = Icon(painterResource(icon), null, Modifier.size(18.dp))

/** The handle of the profile being shown, if any. */
val LocalShownProfile = staticCompositionLocalOf<String?> { null }
