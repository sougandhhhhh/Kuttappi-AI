package com.daykeeper.voice.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

sealed class RecordingResult {
    data class Success(val wavFile: File) : RecordingResult()
    data object NoSpeech : RecordingResult()
    data class Error(val message: String) : RecordingResult()
}

@Singleton
class AudioRecorder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val sampleRate = 16_000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val shouldStop = AtomicBoolean(false)

    fun stop() {
        shouldStop.set(true)
    }

    /**
     * Walkie-talkie recording: records continuously until [stop] is called on finger release.
     * No silence timeout cuts the user off mid-sentence.
     */
    @SuppressLint("MissingPermission")
    suspend fun recordWhileHeld(
        onAmplitude: (Float) -> Unit,
        maxDurationMs: Long = 60_000L
    ): RecordingResult = withContext(Dispatchers.IO) {
        shouldStop.set(false)
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBuf <= 0) {
            return@withContext RecordingResult.Error("Audio recording not supported on this device")
        }

        val bufferSize = maxOf(minBuf * 2, 4096)
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize
            )
        } catch (e: Exception) {
            return@withContext RecordingResult.Error("Unable to access microphone")
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return@withContext RecordingResult.Error("Microphone failed to initialize")
        }

        val pcmOut = ByteArrayOutputStream()
        val readBuf = ShortArray(bufferSize / 2)
        val startTime = System.currentTimeMillis()
        var speechDetected = false

        try {
            record.startRecording()
            while (isActive && !shouldStop.get()) {
                val read = record.read(readBuf, 0, readBuf.size)
                if (read > 0) {
                    var sumSq = 0.0
                    val byteChunk = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until read) {
                        val s = readBuf[i]
                        byteChunk.putShort(s)
                        val norm = s / 32768.0
                        sumSq += norm * norm
                    }
                    pcmOut.write(byteChunk.array())

                    val rms = sqrt(sumSq / read).toFloat().coerceIn(0f, 1f)
                    val displayAmp = (rms * 5f).coerceIn(0f, 1f)
                    onAmplitude(displayAmp)

                    if (rms >= 0.02f) {
                        speechDetected = true
                    }
                    if ((System.currentTimeMillis() - startTime) >= maxDurationMs) {
                        break
                    }
                }
            }
        } catch (e: Exception) {
            return@withContext RecordingResult.Error("Recording failed: ${e.message}")
        } finally {
            onAmplitude(0f)
            runCatching { record.stop() }
            record.release()
        }

        val elapsedMs = System.currentTimeMillis() - startTime
        // Ignore accidental quick taps under 350ms or empty audio
        if (elapsedMs < 350L || (!speechDetected && pcmOut.size() < sampleRate / 2)) {
            return@withContext RecordingResult.NoSpeech
        }

        val wavFile = File(context.cacheDir, "kuttappi_utterance_${System.currentTimeMillis()}.wav")
        return@withContext try {
            writeWav(wavFile, pcmOut.toByteArray(), sampleRate, 1, 16)
            RecordingResult.Success(wavFile)
        } catch (e: Exception) {
            RecordingResult.Error("Failed to prepare audio")
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun recordUtterance(
        onAmplitude: (Float) -> Unit,
        maxDurationMs: Long = 15_000L,
        initialSilenceTimeoutMs: Long = 7_000L,
        endSilenceMs: Long = 1_400L,
        speechThreshold: Float = 0.035f
    ): RecordingResult = withContext(Dispatchers.IO) {
        shouldStop.set(false)
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBuf <= 0) {
            return@withContext RecordingResult.Error("Audio recording not supported on this device")
        }

        val bufferSize = maxOf(minBuf * 2, 4096)
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize
            )
        } catch (e: Exception) {
            return@withContext RecordingResult.Error("Unable to access microphone")
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return@withContext RecordingResult.Error("Microphone failed to initialize")
        }

        val pcmOut = ByteArrayOutputStream()
        val readBuf = ShortArray(bufferSize / 2)
        val startTime = System.currentTimeMillis()
        var speechDetected = false
        var lastSpeechTime = startTime

        try {
            record.startRecording()
            while (isActive && !shouldStop.get()) {
                val read = record.read(readBuf, 0, readBuf.size)
                if (read > 0) {
                    var sumSq = 0.0
                    val byteChunk = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until read) {
                        val s = readBuf[i]
                        byteChunk.putShort(s)
                        val norm = s / 32768.0
                        sumSq += norm * norm
                    }
                    pcmOut.write(byteChunk.array())

                    val rms = sqrt(sumSq / read).toFloat().coerceIn(0f, 1f)
                    val displayAmp = (rms * 5f).coerceIn(0f, 1f)
                    onAmplitude(displayAmp)

                    val now = System.currentTimeMillis()
                    if (rms >= speechThreshold) {
                        speechDetected = true
                        lastSpeechTime = now
                    } else if (speechDetected && (now - lastSpeechTime) >= endSilenceMs) {
                        break
                    } else if (!speechDetected && (now - startTime) >= initialSilenceTimeoutMs) {
                        break
                    }
                    if ((now - startTime) >= maxDurationMs) {
                        break
                    }
                }
            }
        } catch (e: Exception) {
            return@withContext RecordingResult.Error("Recording failed: ${e.message}")
        } finally {
            onAmplitude(0f)
            runCatching { record.stop() }
            record.release()
        }

        if (!speechDetected && pcmOut.size() < sampleRate) {
            return@withContext RecordingResult.NoSpeech
        }

        val wavFile = File(context.cacheDir, "kuttappi_utterance_${System.currentTimeMillis()}.wav")
        return@withContext try {
            writeWav(wavFile, pcmOut.toByteArray(), sampleRate, 1, 16)
            RecordingResult.Success(wavFile)
        } catch (e: Exception) {
            RecordingResult.Error("Failed to prepare audio")
        }
    }

    private fun writeWav(file: File, pcmData: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort()) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }
        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(pcmData)
        }
    }
}
