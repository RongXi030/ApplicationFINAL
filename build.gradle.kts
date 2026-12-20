// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.google.services) apply false
    // AGP 9 內建 Kotlin 編譯；這行只指定 Kotlin 版本（Firebase 需要 2.4 以上）
    alias(libs.plugins.kotlin.android) apply false
}