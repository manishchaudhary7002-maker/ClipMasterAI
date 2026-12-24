package com.clipmasterai.app

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows

class SemanticSceneClientTest {
    @Test
    fun blankTranscriptIsRejected() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            SemanticSceneClient.analyze("https://example.com", "   ")
        }
        assertEquals("Transcript is required.", error.message)
    }

    @Test
    fun oversizedTranscriptIsRejected() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            SemanticSceneClient.analyze("https://example.com", "a".repeat(16_001))
        }
        assertEquals("Transcript is too long.", error.message)
    }

    @Test
    fun insecureEndpointIsRejectedBeforeNetworkRequest() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            SemanticSceneClient.analyze("http://example.com", "hello")
        }
        assertEquals("Semantic AI endpoint must use HTTPS.", error.message)
    }
}
