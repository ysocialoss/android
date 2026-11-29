package cc.ysocial.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import cc.ysocial.android.navigation.MainScreen
import cc.ysocial.android.settings.AppearanceSettings
import cc.ysocial.android.settings.isDark
import cc.ysocial.android.ui.theme.YsocialTheme

// Same scrims enableEdgeToEdge() uses by default for 3-button navigation.
private val LightNavScrim = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DarkNavScrim = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appearance = AppearanceSettings(applicationContext)
        setContent {
            val dark = appearance.isDark()
            // Status and nav bar icons follow the app's theme, not the system's.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    ) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LightNavScrim, DarkNavScrim) { dark },
                )
                onDispose {}
            }
            YsocialTheme(darkTheme = dark, oledBlack = appearance.oledDark) {
                MainScreen(appearance = appearance)
            }
        }
    }
}
