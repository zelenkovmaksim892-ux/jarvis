package com.jarvis.assistant

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PcPairingPayloadTest {
    private fun payload(
        endpoint: String = "https://jarvis-pc-pc.example.ts.net/jarvis-pc",
        expiresAt: Long = 1_000_180,
    ) = JSONObject()
        .put("protocol", "jarvis-pc-pairing-v1")
        .put("endpoint", endpoint)
        .put("pairing_secret", "A".repeat(43))
        .put("expires_at", expiresAt)
        .put("computer_name", "Workstation")
        .toString()

    @Test
    fun acceptsValidPrivateHttpsPairingPayload() {
        val parsed = PcPairingPayload.parse(payload(), nowSeconds = 1_000_000)
        assertEquals("https://jarvis-pc-pc.example.ts.net/jarvis-pc", parsed.endpoint)
        assertEquals("Workstation", parsed.computerName)
    }

    @Test
    fun rejectsPlainHttp() {
        assertThrows(IllegalArgumentException::class.java) {
            PcPairingPayload.parse(payload(endpoint = "http://jarvis-pc-pc.example.ts.net/jarvis-pc"), nowSeconds = 1_000_000)
        }
    }

    @Test
    fun rejectsNonTailnetHost() {
        assertThrows(IllegalArgumentException::class.java) {
            PcPairingPayload.parse(payload(endpoint = "https://example.com/jarvis-pc"), nowSeconds = 1_000_000)
        }
    }

    @Test
    fun rejectsExpiredPairingCode() {
        assertThrows(IllegalArgumentException::class.java) {
            PcPairingPayload.parse(payload(expiresAt = 999_999), nowSeconds = 1_000_000)
        }
    }

    @Test
    fun rejectsUnexpectedEndpointPath() {
        assertThrows(IllegalArgumentException::class.java) {
            PcPairingPayload.parse(payload(endpoint = "https://jarvis-pc-pc.example.ts.net/"), nowSeconds = 1_000_000)
        }
    }
}
