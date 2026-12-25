package us.trmnl.companion.core.model

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Parsed pairing parameters from a QR code or deep link:
 * `trmnlcompanion://pair?code=XXXX-XXXX&api=https%3A%2F%2Fcompanion.trmnl.us`
 */
data class ParsedPairingLink(
    val code: String,
    val apiBaseUrl: String,
)

object PairingLinkParser {
    private val alphanumericRegex = Regex("^[A-Z0-9]{8}$")

    /**
     * Parses a QR code payload or deep-link URI.
     * Returns `null` if the URI is not a valid `trmnlcompanion://pair` link or has an invalid code/URL.
     */
    fun parseDeepLink(
        raw: String,
        allowHttp: Boolean = false,
    ): ParsedPairingLink? {
        val trimmed = raw.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals(CompanionDefaults.PAIR_DEEP_LINK_SCHEME, ignoreCase = true)) return null
        if (!uri.host.equals(CompanionDefaults.PAIR_DEEP_LINK_HOST, ignoreCase = true)) return null

        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val rawCode = params["code"] ?: return null
        val normalizedCode = normalizeCode(rawCode) ?: return null

        val rawApi = params["api"]
        val apiBaseUrl =
            if (rawApi.isNullOrBlank()) {
                CompanionDefaults.DEFAULT_BASE_URL
            } else {
                normalizeBaseUrl(rawApi, allowHttp = allowHttp) ?: return null
            }

        return ParsedPairingLink(
            code = normalizedCode,
            apiBaseUrl = apiBaseUrl,
        )
    }

    /**
     * Normalizes an 8-character pairing code (strips hyphens/spaces, uppercases) and formats as `XXXX-XXXX`.
     * Returns `null` if the stripped code does not contain exactly 8 alphanumeric characters.
     */
    fun normalizeCode(raw: String): String? {
        val stripped =
            raw
                .uppercase()
                .replace("-", "")
                .replace(" ", "")
                .trim()
        if (!alphanumericRegex.matches(stripped)) return null
        return "${stripped.substring(0, 4)}-${stripped.substring(4, 8)}"
    }

    /**
     * Validates and normalizes an API base URL (must be `https://`, or `http://` when [allowHttp] is true)
     * with a trailing slash suitable for Retrofit/OkHttp.
     */
    fun normalizeBaseUrl(
        raw: String,
        allowHttp: Boolean = false,
    ): String? {
        val trimmed = raw.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val validScheme = scheme == "https" || (allowHttp && scheme == "http")
        if (!validScheme || uri.host.isNullOrBlank()) return null

        val normalized = trimmed.trimEnd('/') + "/"
        return normalized
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        return rawQuery
            .split("&")
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) {
                    null
                } else {
                    val key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                    val value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                    key to value
                }
            }.toMap()
    }
}
