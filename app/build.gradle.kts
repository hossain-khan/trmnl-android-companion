import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import dev.zacsweers.metro.gradle.ExperimentalMetroGradleApi

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlinx.kover)
    alias(libs.plugins.metro)
    alias(libs.plugins.kotlinter)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "us.trmnl.companion"
    compileSdk {
        version =
            release(libs.versions.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
            }
    }

    defaultConfig {
        // Distinct from namespace (`us.trmnl.companion`) to align the Play Store package ID
        // with the other TRMNL Android apps:
        // - https://play.google.com/store/apps/details?id=ink.trmnl.android
        // - https://play.google.com/store/apps/details?id=ink.trmnl.android.buddy
        applicationId = "ink.trmnl.android.companion"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 17
        versionName = "0.10.0"

        val gitCommitSha =
            providers
                .exec {
                    commandLine("git", "rev-parse", "--short", "HEAD")
                    isIgnoreExitValue = true
                }.standardOutput
                .asText
                .map { output -> output.trim().ifBlank { "unknown" } }
                .getOrElse("unknown")
        buildConfigField("String", "GIT_COMMIT_SHA", "\"$gitCommitSha\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("../keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val keystoreFile =
                System.getenv("KEYSTORE_FILE")?.let { rootProject.file(it) }
                    ?: file("../keystore/debug.keystore")
            val keystorePassword = System.getenv("KEYSTORE_PASSWORD") ?: "android"
            val keyAliasValue = System.getenv("KEY_ALIAS") ?: "androiddebugkey"
            val keyPasswordValue = keystorePassword

            storeFile = keystoreFile
            storePassword = keystorePassword
            keyAlias = keyAliasValue
            keyPassword = keyPasswordValue
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        disable += "Instantiatable"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"
        }
    }
}

roborazzi {
    outputDir.set(file("src/test/snapshots"))
    @OptIn(ExperimentalRoborazziApi::class)
    generateComposePreviewRobolectricTests {
        enable = true
        packages = listOf("us.trmnl.companion")
        includePrivatePreviews = true
        robolectricConfig =
            mapOf(
                "sdk" to "[35]",
                "qualifiers" to "RobolectricDeviceQualifiers.Pixel7",
            )
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
        allWarningsAsErrors.set(true)
    }
}

kover {
    reports {
        filters {
            excludes {
                androidGeneratedClasses()
                classes(
                    "*$$$*",
                    "*_Factory*",
                    "*Factory$*",
                    "*Serializer*",
                    "*Circuit*",
                    "*.ui.theme.*",
                    "*.ui.components.*",
                    "*ScreenKt*",
                    "*ContentKt*",
                    "*OverlayKt*",
                    "*ArtworkKt*",
                    "*SheetKt*",
                    "*PreviewKt*",
                    "*ComposableSingletons*",
                    "*.di.*",
                    "*Module",
                    "*Activity*",
                    "*Application*",
                )
                annotatedBy(
                    "androidx.compose.runtime.Composable",
                    "androidx.compose.runtime.ComposableTarget",
                    "androidx.compose.ui.tooling.preview.Preview",
                    "*Composable",
                    "*Preview",
                    "javax.annotation.processing.Generated",
                )
            }
        }
    }
}

dependencies {
    kover(projects.core.model)
    kover(projects.core.security)
    kover(projects.core.network)
    kover(projects.core.sync)
    kover(projects.core.ui)
    kover(projects.feature.dashboard)
    kover(projects.feature.pairing)
    kover(projects.feature.privacy)
    kover(projects.source.healthConnect)
    kover(projects.source.screenTime)

    implementation(projects.core.model)
    implementation(projects.core.security)
    implementation(projects.core.network)
    implementation(projects.core.sync)
    implementation(projects.core.ui)

    implementation(projects.feature.dashboard)
    implementation(projects.feature.pairing)
    implementation(projects.feature.privacy)

    implementation(projects.source.healthConnect)
    implementation(projects.source.screenTime)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.tooling.preview)

    implementation(libs.circuit.foundation)
    implementation(libs.circuit.overlay)
    implementation(libs.circuit.serialization)
    implementation(libs.circuitx.gestureNav)
    implementation(libs.circuitx.overlays)

    implementation(libs.metrox.android)
    implementation(libs.androidx.work)

    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.truth)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    debugImplementation(libs.androidx.ui.test.manifest)
    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.circuit.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.compose.preview.scanner.support)
    testImplementation(libs.composable.preview.scanner.android)
}

@OptIn(ExperimentalMetroGradleApi::class)
metro {
    generateContributionProviders.set(true)
    enableCircuitCodegen.set(true)
}
