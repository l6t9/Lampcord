package me.lampu.lampcord.shared.utils

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.lampu.lampcord.shared.api.httpClientEngine
import me.lampu.lampcord.shared.settings.IconPack
import me.lampu.lampcord.shared.ui.icons.ThemePacks
import me.lampu.lampcord.shared.ui.icons.knownDiscordAssets

sealed interface IconPackBundleState {
    data object NotInstalled : IconPackBundleState
    data object Installed : IconPackBundleState
    data class Downloading(val done: Int, val total: Int) : IconPackBundleState
    data class Failed(val message: String) : IconPackBundleState
}

object IconPackBundleManager {
    private val _states = mutableMapOf<IconPack, MutableStateFlow<IconPackBundleState>>()
    private val installedCache = mutableMapOf<IconPack, Boolean>()
    private val client by lazy { HttpClient(httpClientEngine()) }

    fun state(pack: IconPack): StateFlow<IconPackBundleState> =
        _states.getOrPut(pack) { MutableStateFlow(if (isInstalled(pack)) IconPackBundleState.Installed else IconPackBundleState.NotInstalled) }.asStateFlow()

    private fun mutableState(pack: IconPack) =
        _states.getOrPut(pack) { MutableStateFlow(if (isInstalled(pack)) IconPackBundleState.Installed else IconPackBundleState.NotInstalled) }

    fun isInstalled(pack: IconPack): Boolean {
        installedCache[pack]?.let { return it }
        val themePack = ThemePacks.forPack(pack) ?: return false
        val installed = checkInternalFileExists("icon_packs/${themePack.id}/.complete")
        installedCache[pack] = installed
        return installed
    }

    fun remove(pack: IconPack) {
        val themePack = ThemePacks.forPack(pack) ?: return
        deleteInternalDirectory("icon_packs/${themePack.id}")
        installedCache[pack] = false
        mutableState(pack).value = IconPackBundleState.NotInstalled
    }

    suspend fun install(pack: IconPack) {
        val themePack = ThemePacks.forPack(pack) ?: return
        val assets = knownDiscordAssets.toList()
        val total = assets.size
        mutableState(pack).value = IconPackBundleState.Downloading(0, total)
        try {
            withContext(Dispatchers.IO) {
                val sem = Semaphore(8)
                var done = 0
                val progressMutex = Mutex()
                var failures = 0
                coroutineScope {
                    assets.map { assetName ->
                        async {
                            sem.withPermit {
                                val file = "$assetName${themePack.suffix}.png"
                                val path = "icon_packs/${themePack.id}/$file"
                                if (!checkInternalFileExists(path)) {
                                    val url = "${themePack.load}design/components/Icon/native/redesign/generated/images/$file"
                                    val ok = runCatching {
                                        val bytes = client.get(url).bodyAsBytes()
                                        writeInternalBytes(path, bytes)
                                    }.isSuccess
                                    if (!ok) progressMutex.withLock { failures++ }
                                }
                                val current = progressMutex.withLock {
                                    done++
                                    done
                                }
                                if (current % 25 == 0 || current == total) {
                                    mutableState(pack).value = IconPackBundleState.Downloading(current, total)
                                    me.lampu.lampcord.shared.notifications.PackDownloadNotifier.showProgress(
                                        "icon_${pack.name}",
                                        "Downloading ${pack.name.lowercase().replace('_', ' ')} icons",
                                        "$current / $total",
                                        current,
                                        total
                                    )
                                }
                            }
                        }
                    }.awaitAll()
                }
                if (failures > 0) {
                    throw IllegalStateException("Failed to download $failures icons")
                }
            }
            writeInternalBytes("icon_packs/${themePack.id}/.complete", "1".encodeToByteArray())
            installedCache[pack] = true
            mutableState(pack).value = IconPackBundleState.Installed
            me.lampu.lampcord.shared.notifications.PackDownloadNotifier.showComplete(
                "icon_${pack.name}",
                "Icon pack downloaded",
                "${pack.name.lowercase().replace('_', ' ')} is ready offline"
            )
        } catch (e: Exception) {
            mutableState(pack).value = IconPackBundleState.Failed(e.message ?: "Download failed")
            me.lampu.lampcord.shared.notifications.PackDownloadNotifier.showFailed(
                "icon_${pack.name}",
                "Icon pack download failed",
                e.message ?: "Download failed"
            )
        }
    }
}
