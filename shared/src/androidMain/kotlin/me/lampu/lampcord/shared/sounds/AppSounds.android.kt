package me.lampu.lampcord.shared.sounds

import android.media.MediaPlayer
import me.lampu.lampcord.shared.utils.AndroidContextProvider

actual fun previewAppSound(sound: AppSound) {
    runCatching {
        val context = AndroidContextProvider.applicationContext
        val stream = AppSound::class.java.classLoader?.getResourceAsStream("sounds/${sound.asset}") ?: return
        val file = java.io.File.createTempFile("lampcord_sound_", ".wav", context.cacheDir)
        file.outputStream().use { out -> stream.copyTo(out) }
        val mp = MediaPlayer()
        mp.setDataSource(file.absolutePath)
        mp.prepare()
        mp.setOnCompletionListener {
            runCatching { it.release() }
            runCatching { file.delete() }
        }
        mp.start()
    }
}
