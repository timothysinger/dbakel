plugins {
    alias(libs.plugins.cn.android.library)
    alias(libs.plugins.cn.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "de.cologne.navigator.core.data" }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.ktor.client.okhttp)
}
