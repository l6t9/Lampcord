package me.lampu.lampcord.shared.update

import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.utils.AndroidContextProvider
import java.io.File

actual fun installUpdate(
    target: UpdateTarget,
    downloadedFile: String,
    version: String,
): InstallResult {
    if (target != UpdateTarget.ANDROID) return InstallResult.Unsupported("Not an Android build")

    val context = AndroidContextProvider.applicationContext
    val apk = File(downloadedFile)
    if (!apk.isFile) return InstallResult.Failed("The downloaded build is missing")

    val method = runCatching { UpdateInstallMethod.valueOf(Settings.shared.updateInstallMethod) }.getOrDefault(UpdateInstallMethod.SYSTEM)
    if (method != UpdateInstallMethod.SYSTEM) {
        val ok = PrivilegedInstaller.install(method, context.packageName, apk)
        return if (ok) InstallResult.Started else InstallResult.Failed("Privileged install failed")
    }

    return runCatching {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val callback = PendingIntent.getBroadcast(
                context,
                sessionId,
                Intent(context, UpdateInstallReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(callback.intentSender)
        }
        InstallResult.Started
    }.getOrElse {
        // Fallback for environments where session installer is unavailable.
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallResult.Started
        }.getOrElse { e -> InstallResult.Failed(e.message ?: "The installer could not be started") }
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
