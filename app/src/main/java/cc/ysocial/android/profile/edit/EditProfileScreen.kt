package cc.ysocial.android.profile.edit

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.ysocial.android.account.AccountApis
import cc.ysocial.android.profile.ProfileBanner
import cc.ysocial.android.profile.ProfileTabs
import cc.ysocial.android.profile.TabSlide
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.LocalNamePaintsDisabled
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.ProfileDetails
import cc.ysocial.shared.api.PronounSuggestions
import cc.ysocial.shared.contract.Paint
import cc.ysocial.shared.contract.Profile
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** "Edit profile", sliding in over the app. */
@Composable
fun EditProfileOverlay(
    visible: Boolean,
    apis: AccountApis,
    handle: String,
    cached: Profile?,
    connections: (@Composable () -> Unit)?,
    onChanged: () -> Unit,
    onClose: () -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
        EditProfileScreen(apis, handle, cached, connections, onChanged, onClose)
    }
}

private enum class EditTab(@StringRes val label: Int) {
    Profile(R.string.edit_tab_profile),
    Paint(R.string.edit_tab_paint),
    Connections(R.string.edit_tab_connections),
}

/**
 * The web's edit dialog as a screen: banner, picture and texts; the name paint; and [connections],
 * null while the account waits for approval. Pictures and paint are saved as they're chosen, the
 * texts with the button. [onChanged] follows every save.
 */
@Composable
private fun EditProfileScreen(
    apis: AccountApis,
    handle: String,
    cached: Profile?,
    connections: (@Composable () -> Unit)?,
    onChanged: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // As last saved. What was cached may be older, but then only what's typed here is sent.
    var profile by remember { mutableStateOf(cached) }
    var loadError by remember { mutableStateOf<ApiError?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        if (profile != null) return@LaunchedEffect
        loadError = null
        try {
            profile = apis.profiles.card(handle).profile
        } catch (failure: ApiError) {
            loadError = failure
        }
    }
    val saved = profile
    val details = remember(saved) { saved?.let { ProfileDetails(it.handle, it.displayName, it.bio, it.pronouns) } }
    var draft by rememberSaveable(stateSaver = DetailsSaver) { mutableStateOf<ProfileDetails?>(null) }
    LaunchedEffect(details) { if (draft == null) draft = details }
    var suggestions by remember { mutableStateOf(PronounSuggestions()) }
    LaunchedEffect(Unit) {
        try {
            suggestions = apis.account.pronounSuggestions()
        } catch (_: ApiError) {
            // Typing them still works.
        }
    }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableStateOf(EditTab.Profile) }
    var picture by rememberSaveable { mutableStateOf(false) }
    var banner by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (!saving) onClose() }

    val editing = draft ?: details
    val status = rememberHandleStatus(apis.account, editing?.handle.orEmpty(), details?.handle.orEmpty())
    val valid = editing != null && displayNameProblem(editing.displayName) == null &&
        (status == HandleStatus.Available || status == HandleStatus.Unknown)

    fun save() {
        val before = details ?: return
        val after = editing?.let { it.copy(pronouns = it.pronouns.trim()) } ?: return
        if (saving || !valid) return
        if (after == before) return onClose()
        saving = true
        error = null
        scope.launch {
            try {
                apis.account.updateProfile(before, after)
                onChanged()
                onClose()
            } catch (failure: ApiError) {
                error = errorMessage(context, failure)
            } finally {
                saving = false
            }
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, enabled = !saving) {
                    Icon(painterResource(LucideR.drawable.lucide_ic_arrow_left), stringResource(R.string.back))
                }
                Text(
                    stringResource(R.string.edit_profile),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                if (tab == EditTab.Profile && editing != null) {
                    Button(onClick = ::save, enabled = valid && !saving) {
                        Text(stringResource(if (saving) R.string.picture_saving else R.string.edit_save))
                    }
                }
            }
            val paintsOff = LocalNamePaintsDisabled.current
            val tabs = EditTab.entries.filter {
                when (it) {
                    EditTab.Profile -> true
                    EditTab.Paint -> !paintsOff
                    EditTab.Connections -> connections != null
                }
            }
            val shown = if (tab in tabs) tab else EditTab.Profile
            if (tabs.size > 1) {
                val position by animateFloatAsState(tabs.indexOf(shown).toFloat(), TabSlide, label = "tab")
                ProfileTabs(
                    labels = tabs.map { stringResource(it.label) },
                    selected = tabs.indexOf(shown),
                    position = { position },
                    onSelect = { if (!saving) tab = tabs[it] },
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val failure = loadError
                when {
                    shown == EditTab.Connections -> connections?.invoke()
                    saved == null || editing == null -> if (failure != null) {
                        ErrorText("${stringResource(R.string.profile_load_failed)} (${failure.traceCode})")
                        OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.try_again)) }
                    } else {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                    shown == EditTab.Paint -> PaintPicker(apis.paints, saved.displayName.ifBlank { saved.handle }, saved.paint) {
                        profile = saved.copy(paint = it)
                        onChanged()
                    }
                    else -> {
                        ProfilePictures(saved, enabled = !saving, onPicture = { picture = true }, onBanner = { banner = true })
                        error?.let { ErrorText(it) }
                        ProfileFields(editing, { draft = it }, status, suggestions, enabled = !saving)
                    }
                }
            }
        }
    }
    if (saved != null && picture) {
        AvatarEditor(
            api = apis.account,
            onChanged = {
                profile = saved.copy(avatarUrl = it)
                picture = false
                onChanged()
            },
            onDismiss = { picture = false },
        )
    }
    if (saved != null && banner) {
        BannerEditor(
            api = apis.account,
            gifs = apis.gifs,
            current = saved.bannerUrl,
            onChanged = { url, crop ->
                profile = saved.copy(bannerUrl = url, bannerCrop = crop)
                banner = false
                onChanged()
            },
            onDismiss = { banner = false },
        )
    }
}

private val DetailsSaver = listSaver<ProfileDetails?, String>(
    save = { details -> details?.run { listOf(handle, displayName, bio, pronouns) }.orEmpty() },
    restore = { if (it.size == 4) ProfileDetails(it[0], it[1], it[2], it[3]) else null },
)

/** The banner and picture as on the profile, each with a camera to change it. */
@Composable
internal fun ProfilePictures(profile: Profile, enabled: Boolean, onPicture: () -> Unit, onBanner: () -> Unit) {
    Box(Modifier.padding(bottom = 36.dp)) {
        ProfileBanner(
            modifier = Modifier.fillMaxWidth().clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = stringResource(R.string.banner_change),
                onClick = onBanner,
            ),
            url = profile.bannerUrl,
            crop = profile.bannerCrop,
        )
        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(enabled = enabled, role = Role.Button, onClick = onBanner)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(LucideR.drawable.lucide_ic_camera), null, Modifier.size(16.dp), tint = Color.White)
            Text(
                stringResource(if (profile.bannerUrl == null) R.string.banner_add else R.string.banner_change),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
            )
        }
        val change = stringResource(R.string.avatar_change)
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = 12.dp, y = 36.dp)
                .size(72.dp)
                .clip(RoundedCornerShape(30))
                .background(MaterialTheme.colorScheme.background)
                .clickable(enabled = enabled, role = Role.Button, onClick = onPicture)
                .semantics { contentDescription = change }
                .padding(4.dp),
        ) {
            UserAvatar(url = profile.avatarUrl, modifier = Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(30)).background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(LucideR.drawable.lucide_ic_camera), null, Modifier.size(20.dp), tint = Color.White) }
        }
    }
}
