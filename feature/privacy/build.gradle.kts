plugins {
    alias(libs.plugins.companion.android.library)
    alias(libs.plugins.companion.android.compose)
    alias(libs.plugins.companion.metro)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "us.trmnl.companion.feature.privacy"
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.ui)
    implementation(libs.circuit.foundation)
    implementation(libs.circuit.serialization)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.circuit.test)
    testImplementation(libs.kotlinx.coroutines.test)
}
