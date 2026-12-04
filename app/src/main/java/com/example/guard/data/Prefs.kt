package com.example.guard.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Uses device-protected storage for boot-time flags (Direct Boot safe) and
 * private SharedPreferences for PIN hash/state (PBKDF2-HMAC-SHA256 hashed, never plaintext).
 * Intentionally avoids deprecated EncryptedSharedPreferences to prevent Keystore corruption
 * and Direct Boot crashes.
 */
object Prefs {
    private const val BOOT_PREFS = "guard_boot_prefs"
    private const val STATE_PREFS = "guard_state_prefs"

    private lateinit var bootPrefs: SharedPreferences
    private lateinit var statePrefs: SharedPreferences

    fun init(context: Context) {
        val appCtx = context.applicationContext
        val deviceCtx = appCtx.createDeviceProtectedStorageContext()
        bootPrefs = deviceCtx.getSharedPreferences(BOOT_PREFS, Context.MODE_PRIVATE)
        // Fall back to device-protected storage if user hasn't unlocked yet during Direct Boot
        statePrefs = try {
            appCtx.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
        } catch (_: IllegalStateException) {
            bootPrefs
        }
    }

    var isSetupComplete: Boolean
        get() = bootPrefs.getBoolean("setup_complete", false)
        set(value) = bootPrefs.edit().putBoolean("setup_complete", value).apply()

    var isVpnRunning: Boolean
        get() = bootPrefs.getBoolean("vpn_running", false)
        set(value) = bootPrefs.edit().putBoolean("vpn_running", value).apply()

    var isAdBlockEnabled: Boolean
        get() = bootPrefs.getBoolean("ad_block_enabled", true)
        set(value) = bootPrefs.edit().putBoolean("ad_block_enabled", value).apply()

    var tampered: Boolean
        get() = bootPrefs.getBoolean("tampered", false)
        set(value) = bootPrefs.edit().putBoolean("tampered", value).apply()

    var pinHash: String?
        get() = statePrefs.getString("pin_hash", null)
        set(value) = statePrefs.edit().putString("pin_hash", value).apply()

    var pinSalt: String?
        get() = statePrefs.getString("pin_salt", null)
        set(value) = statePrefs.edit().putString("pin_salt", value).apply()

    var failedAttempts: Int
        get() = statePrefs.getInt("failed_attempts", 0)
        set(value) = statePrefs.edit().putInt("failed_attempts", value).apply()

    var lockoutUntilWallMs: Long
        get() = statePrefs.getLong("lockout_until_wall", 0L)
        set(value) = statePrefs.edit().putLong("lockout_until_wall", value).apply()

    var unlockedUntilElapsedMs: Long
        get() = statePrefs.getLong("unlocked_until_elapsed", 0L)
        set(value) = statePrefs.edit().putLong("unlocked_until_elapsed", value).apply()

    var unlockedUntilWallMs: Long
        get() = statePrefs.getLong("unlocked_until_wall", 0L)
        set(value) = statePrefs.edit().putLong("unlocked_until_wall", value).apply()

    var exitCooldownHours: Int
        get() = statePrefs.getInt("exit_cooldown_hours", 24)
        set(value) = statePrefs.edit().putInt("exit_cooldown_hours", value.coerceIn(0, 72)).apply()

    var exitRequestedWallMs: Long
        get() = statePrefs.getLong("exit_requested_wall", 0L)
        set(value) = statePrefs.edit().putLong("exit_requested_wall", value).apply()

    var pauseUntilElapsedMs: Long
        get() = bootPrefs.getLong("pause_until_elapsed", 0L)
        set(value) = bootPrefs.edit().putLong("pause_until_elapsed", value).apply()

    fun isTemporarilyPaused(): Boolean {
        val until = pauseUntilElapsedMs
        return until > 0L && SystemClock.elapsedRealtime() < until
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    @Synchronized
    fun incrementBlockedToday() {
        val today = todayKey()
        val storedDate = bootPrefs.getString("blocked_date", "")
        val count = if (storedDate == today) bootPrefs.getInt("blocked_today", 0) + 1 else 1
        bootPrefs.edit()
            .putString("blocked_date", today)
            .putInt("blocked_today", count)
            .apply()
    }

    fun getBlockedToday(): Int {
        val today = todayKey()
        val storedDate = bootPrefs.getString("blocked_date", "")
        return if (storedDate == today) bootPrefs.getInt("blocked_today", 0) else 0
    }

    @Synchronized
    fun incrementAdsBlockedToday() {
        val today = todayKey()
        val storedDate = bootPrefs.getString("ads_blocked_date", "")
        val count = if (storedDate == today) bootPrefs.getInt("ads_blocked_today", 0) + 1 else 1
        bootPrefs.edit()
            .putString("ads_blocked_date", today)
            .putInt("ads_blocked_today", count)
            .apply()
    }

    fun getAdsBlockedToday(): Int {
        val today = todayKey()
        val storedDate = bootPrefs.getString("ads_blocked_date", "")
        return if (storedDate == today) bootPrefs.getInt("ads_blocked_today", 0) else 0
    }
}
