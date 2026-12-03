package com.example.guard

import com.example.guard.vpn.DnsPacket
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DnsPacketTest {

    private fun buildIpv4DnsQueryPacket(domain: String, qtype: Int = DnsPacket.TYPE_A): ByteArray {
        val dns = DnsPacket.buildSimpleAQuery(domain, txId = 0xABCD)
        // Patch QTYPE at dns.size - 4
        dns[dns.size - 4] = ((qtype ushr 8) and 0xFF).toByte()
        dns[dns.size - 3] = (qtype and 0xFF).toByte()

        val udpLen = 8 + dns.size
        val totalLen = 20 + udpLen
        val pkt = ByteArray(totalLen)
        pkt[0] = 0x45.toByte()
        pkt[2] = ((totalLen ushr 8) and 0xFF).toByte()
        pkt[3] = (totalLen and 0xFF).toByte()
        pkt[8] = 64
        pkt[9] = 17 // UDP
        // src 10.111.0.2 -> dst 10.111.0.1
        pkt[12] = 10; pkt[13] = 111; pkt[14] = 0; pkt[15] = 2
        pkt[16] = 10; pkt[17] = 111; pkt[18] = 0; pkt[19] = 1
        // UDP src 54321 -> dst 53
        pkt[20] = (54321 ushr 8).toByte(); pkt[21] = (54321 and 0xFF).toByte()
        pkt[22] = 0; pkt[23] = 53
        pkt[24] = ((udpLen ushr 8) and 0xFF).toByte(); pkt[25] = (udpLen and 0xFF).toByte()
        System.arraycopy(dns, 0, pkt, 28, dns.size)
        return pkt
    }

    @Test
    fun parsesQueryAndBuildsNxDomain() {
        val req = buildIpv4DnsQueryPacket("pornhub.com")
        val parsed = DnsPacket.parse(req, req.size)
        assertNotNull(parsed)
        assertEquals("pornhub.com", parsed!!.qname)
        assertEquals(DnsPacket.TYPE_A, parsed.qtype)

        val nx = DnsPacket.buildNxDomainResponse(parsed)
        // Verify swapped IPs (src=10.111.0.1, dst=10.111.0.2)
        assertArrayEquals(byteArrayOf(10, 111, 0, 1), nx.copyOfRange(12, 16))
        assertArrayEquals(byteArrayOf(10, 111, 0, 2), nx.copyOfRange(16, 20))
        // Verify RCODE == 3 (NXDOMAIN) and QR == 1
        val flags = ((nx[30].toInt() and 0xFF) shl 8) or (nx[31].toInt() and 0xFF)
        assertEquals(0x8000, flags and 0x8000)
        assertEquals(3, flags and 0x000F)
        // Verify IPv4 header checksum validates to 0
        assertEquals(0, DnsPacket.ipv4HeaderChecksum(nx, 0, 20))
    }

    @Test
    fun buildsARecordAndNoDataResponses() {
        val reqA = buildIpv4DnsQueryPacket("www.google.com", DnsPacket.TYPE_A)
        val parsedA = DnsPacket.parse(reqA, reqA.size)!!
        val safeIp = byteArrayOf(216.toByte(), 239.toByte(), 38, 120)
        val respA = DnsPacket.buildARecordResponse(parsedA, safeIp)
        val dnsPart = respA.copyOfRange(28, respA.size)
        assertArrayEquals(safeIp, DnsPacket.extractFirstARecord(dnsPart))

        val reqAaaa = buildIpv4DnsQueryPacket("www.google.com", DnsPacket.TYPE_AAAA)
        val parsedAaaa = DnsPacket.parse(reqAaaa, reqAaaa.size)!!
        val noData = DnsPacket.buildNoDataResponse(parsedAaaa)
        val anCount = ((noData[34].toInt() and 0xFF) shl 8) or (noData[35].toInt() and 0xFF)
        assertEquals(0, anCount)
    }
}
