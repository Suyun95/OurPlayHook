// 只 apply AGP，不引 Kotlin / KSP 插件。
plugins {
    alias(libs.plugins.android.application) apply false
}
