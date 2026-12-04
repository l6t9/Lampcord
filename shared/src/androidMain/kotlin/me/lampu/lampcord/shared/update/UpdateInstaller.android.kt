package me.lampu.lampcord.shared.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.utils.AndroidContextProvider

actual fun installUpdate(
    target: UpdateTarget,
    downloadedFile: String,
    version: String,
): InstallResult {
    if (target != UpdateTarget.ANDROID) return InstallResult.Unsupported("Not an Android build")
    val context = AndroidContextProvider.applicationContext
    return runBlocking {
        AndroidUpdateInstallManager.install(context, downloadedFile)
    }
}

actual suspend fun selectUpdateInstallMethod(method: String): String {
    val requested = runCatching { UpdateInstallMethod.valueOf(method) }.getOrDefault(UpdateInstallMethod.SYSTEM)
    val access = PrivilegedInstaller.requestAccess(requested)
    if (access != PrivilegedAccess.GRANTED) return "DENIED:$access"
    val context = AndroidContextProvider.applicationContext
    if (requested != UpdateInstallMethod.SYSTEM) {
        withContext(Dispatchers.IO) { PrivilegedInstaller.claimInstaller(requested, context.packageName) }
    }
    Settings.shared.updateInstallMethod = requested.name
    return "OK"
}
