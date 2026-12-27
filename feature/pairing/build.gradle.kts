plugins {
    alias(libs.plugins.companion.android.library)
    alias(libs.plugins.companion.android.compose)
    alias(libs.plugins.companion.metro)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "us.trmnl.companion.feature.pairing"
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.network)
    implementation(projects.core.security)
    implementation(projects.core.sync)
    implementation(projects.core.ui)

    implementation(libs.circuit.foundation)
    implementation(libs.circuit.serialization)
    implementation(libs.play.services.code.scanner)

    testImplementation(testFixtures(projects.core.network))
    testImplementation(testFixtures(projects.core.security))
    testImplementation(testFixtures(projects.core.sync))
    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.circuit.test)
    testImplementation(libs.kotlinx.coroutines.test)
}
