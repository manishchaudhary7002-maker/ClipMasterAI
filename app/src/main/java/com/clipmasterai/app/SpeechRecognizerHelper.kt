
package com.clipmasterai.app

import android.content.Context
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

class SpeechRecognizerHelper(
    private val context: Context
) {
    private var model: Model? = null

    fun loadModel(modelPath: String) {
        model = Model(modelPath)
    }

    fun recognize(audioFile: File): String {
        val loadedModel = model
            ?: throw IllegalStateException("Speech model not loaded")

        val recognizer = Recognizer(loadedModel, 16000.0f)
        recognizer.setWords(true)

        return try {
            audioFile.inputStream().buffered().use { input ->
                val buffer = ByteArray(4096)

                while (true) {
                    val bytesRead = input.read(buffer)
                    if (bytesRead <= 0) break

                    recognizer.acceptWaveForm(buffer, bytesRead)
                }

                recognizer.finalResult
            }
        } finally {
            recognizer.close()
        }
    }

    fun close() {
        model?.close()
        model = null
    }
}
