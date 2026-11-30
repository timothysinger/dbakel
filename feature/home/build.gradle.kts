plugins {
    alias(libs.plugins.cn.android.feature)
}

android { namespace = "de.cologne.navigator.feature.home" }

dependencies {
    implementation(project(":core:map"))
}
