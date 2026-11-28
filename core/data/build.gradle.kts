plugins {
    alias(libs.plugins.cn.android.library)
    alias(libs.plugins.cn.hilt)
}

android { namespace = "de.cologne.navigator.core.data" }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
}
