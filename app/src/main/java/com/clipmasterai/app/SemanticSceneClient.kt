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
        durationSec: Double? = null,
        clipStartSec: Double = 0.0
    ): List<Scene> {
        require(transcript.isNotBlank()) { "Transcript is required." }
        require(transcript.length <= 16_000) { "Transcript is too long." }

        val url = URL(endpoint)
        require(url.protocol.equals("https", ignoreCase = true)) {
            "Semantic AI endpoint must use HTTPS."
        }
        require(url.host.isNotBlank() && url.userInfo == null && url.ref == null) {
            "Semantic AI endpoint URL is invalid."
        }

        val request = JSONObject().put("transcript", transcript)
        if (!wordsJson.isNullOrBlank()) {
            val words = try {
                val source = JSONObject(wordsJson).optJSONArray("result") ?: JSONArray()
                JSONArray().also { normalized ->
                    for (index in 0 until source.length()) {
                        val item = source.optJSONObject(index) ?: continue
                        val start = item.optDouble("start", -1.0) - clipStartSec
                        val end = item.optDouble("end", -1.0) - clipStartSec
                        val word = item.optString("word", "").trim()
                        if (word.isNotEmpty() && start >= 0.0 && end >= start) {
                            normalized.put(JSONObject().put("word", word).put("start", start).put("end", end))
                        }
                    }
                }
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
            instanceFollowRedirects = false
            useCaches = false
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
            val responseText = stream?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 256 * 1024) {
                        throw IllegalStateException("Semantic AI response is too large.")
                    }
                    output.write(buffer, 0, count)
                }
                output.toString(Charsets.UTF_8.name())
            }.orEmpty()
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
