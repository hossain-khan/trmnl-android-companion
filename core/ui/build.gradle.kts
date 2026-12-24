plugins {
    alias(libs.plugins.companion.android.library)
    alias(libs.plugins.companion.android.compose)
}

android {
    namespace = "us.trmnl.companion.core.ui"
}

dependencies {
    api(projects.core.model)
    implementation(libs.compose.highlight)
    implementation(libs.kotlinx.serialization.json)
}
