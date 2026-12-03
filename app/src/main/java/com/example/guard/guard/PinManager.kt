package com.example.guard.guard

import android.os.SystemClock
import android.util.Base64
import com.example.guard.data.Prefs
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinManager {
    private const val ITERATIONS = 210_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val MAX_ATTEMPTS_BEFORE_LOCK = 5
    private const val BASE_LOCKOUT_MS = 15 * 60_000L // 15 minutes
    private const val MAX_LOCKOUT_MS = 24 * 60 * 60_000L // 24 hours

    sealed class VerifyResult {
        data object Success : VerifyResult()
        data class WrongPin(val remainingLockoutMs: Long) : VerifyResult()
        data class LockedOut(val remainingLockoutMs: Long) : VerifyResult()
    }

    fun isPinSet(): Boolean = !Prefs.pinHash.isNullOrEmpty() && !Prefs.pinSalt.isNullOrEmpty()

    fun setPin(pin: String) {
        require(pin.length == 6 && pin.all { it.isDigit() }) { "PIN must be 6 digits" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt)
        Prefs.pinSalt = Base64.encodeToString(salt, Base64.NO_WRAP)
        Prefs.pinHash = Base64.encodeToString(hash, Base64.NO_WRAP)
        Prefs.failedAttempts = 0
        Prefs.lockoutUntilWallMs = 0L
    }

    fun getRemainingLockoutMs(): Long {
        val until = Prefs.lockoutUntilWallMs
        val now = System.currentTimeMillis()
        return if (until > now) until - now else 0L
    }

    /**
     * Verifies the 6-digit PIN (or future TOTP code via the same interface) using constant-time comparison.
     */
    fun verify(code: String): VerifyResult {
        val lockRem = getRemainingLockoutMs()
        if (lockRem > 0L) return VerifyResult.LockedOut(lockRem)

        val storedHashB64 = Prefs.pinHash ?: return VerifyResult.WrongPin(0L)
        val storedSaltB64 = Prefs.pinSalt ?: return VerifyResult.WrongPin(0L)

        val salt = Base64.decode(storedSaltB64, Base64.NO_WRAP)
        val expectedHash = Base64.decode(storedHashB64, Base64.NO_WRAP)
        val actualHash = pbkdf2(code, salt)

        return if (MessageDigest.isEqual(expectedHash, actualHash)) {
            Prefs.failedAttempts = 0
            Prefs.lockoutUntilWallMs = 0L
            VerifyResult.Success
        } else {
            val fails = Prefs.failedAttempts + 1
            Prefs.failedAttempts = fails
            val lockoutMs = computeLockoutMs(fails)
            if (lockoutMs > 0L) {
                Prefs.lockoutUntilWallMs = System.currentTimeMillis() + lockoutMs
            }
            VerifyResult.WrongPin(lockoutMs)
        }
    }

    fun unlock(minutes: Int = 10) {
        val durationMs = minutes.coerceIn(1, 10) * 60_000L
        Prefs.unlockedUntilElapsedMs = SystemClock.elapsedRealtime() + durationMs
        Prefs.unlockedUntilWallMs = System.currentTimeMillis() + durationMs
    }

    fun lockNow() {
        Prefs.unlockedUntilElapsedMs = 0L
        Prefs.unlockedUntilWallMs = 0L
    }

    /**
     * Checks both monotonic elapsedRealtime and wall-clock time so changing the device
     * date/time cannot extend an unlock window.
     */
    fun isUnlocked(): Boolean {
        val untilElapsed = Prefs.unlockedUntilElapsedMs
        val untilWall = Prefs.unlockedUntilWallMs
        if (untilElapsed <= 0L || untilWall <= 0L) return false

        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val valid = nowElapsed < untilElapsed && nowWall < untilWall
        if (!valid) {
            lockNow()
        }
        return valid
    }

    // --- Strict Mode Exit Cooldown ---
    fun startExitCooldown() {
        if (Prefs.exitRequestedWallMs <= 0L) {
            Prefs.exitRequestedWallMs = System.currentTimeMillis()
        }
    }

    fun cancelExitCooldown() {
        Prefs.exitRequestedWallMs = 0L
    }

    fun getRemainingExitCooldownMs(): Long {
        val req = Prefs.exitRequestedWallMs
        if (req <= 0L) return -1L
        val target = req + Prefs.exitCooldownHours * 3_600_000L
        val rem = target - System.currentTimeMillis()
        return if (rem > 0L) rem else 0L
    }

    fun isExitReady(): Boolean {
        val req = Prefs.exitRequestedWallMs
        if (req <= 0L) return false
        return getRemainingExitCooldownMs() == 0L
    }

    internal fun computeLockoutMs(failedAttempts: Int): Long {
        if (failedAttempts < MAX_ATTEMPTS_BEFORE_LOCK) return 0L
        val shift = (failedAttempts - MAX_ATTEMPTS_BEFORE_LOCK).coerceAtMost(10)
        return (BASE_LOCKOUT_MS shl shift).coerceAtMost(MAX_LOCKOUT_MS)
    }

    internal fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
    }
}
