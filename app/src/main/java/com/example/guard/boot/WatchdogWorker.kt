package com.example.guard.boot

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.app.NotificationCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.guard.App
import com.example.guard.data.Prefs
import com.example.guard.guard.TamperCheck
import com.example.guard.ui.MainActivity
import com.example.guard.vpn.DnsVpnService
import java.util.concurrent.TimeUnit

class WatchdogWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        Prefs.init(applicationContext)
        if (!Prefs.isSetupComplete) return Result.success()
        if (Prefs.isTemporarilyPaused()) return Result.success()

        if (!Prefs.isVpnRunning) {
            val prepare = VpnService.prepare(applicationContext)
            if (prepare == null) {
                DnsVpnService.start(applicationContext)
            } else {
                showRestoreNotification("VPN permission missing — tap to re-enable Taeb.")
            }
        }

        val status = TamperCheck.evaluate(applicationContext)
        if (!status.isProtected && !status.isPaused) {
            showRestoreNotification(status.issueDetail ?: "Taeb protection needs attention.")
        }
        return Result.success()
    }

    private fun showRestoreNotification(message: String) {
        val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        val pi = PendingIntent.getActivity(
            applicationContext,
            2,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(applicationContext, App.CHANNEL_ALERT)
            .setContentTitle("Taeb Protection Inactive")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
        nm.notify(1003, notif)
    }

    companion object {
        private const val WORK_NAME = "guard_watchdog_periodic"

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<WatchdogWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
