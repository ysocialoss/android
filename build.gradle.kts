// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // Not applied: AGP 9 compiles Kotlin itself. Declaring the plugin here makes it use this Kotlin
    // version instead of the one AGP bundles.
    alias(libs.plugins.kotlin.android) apply false
}