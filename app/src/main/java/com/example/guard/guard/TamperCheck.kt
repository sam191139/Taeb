package com.example.guard.guard

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.provider.Settings
import com.example.guard.data.Prefs
import java.io.BufferedReader
import java.io.InputStreamReader

object TamperCheck {

    enum class IssueType {
        VPN_OFF,
        ACCESSIBILITY_OFF,
        DEVICE_ADMIN_OFF,
        PRIVATE_DNS_BYPASS,
        OTHER_VPN_ACTIVE,
        ADB_ENABLED
    }

    data class ProtectionStatus(
        val isProtected: Boolean,
        val primaryIssue: IssueType?,
        val issueTitle: String?,
        val issueDetail: String?,
        val isStrictMode: Boolean,
        val isPaused: Boolean,
        val installedBypassApps: List<String>
    )

    fun evaluate(context: Context): ProtectionStatus {
        val strict = DeviceOwnerPolicy.isDeviceOwner(context)
        val paused = Prefs.isTemporarilyPaused()
        val bypassApps = findInstalledBypassApps(context)

        val vpnActive = Prefs.isVpnRunning
        val otherVpn = !vpnActive && isAnyVpnTransportActive(context)
        val privateDnsBypass = isPrivateDnsBypassActive(context)
        val adminActive = isDeviceAdminActive(context)
        val accessibilityActive = isAccessibilityEnabled(context)
        val adbEnabled = !strict && isAdbEnabled(context)

        val issue: Triple<IssueType, String, String>? = when {
            otherVpn -> Triple(
                IssueType.OTHER_VPN_ACTIVE,
                "Another VPN is Active",
                "Disconnect the other VPN so Taeb can protect your device."
            )
            privateDnsBypass -> Triple(
                IssueType.PRIVATE_DNS_BYPASS,
                "Private DNS Bypass Detected",
                "Set Private DNS to Off or Automatic so Taeb can filter DNS."
            )
            !vpnActive && !paused -> Triple(
                IssueType.VPN_OFF,
                "DNS Protection is Off",
                "Tap below to restore the Taeb DNS filter immediately."
            )
            !adminActive && !strict -> Triple(
                IssueType.DEVICE_ADMIN_OFF,
                "Uninstall Protection is Off",
                "Re-enable Taeb as a Device Admin to prevent removal."
            )
            !accessibilityActive -> Triple(
                IssueType.ACCESSIBILITY_OFF,
                "Taeb Tamper Guard is Off",
                "Re-enable Taeb in Accessibility settings to lock settings."
            )
            adbEnabled -> Triple(
                IssueType.ADB_ENABLED,
                "USB Debugging is On",
                "Disable USB debugging in Developer options so Taeb cannot be removed via ADB."
            )
            else -> null
        }

        return ProtectionStatus(
            isProtected = issue == null && !paused,
            primaryIssue = issue?.first,
            issueTitle = issue?.second,
            issueDetail = issue?.third,
            isStrictMode = strict,
            isPaused = paused,
            installedBypassApps = bypassApps
        )
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return false
        return dpm.isAdminActive(AdminReceiver.componentName(context))
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val expected = ComponentName(context, GuardAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any {
            it.equals(expected, ignoreCase = true) ||
                it.endsWith("/.guard.GuardAccessibilityService", ignoreCase = true)
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isAdbEnabled(context: Context): Boolean {
        return try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Exception) {
            false
        }
    }

    fun isPrivateDnsBypassActive(context: Context): Boolean {
        return try {
            val mode = Settings.Global.getString(context.contentResolver, "private_dns_mode")
            val specifier = Settings.Global.getString(context.contentResolver, "private_dns_specifier")
            mode.equals("hostname", ignoreCase = true) ||
                (!specifier.isNullOrBlank() && !mode.equals("off", ignoreCase = true))
        } catch (_: Exception) {
            false
        }
    }

    fun isAnyVpnTransportActive(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        return cm.allNetworks.any { network ->
            val caps = cm.getNetworkCapabilities(network)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
    }

    fun findInstalledBypassApps(context: Context): List<String> {
        val pm = context.packageManager
        val found = mutableListOf<String>()
        try {
            context.assets.open("bypass_apps.txt").use { input ->
                BufferedReader(InputStreamReader(input)).useLines { lines ->
                    lines.forEach { raw ->
                        val pkg = raw.trim()
                        if (pkg.isNotEmpty() && !pkg.startsWith("#")) {
                            try {
                                pm.getPackageInfo(pkg, 0)
                                found.add(pkg)
                            } catch (_: PackageManager.NameNotFoundException) {
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return found
    }
}
