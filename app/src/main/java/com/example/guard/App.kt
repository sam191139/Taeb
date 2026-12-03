package com.example.guard

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.guard.boot.WatchdogWorker
import com.example.guard.data.Prefs
import com.example.guard.guard.DeviceOwnerPolicy
import com.example.guard.vpn.Blocklist

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Blocklist.loadAsync(this)
        createNotificationChannels()

        if (DeviceOwnerPolicy.isDeviceOwner(this)) {
            DeviceOwnerPolicy.apply(this)
        }

        WatchdogWorker.schedule(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return

            val vpnChannel = NotificationChannel(
                CHANNEL_VPN,
                "Protection active",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent status while DNS filtering is active"
                setShowBadge(false)
            }

            val alertChannel = NotificationChannel(
                CHANNEL_ALERT,
                "Protection alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when protection is disabled or tampered with"
            }

            nm.createNotificationChannel(vpnChannel)
            nm.createNotificationChannel(alertChannel)
        }
    }

    companion object {
        const val CHANNEL_VPN = "guard_vpn_channel"
        const val CHANNEL_ALERT = "guard_alert_channel"
    }
}
