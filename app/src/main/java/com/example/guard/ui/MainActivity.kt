package com.example.guard.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.guard.data.Prefs
import com.example.guard.guard.AdminReceiver
import com.example.guard.guard.DeviceOwnerPolicy
import com.example.guard.guard.TamperCheck
import com.example.guard.vpn.DnsVpnService

class MainActivity : ComponentActivity() {

    private var refreshTick by mutableIntStateOf(0)
    private var isSetupComplete by mutableStateOf(false)
    private var isSessionUnlocked by mutableStateOf(false)

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            Prefs.isVpnRunning = true
            DnsVpnService.start(this)
        }
        refreshTick++
    }

    private val deviceAdminLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        isSetupComplete = Prefs.isSetupComplete
        isSessionUnlocked = com.example.guard.guard.PinManager.isUnlocked()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (DeviceOwnerPolicy.isDeviceOwner(this)) {
            DeviceOwnerPolicy.apply(this)
        }

        val colors = darkColorScheme(
            primary = Color(0xFF22C55E),
            onPrimary = Color(0xFF052E16),
            background = Color(0xFF111827),
            surface = Color(0xFF1F2937),
            error = Color(0xFFDC2626),
            onBackground = Color(0xFFF9FAFB),
            onSurface = Color(0xFFF9FAFB)
        )

        setContent {
            MaterialTheme(colorScheme = colors) {
                if (!isSetupComplete) {
                    SetupWizard(
                        refreshTick = refreshTick,
                        onRequestVpn = { requestVpn() },
                        onRequestAdmin = { requestDeviceAdmin() },
                        onOpenAccessibility = { openAccessibilitySettings() },
                        onOpenAppInfo = { openAppInfoSettings() },
                        onRequestBatteryOpt = { requestIgnoreBatteryOptimization() },
                        onFinishSetup = {
                            Prefs.isSetupComplete = true
                            isSetupComplete = true
                            ensureVpnStarted()
                            refreshTick++
                        }
                    )
                } else if (!isSessionUnlocked) {
                    PinScreen(
                        mode = PinActivity.MODE_GUARD_UNLOCK,
                        onVerified = {
                            com.example.guard.guard.PinManager.unlock(10)
                            isSessionUnlocked = true
                            refreshTick++
                        },
                        onCancel = { finish() }
                    )
                } else {
                    HomeScreen(
                        refreshTick = refreshTick,
                        onFixIssue = { issue -> handleFixIssue(issue) },
                        onUnlockSettings = {
                            startActivity(
                                Intent(this, PinActivity::class.java).apply {
                                    putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_GUARD_UNLOCK)
                                }
                            )
                        },
                        onResumeProtection = {
                            Prefs.pauseUntilElapsedMs = 0L
                            ensureVpnStarted()
                        },
                        onPauseProtection = {
                            if (com.example.guard.guard.PinManager.isUnlocked()) {
                                Prefs.pauseUntilElapsedMs = android.os.SystemClock.elapsedRealtime() + 10 * 60_000L
                                DnsVpnService.pauseTemporarily(this)
                                refreshTick++
                            } else {
                                startActivity(
                                    Intent(this, PinActivity::class.java).apply {
                                        putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_TEMP_PAUSE)
                                    }
                                )
                            }
                        },
                        onLockNow = {
                            com.example.guard.guard.PinManager.lockNow()
                            isSessionUnlocked = false
                            Prefs.pauseUntilElapsedMs = 0L
                            ensureVpnStarted()
                        },
                        onStrictExitAction = {
                            startActivity(
                                Intent(this, PinActivity::class.java).apply {
                                    putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_STRICT_EXIT)
                                }
                            )
                        },
                        onChangePin = {
                            startActivity(
                                Intent(this, PinActivity::class.java).apply {
                                    putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_CHANGE_PIN)
                                }
                            )
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isSetupComplete = Prefs.isSetupComplete
        isSessionUnlocked = com.example.guard.guard.PinManager.isUnlocked()
        if (DeviceOwnerPolicy.isDeviceOwner(this)) {
            DeviceOwnerPolicy.apply(this)
        }
        refreshTick++
    }

    private fun handleFixIssue(issue: TamperCheck.IssueType) {
        when (issue) {
            TamperCheck.IssueType.VPN_OFF -> requestVpn()
            TamperCheck.IssueType.DEVICE_ADMIN_OFF -> requestDeviceAdmin()
            TamperCheck.IssueType.ACCESSIBILITY_OFF -> openAccessibilitySettings()
            TamperCheck.IssueType.PRIVATE_DNS_BYPASS -> {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }
            TamperCheck.IssueType.OTHER_VPN_ACTIVE -> {
                startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
            }
            TamperCheck.IssueType.ADB_ENABLED -> {
                startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            }
        }
    }

    private fun ensureVpnStarted() {
        val intent = VpnService.prepare(this)
        if (intent == null) {
            Prefs.isVpnRunning = true
            DnsVpnService.start(this)
            refreshTick++
        } else {
            vpnPermissionLauncher.launch(intent)
        }
    }

    private fun requestVpn() {
        ensureVpnStarted()
    }

    private fun requestDeviceAdmin() {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.componentName(this@MainActivity))
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Prevents Taeb from being uninstalled without your accountability partner PIN."
            )
        }
        deviceAdminLauncher.launch(intent)
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openAppInfoSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimization() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }
}
