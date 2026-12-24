package com.clipmasterai.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Thin client for ClipMaster AI's Cloudflare semantic scene endpoint.
 *
 * Call analyze() from a background thread. The endpoint must be HTTPS.
 * No API key or shared secret is stored in the APK.
 */
object SemanticSceneClient {
    data class Scene(
        val sceneTitle: String,
        val visualQuery: String,
        val mood: String,
        val startSec: Double,
        val endSec: Double,
        val reason: String,
        val confidence: Double
    )

    fun analyze(
        endpoint: String,
        transcript: String,
        wordsJson: String? = null,
        durationSec: Double? = null
    ): List<Scene> {
        require(transcript.isNotBlank()) { "Transcript is required." }
        require(transcript.length <= 16_000) { "Transcript is too long." }

        val url = URL(endpoint)
        require(url.protocol.equals("https", ignoreCase = true)) {
            "Semantic AI endpoint must use HTTPS."
        }

        val request = JSONObject().put("transcript", transcript)
        if (!wordsJson.isNullOrBlank()) {
            val words = try {
                JSONArray(wordsJson)
            } catch (_: Exception) {
                JSONArray()
            }
            request.put("words", words)
        }
        if (durationSec != null && durationSec > 0) {
            request.put("durationSec", durationSec)
        }

        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }

        try {
            connection.outputStream.use { output ->
                output.write(request.toString().toByteArray(Charsets.UTF_8))
            }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = try {
                    JSONObject(responseText).optString("error", "Semantic AI request failed ($status).")
                } catch (_: Exception) {
                    "Semantic AI request failed ($status)."
                }
                throw IllegalStateException(message)
            }

            val response = JSONObject(responseText)
            val array = response.optJSONArray("scenes")
                ?: throw IllegalStateException("Semantic AI returned no scene list.")
            val scenes = mutableListOf<Scene>()
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val query = item.optString("visualQuery").trim()
                val start = item.optDouble("startSec", -1.0)
                val end = item.optDouble("endSec", -1.0)
                if (query.isEmpty() || start < 0 || end <= start) continue
                scenes += Scene(
                    sceneTitle = item.optString("sceneTitle", query),
                    visualQuery = query,
                    mood = item.optString("mood", "neutral"),
                    startSec = start,
                    endSec = end,
                    reason = item.optString("reason", ""),
                    confidence = item.optDouble("confidence", 0.5).coerceIn(0.0, 1.0)
                )
                if (scenes.size == 8) break
            }
            return scenes.sortedBy { it.startSec }
        } finally {
            connection.disconnect()
        }
    }
}
