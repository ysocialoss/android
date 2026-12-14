package cc.ysocial.android.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import cc.ysocial.android.BuildConfig
import cc.ysocial.shared.network.MediaUrl
import coil3.compose.AsyncImage
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.max
import cc.ysocial.android.R
import com.composables.icons.lucide.R as LucideR
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.selected
import cc.ysocial.android.presence.LocalPresence
import cc.ysocial.android.presence.StatusIndicator
import androidx.annotation.DrawableRes
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.min
import cc.ysocial.android.celebrations.festiveHat

// Styling from the web's mobile navigation: web/src/components/ui/floating-navigation.tsx and
// web/src/components/layout/mobile-navigation.tsx. The bar is dark glass in both themes.

private val ItemSize = 48.dp // size-12
private val IconSize = 24.dp // [&_svg]:size-6
private val AvatarSize = 28.dp // size-7
private val BarPadding = 4.dp // p-1
private val NewPostSize = 56.dp // size-14
private val NewPostGap = 8.dp // ml-2
private val EdgeGap = 16.dp // max(1rem, safe-area)

// bg-zinc-950/32 with backdrop-blur-2xl (40px). Blurred with Haze on Android 12+; older versions
// can't blur what's behind a view, so they get a more opaque tint instead.
private val GlassTint = Color(0xFF09090B).copy(alpha = 0.32f)
private val GlassFallback = Color(0xFF09090B).copy(alpha = 0.72f)
private val GlassBlur = 40.dp
private val GlassStyle = HazeBlurStyle {
    blurRadius(GlassBlur)
    noiseFactor(0f)
    colorEffects(listOf(HazeColorEffect.tint(GlassTint)))
    fallbackColorEffect(HazeColorEffect.tint(GlassFallback))
}
// border-white/15, plus the web's inset 0 1px 1px white/20 highlight along the top edge.
private val GlassBorder = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.3f),
    0.5f to Color.White.copy(alpha = 0.15f),
    1f to Color.White.copy(alpha = 0.15f),
)
private val Ring = Color.White.copy(alpha = 0.15f) // ring-1 ring-white/15
private val Highlight = Color.White.copy(alpha = 0.2f) // indicator bg-white/20
private val IconActive = Color.White
private val IconInactive = Color.White.copy(alpha = 0.75f) // text-white/75
private val AvatarFallback = Color.White.copy(alpha = 0.15f) // bg-white/15
private val BadgeRing = Color(0xFF09090B) // ring-zinc-950
private val BadgeSize = 18.dp // h-[1.125rem]
private val NavEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** How much bottom padding scrolling content needs so its end isn't hidden under the bar. */
val LocalFloatingNavPadding = compositionLocalOf { 0.dp }

@Composable
fun floatingNavPadding(): Dp {
    val bottomInset = bottomInset()
    return max(EdgeGap, bottomInset) + NewPostSize + EdgeGap
}

/** Something under the app, like the voice chat bar, already keeps clear of the system's navigation. */
val LocalBottomTaken = staticCompositionLocalOf { false }

@Composable
private fun bottomInset(): Dp =
    if (LocalBottomTaken.current) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Who's signed in, for the Profile tab. [avatarUrl] is their picture (the API's), if they've set one. */
data class NavProfile(val displayName: String, val handle: String, val avatarUrl: String? = null)

/**
 * The web's ProgressiveBlur under the bar: content behind it blurs more towards the bottom edge
 * (up to 32px, like the web), and the blur goes away while the bar is compact. Below Android 12
 * it's a fade into the background colour instead.
 */
@Composable
fun FloatingNavScrim(hazeState: HazeState, compact: Boolean, modifier: Modifier = Modifier) {
    val alpha by animateFloatAsState(
        targetValue = if (compact) 0f else 1f,
        animationSpec = tween(durationMillis = 500, easing = NavEasing),
        label = "FloatingNavScrim",
    )
    val background = MaterialTheme.colorScheme.background
    val style = remember(background) {
        HazeBlurStyle {
            blurRadius(32.dp)
            noiseFactor(0f)
            progressive(HazeProgressive.verticalGradient(startIntensity = 0f, endIntensity = 1f))
            fallbackColorEffect(
                HazeColorEffect.tint(
                    Brush.verticalGradient(listOf(Color.Transparent, background.copy(alpha = 0.85f))),
                ),
            )
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(floatingNavPadding())
            .graphicsLayer { this.alpha = alpha }
            .hazeBlur(input = HazeInput.Sources(hazeState), style = style),
    )
}

/**
 * The web's mobile navigation: a glass pill of icon-only tabs with a highlight that slides to the
 * active one, and the round new-post button beside it. [position] is the pager's page plus swipe
 * fraction, so the highlight follows the finger. When [compact] everything scales to 80% from its
 * bottom edge.
 */
@Composable
fun FloatingNavigation(
    tabs: List<BottomNavTab>,
    selected: Int,
    position: () -> Float,
    onSelect: (Int) -> Unit,
    compact: Boolean,
    onNewPostClick: () -> Unit,
    /** The content behind the bar, marked with Modifier.hazeSource, so the glass can blur it. */
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    /** The profile tab was held: sets the status. */
    onProfileHold: () -> Unit = {},
    /** The signed-in user; null when signed out, which shows the plain user icon like the web. */
    profile: NavProfile? = null,
    /** How much is unread on a tab; 0 shows no badge. */
    badges: (BottomNavTab) -> Int = { 0 },
    /** Opens the shortcuts that aren't in the bar; null without a button for them. Its place is after the last tab. */
    onHiddenClick: (() -> Unit)? = null,
    hiddenUnread: Int = 0,
) {
    val scale by animateFloatAsState(
        targetValue = if (compact) 0.8f else 1f,
        animationSpec = tween(durationMillis = 500, easing = NavEasing),
        label = "FloatingNavScale",
    )
    val bottomInset = bottomInset()
    // Narrower than usual when a full bar wouldn't fit beside the button.
    val count = tabs.size + if (onHiddenClick != null) 1 else 0
    val room = LocalConfiguration.current.screenWidthDp.dp - EdgeGap * 2 - NewPostGap - NewPostSize - BarPadding * 2
    val itemWidth = if (count == 0) ItemSize else min(ItemSize, room / count)
    Row(
        modifier = modifier
            .padding(horizontal = EdgeGap)
            .padding(bottom = max(EdgeGap, bottomInset))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0.5f, 1f)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                // shadow-[0_4px_16px_-6px_rgb(0_0_0/0.2)]
                .shadow(elevation = 8.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(CircleShape)
                .hazeBlur(input = HazeInput.Sources(hazeState), style = GlassStyle)
                .border(1.dp, GlassBorder, CircleShape)
                .padding(BarPadding),
        ) {
            // One highlight that slides between tabs.
            Box(
                modifier = Modifier
                    .size(itemWidth, ItemSize)
                    .graphicsLayer {
                        translationX = position() * itemWidth.toPx()
                        alpha = if (count == 0) 0f else 1f
                    }
                    .clip(CircleShape)
                    .background(Highlight),
            )
            Row(modifier = Modifier.selectableGroup()) {
                tabs.forEachIndexed { index, tab ->
                    NavItem(
                        label = stringResource(tab.label),
                        icon = tab.icon,
                        width = itemWidth,
                        active = index == selected,
                        onClick = { onSelect(index) },
                        profile = if (tab == BottomNavTab.Profile) profile else null,
                        badge = badges(tab),
                        onHold = if (tab == BottomNavTab.Profile && profile != null) onProfileHold else null,
                    )
                }
                if (onHiddenClick != null) {
                    NavItem(
                        label = stringResource(R.string.nav_show_hidden),
                        icon = LucideR.drawable.lucide_ic_ellipsis,
                        width = itemWidth,
                        active = selected == tabs.size,
                        onClick = onHiddenClick,
                        badge = hiddenUnread,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(NewPostGap))
        NewPostButton(onClick = onNewPostClick, hazeState = hazeState)
    }
}

@Composable
private fun NavItem(
    label: String,
    @DrawableRes icon: Int,
    width: Dp,
    active: Boolean,
    onClick: () -> Unit,
    profile: NavProfile? = null,
    badge: Int = 0,
    onHold: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // group-active:scale-90, duration-300 ease-out
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = tween(durationMillis = 300),
        label = "NavItemPress",
    )
    val tint by animateColorAsState(
        targetValue = if (active) IconActive else IconInactive,
        animationSpec = tween(durationMillis = 300),
        label = "NavItemTint",
    )
    val description = if (badge > 0) pluralStringResource(R.plurals.tab_unread, badge, label, badge) else label
    Box(
        modifier = Modifier
            // Not clipped to the circle, which would cut the badge.
            .size(width, ItemSize)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onLongClickLabel = if (onHold != null) stringResource(R.string.status_set) else null,
                onLongClick = onHold,
                onClick = onClick,
            )
            .semantics { this.selected = active },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        ) {
            if (profile != null) {
                NavAvatar(profile = profile, label = description)
                LocalPresence.current?.takeIf { it.viewerId != null }?.let { presence ->
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 3.dp, y = 3.dp)
                            .size(12.dp)
                            .background(BadgeRing, CircleShape)
                            .padding(2.dp),
                    ) { StatusIndicator(presence.chosen, Modifier.fillMaxSize()) }
                }
            } else {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = description,
                    tint = tint,
                    modifier = Modifier.size(IconSize),
                )
            }
            if (badge > 0) UnreadBadge(badge, Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-8).dp))
        }
    }
}

/** The web's count on a tab: the primary colour with a dark ring, over the icon's top right corner. */
@Composable
private fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(BadgeRing, CircleShape)
            .padding(2.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .defaultMinSize(minWidth = BadgeSize, minHeight = BadgeSize)
            .padding(horizontal = 4.dp)
            // The tab's description says it.
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            color = MaterialTheme.colorScheme.onPrimary,
            fontSize = 10.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * The web's nav avatar: 28dp rounded square with a faint border, showing the picture or, without
 * one, the first two letters of the name on a light tint.
 */
@Composable
private fun NavAvatar(profile: NavProfile, label: String) {
    val shape = RoundedCornerShape(30)
    Box(
        modifier = Modifier
            .size(AvatarSize)
            .festiveHat()
            .clip(shape)
            .background(AvatarFallback)
            .semantics(mergeDescendants = true) { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        // The initials show until the picture loads, and stay if it can't be.
        Text(
            text = profile.displayName.trim().ifEmpty { profile.handle }.take(2),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.clearAndSetSemantics {},
        )
        MediaUrl.resolve(BuildConfig.API_URL, profile.avatarUrl)?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(modifier = Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.1f), shape))
    }
}

@Composable
private fun newPostStyle(primary: Color) = remember(primary) {
    HazeBlurStyle {
        blurRadius(GlassBlur)
        noiseFactor(0f)
        colorEffects(listOf(HazeColorEffect.tint(primary.copy(alpha = 0.88f))))
        fallbackColorEffect(HazeColorEffect.tint(primary))
    }
}

/** The web's new-post button: 56dp brand-green circle with a Plus, beside the bar. */
@Composable
private fun NewPostButton(onClick: () -> Unit, hazeState: HazeState) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // active:scale-95, duration-200
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "NewPostPress",
    )
    Box(
        modifier = Modifier
            .size(NewPostSize)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            // shadow-[0_4px_16px_-6px_rgb(0_0_0/0.3)]
            .shadow(elevation = 8.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            // bg-primary/88 with backdrop-blur-2xl
            .hazeBlur(input = HazeInput.Sources(hazeState), style = newPostStyle(MaterialTheme.colorScheme.primary))
            .border(1.dp, Ring, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(LucideR.drawable.lucide_ic_plus),
            contentDescription = stringResource(R.string.new_post),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(IconSize),
        )
    }
}
