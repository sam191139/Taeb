package com.example.guard.vpn

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

object Blocklist {
    // Always blocked even before assets finish loading
    private val CRITICAL_BYPASS_DOMAINS = setOf(
        "dns.google",
        "dns.google.com",
        "8888.google",
        "cloudflare-dns.com",
        "mozilla.cloudflare-dns.com",
        "one.one.one.one",
        "dns.quad9.net",
        "doh.opendns.com",
        "dns.nextdns.io",
        "doh.cleanbrowsing.org",
        "dns.adguard.com",
        "dns.adguard-dns.com",
        "doh.mullvad.net"
    )

    @Volatile
    private var domains: Set<String> = CRITICAL_BYPASS_DOMAINS

    @Volatile
    private var adDomains: Set<String> = emptySet()

    fun loadAsync(context: Context) {
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            loadSync(appCtx)
        }
    }

    fun loadSync(context: Context) {
        val loaded = HashSet<String>(131_072)
        loaded.addAll(CRITICAL_BYPASS_DOMAINS)
        loadAssetDomains(context, "blocklist.txt", loaded)
        domains = loaded

        val loadedAds = HashSet<String>(65_536)
        loadAssetDomains(context, "ad_blocklist.txt", loadedAds)
        adDomains = loadedAds
    }

    private fun loadAssetDomains(context: Context, assetName: String, target: MutableSet<String>) {
        try {
            context.assets.open(assetName).use { input ->
                BufferedReader(InputStreamReader(input)).useLines { lines ->
                    lines.forEach { raw ->
                        val line = raw.trim().lowercase(Locale.US)
                        if (line.isNotEmpty() && !line.startsWith("#")) {
                            target.add(line.trimEnd('.'))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Fallback if asset missing
        }
    }

    /** Exposed for unit tests. */
    internal fun setDomainsForTest(testDomains: Set<String>) {
        val normalized = HashSet<String>(testDomains.size + CRITICAL_BYPASS_DOMAINS.size)
        normalized.addAll(CRITICAL_BYPASS_DOMAINS)
        testDomains.forEach { normalized.add(it.trim().lowercase(Locale.US).trimEnd('.')) }
        domains = normalized
    }

    /** Exposed for unit tests. */
    internal fun setAdDomainsForTest(testAdDomains: Set<String>) {
        val normalized = HashSet<String>(testAdDomains.size)
        testAdDomains.forEach { normalized.add(it.trim().lowercase(Locale.US).trimEnd('.')) }
        adDomains = normalized
    }

    fun isBlocked(rawDomain: String): Boolean = matchesDomain(domains, rawDomain)

    fun isAdBlocked(rawDomain: String): Boolean = matchesDomain(adDomains, rawDomain)

    private fun matchesDomain(set: Set<String>, rawDomain: String): Boolean {
        val clean = rawDomain.trim().lowercase(Locale.US).trimEnd('.')
        if (clean.isEmpty() || set.isEmpty()) return false

        if (set.contains(clean)) return true

        var dotIdx = clean.indexOf('.')
        while (dotIdx != -1) {
            val parent = clean.substring(dotIdx + 1)
            if (parent.isNotEmpty() && set.contains(parent)) return true
            dotIdx = clean.indexOf('.', dotIdx + 1)
        }
        return false
    }
}
