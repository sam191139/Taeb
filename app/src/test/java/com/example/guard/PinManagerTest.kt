package com.example.guard

import com.example.guard.guard.PinManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class PinManagerTest {

    @Test
    fun pbkdf2IsDeterministicAndDistinctPerSalt() {
        val salt1 = ByteArray(16) { it.toByte() }
        val salt2 = ByteArray(16) { (it + 1).toByte() }

        val h1 = PinManager.pbkdf2("123456", salt1)
        val h1Again = PinManager.pbkdf2("123456", salt1)
        val h2 = PinManager.pbkdf2("123456", salt2)
        val hWrong = PinManager.pbkdf2("654321", salt1)

        assertTrue(MessageDigest.isEqual(h1, h1Again))
        assertFalse(MessageDigest.isEqual(h1, h2))
        assertFalse(MessageDigest.isEqual(h1, hWrong))
    }

    @Test
    fun lockoutEscalatesExponentiallyAndCapsAt24Hours() {
        assertEquals(0L, PinManager.computeLockoutMs(4))
        assertEquals(15 * 60_000L, PinManager.computeLockoutMs(5))
        assertEquals(30 * 60_000L, PinManager.computeLockoutMs(6))
        assertEquals(60 * 60_000L, PinManager.computeLockoutMs(7))
        assertEquals(24 * 60 * 60_000L, PinManager.computeLockoutMs(20))
    }
}
