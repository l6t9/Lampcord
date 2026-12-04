package me.lampu.lampcord.shared.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import me.lampu.lampcord.shared.utils.AndroidContextProvider

actual object PackDownloadNotifier {
    private const val CHANNEL_ID = "lampcord_pack_downloads"
    private const val NOTIF_BASE = 0x2000_0000
    private const val NOTIF_MASK = 0x0FFF_FFFF

    private fun notifId(packId: String): Int = NOTIF_BASE or (packId.hashCode() and NOTIF_MASK)

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val context = AndroidContextProvider.applicationContext
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Pack downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progress for icon and emoji pack downloads"
                setSound(null, null)
            }
        )
    }

    actual fun showProgress(packId: String, title: String, text: String, done: Int, total: Int) {
        val context = AndroidContextProvider.applicationContext
        ensureChannel()
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (total > 0) builder.setProgress(total, done.coerceIn(0, total), false)
        else builder.setProgress(0, 0, true)
        try {
            NotificationManagerCompat.from(context).notify(notifId(packId), builder.build())
        } catch (_: SecurityException) {}
    }

    actual fun showComplete(packId: String, title: String, text: String) {
        val context = AndroidContextProvider.applicationContext
        ensureChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setOngoing(false)
            .setProgress(0, 0, false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        try { NotificationManagerCompat.from(context).notify(notifId(packId), notification) } catch (_: SecurityException) {}
    }

    actual fun showFailed(packId: String, title: String, text: String) {
        val context = AndroidContextProvider.applicationContext
        ensureChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setOngoing(false)
            .setProgress(0, 0, false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        try { NotificationManagerCompat.from(context).notify(notifId(packId), notification) } catch (_: SecurityException) {}
    }

    actual fun cancel(packId: String) {
        val context = AndroidContextProvider.applicationContext
        try { NotificationManagerCompat.from(context).cancel(notifId(packId)) } catch (_: SecurityException) {}
    }
}
