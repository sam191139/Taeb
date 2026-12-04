package com.example.guard

import com.example.guard.vpn.Blocklist
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BlocklistTest {

    @Before
    fun setup() {
        Blocklist.setDomainsForTest(setOf("example-adult.com", "badsite.org"))
        Blocklist.setAdDomainsForTest(setOf("ads.example.com", "tracker.net"))
    }

    @Test
    fun matchesExactAndSubdomains() {
        assertTrue(Blocklist.isBlocked("example-adult.com"))
        assertTrue(Blocklist.isBlocked("www.example-adult.com"))
        assertTrue(Blocklist.isBlocked("a.b.c.example-adult.com."))
        assertTrue(Blocklist.isBlocked("DNS.GOOGLE")) // critical bypass list
    }

    @Test
    fun doesNotMatchUnrelatedDomains() {
        assertFalse(Blocklist.isBlocked("notexample-adult.com"))
        assertFalse(Blocklist.isBlocked("wikipedia.org"))
        assertFalse(Blocklist.isBlocked(""))
    }

    @Test
    fun matchesAdDomainsAndSubdomains() {
        assertTrue(Blocklist.isAdBlocked("ads.example.com"))
        assertTrue(Blocklist.isAdBlocked("sub.ads.example.com"))
        assertTrue(Blocklist.isAdBlocked("TRACKER.NET."))
        assertFalse(Blocklist.isAdBlocked("example.com"))
        assertFalse(Blocklist.isAdBlocked("wikipedia.org"))
        assertFalse(Blocklist.isAdBlocked("example-adult.com"))
    }
}
