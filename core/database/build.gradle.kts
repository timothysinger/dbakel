plugins {
    alias(libs.plugins.cn.android.library)
    alias(libs.plugins.cn.hilt)
}

android { namespace = "de.cologne.navigator.core.database" }

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    api(project(":core:model"))
    api(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
}
