package com.example.guard.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.example.guard.data.Prefs
import com.example.guard.guard.DeviceOwnerPolicy
import com.example.guard.vpn.DnsVpnService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        Prefs.init(context)
        if (DeviceOwnerPolicy.isDeviceOwner(context)) {
            DeviceOwnerPolicy.apply(context)
        }

        if (!Prefs.isSetupComplete) return

        WatchdogWorker.schedule(context)

        val prepare = VpnService.prepare(context)
        if (prepare == null) {
            DnsVpnService.start(context)
        }
    }
}
