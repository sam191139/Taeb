package com.example.guard.guard

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.os.UserManager
import android.provider.Settings

object DeviceOwnerPolicy {

    private val RESTRICTIONS = buildList {
        add(UserManager.DISALLOW_CONFIG_VPN)
        add(UserManager.DISALLOW_APPS_CONTROL)
        add(UserManager.DISALLOW_FACTORY_RESET)
        add(UserManager.DISALLOW_SAFE_BOOT)
        add(UserManager.DISALLOW_DEBUGGING_FEATURES)
        add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
        add(UserManager.DISALLOW_ADD_USER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(UserManager.DISALLOW_CONFIG_PRIVATE_DNS)
        }
        // Intentionally omitting DISALLOW_MODIFY_ACCOUNTS so the user can still sign into Google accounts
    }

    fun isDeviceOwner(context: Context): Boolean {
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return false
        return dpm.isDeviceOwnerApp(context.packageName)
    }

    fun apply(context: Context) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return
        if (!dpm.isDeviceOwnerApp(context.packageName)) return
        val admin = AdminReceiver.componentName(context)

        try {
            dpm.setUninstallBlocked(admin, context.packageName, true)
        } catch (_: Exception) {
        }

        try {
            // Lockdown = no internet if VPN is not active
            dpm.setAlwaysOnVpnPackage(admin, context.packageName, true)
        } catch (_: Exception) {
        }

        for (restriction in RESTRICTIONS) {
            try {
                dpm.addUserRestriction(admin, restriction)
            } catch (_: Exception) {
            }
        }

        try {
            dpm.setGlobalSetting(admin, "private_dns_mode", "off")
        } catch (_: Exception) {
        }

        // Suspend any installed VPN/Tor/Proxy bypass apps
        val installedBypass = TamperCheck.findInstalledBypassApps(context)
        if (installedBypass.isNotEmpty()) {
            try {
                dpm.setPackagesSuspended(admin, installedBypass.toTypedArray(), true)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Mandatory Strict Mode exit path: removes all restrictions and clears Device Owner.
     * Should only be invoked after PIN verification + cooldown expiry.
     */
    @Suppress("DEPRECATION")
    fun releaseDeviceOwner(context: Context) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return
        if (!dpm.isDeviceOwnerApp(context.packageName)) return
        val admin = AdminReceiver.componentName(context)

        for (restriction in RESTRICTIONS) {
            try {
                dpm.clearUserRestriction(admin, restriction)
            } catch (_: Exception) {
            }
        }

        val installedBypass = TamperCheck.findInstalledBypassApps(context)
        if (installedBypass.isNotEmpty()) {
            try {
                dpm.setPackagesSuspended(admin, installedBypass.toTypedArray(), false)
            } catch (_: Exception) {
            }
        }

        try {
            dpm.setAlwaysOnVpnPackage(admin, null, false)
        } catch (_: Exception) {
        }

        try {
            dpm.setUninstallBlocked(admin, context.packageName, false)
        } catch (_: Exception) {
        }

        try {
            dpm.clearDeviceOwnerApp(context.packageName)
        } catch (_: Exception) {
        }
    }
}
