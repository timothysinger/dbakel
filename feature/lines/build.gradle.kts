plugins {
    alias(libs.plugins.cn.android.feature)
}

android { namespace = "de.cologne.navigator.feature.lines" }

dependencies {
    implementation(project(":core:map"))
}
