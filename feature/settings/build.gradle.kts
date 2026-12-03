plugins {
    alias(libs.plugins.cn.android.feature)
}

android { namespace = "de.cologne.navigator.feature.settings" }

dependencies {
    implementation(project(":core:map"))
}
