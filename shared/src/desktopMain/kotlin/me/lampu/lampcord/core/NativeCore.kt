package me.lampu.lampcord.core

import java.nio.file.Files
import java.nio.file.Path

object NativeCore {
    @Volatile
    private var loaded = false
    private var loadError: Throwable? = null

    fun load(): Boolean {
        if (loaded) return true
        synchronized(this) {
            if (loaded) return true
            val err = loadError
            if (err != null) return false
            return runCatching {
                val explicit = System.getProperty("lampcord.core.lib")
                if (!explicit.isNullOrBlank()) {
                    System.load(Path.of(explicit).toAbsolutePath().toString())
                } else {
                    val name = System.mapLibraryName("lampcord_core")
                    val cwd = Path.of("").toAbsolutePath()
                    val candidates = listOf(
                        cwd.resolve("rust/crates/lampcord-core/target/release/$name"),
                        cwd.resolve("rust/crates/lampcord-core/target/debug/$name"),
                    )
                    val found = candidates.firstOrNull { Files.exists(it) }
                    if (found != null) System.load(found.toString()) else System.loadLibrary("lampcord_core")
                }
                loaded = true
                true
            }.getOrElse {
                loadError = it
                false
            }
        }
    }

    fun available(): Boolean = load()

    @JvmStatic external fun ping(): Int
    @JvmStatic external fun parseMessageId(json: String): Long
    @JvmStatic external fun parseMessagesBatch(json: String): Int
    @JvmStatic external fun computeUnreadJson(json: String): Long
}
