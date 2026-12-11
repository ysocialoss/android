package cc.ysocial.android.changelog

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.ui.theme.ExtraColors
import cc.ysocial.android.ui.theme.YsocialTheme
import cc.ysocial.shared.contract.ChangelogCategory
import cc.ysocial.shared.contract.ChangelogEntry
import cc.ysocial.shared.contract.ChangelogRelease
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "What's new" after an update, covering the whole app. It can't be dismissed: the only way out
 * is the confirm button at the very end, after the changes and the thanks for testing, so it is
 * read (or at least scrolled through) once per update. Until the end is reached a "Scroll to
 * continue" pill shows there is more; tapping it scrolls on. Back scrolls on too, instead of
 * closing.
 */
@Composable
fun WhatsNewSheet(whatsNew: WhatsNew?, onConfirm: () -> Unit) {
    // Kept while sliding out, so the content doesn't vanish under the animation.
    var shown by remember { mutableStateOf(whatsNew) }
    if (whatsNew != null) shown = whatsNew
    AnimatedVisibility(
        visible = whatsNew != null,
        enter = fadeIn(tween(220)) + slideInVertically(tween(320)) { it / 8 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { it / 8 },
    ) {
        shown?.let { WhatsNewContent(it, onConfirm) }
    }
}

@Composable
private fun WhatsNewContent(whatsNew: WhatsNew, onConfirm: () -> Unit) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val moreBelow = list.canScrollForward
    val scrollOn: () -> Unit = {
        scope.launch { list.animateScrollBy(list.layoutInfo.viewportSize.height * 0.75f) }
    }
    BackHandler { if (moreBelow) scrollOn() }
    // The button turns on a moment after the end comes into view, so the tap that scrolled there
    // (on the hint, where the button then appears) can't confirm by accident.
    var confirmReady by remember { mutableStateOf(false) }
    LaunchedEffect(moreBelow) {
        if (!moreBelow) {
            delay(500)
            confirmReady = true
        }
    }

    // Covers the app and takes every touch, so nothing underneath reacts.
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            val insets = WindowInsets.safeDrawing.asPaddingValues()
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = insets.calculateTopPadding() + 32.dp,
                    bottom = insets.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header") { WhatsNewHeader(whatsNew) }
                if (whatsNew.releases.isEmpty()) {
                    item(key = "general") {
                        Text(
                            stringResource(R.string.whats_new_general),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }
                itemsIndexed(whatsNew.releases, key = { _, release -> release.id }) { index, release ->
                    ReleaseCard(release, latest = index == 0)
                }
                item(key = "thanks") { ThanksForTesting(whatsNew.versionName) }
                item(key = "confirm") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 8.dp)) {
                        Button(
                            enabled = confirmReady,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                onConfirm()
                            },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(vertical = 16.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        ) {
                            Text(stringResource(R.string.whats_new_confirm), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            // A fade at the bottom while there's more, so the cut-off content reads as "keeps going".
            AnimatedVisibility(
                visible = moreBelow,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Box(
                    contentAlignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to MaterialTheme.colorScheme.background.copy(alpha = 0f),
                                0.7f to MaterialTheme.colorScheme.background,
                            ),
                        ),
                ) {
                    ScrollHint(onClick = scrollOn, modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 20.dp))
                }
            }
            // Content scrolls under the status bar; keep its icons readable.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.background),
            )
        }
    }
}

@Composable
private fun WhatsNewHeader(whatsNew: WhatsNew) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        Text(
            stringResource(R.string.whats_new_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.whats_new_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                stringResource(R.string.whats_new_version, whatsNew.versionName),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ThanksForTesting(versionName: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ExtraColors.current.mentionSurface,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Icon(
                painterResource(LucideR.drawable.lucide_ic_heart_handshake),
                contentDescription = null,
                tint = ExtraColors.current.mention,
                modifier = Modifier.size(32.dp),
            )
            Text(
                stringResource(R.string.whats_new_thanks_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.whats_new_thanks_body, versionName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** "Scroll to continue", bobbing gently so it reads as a direction. */
@Composable
private fun ScrollHint(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bob by rememberInfiniteTransition(label = "hint").animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "bob",
    )
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Text(stringResource(R.string.whats_new_scroll_hint), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            Icon(
                painterResource(LucideR.drawable.lucide_ic_chevron_down),
                contentDescription = null,
                modifier = Modifier.size(18.dp).graphicsLayer { translationY = bob.dp.toPx() },
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun WhatsNewPreview() {
    YsocialTheme {
        WhatsNewSheet(
            WhatsNew(
                releases = listOf(
                    ChangelogRelease(
                        id = "r1",
                        tag = "release-1",
                        createdAt = "2026-12-05T23:26:00.236Z",
                        entries = listOf(
                            ChangelogEntry("e1", ChangelogCategory.New, "Song posts and drafts", "Post your favourite songs.\nSave posts as drafts."),
                            ChangelogEntry("e2", ChangelogCategory.Fixed, "GIFs in the banner editor", "They show up again."),
                        ),
                    ),
                ),
                versionName = "0.1.42",
            ),
            onConfirm = {},
        )
    }
}
