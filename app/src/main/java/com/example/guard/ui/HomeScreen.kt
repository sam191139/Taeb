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
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.guard.data.Prefs
import com.example.guard.guard.PinManager
import com.example.guard.guard.TamperCheck

@Composable
fun HomeScreen(
    refreshTick: Int,
    onFixIssue: (TamperCheck.IssueType) -> Unit,
    onUnlockSettings: () -> Unit,
    onResumeProtection: () -> Unit,
    onPauseProtection: () -> Unit,
    onLockNow: () -> Unit,
    onStrictExitAction: () -> Unit,
    onChangePin: () -> Unit
) {
    val context = LocalContext.current
    val status = remember(refreshTick) { TamperCheck.evaluate(context) }
    val blockedToday = remember(refreshTick) { Prefs.getBlockedToday() }
    val adsBlockedToday = remember(refreshTick) { Prefs.getAdsBlockedToday() }
    var adBlockEnabled by remember(refreshTick) { mutableStateOf(Prefs.isAdBlockEnabled) }
    val exitRemMs = remember(refreshTick) { PinManager.getRemainingExitCooldownMs() }
    val isSessionUnlocked = remember(refreshTick) { PinManager.isUnlocked() }

    if (!status.isProtected && !status.isPaused && status.primaryIssue != null) {
        // Full-screen RED state forcing immediate restoration
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF7F1D1D))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.GppBad,
                contentDescription = "Not Protected",
                tint = Color.White,
                modifier = Modifier.size(110.dp)
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = "NOT PROTECTED",
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = status.issueTitle ?: "Protection Interrupted",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFECACA),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = status.issueDetail ?: "",
                fontSize = 16.sp,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = { onFixIssue(status.primaryIssue) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF7F1D1D)
                ),
                modifier = Modifier.fillMaxWidth().height(58.dp)
            ) {
                Text("FIX NOW", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onUnlockSettings) {
                Text(
                    text = "Partner: Unlock Settings (10 min)",
                    color = Color(0xFFFECACA),
                    fontSize = 15.sp
                )
            }
        }
        return
    }

    // Protected (or temporary 10-min pause) screen
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111827))
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(16.dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = "Protected",
                tint = if (status.isPaused) Color(0xFFF59E0B) else Color(0xFF22C55E),
                modifier = Modifier.size(120.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (status.isPaused) "PAUSED (TEMP)" else "PROTECTED",
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                color = if (status.isPaused) Color(0xFFFBBF24) else Color(0xFF4ADE80)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (status.isStrictMode) "Strict Mode (Device Owner)" else "Normal Mode",
                fontSize = 15.sp,
                color = Color(0xFF9CA3AF)
            )
            if (isSessionUnlocked) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Partner session unlocked (10 min window)",
                    fontSize = 13.sp,
                    color = Color(0xFFFBBF24)
                )
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Blocked today: $blockedToday",
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Ads blocked today: $adsBlockedToday",
                fontSize = 14.sp,
                color = Color(0xFF9CA3AF)
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Block App Ads",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    Text(
                        text = "Filter ad & tracker domains system-wide",
                        fontSize = 12.sp,
                        color = Color(0xFF9CA3AF)
                    )
                }
                Switch(
                    checked = adBlockEnabled,
                    onCheckedChange = { enabled ->
                        adBlockEnabled = enabled
                        Prefs.isAdBlockEnabled = enabled
                    }
                )
            }

            if (status.installedBypassApps.isNotEmpty() && !status.isStrictMode) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Warning: ${status.installedBypassApps.size} VPN/proxy bypass app(s) installed.",
                    color = Color(0xFFFBBF24),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }

            if (status.isStrictMode && exitRemMs >= 0L) {
                Spacer(Modifier.height(16.dp))
                val hrs = exitRemMs / 3_600_000L
                val mins = (exitRemMs % 3_600_000L) / 60_000L
                Text(
                    text = if (exitRemMs == 0L) "Strict Mode exit ready (PIN required)"
                    else "Strict Mode exit cooldown: ${hrs}h ${mins}m remaining",
                    color = Color(0xFFFCA5A5),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (status.isPaused) {
                Button(
                    onClick = onResumeProtection,
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Text("Resume protection now", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = onPauseProtection,
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Text("Turn off protection (10 min max)", fontSize = 16.sp, color = Color.White)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (isSessionUnlocked) {
                TextButton(onClick = onLockNow) {
                    Text("Lock Taeb now", color = Color(0xFFFBBF24))
                }
            }
            TextButton(onClick = onChangePin) {
                Text("Partner: Change PIN", color = Color(0xFF9CA3AF))
            }
            if (status.isStrictMode) {
                TextButton(onClick = onStrictExitAction) {
                    Text("Strict Mode Emergency Exit", color = Color(0xFFF87171))
                }
            }
        }
    }
}
