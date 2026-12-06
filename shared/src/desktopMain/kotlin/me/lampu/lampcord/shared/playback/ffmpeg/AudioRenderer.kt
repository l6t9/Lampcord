package me.lampu.lampcord.shared.playback.ffmpeg

import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.FloatControl
import kotlin.math.log10

class AudioRenderer(
    private val audioFormat: AudioFormat,
) {
    private val sink: AudioSink = LinuxAudioOutput.open(
        format = audioFormat,
        bufferSize = (0.15 * audioFormat.sampleRate * audioFormat.frameSize).toInt()
    ).also { it.start() }

    private val masterGainControl: FloatControl? = sink.masterGainControl

    @Volatile
    private var volume = 1.0f

    @Volatile
    private var isPlaying = false

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private val safeLock = Object()

    init {
        isPlaying = true
    }

    fun writePcmData(data: ByteArray?) {
        if (data == null || data.isEmpty()) return
        if (!sink.isOpen || !isPlaying) return

        val currentVol = volume
        val processedData =
            if (masterGainControl == null && currentVol != 1.0f) {
                applyVolume(data, currentVol)
            } else {
                data
            }

        try {
            if (sink.isOpen && isPlaying) {
                sink.write(processedData, 0, processedData.size)
            }
        } catch (_: Exception) {
        }
    }

    private fun applyVolume(
        data: ByteArray,
        volume: Float,
    ): ByteArray {
        val originalBuffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val originalShorts = originalBuffer.asShortBuffer()

        val result = ByteArray(data.size)
        val resultBuffer = ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN)
        val resultShorts = resultBuffer.asShortBuffer()

        val limit = originalShorts.limit()
        for (i in 0 until limit) {
            val sample = originalShorts[i]
            val scaled = (sample * volume).toInt()
            val clamped = scaled.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            resultShorts.put(i, clamped.toShort())
        }
        return result
    }

    @Volatile
    private var positionAnchorMediaMs = 0L

    @Volatile
    private var positionAnchorLineFrame = 0L

    fun resetPosition(mediaMs: Long) {
        positionAnchorMediaMs = mediaMs
        positionAnchorLineFrame = sink.longFramePosition
    }

    fun getPlayedPositionMs(): Long {
        val sampleRate = audioFormat.sampleRate
        return if (sink.isOpen && sampleRate > 0f) {
            positionAnchorMediaMs + (sink.longFramePosition - positionAnchorLineFrame) * 1000L / sampleRate.toLong()
        } else {
            0L
        }
    }

    fun pause() {
        synchronized(safeLock) {
            isPlaying = false
            if (sink.isOpen && sink.isActive) {
                Thread {
                    try {
                        sink.stop()
                    } catch (_: Exception) {}
                }.start()
            }
        }
    }

    fun resume() {
        synchronized(safeLock) {
            isPlaying = true
            if (sink.isOpen && !sink.isActive) {
                Thread {
                    try {
                        sink.start()
                    } catch (_: Exception) {}
                }.start()
            }
        }
    }

    fun flush() {
        synchronized(safeLock) {
            if (sink.isOpen) {
                runCatching { sink.flush() }
            }
        }
    }

    fun setVolume(volume: Float) {
        val clampedVol = volume.coerceIn(0.0f, 1.0f)
        this.volume = clampedVol
        masterGainControl?.let { control ->
            try {
                if (clampedVol <= 0.0001f) {
                    control.value = control.minimum
                } else {
                    val dB = (20.0f * log10(clampedVol)).coerceIn(control.minimum, control.maximum)
                    control.value = dB
                }
            } catch (_: Exception) {

            }
        }
    }

    fun getVolume(): Float = this.volume

    fun isPlaying(): Boolean = this.isPlaying

    fun close() {
        synchronized(safeLock) {
            isPlaying = false
            if (sink.isOpen) {
                runCatching { sink.flush() }
                runCatching { sink.stop() }
                runCatching { sink.close() }
            }
        }
    }
}
