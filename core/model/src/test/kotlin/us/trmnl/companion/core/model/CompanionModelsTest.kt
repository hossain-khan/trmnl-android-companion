package us.trmnl.companion.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CompanionModelsTest {
    @Test
    fun `default base url points to wellbeing trmnl us`() {
        assertThat(CompanionDefaults.DEFAULT_BASE_URL).isEqualTo("https://companion.trmnl.us/")
        assertThat(CompanionDefaults.PAIR_DEEP_LINK_SCHEME).isEqualTo("trmnlcompanion")
        assertThat(CompanionDefaults.MAX_PAIR_PAYLOAD_BYTES).isEqualTo(1_024)
    }

    @Test
    fun `sync source ids expose expected api paths and payload limits`() {
        assertThat(SyncSourceId.HEALTH_CONNECT.apiPath).isEqualTo("health")
        assertThat(SyncSourceId.HEALTH_CONNECT.maxPayloadBytes).isEqualTo(4_096)
        assertThat(SyncSourceId.SCREEN_TIME.apiPath).isEqualTo("screen-time")
        assertThat(SyncSourceId.SCREEN_TIME.maxPayloadBytes).isEqualTo(2_048)
    }

    @Test
    fun `parses valid pairing deep link with custom api`() {
        val link =
            PairingLinkParser.parseDeepLink(
                "trmnlcompanion://pair?code=k7m9p2qr&api=https%3A%2F%2Fcompanion.trmnl.us",
            )
        assertThat(link).isEqualTo(
            ParsedPairingLink(
                code = "K7M9-P2QR",
                apiBaseUrl = "https://companion.trmnl.us/",
            ),
        )
    }

    @Test
    fun `rejects http api in production mode and allows in debug mode`() {
        val raw = "trmnlcompanion://pair?code=K7M9-P2QR&api=http%3A%2F%2F10.0.2.2%3A8787"
        assertThat(PairingLinkParser.parseDeepLink(raw, allowHttp = false)).isNull()
        assertThat(PairingLinkParser.parseDeepLink(raw, allowHttp = true)).isEqualTo(
            ParsedPairingLink(
                code = "K7M9-P2QR",
                apiBaseUrl = "http://10.0.2.2:8787/",
            ),
        )
    }

    @Test
    fun `normalizes manual 8-char pairing code and rejects invalid lengths`() {
        assertThat(PairingLinkParser.normalizeCode(" k7m9 p2qr ")).isEqualTo("K7M9-P2QR")
        assertThat(PairingLinkParser.normalizeCode("K7M9-P2Q")).isNull()
        assertThat(PairingLinkParser.normalizeCode("K7M9-P2Q!")).isNull()
    }

    @Test
    fun `normalizeBaseUrl enforces strict origin without userinfo query fragment or path`() {
        assertThat(PairingLinkParser.normalizeBaseUrl("https://Companion.TRMNL.us:8443/"))
            .isEqualTo("https://companion.trmnl.us:8443/")
        assertThat(PairingLinkParser.normalizeBaseUrl("https://user:pass@companion.trmnl.us")).isNull()
        assertThat(PairingLinkParser.normalizeBaseUrl("https://companion.trmnl.us?foo=bar")).isNull()
        assertThat(PairingLinkParser.normalizeBaseUrl("https://companion.trmnl.us#frag")).isNull()
        assertThat(PairingLinkParser.normalizeBaseUrl("https://companion.trmnl.us/custom/path")).isNull()
        assertThat(PairingLinkParser.normalizeBaseUrl("http://companion.trmnl.us", allowHttp = false)).isNull()
    }
}
