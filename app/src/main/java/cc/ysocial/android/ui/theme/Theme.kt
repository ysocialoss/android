package cc.ysocial.android.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightPrimaryForeground,
    primaryContainer = LightSecondary,
    onPrimaryContainer = LightPrimary,
    secondary = LightPrimary,
    onSecondary = LightPrimaryForeground,
    secondaryContainer = LightMuted,
    onSecondaryContainer = LightPrimary,
    tertiary = LightMention,
    onTertiary = LightPrimaryForeground,
    background = LightBackground,
    onBackground = LightForeground,
    surface = LightBackground,
    onSurface = LightForeground,
    surfaceVariant = LightMuted,
    onSurfaceVariant = LightMutedForeground,
    surfaceContainerLowest = LightBackground,
    surfaceContainerLow = LightSidebar,
    surfaceContainer = LightSidebar,
    surfaceContainerHigh = LightSecondary,
    surfaceContainerHighest = LightMuted,
    outline = LightInput,
    outlineVariant = LightBorder,
    error = LightDestructive,
    onError = LightPrimaryForeground,
    inverseSurface = LightPrimary,
    inverseOnSurface = LightPrimaryForeground,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkPrimaryForeground,
    primaryContainer = DarkSecondary,
    onPrimaryContainer = DarkForeground,
    secondary = DarkPrimary,
    onSecondary = DarkPrimaryForeground,
    secondaryContainer = DarkSecondary,
    onSecondaryContainer = DarkForeground,
    tertiary = DarkMention,
    onTertiary = DarkPrimaryForeground,
    background = DarkBackground,
    onBackground = DarkForeground,
    surface = DarkBackground,
    onSurface = DarkForeground,
    surfaceVariant = DarkMuted,
    onSurfaceVariant = DarkMutedForeground,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkCard,
    surfaceContainer = DarkCard,
    surfaceContainerHigh = DarkMuted,
    surfaceContainerHighest = DarkMuted,
    outline = DarkInput,
    outlineVariant = DarkBorder,
    error = DarkDestructive,
    onError = DarkPrimaryForeground,
    inverseSurface = DarkForeground,
    inverseOnSurface = DarkBackground,
)

@Composable
fun YsocialTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Off: the app uses ysocial's colours, not the wallpaper's (Android 12+ dynamic colour).
    dynamicColor: Boolean = false,
    // Pure black backgrounds in dark mode, for OLED screens.
    oledBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    // Black for the page, bars and lowest containers; raised surfaces (avatars, banners, cards)
    // keep their grey so they still stand out.
    val colorScheme = if (darkTheme && oledBlack) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainer = Color.Black,
        )
    } else {
        baseScheme
    }

    val extra = if (darkTheme) DarkExtraColors else LightExtraColors
    CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

/** ysocial colours that have no Material role. Read them through [ExtraColors.current]. */
@Immutable
data class ExtraColors(
    /** @mentions and "Read more". */
    val mention: Color,
    val mentionSurface: Color,
    val linkChip: Color,
    val linkChipSurface: Color,
    val topic: Color,
) {
    companion object {
        val current: ExtraColors
            @Composable @ReadOnlyComposable get() = LocalExtraColors.current
    }
}

private val LightExtraColors = ExtraColors(
    mention = LightMention,
    mentionSurface = LightMentionSurface,
    linkChip = LightLinkChip,
    linkChipSurface = LinkChipSurface,
    topic = LightTopic,
)

private val DarkExtraColors = ExtraColors(
    mention = DarkMention,
    mentionSurface = DarkMentionSurface,
    linkChip = DarkLinkChip,
    linkChipSurface = LinkChipSurface,
    topic = DarkTopic,
)

private val LocalExtraColors = staticCompositionLocalOf { LightExtraColors }