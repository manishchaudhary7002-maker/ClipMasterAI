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

    @Test
    fun endpointWithEmbeddedCredentialsIsRejected() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            SemanticSceneClient.analyze("https://user:password@example.com/api", "hello")
        }
        assertEquals("Semantic AI endpoint URL is invalid.", error.message)
    }

    @Test
    fun endpointWithFragmentIsRejected() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            SemanticSceneClient.analyze("https://example.com/api#secret", "hello")
        }
        assertEquals("Semantic AI endpoint URL is invalid.", error.message)
    }
}
