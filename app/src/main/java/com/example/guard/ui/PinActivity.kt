package com.example.guard.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.guard.data.Prefs
import com.example.guard.guard.DeviceOwnerPolicy
import com.example.guard.guard.PinManager
import com.example.guard.vpn.DnsVpnService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class PinActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_GUARD_UNLOCK

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                PinScreen(
                    mode = mode,
                    onVerified = { handleSuccess(mode) },
                    onCancel = { finish() }
                )
            }
        }
    }

    private fun handleSuccess(mode: String) {
        when (mode) {
            MODE_GUARD_UNLOCK -> {
                PinManager.unlock(10)
                Toast.makeText(this, "Unlocked for 10 minutes", Toast.LENGTH_SHORT).show()
                finish()
            }
            MODE_TEMP_PAUSE -> {
                PinManager.unlock(10)
                DnsVpnService.pauseTemporarily(this)
                Toast.makeText(this, "Protection paused for 10 minutes", Toast.LENGTH_LONG).show()
                finish()
            }
            MODE_STRICT_EXIT -> {
                if (PinManager.isExitReady()) {
                    DeviceOwnerPolicy.releaseDeviceOwner(this)
                    PinManager.cancelExitCooldown()
                    Toast.makeText(this, "Strict Mode released. App can now be removed.", Toast.LENGTH_LONG).show()
                } else {
                    PinManager.startExitCooldown()
                    val hrs = Prefs.exitCooldownHours
                    Toast.makeText(this, "Exit cooldown started (${hrs}h). Return after cooldown to finish.", Toast.LENGTH_LONG).show()
                }
                finish()
            }
            MODE_CHANGE_PIN -> {
                // Handled inline inside PinScreen
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_MODE = "pin_mode"
        const val MODE_GUARD_UNLOCK = "guard_unlock"
        const val MODE_TEMP_PAUSE = "temp_pause"
        const val MODE_CHANGE_PIN = "change_pin"
        const val MODE_STRICT_EXIT = "strict_exit"
    }
}

@Composable
internal fun PinScreen(
    mode: String,
    onVerified: () -> Unit,
    onCancel: () -> Unit
) {
    var digits by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var lockoutMs by remember { mutableLongStateOf(PinManager.getRemainingLockoutMs()) }
    var changeStage by remember {
        mutableStateOf(
            if (mode == PinActivity.MODE_CHANGE_PIN && PinManager.isUnlocked()) 1 else 0
        )
    } // 0=verify old, 1=enter new, 2=confirm new
    var pendingNewPin by remember { mutableStateOf("") }

    val shakeOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(lockoutMs) {
        while (lockoutMs > 0L) {
            delay(1000L)
            lockoutMs = PinManager.getRemainingLockoutMs()
        }
    }

    fun triggerShake() {
        scope.launch {
            listOf(-18f, 18f, -12f, 12f, 0f).forEach { target ->
                shakeOffset.animateTo(target, tween(45))
            }
        }
    }

    fun onDigit(d: String) {
        if (lockoutMs > 0L || digits.length >= 6) return
        digits += d
        errorMsg = null

        if (digits.length == 6) {
            if (mode == PinActivity.MODE_CHANGE_PIN && changeStage > 0) {
                if (changeStage == 1) {
                    pendingNewPin = digits
                    digits = ""
                    changeStage = 2
                } else {
                    if (digits == pendingNewPin) {
                        PinManager.setPin(digits)
                        onVerified()
                    } else {
                        errorMsg = "New PINs did not match. Try again."
                        digits = ""
                        changeStage = 1
                        triggerShake()
                    }
                }
                return
            }

            when (val res = PinManager.verify(digits)) {
                is PinManager.VerifyResult.Success -> {
                    if (mode == PinActivity.MODE_CHANGE_PIN) {
                        digits = ""
                        changeStage = 1
                    } else {
                        onVerified()
                    }
                }
                is PinManager.VerifyResult.WrongPin -> {
                    digits = ""
                    lockoutMs = res.remainingLockoutMs
                    errorMsg = if (lockoutMs > 0L) "Too many wrong attempts." else "Wrong PIN"
                    triggerShake()
                }
                is PinManager.VerifyResult.LockedOut -> {
                    digits = ""
                    lockoutMs = res.remainingLockoutMs
                    triggerShake()
                }
            }
        }
    }

    val title = when {
        mode == PinActivity.MODE_CHANGE_PIN && changeStage == 1 -> "Enter New Partner PIN"
        mode == PinActivity.MODE_CHANGE_PIN && changeStage == 2 -> "Confirm New Partner PIN"
        mode == PinActivity.MODE_TEMP_PAUSE -> "Partner PIN to Pause (10 min)"
        mode == PinActivity.MODE_STRICT_EXIT -> "Partner PIN for Strict Exit"
        else -> "Protected by Taeb"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111827))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(36.dp))
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text("Enter your accountability partner's 6-digit PIN", color = Color(0xFF9CA3AF), fontSize = 14.sp)
            Spacer(Modifier.height(28.dp))

            // 6 PIN dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
            ) {
                repeat(6) { idx ->
                    val filled = idx < digits.length
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (filled) Color(0xFF22C55E) else Color(0xFF374151))
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            if (lockoutMs > 0L) {
                val mins = (lockoutMs / 60_000L)
                val secs = (lockoutMs % 60_000L) / 1000L
                Text(
                    text = "Locked out: %02d:%02d".format(mins, secs),
                    color = Color(0xFFEF4444),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            } else if (errorMsg != null) {
                Text(errorMsg!!, color = Color(0xFFEF4444), fontSize = 15.sp)
            }
        }

        // Numeric keypad
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("C", "0", "⌫")
            )
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { key ->
                        Button(
                            onClick = {
                                when (key) {
                                    "C" -> digits = ""
                                    "⌫" -> if (digits.isNotEmpty()) digits = digits.dropLast(1)
                                    else -> onDigit(key)
                                }
                            },
                            enabled = lockoutMs == 0L,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1F2937),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.size(78.dp),
                            shape = CircleShape
                        ) {
                            Text(key, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Cancel", color = Color(0xFF9CA3AF), fontSize = 16.sp)
            }
        }
    }
}
