import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Version code: the android repo's commit count, so every committed build is newer than the last.
// Override with -Pysocial.versionCode=N to rebuild without a new commit.
val gitVersionCode: Int = providers.gradleProperty("ysocial.versionCode").orNull?.toIntOrNull()
    ?: runCatching {
        providers.exec {
            commandLine("git", "rev-list", "--count", "HEAD")
            workingDir = rootProject.projectDir
        }.standardOutput.asText.get().trim().toInt()
    }.getOrDefault(1)

val localProps = rootProject.file("local.properties").takeIf { it.exists() }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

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
        versionCode = gitVersionCode
        versionName = "0.1.$gitVersionCode"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // API base URL. Debug defaults to the API on this PC, reached from a USB or wireless-adb device
    // through `adb reverse tcp:3100 tcp:3100`. Override with `ysocial.apiUrl=` in local.properties.
    val localApiUrl = localProps?.getProperty("ysocial.apiUrl")

    // Forced update for test builds: release checks this manifest and blocks the app while a newer
    // build is listed. For the public release, set the default to "" (or `ysocial.updateManifestUrl=`
    // in local.properties) and the check disappears.
    val updateManifestUrl = localProps?.getProperty("ysocial.updateManifestUrl")
        ?: "https://raw.githubusercontent.com/ysocialoss/android-testing-releases/main/latest.json"

    // The app's own changelog ("What's new"), kept with the builds in the releases repo. Debug reads
    // it too, so the popup can be tried; point it elsewhere with `ysocial.changelogUrl=`.
    val changelogUrl = localProps?.getProperty("ysocial.changelogUrl")
        ?: "https://raw.githubusercontent.com/ysocialoss/android-testing-releases/main/changelog.json"
    defaultConfig.buildConfigField("String", "CHANGELOG_URL", "\"$changelogUrl\"")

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
            // Same key as release when there is one, so a debug build installs over the release
            // build on a phone (and the other way round) without uninstalling it first.
            if (keystoreProps != null) signingConfig = signingConfigs.getByName("release")
            buildConfigField("String", "API_URL", "\"${localApiUrl ?: "http://localhost:3100"}\"")
            buildConfigField("String", "UPDATE_MANIFEST_URL", "\"\"")
        }
        release {
            buildConfigField("String", "API_URL", "\"https://ysocial.cc\"")
            buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$updateManifestUrl\"")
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
    implementation(libs.coil.svg)
    implementation(libs.telephoto.zoomable.image.coil3)
    implementation(libs.icons.lucide)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.ysocial.shared)
    implementation(libs.ktor.client.core)
    implementation(libs.androidx.browser)
    // Tink's Android build instead: the other brings a second protobuf, which clashes with LiveKit's.
    implementation(libs.unifiedpush.connector) { exclude(group = "com.google.crypto.tink", module = "tink") }
    implementation(libs.tink.android)
    implementation(libs.unifiedpush.fcm)
    implementation(libs.livekit.android)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}