plugins {
    alias(libs.plugins.cn.android.library)
    alias(libs.plugins.cn.android.compose)
}

android { namespace = "de.cologne.navigator.core.ui" }

dependencies {
    api(project(":core:model"))
    testImplementation(libs.junit)
}
