package com.example.guard.vpn

import java.nio.ByteBuffer
import java.util.Locale

/**
 * Lightweight, allocation-conscious IPv4/IPv6 + UDP + DNS packet parser and response builder.
 * Handles standard 20-byte IPv4 and 40-byte IPv6 headers; drops fragmented or non-UDP-53 packets.
 */
object DnsPacket {
    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val TYPE_HTTPS = 65

    private const val PROTO_UDP = 17
    private const val DNS_PORT = 53

    data class ParsedQuery(
        val ipVersion: Int,          // 4 or 6
        val ipHeaderLen: Int,        // 20 (IPv4) or 40 (IPv6)
        val srcIp: ByteArray,        // 4 or 16 bytes
        val dstIp: ByteArray,        // 4 or 16 bytes
        val srcPort: Int,
        val dstPort: Int,
        val dnsPayload: ByteArray,
        val txId: Int,
        val qname: String,
        val qtype: Int,
        val qclass: Int,
        val questionEndOffset: Int   // offset inside dnsPayload right after QCLASS
    )

    fun parse(packet: ByteArray, length: Int): ParsedQuery? {
        if (length < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F

        val ipHeaderLen: Int
        val srcIp: ByteArray
        val dstIp: ByteArray

        when (version) {
            4 -> {
                ipHeaderLen = (packet[0].toInt() and 0x0F) * 4
                if (ipHeaderLen < 20 || length < ipHeaderLen + 8) return null
                // Drop fragmented IPv4 packets
                val flagsFrag = readU16(packet, 6)
                if ((flagsFrag and 0x3FFF) != 0) return null
                val proto = packet[9].toInt() and 0xFF
                if (proto != PROTO_UDP) return null
                srcIp = packet.copyOfRange(12, 16)
                dstIp = packet.copyOfRange(16, 20)
            }
            6 -> {
                ipHeaderLen = 40
                if (length < 48) return null
                val nextHeader = packet[6].toInt() and 0xFF
                if (nextHeader != PROTO_UDP) return null
                srcIp = packet.copyOfRange(8, 24)
                dstIp = packet.copyOfRange(24, 40)
            }
            else -> return null
        }

        val srcPort = readU16(packet, ipHeaderLen)
        val dstPort = readU16(packet, ipHeaderLen + 2)
        if (dstPort != DNS_PORT) return null

        val udpLen = readU16(packet, ipHeaderLen + 4)
        val dnsStart = ipHeaderLen + 8
        val dnsLen = minOf(udpLen - 8, length - dnsStart)
        if (dnsLen < 12) return null

        val dnsPayload = packet.copyOfRange(dnsStart, dnsStart + dnsLen)
        val txId = readU16(dnsPayload, 0)
        val flags = readU16(dnsPayload, 2)
        // Must be a standard query (QR == 0) with at least 1 question
        if ((flags and 0x8000) != 0) return null
        val qdCount = readU16(dnsPayload, 4)
        if (qdCount < 1) return null

        val parsedName = parseQname(dnsPayload, 12) ?: return null
        val qname = parsedName.first
        val offset = parsedName.second
        if (offset + 4 > dnsPayload.size) return null

        val qtype = readU16(dnsPayload, offset)
        val qclass = readU16(dnsPayload, offset + 2)

        return ParsedQuery(
            ipVersion = version,
            ipHeaderLen = ipHeaderLen,
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            txId = txId,
            qname = qname,
            qtype = qtype,
            qclass = qclass,
            questionEndOffset = offset + 4
        )
    }

    private fun parseQname(dns: ByteArray, start: Int): Pair<String, Int>? {
        val sb = StringBuilder()
        var pos = start
        var safety = 0
        while (pos < dns.size && safety++ < 128) {
            val len = dns[pos].toInt() and 0xFF
            if (len == 0) {
                return Pair(sb.toString().lowercase(Locale.US), pos + 1)
            }
            // Reject compressed pointers in QNAME for safety
            if ((len and 0xC0) != 0) return null
            pos++
            if (pos + len > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until len) {
                sb.append((dns[pos + i].toInt() and 0xFF).toChar())
            }
            pos += len
        }
        return null
    }

    /** Builds an NXDOMAIN (RCODE 3) IP+UDP+DNS packet responding to [query]. */
    fun buildNxDomainResponse(query: ParsedQuery): ByteArray {
        val dnsResp = buildHeaderOnlyDnsResponse(query, rcode = 3)
        return wrapUdpResponse(query, dnsResp)
    }

    /** Builds a NODATA (RCODE 0, 0 answers) IP+UDP+DNS packet (used for AAAA/HTTPS on SafeSearch hosts). */
    fun buildNoDataResponse(query: ParsedQuery): ByteArray {
        val dnsResp = buildHeaderOnlyDnsResponse(query, rcode = 0)
        return wrapUdpResponse(query, dnsResp)
    }

    /** Builds an A-record IP+UDP+DNS response pointing to [ipv4] (4 bytes). */
    fun buildARecordResponse(query: ParsedQuery, ipv4: ByteArray, ttlSeconds: Int = 300): ByteArray {
        require(ipv4.size == 4) { "IPv4 address must be 4 bytes" }
        val qSectionLen = query.questionEndOffset - 12
        // 12 header + question + 16-byte A-record answer (pointer 0xC00C + type + class + ttl + rdlen + 4 ip)
        val dns = ByteArray(12 + qSectionLen + 16)
        writeU16(dns, 0, query.txId)
        val rd = readU16(query.dnsPayload, 2) and 0x0100
        writeU16(dns, 2, 0x8080 or rd) // QR=1, RA=1, RCODE=0
        writeU16(dns, 4, 1) // QDCOUNT = 1
        writeU16(dns, 6, 1) // ANCOUNT = 1
        writeU16(dns, 8, 0) // NSCOUNT = 0
        writeU16(dns, 10, 0) // ARCOUNT = 0
        System.arraycopy(query.dnsPayload, 12, dns, 12, qSectionLen)

        val ans = 12 + qSectionLen
        writeU16(dns, ans, 0xC00C) // pointer to QNAME at offset 12
        writeU16(dns, ans + 2, TYPE_A)
        writeU16(dns, ans + 4, 1) // CLASS IN
        writeU32(dns, ans + 6, ttlSeconds)
        writeU16(dns, ans + 10, 4) // RDLENGTH = 4
        System.arraycopy(ipv4, 0, dns, ans + 12, 4)

        return wrapUdpResponse(query, dns)
    }

    private fun buildHeaderOnlyDnsResponse(query: ParsedQuery, rcode: Int): ByteArray {
        val qSectionLen = query.questionEndOffset - 12
        val dns = ByteArray(12 + qSectionLen)
        writeU16(dns, 0, query.txId)
        val rd = readU16(query.dnsPayload, 2) and 0x0100
        writeU16(dns, 2, 0x8080 or rd or (rcode and 0x0F))
        writeU16(dns, 4, 1) // QDCOUNT = 1
        writeU16(dns, 6, 0) // ANCOUNT = 0
        writeU16(dns, 8, 0)
        writeU16(dns, 10, 0)
        System.arraycopy(query.dnsPayload, 12, dns, 12, qSectionLen)
        return dns
    }

    /** Wraps raw DNS response bytes in an IPv4 or IPv6 + UDP packet swapping src/dst from [query]. */
    fun wrapUdpResponse(query: ParsedQuery, dnsResponse: ByteArray): ByteArray {
        val udpLen = 8 + dnsResponse.size
        return if (query.ipVersion == 4) {
            val totalLen = 20 + udpLen
            val out = ByteArray(totalLen)
            out[0] = 0x45.toByte() // IPv4, IHL=5 (20 bytes)
            out[1] = 0
            writeU16(out, 2, totalLen)
            writeU16(out, 4, (query.txId xor 0x5A5A) and 0xFFFF)
            writeU16(out, 6, 0x4000) // Don't Fragment
            out[8] = 64 // TTL
            out[9] = PROTO_UDP.toByte()
            writeU16(out, 10, 0) // checksum placeholder
            // Swap src and dst IPs
            System.arraycopy(query.dstIp, 0, out, 12, 4)
            System.arraycopy(query.srcIp, 0, out, 16, 4)
            writeU16(out, 10, ipv4HeaderChecksum(out, 0, 20))

            // UDP header
            writeU16(out, 20, query.dstPort)
            writeU16(out, 22, query.srcPort)
            writeU16(out, 24, udpLen)
            writeU16(out, 26, 0) // checksum placeholder
            System.arraycopy(dnsResponse, 0, out, 28, dnsResponse.size)

            val udpCs = udpChecksumV4(query.dstIp, query.srcIp, out, 20, udpLen)
            writeU16(out, 26, udpCs)
            out
        } else {
            val totalLen = 40 + udpLen
            val out = ByteArray(totalLen)
            out[0] = 0x60.toByte() // IPv6
            writeU16(out, 4, udpLen)
            out[6] = PROTO_UDP.toByte()
            out[7] = 64 // Hop Limit
            // Swap src and dst IPs
            System.arraycopy(query.dstIp, 0, out, 8, 16)
            System.arraycopy(query.srcIp, 0, out, 24, 16)

            // UDP header
            writeU16(out, 40, query.dstPort)
            writeU16(out, 42, query.srcPort)
            writeU16(out, 44, udpLen)
            writeU16(out, 46, 0)
            System.arraycopy(dnsResponse, 0, out, 48, dnsResponse.size)

            val udpCs = udpChecksumV6(query.dstIp, query.srcIp, out, 40, udpLen)
            writeU16(out, 46, udpCs)
            out
        }
    }

    /** Extracts the first A-record IPv4 address from a raw DNS response payload (for SafeSearch cache). */
    fun extractFirstARecord(dns: ByteArray): ByteArray? {
        if (dns.size < 12) return null
        val qdCount = readU16(dns, 4)
        val anCount = readU16(dns, 6)
        if (anCount == 0) return null

        var pos = 12
        repeat(qdCount) {
            pos = skipName(dns, pos) ?: return null
            pos += 4 // QTYPE + QCLASS
            if (pos > dns.size) return null
        }

        repeat(anCount) {
            pos = skipName(dns, pos) ?: return null
            if (pos + 10 > dns.size) return null
            val type = readU16(dns, pos)
            val rdLen = readU16(dns, pos + 8)
            pos += 10
            if (pos + rdLen > dns.size) return null
            if (type == TYPE_A && rdLen == 4) {
                return dns.copyOfRange(pos, pos + 4)
            }
            pos += rdLen
        }
        return null
    }

    /** Builds a raw DNS A-record query payload for [domain] (used to resolve SafeSearch targets). */
    fun buildSimpleAQuery(domain: String, txId: Int = 0x1234): ByteArray {
        val labels = domain.trimEnd('.').split('.')
        val bodyLen = labels.sumOf { 1 + it.length } + 1 + 4
        val buf = ByteBuffer.allocate(12 + bodyLen)
        buf.putShort(txId.toShort())
        buf.putShort(0x0100.toShort()) // Standard query, RD=1
        buf.putShort(1) // QDCOUNT
        buf.putShort(0)
        buf.putShort(0)
        buf.putShort(0)
        for (label in labels) {
            buf.put(label.length.toByte())
            for (ch in label) buf.put(ch.code.toByte())
        }
        buf.put(0)
        buf.putShort(TYPE_A.toShort())
        buf.putShort(1) // CLASS IN
        return buf.array()
    }

    private fun skipName(dns: ByteArray, start: Int): Int? {
        var pos = start
        var safety = 0
        while (pos < dns.size && safety++ < 128) {
            val len = dns[pos].toInt() and 0xFF
            if (len == 0) return pos + 1
            if ((len and 0xC0) == 0xC0) return pos + 2
            pos += 1 + len
        }
        return null
    }

    internal fun ipv4HeaderChecksum(buf: ByteArray, offset: Int, len: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + len) {
            sum += readU16(buf, i)
            i += 2
        }
        return foldChecksum(sum)
    }

    internal fun udpChecksumV4(
        srcIp: ByteArray,
        dstIp: ByteArray,
        buf: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        var sum = 0L
        sum += readU16(srcIp, 0) + readU16(srcIp, 2)
        sum += readU16(dstIp, 0) + readU16(dstIp, 2)
        sum += PROTO_UDP
        sum += udpLen
        sum += sumBytes(buf, udpOffset, udpLen)
        val result = foldChecksum(sum)
        return if (result == 0) 0xFFFF else result
    }

    internal fun udpChecksumV6(
        srcIp: ByteArray,
        dstIp: ByteArray,
        buf: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        var sum = 0L
        for (i in 0 until 16 step 2) {
            sum += readU16(srcIp, i)
            sum += readU16(dstIp, i)
        }
        sum += (udpLen ushr 16) and 0xFFFF
        sum += udpLen and 0xFFFF
        sum += PROTO_UDP
        sum += sumBytes(buf, udpOffset, udpLen)
        val result = foldChecksum(sum)
        return if (result == 0) 0xFFFF else result
    }

    private fun sumBytes(buf: ByteArray, offset: Int, len: Int): Long {
        var sum = 0L
        var i = offset
        val end = offset + len
        while (i + 1 < end) {
            sum += readU16(buf, i)
            i += 2
        }
        if (i < end) {
            sum += (buf[i].toInt() and 0xFF) shl 8
        }
        return sum
    }

    private fun foldChecksum(initial: Long): Int {
        var sum = initial
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun readU16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun writeU16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }

    private fun writeU32(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }
}
