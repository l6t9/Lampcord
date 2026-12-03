package me.lampu.lampcord.shared.utils

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import me.lampu.lampcord.shared.api.httpClientEngine
import me.lampu.lampcord.shared.model.NOTO_3D_CDN_BASE_URL
import me.lampu.lampcord.shared.model.TWEMOJI_CDN_BASE_URL
import me.lampu.lampcord.shared.settings.EmojiPack

sealed interface EmojiBundleState {
    data object NotInstalled : EmojiBundleState
    data object Installed : EmojiBundleState
    data class Downloading(val done: Int, val total: Int) : EmojiBundleState
    data class Failed(val message: String) : EmojiBundleState
}

object EmojiBundleManager {
    private val _states = mutableMapOf<EmojiPack, MutableStateFlow<EmojiBundleState>>()
    private val installedCache = mutableMapOf<EmojiPack, Boolean>()
    private val client by lazy { HttpClient(httpClientEngine()) }

    fun state(pack: EmojiPack): StateFlow<EmojiBundleState> =
        _states.getOrPut(pack) { MutableStateFlow(if (isInstalled(pack)) EmojiBundleState.Installed else EmojiBundleState.NotInstalled) }.asStateFlow()

    private fun mutableState(pack: EmojiPack) =
        _states.getOrPut(pack) { MutableStateFlow(if (isInstalled(pack)) EmojiBundleState.Installed else EmojiBundleState.NotInstalled) }

    fun isInstalled(pack: EmojiPack): Boolean {
        installedCache[pack]?.let { return it }
        val dir = dirName(pack) ?: return false
        val installed = checkInternalFileExists("$dir/.complete")
        installedCache[pack] = installed
        return installed
    }

    fun remove(pack: EmojiPack) {
        val dir = dirName(pack) ?: return
        deleteInternalDirectory(dir)
        installedCache[pack] = false
        mutableState(pack).value = EmojiBundleState.NotInstalled
    }

    suspend fun install(pack: EmojiPack) {
        val dir = dirName(pack) ?: return
        val all = EmojiIndex.getAllEmojis()
        if (all.isEmpty()) {
            mutableState(pack).value = EmojiBundleState.Failed("Emoji index not loaded")
            return
        }
        val unique = all.mapNotNull { it.name }.distinct()
        val total = unique.size
        mutableState(pack).value = EmojiBundleState.Downloading(0, total)
        try {
            withContext(Dispatchers.IO) {
                val sem = Semaphore(8)
                var done = 0
                val progressMutex = kotlinx.coroutines.sync.Mutex()
                coroutineScope {
                    unique.map { surrogate ->
                        async {
                            sem.withPermit {
                                val (fileName, url) = fileAndUrl(pack, surrogate) ?: return@withPermit
                                val path = "$dir/$fileName"
                                if (!checkInternalFileExists(path)) {
                                    val bytes = client.get(url).bodyAsBytes()
                                    writeInternalBytes(path, bytes)
                                }
                                val current = progressMutex.withLock {
                                    done++
                                    done
                                }
                                if (current % 25 == 0 || current == total) {
                                    mutableState(pack).value = EmojiBundleState.Downloading(current, total)
                                    me.lampu.lampcord.shared.notifications.PackDownloadNotifier.showProgress(
                                        "emoji_${pack.name}",
                                        "Downloading ${pack.label} emoji",
                                        "$current / $total",
                                        current,
                                        total
                                    )
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
            writeInternalBytes("$dir/.complete", "1".encodeToByteArray())
            installedCache[pack] = true
            mutableState(pack).value = EmojiBundleState.Installed
            me.lampu.lampcord.shared.notifications.PackDownloadNotifier.showComplete(
                "emoji_${pack.name}",
                "Emoji pack downloaded",
                "${pack.label} is ready offline"
            )
        } catch (e: Exception) {
            mutableState(pack).value = EmojiBundleState.Failed(e.message ?: "Download failed")
            me.lampu.lampcord.shared.notifications.PackDownloadNotifier.showFailed(
                "emoji_${pack.name}",
                "Emoji pack download failed",
                e.message ?: "Download failed"
            )
        }
    }

    private fun dirName(pack: EmojiPack): String? = when (pack) {
        EmojiPack.TWEMOJI -> "emoji_packs/twemoji"
        EmojiPack.NOTO_3D -> "emoji_packs/noto_3d"
        else -> null
    }

    private fun fileAndUrl(pack: EmojiPack, surrogate: String): Pair<String, String>? {
        val twemojiStr = surrogate.toTwemojiCodepoints() ?: return null
        return when (pack) {
            EmojiPack.TWEMOJI -> "$twemojiStr.png" to "$TWEMOJI_CDN_BASE_URL/$twemojiStr.png"
            EmojiPack.NOTO_3D -> {
                val name = "emoji_u${twemojiStr.replace("-", "_")}.png"
                name to "$NOTO_3D_CDN_BASE_URL/$name"
            }
            else -> null
        }
    }
}

private fun String.toTwemojiCodepoints(): String? {
    val twemojiCodepoints = mutableListOf<String>()
    val hasJoiner = contains('\u200D')
    var i = 0
    while (i < length) {
        val c1 = this[i]
        if (c1.isHighSurrogate() && i + 1 < length) {
            val c2 = this[i + 1]
            if (c2.isLowSurrogate()) {
                val codepoint = (c1.code - 0xD800 shl 10) + (c2.code - 0xDC00) + 0x10000
                twemojiCodepoints.add(codepoint.toString(16).lowercase())
                i += 2
                continue
            }
        }
        val hex = c1.code.toString(16).lowercase()
        if (c1.code != 0xFE0F || hasJoiner) {
            twemojiCodepoints.add(hex)
        }
        i++
    }
    if (twemojiCodepoints.isEmpty()) return null
    return twemojiCodepoints.joinToString("-").replace(
        "1f441-fe0f-200d-1f5e8-fe0f",
        "1f441-200d-1f5e8"
    )
}
