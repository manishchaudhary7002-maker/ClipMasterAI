
package com.clipmasterai.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

object SpeechModelManager {

    private const val HINDI_URL =
        "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip"

    private const val ENGLISH_URL =
        "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    enum class Language {
        HINDI, ENGLISH
    }

    fun isModelDownloaded(
        context: Context,
        language: Language
    ): Boolean {
        return modelDirectory(context, language)
            .resolve("am/final.mdl")
            .exists()
    }

    fun modelPath(
        context: Context,
        language: Language
    ): String {
        val directory = modelDirectory(context, language)

        require(directory.resolve("am/final.mdl").exists()) {
            "Speech model is not downloaded"
        }

        return directory.absolutePath
    }

    suspend fun downloadModel(
        context: Context,
        language: Language,
        onProgress: (Int) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {

        val target = modelDirectory(context, language)
        val parent = target.parentFile ?: error("Invalid model directory")

        parent.mkdirs()

        if (target.resolve("am/final.mdl").exists()) {
            onProgress(100)
            return@withContext target
        }

        val url = when (language) {
            Language.HINDI -> HINDI_URL
            Language.ENGLISH -> ENGLISH_URL
        }

        val zipFile = File(parent, "model_download.zip")
        val temporary = File(parent, "model_extract")

        try {
            val connection = URL(url).openConnection()
                as HttpURLConnection

            connection.connectTimeout = 20000
            connection.readTimeout = 30000
            connection.instanceFollowRedirects = true

            try {
                connection.connect()

                if (connection.responseCode !in 200..299) {
                    error("Model download failed: ${connection.responseCode}")
                }

                val total = connection.contentLengthLong

                connection.inputStream.use { input ->
                    FileOutputStream(zipFile).use { output ->
                        val buffer = ByteArray(8192)
                        var downloaded = 0L

                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break

                            output.write(buffer, 0, count)
                            downloaded += count

                            if (total > 0) {
                                onProgress(
                                    (downloaded * 100 / total)
                                        .toInt().coerceIn(0, 100)
                                )
                            }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }

            temporary.deleteRecursively()
            temporary.mkdirs()

            ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break

                    val output = File(temporary, entry.name)
                    val root = temporary.canonicalPath + File.separator

                    require(
                        output.canonicalPath.startsWith(root) ||
                            output.canonicalPath == temporary.canonicalPath
                    ) {
                        "Invalid model archive"
                    }

                    if (entry.isDirectory) {
                        output.mkdirs()
                    } else {
                        output.parentFile?.mkdirs()
                        FileOutputStream(output).use { fileOutput ->
                            zip.copyTo(fileOutput)
                        }
                    }

                    zip.closeEntry()
                }
            }

            val extractedModel = temporary.walkTopDown()
                .firstOrNull {
                    it.isDirectory &&
                        it.resolve("am/final.mdl").exists()
                } ?: error("Model files are incomplete")

            target.deleteRecursively()

            if (!extractedModel.renameTo(target)) {
                extractedModel.copyRecursively(target, overwrite = true)
            }

            require(target.resolve("am/final.mdl").exists()) {
                "Model installation failed"
            }

            onProgress(100)
            target

        } finally {
            zipFile.delete()
            temporary.deleteRecursively()
        }
    }

    private fun modelDirectory(
        context: Context,
        language: Language
    ): File {
        val name = when (language) {
            Language.HINDI -> "vosk-hindi"
            Language.ENGLISH -> "vosk-english"
        }

        return File(context.filesDir, "speech-models/$name")
    }
}
