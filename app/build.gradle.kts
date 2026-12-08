import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "cc.ysocial.android"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "cc.ysocial.android"
        // ../shared needs 24.
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // API base URL. Debug defaults to the API on this PC, reached from a USB or wireless-adb device
    // through `adb reverse tcp:3100 tcp:3100`. Override with `ysocial.apiUrl=` in local.properties.
    val localApiUrl = rootProject.file("local.properties").takeIf { it.exists() }
        ?.let { file -> Properties().apply { file.inputStream().use(::load) }.getProperty("ysocial.apiUrl") }

    // Release signing from android/keystore.properties (gitignored). Without it, release is unsigned.
    val keystoreProps = rootProject.file("keystore.properties").takeIf { it.exists() }
        ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

    signingConfigs {
        create("release") {
            keystoreProps?.let {
                storeFile = file(it.getProperty("storeFile"))
                storePassword = it.getProperty("storePassword")
                keyAlias = it.getProperty("keyAlias")
                keyPassword = it.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_URL", "\"${localApiUrl ?: "http://localhost:3100"}\"")
        }
        release {
            buildConfigField("String", "API_URL", "\"https://ysocial.cc\"")
            if (keystoreProps != null) signingConfig = signingConfigs.getByName("release")
            optimization {
                enable = true
                // Not kotlin.** or kotlinx.**: making them package-private breaks Ktor at startup
                // (IllegalAccessError on kotlin.text.p in release).
                packageScope = setOf("androidx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    // Avatars. AVIF uploads decode on Android 12+; older versions show the default avatar.
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.gif)
    implementation(libs.icons.lucide)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.ysocial.shared)
    implementation(libs.ktor.client.core)
    implementation(libs.androidx.browser)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}