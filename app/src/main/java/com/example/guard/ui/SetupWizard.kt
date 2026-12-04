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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    var showAdvancedStrict by remember { mutableStateOf(false) }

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
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { step / 7f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = Color(0xFF22C55E),
                trackColor = Color(0xFF1F2937)
            )
            Spacer(Modifier.height(14.dp))

            when (step) {
                1 -> {
                    Text("Welcome to Taeb (تائب)", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Taeb keeps adult websites and annoying app ads off your phone. A trusted friend sets a secret PIN so you can't turn it off in a moment of weakness.",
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
                        Text("What Taeb does for you:", fontWeight = FontWeight.Bold, color = Color(0xFF4ADE80), fontSize = 15.sp)
                        Text("• Blocks adult websites system-wide & enables SafeSearch automatically.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("• Blocks ads & trackers across your apps and browsers.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("• Locks itself behind a 6-digit PIN that only your friend knows.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("Before you start:", fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24), fontSize = 14.sp)
                        Text("• Have your trusted friend nearby for Step 6 to type in the secret PIN.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "100% Private: Everything runs on your phone. Nothing you browse is ever sent to us.",
                        fontSize = 13.sp,
                        color = Color(0xFF9CA3AF)
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consented, onCheckedChange = { consented = it })
                        Text(
                            text = "I understand my friend will set a secret PIN and I won't be able to remove Taeb without it.",
                            color = Color.White,
                            fontSize = 15.sp
                        )
                    }
                }

                2 -> {
                    Text("Turn On Filter", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Tap the button below and press 'OK' (or 'Allow') on the popup so Taeb can block adult sites and ads.",
                        color = Color(0xFFD1D5DB)
                    )
                    Spacer(Modifier.height(24.dp))
                    StatusBadge(
                        granted = vpnGranted,
                        label = if (vpnGranted) "✓ Filter is ON — tap Next below" else "Waiting for you to tap the button below"
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onRequestVpn, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        Text("Turn On Filter", fontSize = 16.sp)
                    }
                }

                3 -> {
                    Text("Protect Against Deleting", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "This prevents Taeb from being uninstalled without your friend's PIN.",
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
                        Text("Easy steps:", fontWeight = FontWeight.Bold, color = Color(0xFF4ADE80), fontSize = 14.sp)
                        Text("1. Tap 'Activate Protection' below, then tap 'Activate' on the next screen.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("2. On Xiaomi/Redmi phones: wait 10 seconds, check 'I'm aware', and tap OK.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("3. If your phone says 'Restricted setting': tap 'Allow Restricted Settings' below -> tap ⋮ (top-right) -> 'Allow restricted settings', then retry step 1.", color = Color(0xFFFDE68A), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    StatusBadge(
                        granted = adminGranted,
                        label = if (adminGranted) "✓ Uninstall protection ON — tap Next below" else "Not activated yet"
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onRequestAdmin, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        Text("1. Activate Protection", fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onOpenAppInfo, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("2. Allow Restricted Settings (if blocked)")
                    }
                }

                4 -> {
                    Text("Lock Phone Settings", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "This stops anyone from turning off Taeb in your phone's Settings without your friend's PIN.",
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
                        Text("Easy steps:", fontWeight = FontWeight.Bold, color = Color(0xFF4ADE80), fontSize = 14.sp)
                        Text("1. Tap 'Open Accessibility Settings' -> find 'Downloaded apps' (or 'Installed apps') -> tap 'Taeb Protection' and turn it ON.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                        Text("2. If your phone says 'Restricted setting': come back here, tap 'Allow Restricted Settings' -> tap ⋮ (top-right) -> 'Allow restricted settings'.", color = Color(0xFFFDE68A), fontSize = 13.sp)
                        Text("3. Go back to Accessibility Settings and turn 'Taeb Protection' ON.", color = Color(0xFFE5E7EB), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    StatusBadge(
                        granted = accessibilityGranted,
                        label = if (accessibilityGranted) "✓ Settings lock ON — tap Next below" else "Not enabled yet"
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onOpenAccessibility, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        Text("1. Open Accessibility Settings", fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onOpenAppInfo, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("2. Allow Restricted Settings (if blocked)")
                    }
                }

                5 -> {
                    Text("Keep Taeb Running", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Tap the button below and choose 'Allow' so your phone doesn't turn Taeb off in the background.",
                        color = Color(0xFFD1D5DB)
                    )
                    Spacer(Modifier.height(24.dp))
                    StatusBadge(
                        granted = batteryGranted,
                        label = if (batteryGranted) "✓ Ready — tap Next below" else "Waiting for you to tap the button below"
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onRequestBatteryOpt, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                        Text("Allow Background Protection", fontSize = 16.sp)
                    }
                }

                6 -> {
                    Text("Hand Phone to Your Friend", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Your trusted friend should type a secret 6-digit PIN here and NOT share it with you.",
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
                    Text("Emergency unlock wait time (for Strict Mode only):", color = Color(0xFFD1D5DB), fontSize = 13.sp)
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
                    Text("You're All Set!", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    val isOwner = DeviceOwnerPolicy.isDeviceOwner(context)
                    if (isOwner) {
                        StatusBadge(granted = true, label = "✓ Strict Mode (Device Owner) Active!")
                    } else {
                        StatusBadge(granted = true, label = "✓ Protection is ready! Tap 'Finish & Protect' below.")
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Your phone is now protected against adult content and app ads, and locked with your friend's PIN.",
                            color = Color(0xFFD1D5DB),
                            fontSize = 15.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = { showAdvancedStrict = !showAdvancedStrict }) {
                            Text(
                                text = if (showAdvancedStrict) "Hide Advanced Strict Mode (PC required)" else "Advanced: Extra-Strict Mode (PC required)",
                                color = Color(0xFF9CA3AF),
                                fontSize = 13.sp
                            )
                        }
                        if (showAdvancedStrict) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "For Device Owner Strict Mode, run this ADB command on a fresh device with no accounts:",
                                color = Color(0xFF9CA3AF),
                                fontSize = 13.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "adb shell dpm set-device-owner app.taeb.blocker/com.example.guard.guard.AdminReceiver",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = Color(0xFF34D399),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF030712))
                                    .padding(12.dp)
                            )
                        }
                    }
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
