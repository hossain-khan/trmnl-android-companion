plugins {
    alias(libs.plugins.companion.android.library)
    alias(libs.plugins.companion.metro)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "us.trmnl.companion.core.network"
    testFixtures.enable = true
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.security)

    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
}
