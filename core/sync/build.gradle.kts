plugins {
    alias(libs.plugins.companion.android.library)
    alias(libs.plugins.companion.metro)
}

android {
    namespace = "us.trmnl.companion.core.sync"
    testFixtures.enable = true
}

dependencies {
    api(projects.core.model)
    api(libs.circuit.foundation)
    implementation(projects.core.network)
    implementation(projects.core.security)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    testFixturesApi(libs.kotlinx.coroutines.core)

    testImplementation(testFixtures(projects.core.network))
    testImplementation(testFixtures(projects.core.security))
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
}
