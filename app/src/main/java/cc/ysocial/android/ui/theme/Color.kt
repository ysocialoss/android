package cc.ysocial.android.ui.theme

import androidx.compose.ui.graphics.Color

// ysocial colours, converted from the oklch tokens in web/src/index.css (:root and .dark).
// Names follow the web tokens; Theme.kt maps them onto Material's colour roles.

// Light (:root) — neutral, near-black primary.
val LightBackground = Color(0xFFFFFFFF)
val LightForeground = Color(0xFF0A0A0A)
val LightPrimary = Color(0xFF171717)
val LightPrimaryForeground = Color(0xFFFAFAFA)
val LightSecondary = Color(0xFFF5F5F5)
val LightMuted = Color(0xFFF0F0F0)
val LightMutedForeground = Color(0xFF606060)
val LightSidebar = Color(0xFFFAFAFA)
val LightBorder = Color(0xFFE5E5E5)
val LightInput = Color(0xFFCACACA)
val LightDestructive = Color(0xFFE7000B)
val LightMention = Color(0xFF00822B)

// Dark (.dark) — brand green primary.
val DarkBackground = Color(0xFF111111)
val DarkForeground = Color(0xFFFAFAFA)
val DarkCard = Color(0xFF171717)
val DarkPrimary = Color(0xFF16DB65)
val DarkPrimaryForeground = Color(0xFF1F1F1F)
val DarkSecondary = Color(0xFF0D2818)
val DarkMuted = Color(0xFF262626)
val DarkMutedForeground = Color(0xFFA1A1A1)
// The web's border and input are white at 10% / 20%; these are those over the dark background.
val DarkBorder = Color(0xFF292929)
val DarkInput = Color(0xFF414141)
val DarkDestructive = Color(0xFFFF6467)
val DarkMention = Color(0xFF45E77A)

// Post action colours, same as the web (Tailwind v4 red-500 / green-500).
val LikeRed = Color(0xFFFB2C36)
val RepostGreen = Color(0xFF00C950)
