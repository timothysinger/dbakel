plugins {
    alias(libs.plugins.cn.android.library)
    alias(libs.plugins.cn.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "de.cologne.navigator.core.network"
    buildFeatures { buildConfig = true }
    defaultConfig {
        // Gleiche Version wie die App (gradle.properties), für den User-Agent
        buildConfigField("String", "APP_VERSION", "\"${providers.gradleProperty("cn.versionName").get()}\"")
    }
}

dependencies {
    api(project(":core:model"))
    api(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.jsoup)
    testImplementation(libs.ktor.client.mock)
}
