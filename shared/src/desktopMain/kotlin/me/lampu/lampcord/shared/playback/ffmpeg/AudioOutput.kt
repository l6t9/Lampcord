package me.lampu.lampcord.shared.playback.ffmpeg

import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.FloatControl
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.Mixer
import javax.sound.sampled.SourceDataLine

internal interface AudioSink {
    val isOpen: Boolean
    val isActive: Boolean
    val isRunning: Boolean
    val bufferSize: Int
    val longFramePosition: Long
    val masterGainControl: FloatControl? get() = null

    fun available(): Int

    fun write(
        data: ByteArray,
        offset: Int,
        length: Int,
    ): Int

    fun start()

    fun stop()

    fun flush()

    fun close()
}

internal class JavaSoundSink(
    private val line: SourceDataLine,
) : AudioSink {
    override val isOpen get() = line.isOpen
    override val isActive get() = line.isActive
    override val isRunning get() = line.isRunning
    override val bufferSize get() = line.bufferSize
    override val longFramePosition get() = line.longFramePosition
    override val masterGainControl: FloatControl?
        get() =
            if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                line.getControl(FloatControl.Type.MASTER_GAIN) as? FloatControl
            } else {
                null
            }

    override fun available() = line.available()

    override fun write(
        data: ByteArray,
        offset: Int,
        length: Int,
    ) = line.write(data, offset, length)

    override fun start() = line.start()
    override fun stop() = line.stop()
    override fun flush() = line.flush()
    override fun close() = line.close()
}

object LinuxAudioOutput {
    private val legacyOutput = AtomicBoolean(false)

    internal fun fallBack() {
        legacyOutput.set(true)
    }

    internal fun open(
        format: AudioFormat,
        bufferSize: Int,
        target: String? = null,
    ): AudioSink {
        if (System.getProperty("os.name").contains("Linux", ignoreCase = true) && !legacyOutput.get()) {
            try {
                return PipeWireAudioSink(format, bufferSize, target)
            } catch (_: LinkageError) {
                fallBack()
            } catch (_: Throwable) {
                fallBack()
            }
        }
        return JavaSoundSink(openAudioLine(format, bufferSize))
    }
}

internal fun openAudioLine(
    format: AudioFormat,
    bufferSize: Int,
): SourceDataLine =
    openAudioLine(
        format,
        bufferSize,
        System.getProperty("os.name"),
        System.getProperty(SourceDataLine::class.java.name),
        { AudioSystem.getMixerInfo().toList() },
        { mixer, info ->
            (if (mixer == null) AudioSystem.getLine(info) else AudioSystem.getMixer(mixer).getLine(info)) as SourceDataLine
        },
        Thread::sleep,
    )

internal fun openAudioLine(
    format: AudioFormat,
    bufferSize: Int,
    osName: String,
    configuredLine: String?,
    mixers: () -> List<Mixer.Info>,
    getLine: (Mixer.Info?, DataLine.Info) -> SourceDataLine,
    sleep: (Long) -> Unit,
): SourceDataLine {
    val info = DataLine.Info(SourceDataLine::class.java, format)
    var failure: Exception? = null
    for (attempt in 0..3) {
        if (attempt > 0) sleep(100L shl (attempt - 1))
        for (mixer in audioOutputMixers(osName, configuredLine, mixers())) {
            var line: SourceDataLine? = null
            var opened = false
            try {
                line = getLine(mixer, info)
                line.open(format, bufferSize)
                opened = true
                return line
            } catch (_: IllegalArgumentException) {
            } catch (error: LineUnavailableException) {
                failure = error
            } catch (error: SecurityException) {
                failure = error
            } finally {
                if (line != null && !opened) {
                    runCatching(line::close)
                }
            }
        }
    }
    val message = buildString {
        append("No usable audio output for $format")
        val name = System.getProperty("os.name").orEmpty()
        val version = System.getProperty("os.version").orEmpty()
        if (name.isNotEmpty() || version.isNotEmpty()) {
            append(" (os=$name $version)")
        }
    }
    throw LineUnavailableException(message).apply { failure?.let(::initCause) }
}

internal fun audioOutputMixers(
    osName: String,
    configuredLine: String?,
    mixers: List<Mixer.Info>,
): List<Mixer.Info?> {
    val requested = configuredLine?.takeIf { it.isNotBlank() }
    if (requested != null) {
        val match = mixers.find { it.name == requested } ?: return emptyList()
        return listOf(match)
    }
    val sinkMixers = mixers.filterNot(::looksLikeInputMixer)
    val preferred = if (osName.equals("Linux", ignoreCase = true)) sinkMixers + listOf<Mixer.Info?>(null) else listOf<Mixer.Info?>(null) + sinkMixers
    return preferred.distinctBy { it?.name ?: "<default>" }
}

private fun looksLikeInputMixer(info: Mixer.Info): Boolean {
    val text = "${info.name} ${info.description}".lowercase()
    return "capture" in text || "microphone" in text || "mic" in text || "monitor" in text || "input" in text
}
