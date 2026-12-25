package us.trmnl.companion.core.model

import kotlinx.serialization.Serializable

/**
 * Immutable build and version metadata exposed to UI screens without leaking `:app`'s `BuildConfig`.
 */
@Serializable
data class AppBuildInfo(
    val versionName: String,
    val versionCode: Int,
    val buildType: String,
    val gitCommitSha: String,
)
