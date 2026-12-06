package me.lampu.lampcord.shared.sounds

import java.io.BufferedInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineEvent

actual fun previewAppSound(sound: AppSound) {
    runCatching {
        val stream = AppSound::class.java.classLoader?.getResourceAsStream("sounds/${sound.asset}") ?: return
        val audio = AudioSystem.getAudioInputStream(BufferedInputStream(stream))
        val clip = AudioSystem.getClip()
        clip.addLineListener { event ->
            if (event.type == LineEvent.Type.STOP || event.type == LineEvent.Type.CLOSE) {
                runCatching { clip.close() }
                runCatching { audio.close() }
            }
        }
        clip.open(audio)
        clip.start()
    }
}
