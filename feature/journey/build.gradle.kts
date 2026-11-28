plugins {
    alias(libs.plugins.cn.android.feature)
}

android { namespace = "de.cologne.navigator.feature.journey" }

dependencies {
    implementation(project(":core:map"))
}
