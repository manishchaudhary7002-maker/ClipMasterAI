
package com.clipmasterai.app

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import kotlin.math.roundToInt

object AudioExtractor {

    fun extractClipAudio(
        context: Context,
        uri: Uri,
        startMs: Long,
        endMs: Long,
        outputFile: File
    ) {
        require(startMs >= 0 && endMs > startMs) {
            "Invalid clip range"
        }

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)

            var audioTrack = -1

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)

                if (mime?.startsWith("audio/") == true) {
                    audioTrack = i
                    break
                }
            }

            require(audioTrack >= 0) {
                "No audio track found"
            }

            extractor.selectTrack(audioTrack)

            val inputFormat = extractor.getTrackFormat(audioTrack)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: error("Audio format unavailable")

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            extractor.seekTo(
                startMs * 1000,
                MediaExtractor.SEEK_TO_PREVIOUS_SYNC
            )

            var sampleRate = 0
            var channels = 0
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            var inputDone = false
            var outputDone = false

            val info = MediaCodec.BufferInfo()
            val samples = ArrayList<Short>()

            while (!outputDone) {

                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(10000)

                    if (inputIndex >= 0) {
                        val inputBuffer =
                            decoder.getInputBuffer(inputIndex)
                                ?: error("Input buffer unavailable")

                        val sampleTime = extractor.sampleTime

                        if (sampleTime < 0 ||
                            sampleTime >= endMs * 1000
                        ) {
                            decoder.queueInputBuffer(
                                inputIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val size = extractor.readSampleData(
                                inputBuffer, 0
                            )

                            if (size < 0) {
                                decoder.queueInputBuffer(
                                    inputIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    size,
                                    sampleTime,
                                    0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                val outputIndex = decoder.dequeueOutputBuffer(
                    info, 10000
                )

                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = decoder.outputFormat
                        sampleRate = format.getInteger(
                            MediaFormat.KEY_SAMPLE_RATE
                        )
                        channels = format.getInteger(
                            MediaFormat.KEY_CHANNEL_COUNT
                        )
                        pcmEncoding = if (
                            format.containsKey(
                                MediaFormat.KEY_PCM_ENCODING
                            )
                        ) {
                            format.getInteger(
                                MediaFormat.KEY_PCM_ENCODING
                            )
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                    }

                    outputIndex >= 0 -> {
                        val buffer = decoder.getOutputBuffer(outputIndex)

                        if (buffer != null && info.size > 0) {
                            val rate = if (sampleRate > 0) sampleRate
                                else inputFormat.getInteger(
                                    MediaFormat.KEY_SAMPLE_RATE
                                )

                            val channelCount = if (channels > 0) channels
                                else inputFormat.getInteger(
                                    MediaFormat.KEY_CHANNEL_COUNT
                                )

                            val bytesPerSample = when (pcmEncoding) {
                                AudioFormat.ENCODING_PCM_16BIT -> 2
                                AudioFormat.ENCODING_PCM_FLOAT -> 4
                                AudioFormat.ENCODING_PCM_8BIT -> 1
                                else -> error("Unsupported PCM format")
                            }

                            val frameCount = info.size /
                                (channelCount * bytesPerSample)

                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            buffer.order(ByteOrder.LITTLE_ENDIAN)

                            for (frame in 0 until frameCount) {
                                val timeUs = info.presentationTimeUs +
                                    frame * 1_000_000L / rate

                                if (timeUs < startMs * 1000 ||
                                    timeUs >= endMs * 1000
                                ) {
                                    when (pcmEncoding) {
                                        AudioFormat.ENCODING_PCM_16BIT ->
                                            buffer.position(
                                                buffer.position() +
                                                    channelCount * 2
                                            )
                                        AudioFormat.ENCODING_PCM_FLOAT ->
                                            buffer.position(
                                                buffer.position() +
                                                    channelCount * 4
                                            )
                                        AudioFormat.ENCODING_PCM_8BIT ->
                                            buffer.position(
                                                buffer.position() +
                                                    channelCount
                                            )
                                    }
                                    continue
                                }

                                var total = 0L

                                repeat(channelCount) {
                                    val value = when (pcmEncoding) {
                                        AudioFormat.ENCODING_PCM_16BIT ->
                                            buffer.short.toInt()

                                        AudioFormat.ENCODING_PCM_FLOAT ->
                                            (buffer.float.coerceIn(-1f, 1f) *
                                                32767f).roundToInt()

                                        else ->
                                            ((buffer.get().toInt() and 0xFF) - 128) * 256
                                    }

                                    total += value
                                }

                                samples.add(
                                    (total / channelCount).toInt()
                                        .coerceIn(-32768, 32767)
                                        .toShort()
                                )
                            }
                        }

                        if (info.flags and
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        ) {
                            outputDone = true
                        }

                        decoder.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }

            require(sampleRate > 0 && samples.isNotEmpty()) {
                "No audio samples found in selected range"
            }

            val source = samples.toShortArray()
            val outputCount = (
                source.size.toLong() * 16000L / sampleRate
            ).toInt()

            require(outputCount > 0) {
                "Audio is too short"
            }

            outputFile.parentFile?.mkdirs()

            FileOutputStream(outputFile).use { stream ->
                for (i in 0 until outputCount) {
                    val position = i.toDouble() *
                        sampleRate / 16000.0

                    val left = position.toInt()
                        .coerceIn(0, source.lastIndex)

                    val right = (left + 1)
                        .coerceAtMost(source.lastIndex)

                    val fraction = position - left

                    val value = (
                        source[left] * (1.0 - fraction) +
                        source[right] * fraction
                    ).roundToInt().coerceIn(-32768, 32767)

                    stream.write(value and 0xFF)
                    stream.write((value shr 8) and 0xFF)
                }
            }

        } finally {
            try {
                decoder?.stop()
            } catch (_: Exception) {}

            try {
                decoder?.release()
            } catch (_: Exception) {}

            extractor.release()
        }
    }
}
