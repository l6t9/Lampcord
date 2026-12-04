package me.lampu.lampcord.shared.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AndroidUpdateInstallManager.onPackageReplaced(context)
            return
        }
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm == null || !AndroidUpdateInstallManager.launchConfirmationPrompt(context, confirm, sessionId)) {
                    AndroidUpdateInstallManager.onInstallFinished(context, success = false, sessionId = sessionId, message = message)
                    AndroidUpdateInstallManager.abandonPendingSession(context, sessionId)
                }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AndroidUpdateInstallManager.onInstallAborted(context, sessionId)
            }
            else -> {
                AndroidUpdateInstallManager.onInstallFinished(
                    context = context,
                    success = status == PackageInstaller.STATUS_SUCCESS,
                    sessionId = sessionId,
                    message = message,
                )
            }
        }
    }
}
