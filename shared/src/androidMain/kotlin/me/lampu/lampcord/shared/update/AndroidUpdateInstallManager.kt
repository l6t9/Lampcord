package me.lampu.lampcord.shared.update

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import me.lampu.lampcord.shared.settings.Settings
import java.io.File
import java.lang.ref.WeakReference

object AndroidUpdateInstallManager {
    private const val CHANNEL_ID = "updates"
    private const val INSTALL_PROMPT_NOTIFICATION_ID = 1402
    private const val INSTALL_RESULT_NOTIFICATION_ID = 1401

    @Volatile private var foregroundActivityRef: WeakReference<Activity>? = null
    @Volatile private var activeSessionId: Int = -1
    @Volatile private var ignoredSessionIds: Set<Int> = emptySet()

    private val _installing = MutableStateFlow(false)
    val installing: StateFlow<Boolean> = _installing.asStateFlow()

    fun setForegroundActivity(activity: Activity?, active: Boolean) {
        val act = activity
        if (active && act != null) {
            foregroundActivityRef = WeakReference(act)
        } else if (!active && foregroundActivityRef?.get() === act) {
            foregroundActivityRef = null
        }
    }

    fun installMethod(): UpdateInstallMethod =
        runCatching { UpdateInstallMethod.valueOf(Settings.shared.updateInstallMethod) }.getOrDefault(UpdateInstallMethod.SYSTEM)

    suspend fun install(context: Context, downloadedFile: String): InstallResult = withContext(Dispatchers.IO) {
        val apk = File(downloadedFile)
        if (!apk.isFile) return@withContext InstallResult.Failed("The downloaded build is missing")
        val method = installMethod()
        try {
            if (method != UpdateInstallMethod.SYSTEM) {
                _installing.value = true
                val ok = PrivilegedInstaller.install(method, context.packageName, apk)
                _installing.value = false
                return@withContext if (ok) InstallResult.Started else InstallResult.Failed("Privileged install failed")
            }

            cancelInstallPromptNotification(context)
            cancelInstallResultNotification(context)
            val installer = context.packageManager.packageInstaller
            val staleIds = installer.mySessions.mapTo(mutableSetOf()) { it.sessionId }
            ignoredSessionIds = staleIds
            activeSessionId = -1
            staleIds.forEach { staleId -> runCatching { installer.abandonSession(staleId) } }

            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apk.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            val sessionId = installer.createSession(params)
            activeSessionId = sessionId
            _installing.value = true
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
        } catch (e: Exception) {
            _installing.value = false
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                _installing.value = false
                InstallResult.Started
            }.getOrElse {
                _installing.value = false
                InstallResult.Failed(e.message ?: "The installer could not be started")
            }
        }
    }

    internal fun launchConfirmationPrompt(context: Context, confirm: Intent, sessionId: Int): Boolean {
        if (isStaleSession(sessionId)) return true
        val foreground = foregroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
        if (foreground != null && runCatching { foreground.startActivity(confirm) }.isSuccess) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val started = runCatching { context.startActivity(Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            if (started) return true
        }
        return notifyInstallPrompt(context, confirm)
    }

    internal fun abandonPendingSession(context: Context, sessionId: Int) {
        if (sessionId < 0) return
        ignoredSessionIds = ignoredSessionIds + sessionId
        runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
    }

    internal fun onInstallFinished(context: Context?, success: Boolean, sessionId: Int, message: String?) {
        if (isStaleSession(sessionId)) return
        activeSessionId = -1
        _installing.value = false
        context?.let { cancelInstallPromptNotification(it) }
        if (!success && context != null) {
            notifyInstallFailure(context, message)
        }
    }

    internal fun onInstallAborted(context: Context?, sessionId: Int) {
        if (isStaleSession(sessionId)) return
        activeSessionId = -1
        _installing.value = false
        context?.let {
            cancelInstallPromptNotification(it)
            if (sessionId >= 0) runCatching { it.packageManager.packageInstaller.abandonSession(sessionId) }
        }
    }

    internal fun onPackageReplaced(context: Context) {
        activeSessionId = -1
        _installing.value = false
        cancelInstallPromptNotification(context)
        cancelInstallResultNotification(context)
    }

    private fun isStaleSession(sessionId: Int): Boolean {
        if (sessionId < 0) return false
        if (sessionId in ignoredSessionIds) return true
        return activeSessionId >= 0 && sessionId != activeSessionId
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Updates", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun notifyInstallPrompt(context: Context, confirm: Intent): Boolean {
        ensureChannel(context)
        val pendingIntent = PendingIntent.getActivity(
            context, INSTALL_PROMPT_NOTIFICATION_ID, confirm,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Update ready to install")
            .setContentText("Tap to continue installing the update.")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(INSTALL_PROMPT_NOTIFICATION_ID, notification)
        return true
    }

    private fun cancelInstallPromptNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(INSTALL_PROMPT_NOTIFICATION_ID)
    }

    private fun cancelInstallResultNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(INSTALL_RESULT_NOTIFICATION_ID)
    }

    private fun notifyInstallFailure(context: Context, message: String?) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Update install failed")
            .setContentText(message ?: "The update could not be installed.")
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(INSTALL_RESULT_NOTIFICATION_ID, notification)
    }
}
