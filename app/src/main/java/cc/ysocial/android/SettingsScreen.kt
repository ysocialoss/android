package cc.ysocial.android

import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cc.ysocial.android.ui.theme.YsocialTheme
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** Same sections, in the same order, as the web's account settings. */
enum class SettingsSection(
    @StringRes val title: Int,
    val icon: ImageVector? = null,
    @DrawableRes val iconRes: Int? = null,
) {
    Account(R.string.settings_account, icon = Icons.Filled.Person),
    Appearance(R.string.settings_appearance, iconRes = R.drawable.ic_palette),
    Connections(R.string.settings_connections, iconRes = R.drawable.ic_link),
    Notifications(R.string.settings_notifications, icon = Icons.Filled.Notifications),
    Privacy(R.string.settings_privacy, icon = Icons.Filled.Lock),
}

/**
 * Settings and its section pages, layered over the app. Each page slides in from the right and
 * supports predictive back: while the back gesture is held the top page shrinks, rounds its
 * corners and shifts with the swipe, showing what's behind it.
 */
@Composable
fun SettingsOverlay(
    visible: Boolean,
    onClose: () -> Unit,
    appearance: AppearanceSettings,
) {
    val scope = rememberCoroutineScope()
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    // Kept after closing so the section page still has content while it slides out.
    var lastSection by remember { mutableStateOf(SettingsSection.Account) }

    // One progress per layer: the gesture only ever transforms the page on top, and that page
    // keeps its shape while it slides out. Each resets when it's shown again.
    val settingsBack = remember { Animatable(0f) }
    val sectionBack = remember { Animatable(0f) }
    var backFromLeft by remember { mutableStateOf(true) }
    LaunchedEffect(visible) {
        if (visible) settingsBack.snapTo(0f) else section = null
    }
    PredictiveBackHandler(enabled = visible) { events ->
        val closingSection = section != null
        val progress = if (closingSection) sectionBack else settingsBack
        try {
            events.collect { event ->
                backFromLeft = event.swipeEdge == BackEventCompat.EDGE_LEFT
                progress.snapTo(event.progress)
            }
            if (closingSection) section = null else onClose()
        } catch (cancelled: CancellationException) {
            scope.launch { progress.animateTo(0f) }
            throw cancelled
        }
    }
    fun Modifier.predictiveBack(progress: Animatable<Float, *>) = graphicsLayer {
        // Only read while drawing, so the gesture doesn't recompose anything.
        val p = progress.value
        val scale = 1f - 0.1f * p
        scaleX = scale
        scaleY = scale
        translationX = (if (backFromLeft) 1f else -1f) * p * size.width * 0.05f
        shape = RoundedCornerShape(32.dp * p)
        clip = p > 0f
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally { it },
        exit = slideOutHorizontally { it },
    ) {
        SettingsScreen(
            onClose = onClose,
            onSectionClick = {
                scope.launch { sectionBack.snapTo(0f) }
                lastSection = it
                section = it
            },
            modifier = Modifier.predictiveBack(settingsBack),
        )
    }
    AnimatedVisibility(
        visible = visible && section != null,
        enter = slideInHorizontally { it },
        exit = slideOutHorizontally { it },
    ) {
        SettingsSectionScreen(
            section = section ?: lastSection,
            appearance = appearance,
            onBack = { section = null },
            modifier = Modifier.predictiveBack(sectionBack),
        )
    }
}

/** Full-screen page with a back arrow and title. It sits above the nav bar, so it pads itself for the system bars. */
@Composable
private fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            content()
        }
    }
}

/** The list of settings sections, with the build and source-code labels at the bottom. */
@Composable
fun SettingsScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSectionClick: (SettingsSection) -> Unit = {},
) {
    SettingsPage(title = stringResource(R.string.settings), onBack = onClose, modifier = modifier) {
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SettingsSection.entries.forEach { section ->
                SettingsRow(
                    title = stringResource(section.title),
                    icon = section.icon?.let { rememberVectorPainter(it) }
                        ?: painterResource(section.iconRes!!),
                    onClick = { onSectionClick(section) },
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BuildLabel()
            SourceCodeLabel()
        }
    }
}

/** One section's page. Only Appearance is built so far; the rest say so. */
@Composable
fun SettingsSectionScreen(
    section: SettingsSection,
    appearance: AppearanceSettings,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPage(title = stringResource(section.title), onBack = onBack, modifier = modifier) {
        when (section) {
            SettingsSection.Appearance -> AppearanceSettingsContent(appearance)
            else -> Box(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.not_implemented),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AppearanceSettingsContent(appearance: AppearanceSettings) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        SettingsGroupTitle(stringResource(R.string.theme))
        Column(modifier = Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { mode ->
                val selected = appearance.themeMode == mode
                ListItem(
                    headlineContent = { Text(text = stringResource(mode.label)) },
                    leadingContent = { RadioButton(selected = selected, onClick = null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                    modifier = Modifier.selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { appearance.updateThemeMode(mode) },
                    ),
                )
            }
        }
        ListItem(
            headlineContent = { Text(text = stringResource(R.string.oled_dark)) },
            supportingContent = { Text(text = stringResource(R.string.oled_dark_description)) },
            trailingContent = { Switch(checked = appearance.oledDark, onCheckedChange = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
            modifier = Modifier.toggleable(
                value = appearance.oledDark,
                role = Role.Switch,
                onValueChange = appearance::updateOledDark,
            ),
        )
    }
}

@Composable
private fun SettingsGroupTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
    )
}

/** "Running ysocial 1.0 debug build", from the installed package, so it's always the real build. */
@Composable
private fun BuildLabel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember(context) {
        // runCatching: the Android Studio preview has no installed package to look up.
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            .orEmpty()
    }
    val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    Text(
        text = stringResource(
            R.string.running_build,
            version,
            stringResource(if (debug) R.string.build_debug else R.string.build_prod),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

private const val SOURCE_CODE_URL = "https://git.ysocial.cc/android"

/** "ysocial is open source. Source code is available here." with "here" opening the repo. */
@Composable
private fun SourceCodeLabel(modifier: Modifier = Modifier) {
    val linkText = stringResource(R.string.open_source_link)
    val sentence = stringResource(R.string.open_source, linkText)
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
        ),
    )
    val text = buildAnnotatedString {
        append(sentence)
        // Link the word wherever the (possibly translated) sentence puts it.
        val start = sentence.lastIndexOf(linkText)
        if (start >= 0) {
            addLink(LinkAnnotation.Url(SOURCE_CODE_URL, linkStyles), start, start + linkText.length)
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
private fun SettingsRow(title: String, icon: Painter, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text = title) },
        leadingContent = { Icon(painter = icon, contentDescription = null) },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
            )
        },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.background,
            leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            trailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Preview(name = "Settings", showBackground = true)
@Composable
fun SettingsScreenPreview() {
    YsocialTheme {
        SettingsScreen(onClose = {})
    }
}

@Preview(name = "Settings · dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun SettingsScreenDarkPreview() {
    YsocialTheme(darkTheme = true) {
        SettingsScreen(onClose = {})
    }
}

@Preview(name = "Appearance", showBackground = true)
@Composable
fun AppearancePreview() {
    // Interactive mode: the radio buttons and switch work, in memory only.
    val appearance = remember { AppearanceSettings.inMemory() }
    YsocialTheme(darkTheme = appearance.isDark(), oledBlack = appearance.oledDark) {
        SettingsSectionScreen(section = SettingsSection.Appearance, appearance = appearance, onBack = {})
    }
}

@Preview(name = "Appearance · dark OLED", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun AppearanceOledPreview() {
    val appearance = remember { AppearanceSettings.inMemory(ThemeMode.Dark, oledDark = true) }
    YsocialTheme(darkTheme = true, oledBlack = true) {
        SettingsSectionScreen(section = SettingsSection.Appearance, appearance = appearance, onBack = {})
    }
}

@Preview(name = "Section placeholder", showBackground = true)
@Composable
fun SettingsPlaceholderPreview() {
    YsocialTheme {
        SettingsSectionScreen(
            section = SettingsSection.Account,
            appearance = remember { AppearanceSettings.inMemory() },
            onBack = {},
        )
    }
}
