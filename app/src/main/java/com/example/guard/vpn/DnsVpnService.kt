package com.example.guard.vpn

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.guard.App
import com.example.guard.data.Prefs
import com.example.guard.guard.DeviceOwnerPolicy
import com.example.guard.guard.PinManager
import com.example.guard.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

class DnsVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunInterface: ParcelFileDescriptor? = null
    private var packetJob: Job? = null
    private var resumeJob: Job? = null
    private val writeLock = Any()

    // Cached SafeSearch target IPv4 addresses: targetHost -> (ipv4Bytes, expiresAtMs)
    private val safeSearchCache = ConcurrentHashMap<String, Pair<ByteArray, Long>>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_TEMP -> {
                if (PinManager.isUnlocked()) {
                    pauseTemporarily(10)
                }
                return START_STICKY
            }
            ACTION_STOP -> {
                if (PinManager.isUnlocked()) {
                    stopTunnel()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }

        startForegroundCompat()
        if (tunInterface == null) {
            startTunnel()
        }
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val notification = buildVpnNotification("DNS protection active")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIF_ID_VPN,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID_VPN, notification)
        }
    }

    private fun startTunnel() {
        resumeJob?.cancel()
        resumeJob = null
        Prefs.pauseUntilElapsedMs = 0L
        Blocklist.loadSync(this)

        val builder = Builder()
            .setSession("Taeb")
            .addAddress("10.111.0.2", 32)
            .addAddress("fd00:111::2", 128)
            .addDnsServer("10.111.0.1")
            .addDnsServer("fd00:111::1")
            .addRoute("10.111.0.1", 32)
            .addRoute("fd00:111::1", 128)
            .apply {
                // Sinkhole well-known public DoH/DoT IPs (IPv4 & IPv6) so browsers cannot bypass via direct IP
                for (ip in BLACKHOLE_DNS_IPS) {
                    addRoute(ip, 32)
                }
                for (ip6 in BLACKHOLE_DNS_IPV6_IPS) {
                    addRoute(ip6, 128)
                }
            }
            .setBlocking(true)
            .setMtu(1500)

        val tun = builder.establish() ?: run {
            Prefs.isVpnRunning = false
            showAlertNotification("VPN permission needed", "Tap to re-enable Taeb protection.")
            return
        }

        tunInterface = tun
        Prefs.isVpnRunning = true
        Prefs.tampered = false

        packetJob?.cancel()
        packetJob = scope.launch {
            runPacketLoop(tun)
        }
    }

    private fun stopTunnel() {
        packetJob?.cancel()
        packetJob = null
        try {
            tunInterface?.close()
        } catch (_: Exception) {
        }
        tunInterface = null
        Prefs.isVpnRunning = false
    }

    private fun pauseTemporarily(minutes: Int) {
        stopTunnel()
        val pauseMs = minutes * 60_000L
        Prefs.pauseUntilElapsedMs = SystemClock.elapsedRealtime() + pauseMs
        updateVpnNotification("Protection paused for $minutes min (auto-resumes)")

        resumeJob?.cancel()
        resumeJob = scope.launch {
            delay(pauseMs)
            Prefs.pauseUntilElapsedMs = 0L
            startForegroundCompat()
            startTunnel()
        }
    }

    private fun runPacketLoop(tun: ParcelFileDescriptor) {
        val input = FileInputStream(tun.fileDescriptor)
        val output = FileOutputStream(tun.fileDescriptor)
        val buffer = ByteArray(4096)

        while (scope.isActive && tunInterface != null) {
            val read = try {
                input.read(buffer)
            } catch (_: Exception) {
                break
            }
            if (read <= 0) continue

            val query = DnsPacket.parse(buffer, read) ?: continue
            scope.launch {
                val response = handleDnsQuery(query)
                if (response != null) {
                    synchronized(writeLock) {
                        try {
                            output.write(response)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    private fun handleDnsQuery(query: DnsPacket.ParsedQuery): ByteArray? {
        val domain = query.qname

        // 1. Local blocklist & DoH/Proxy bypass list
        if (Blocklist.isBlocked(domain)) {
            Prefs.incrementBlockedToday()
            return DnsPacket.buildNxDomainResponse(query)
        }

        // 2. Ad-blocking list (when enabled)
        if (Prefs.isAdBlockEnabled && Blocklist.isAdBlocked(domain)) {
            Prefs.incrementBlockedToday()
            Prefs.incrementAdsBlockedToday()
            return DnsPacket.buildNxDomainResponse(query)
        }

        // 2. SafeSearch enforcement (with AAAA + HTTPS NODATA fix to prevent IPv6/QUIC leak)
        val safeTarget = safeSearchTargetFor(domain)
        if (safeTarget != null) {
            return when (query.qtype) {
                DnsPacket.TYPE_A -> {
                    val ip = resolveSafeSearchTarget(safeTarget)
                    if (ip != null) DnsPacket.buildARecordResponse(query, ip)
                    else forwardUpstream(query)
                }
                DnsPacket.TYPE_AAAA, DnsPacket.TYPE_HTTPS -> {
                    DnsPacket.buildNoDataResponse(query)
                }
                else -> forwardUpstream(query)
            }
        }

        // 3. Forward to CleanBrowsing Adult Filter upstream (second layer of filtering)
        return forwardUpstream(query)
    }

    private fun safeSearchTargetFor(domain: String): String? {
        if (domain == "www.bing.com" || domain == "bing.com") return "strict.bing.com"
        if (domain == "www.youtube.com" || domain == "m.youtube.com" || domain == "youtubei.googleapis.com") {
            return "restrict.youtube.com"
        }
        if (domain == "www.google.com" || domain == "google.com" ||
            (domain.startsWith("www.google.") && domain.length <= 20) ||
            (domain.startsWith("google.") && domain.length <= 16)
        ) {
            return "forcesafesearch.google.com"
        }
        return null
    }

    private fun resolveSafeSearchTarget(targetHost: String): ByteArray? {
        val now = System.currentTimeMillis()
        safeSearchCache[targetHost]?.let { (ip, exp) ->
            if (now < exp) return ip
        }
        val queryBytes = DnsPacket.buildSimpleAQuery(targetHost)
        val resp = sendUdpDns(queryBytes) ?: return null
        val ip = DnsPacket.extractFirstARecord(resp) ?: return null
        safeSearchCache[targetHost] = Pair(ip, now + 3_600_000L) // cache 1 hour
        return ip
    }

    private fun forwardUpstream(query: DnsPacket.ParsedQuery): ByteArray? {
        val resp = sendUdpDns(query.dnsPayload) ?: return null
        return DnsPacket.wrapUdpResponse(query, resp)
    }

    private fun sendUdpDns(dnsPayload: ByteArray): ByteArray? {
        for (resolver in UPSTREAM_RESOLVERS) {
            repeat(2) { // initial attempt + 1 retry
                var socket: DatagramSocket? = null
                try {
                    socket = DatagramSocket()
                    if (!protect(socket)) return@repeat
                    socket.soTimeout = 3000
                    val addr = InetAddress.getByName(resolver)
                    val outPkt = DatagramPacket(dnsPayload, dnsPayload.size, addr, 53)
                    socket.send(outPkt)

                    val recvBuf = ByteArray(1500)
                    val inPkt = DatagramPacket(recvBuf, recvBuf.size)
                    socket.receive(inPkt)
                    return recvBuf.copyOf(inPkt.length)
                } catch (_: Exception) {
                    // retry or try fallback resolver
                } finally {
                    try {
                        socket?.close()
                    } catch (_: Exception) {
                    }
                }
            }
        }
        return null
    }

    override fun onRevoke() {
        stopTunnel()
        Prefs.tampered = true
        showAlertNotification(
            "Taeb protection was disabled!",
            "Open Taeb immediately to restore DNS protection."
        )
        // In Strict mode (Device Owner), Android allows silent restart
        if (DeviceOwnerPolicy.isDeviceOwner(this)) {
            startTunnel()
        }
        super.onRevoke()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (Prefs.isSetupComplete && !Prefs.isTemporarilyPaused()) {
            val am = getSystemService(AlarmManager::class.java)
            val restartIntent = Intent(this, DnsVpnService::class.java).apply { action = ACTION_START }
            val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    this, 99, restartIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
                )
            } else {
                PendingIntent.getService(
                    this, 99, restartIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
                )
            }
            am?.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 1000L, pi)
        }
    }

    override fun onDestroy() {
        stopTunnel()
        scope.cancel()
        super.onDestroy()
    }

    private fun buildVpnNotification(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, App.CHANNEL_VPN)
            .setContentTitle("Taeb")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun updateVpnNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIF_ID_VPN, buildVpnNotification(text))
    }

    private fun showAlertNotification(title: String, text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val pi = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(this, App.CHANNEL_ALERT)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
        nm.notify(NOTIF_ID_ALERT, notif)
    }

    companion object {
        const val ACTION_START = "com.example.guard.ACTION_START"
        const val ACTION_PAUSE_TEMP = "com.example.guard.ACTION_PAUSE_TEMP"
        const val ACTION_STOP = "com.example.guard.ACTION_STOP"

        private const val NOTIF_ID_VPN = 1001
        private const val NOTIF_ID_ALERT = 1002

        // CleanBrowsing Adult Filter primary/secondary + Cloudflare Family fallback
        private val UPSTREAM_RESOLVERS = listOf(
            "185.228.168.10",
            "185.228.169.11",
            "1.1.1.3"
        )

        // Public DoH/DoT IPs routed into TUN and dropped to block direct-IP DNS bypasses
        private val BLACKHOLE_DNS_IPS = listOf(
            "8.8.8.8", "8.8.4.4",
            "1.1.1.1", "1.0.0.1",
            "9.9.9.9", "149.112.112.112",
            "208.67.222.222", "208.67.220.220"
        )

        private val BLACKHOLE_DNS_IPV6_IPS = listOf(
            "2001:4860:4860::8888", "2001:4860:4860::8844",
            "2606:4700:4700::1111", "2606:4700:4700::1001",
            "2620:fe::fe", "2620:fe::9",
            "2620:119:35::35", "2620:119:53::53"
        )

        fun start(context: Context) {
            val intent = Intent(context, DnsVpnService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun pauseTemporarily(context: Context) {
            val intent = Intent(context, DnsVpnService::class.java).apply { action = ACTION_PAUSE_TEMP }
            context.startService(intent)
        }
    }
}
