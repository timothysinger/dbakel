plugins {
    alias(libs.plugins.cn.android.library)
    alias(libs.plugins.cn.android.compose)
}

android { namespace = "de.cologne.navigator.core.map" }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(libs.maplibre.android)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
