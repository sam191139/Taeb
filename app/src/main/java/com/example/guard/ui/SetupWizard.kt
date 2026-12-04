package com.example.guard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.guard.data.Prefs
import com.example.guard.guard.DeviceOwnerPolicy
import com.example.guard.guard.PinManager
import com.example.guard.guard.TamperCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun SetupWizard(
    refreshTick: Int,
    onRequestVpn: () -> Unit,
    onRequestAdmin: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestBatteryOpt: () -> Unit,
    onFinishSetup: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(1) }
    var consented by remember { mutableStateOf(false) }

    // Friend PIN state
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var cooldownHours by remember { mutableIntStateOf(24) }

    // Re-evaluated dynamically on tick and periodic polling loop
    var vpnGranted by remember { mutableStateOf(Prefs.isVpnRunning) }
    var adminGranted by remember {
        mutableStateOf(TamperCheck.isDeviceAdminActive(context) || DeviceOwnerPolicy.isDeviceOwner(context))
    }
    var accessibilityGranted by remember { mutableStateOf(TamperCheck.isAccessibilityEnabled(context)) }
    var batteryGranted by remember { mutableStateOf(TamperCheck.isIgnoringBatteryOptimizations(context)) }

    LaunchedEffect(refreshTick, step) {
        while (isActive) {
            vpnGranted = Prefs.isVpnRunning
            adminGranted = TamperCheck.isDeviceAdminActive(context) || DeviceOwnerPolicy.isDeviceOwner(context)
            accessibilityGranted = TamperCheck.isAccessibilityEnabled(context)
            batteryGranted = TamperCheck.isIgnoringBatteryOptimizations(context)
            delay(400)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "Step $step of 7",
                color = Color(0xFF9CA3AF),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))

            when (step) {
                1 -> {
                    Text("Welcome to Taeb (تائب)", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Taeb blocks adult websites system-wide and locks its protection behind a secret 6-digit PIN set by your accountability partner (a trusted friend).",
                        fontSize = 15.sp,
                        color = Color(0xFFD1D5DB)
                    )
                    Spacer(Modifier.height(16.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1F2937))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("How it works:", fontWeight = FontWeight.Bold, color = Color(0xFF4ADE80), fontSize = 15.sp)
                        Text("1. DNS Filter VPN: Blocks 40,000+ adult & proxy domains on your phone and enforces SafeSearch on Google, Bing, and YouTube.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("2. Tamper Lock: Device Admin + Accessibility protect Taeb from being disabled or removed.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("3. Partner PIN: Once setup finishes, Taeb cannot be opened or paused without your friend's PIN.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("What you need right now:", fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24), fontSize = 14.sp)
                        Text("• Have your trusted friend nearby for Step 6 to enter and keep the secret PIN.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Privacy guarantee: Zero analytics, zero remote servers, zero domain logging. Only an anonymous daily blocked counter is kept on your phone.",
                        fontSize = 13.sp,
                        color = Color(0xFF9CA3AF)
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consented, onCheckedChange = { consented = it })
                        Text(
                            text = "My friend will set a PIN. I understand I won't be able to remove Taeb without it.",
                            color = Color.White,
                            fontSize = 15.sp
                        )
                    }
                }

                2 -> {
                    Text("Enable DNS Filter VPN", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Only DNS requests pass through Taeb — your normal browsing traffic stays fast and direct.",
                        color = Color(0xFFD1D5DB)
                    )
                    Spacer(Modifier.height(24.dp))
                    StatusBadge(granted = vpnGranted, label = if (vpnGranted) "VPN Active" else "VPN Not Active")
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onRequestVpn, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        Text("Enable VPN Protection", fontSize = 16.sp)
                    }
                }

                3 -> {
                    Text("Prevent Uninstallation", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Activate Device Admin so Taeb cannot be casually uninstalled from the home screen.",
                        color = Color(0xFFD1D5DB)
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1F2937))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("How to enable:", fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24), fontSize = 14.sp)
                        Text("1. Tap 'Activate Device Admin' below, then tap 'Activate this device admin app'.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("2. On Xiaomi/Redmi/Poco: wait for the 10-second countdown, check 'I'm aware', and tap OK.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("3. If Android shows 'Restricted setting': tap 'Open App Info' below -> 3-dot menu (⋮) top-right -> 'Allow restricted settings', then retry.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    StatusBadge(granted = adminGranted, label = if (adminGranted) "Device Admin Active" else "Not Activated")
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onRequestAdmin, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        Text("1. Activate Device Admin", fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onOpenAppInfo, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("2. Open App Info (if Restricted)")
                    }
                }

                4 -> {
                    Text("Enable Tamper Guard", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Accessibility lets Taeb lock VPN, Private DNS, and Uninstall screens behind your partner's PIN.",
                        color = Color(0xFFD1D5DB)
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1F2937))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Android 13+ (Allow Restricted Settings):", fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24), fontSize = 14.sp)
                        Text("1. First tap 'Open Accessibility Settings' -> 'Downloaded apps' (or 'Installed apps') -> 'Taeb Protection' and try to turn it on.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("2. If it says 'Restricted setting', come back and tap 'Open App Info' -> 3-dot menu (⋮) top-right -> 'Allow restricted settings'.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("3. Return to Accessibility Settings and turn 'Taeb Protection' ON.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    StatusBadge(
                        granted = accessibilityGranted,
                        label = if (accessibilityGranted) "Accessibility Enabled" else "Not Enabled"
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onOpenAccessibility, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        Text("1. Open Accessibility Settings", fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onOpenAppInfo, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("2. Open App Info (Allow Restricted)")
                    }
                }

                5 -> {
                    Text("Keep Taeb Alive", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Disable battery optimization so Android does not kill the DNS filter in the background. On Xiaomi/Oppo/Samsung phones, also enable 'Autostart' in App Info.",
                        color = Color(0xFFD1D5DB)
                    )
                    Spacer(Modifier.height(24.dp))
                    StatusBadge(
                        granted = batteryGranted,
                        label = if (batteryGranted) "Battery Optimization Disabled" else "Optimization Still On"
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onRequestBatteryOpt, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        Text("Disable Battery Optimization", fontSize = 16.sp)
                    }
                }

                6 -> {
                    Text("Hand Phone to Your Friend", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Your accountability partner must choose a secret 6-digit PIN and NOT share it with you. There is no on-device recovery.",
                        color = Color(0xFFFBBF24)
                    )
                    Spacer(Modifier.height(20.dp))
                    OutlinedTextField(
                        value = pin1,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin1 = it },
                        label = { Text("Enter 6-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pin2,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin2 = it },
                        label = { Text("Confirm 6-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(pinError!!, color = Color(0xFFEF4444), fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Strict Mode Exit Cooldown (hours):", color = Color(0xFFD1D5DB), fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 24, 48, 72).forEach { hrs ->
                            FilterChip(
                                selected = cooldownHours == hrs,
                                onClick = { cooldownHours = hrs },
                                label = { Text("${hrs}h") }
                            )
                        }
                    }
                }

                7 -> {
                    Text("Strict Mode (Optional)", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    val isOwner = DeviceOwnerPolicy.isDeviceOwner(context)
                    if (isOwner) {
                        StatusBadge(granted = true, label = "Strict Mode (Device Owner) Active!")
                    } else {
                        Text(
                            text = "Normal Mode is ready. For Device Owner Strict Mode (maximum system-level protection), provision via ADB on a fresh device with no accounts:",
                            color = Color(0xFFD1D5DB)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "adb shell dpm set-device-owner app.taeb.blocker/com.example.guard.guard.AdminReceiver",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = Color(0xFF34D399),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF030712))
                                .padding(12.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Safety notice: An emergency exit path (Partner PIN + ${Prefs.exitCooldownHours}h cooldown) is always available so your device can never be permanently locked.",
                        fontSize = 13.sp,
                        color = Color(0xFF9CA3AF)
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        val canAdvance = when (step) {
            1 -> consented
            2 -> vpnGranted
            3 -> adminGranted
            4 -> accessibilityGranted
            5 -> batteryGranted
            6 -> pin1.length == 6 && pin2.length == 6
            7 -> true
            else -> false
        }

        Button(
            onClick = {
                if (step == 6) {
                    if (pin1 != pin2) {
                        pinError = "PINs do not match."
                        return@Button
                    }
                    pinError = null
                    PinManager.setPin(pin1)
                    Prefs.exitCooldownHours = cooldownHours
                    step = 7
                } else if (step == 7) {
                    onFinishSetup()
                } else {
                    step++
                }
            },
            enabled = canAdvance,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text(if (step == 7) "Finish & Protect" else "Next", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatusBadge(granted: Boolean, label: String) {
    val bg = if (granted) Color(0xFF064E3B) else Color(0xFF7F1D1D)
    val fg = if (granted) Color(0xFF6EE7B7) else Color(0xFFFCA5A5)
    Text(
        text = label,
        color = fg,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(14.dp)
    )
}
