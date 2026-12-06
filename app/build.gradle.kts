import java.time.Instant

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.cn.android.compose)
    alias(libs.plugins.cn.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "de.cologne.navigator"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.cologne.navigator"
        minSdk = 26
        targetSdk = 35
        versionCode = buildVersionCode()
        versionName = providers.gradleProperty("cn.versionName").get()
    }

    signingConfigs {
        // Fester Debug-Schlüssel im Repository: Lokale Builds und GitHub-Builds sind gleich signiert,
        // neue APKs lassen sich daher immer über die alte installieren. Nur für den Eigengebrauch.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            // Nur 64-Bit-ARM (praktisch alle Handys seit etwa 2017): spart rund 40 MB nativen Code der Karte
            ndk { abiFilters += "arm64-v8a" }
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                // Vollständige Fehlermeldung im CI-Log (z. B. welche waitFor-Bedingung scheiterte)
                it.testLogging {
                    events("failed")
                    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":core:data"))
    implementation(project(":core:map"))
    implementation(project(":feature:home"))
    implementation(project(":feature:journey"))
    implementation(project(":feature:departures"))
    implementation(project(":feature:lines"))
    implementation(project(":feature:alerts"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    debugImplementation(platform(libs.androidx.compose.bom))
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

/**
 * Versionsnummer = Minuten seit 1.1.2026. Steigt mit jedem Build, damit Android ein Update nie als
 * Downgrade ablehnt; passt bis ins Jahr 6000 in einen Int.
 */
fun buildVersionCode(): Int {
    val start = Instant.parse("2026-01-01T00:00:00Z").epochSecond
    return ((Instant.now().epochSecond - start) / 60).toInt().coerceAtLeast(1)
}
