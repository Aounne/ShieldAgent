package com.shieldagent2

/** Consulta DNS (IPv4/UDP:53) leída desde el túnel. */
class DnsQuery(
    val srcIp: ByteArray, val dstIp: ByteArray,
    val srcPort: Int, val dstPort: Int,
    val dns: ByteArray,      // solo la carga DNS
    val qname: String,
    val questionEnd: Int     // fin de la sección "question" dentro de dns
)

object DnsPacket {

    fun parse(buf: ByteArray, len: Int): DnsQuery? {
        if (len < 28 || (buf[0].toInt() shr 4) != 4) return null          // solo IPv4 por ahora
        val ihl = (buf[0].toInt() and 0x0F) * 4
        if (buf[9].toInt() != 17) return null                              // solo UDP
        val srcPort = u16(buf, ihl)
        val dstPort = u16(buf, ihl + 2)
        if (dstPort != 53) return null
        val dnsStart = ihl + 8
        val dnsLen = minOf(u16(buf, 2), len) - dnsStart
        if (dnsLen < 17) return null
        val dns = buf.copyOfRange(dnsStart, dnsStart + dnsLen)

        // Nombre de la consulta (formato de etiquetas)
        var p = 12
        val sb = StringBuilder()
        while (p < dns.size) {
            val l = dns[p].toInt() and 0xFF
            if (l == 0) { p++; break }
            if (l and 0xC0 != 0 || p + l >= dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(dns, p + 1, l, Charsets.US_ASCII))
            p += l + 1
        }
        val qEnd = p + 4                                                   // QTYPE + QCLASS
        if (qEnd > dns.size) return null
        return DnsQuery(buf.copyOfRange(12, 16), buf.copyOfRange(16, 20), srcPort, dstPort, dns, sb.toString(), qEnd)
    }

    /** Respuesta NXDOMAIN: "ese dominio no existe", el anuncio nunca carga. */
    fun nxdomain(q: DnsQuery): ByteArray {
        val r = q.dns.copyOf(q.questionEnd)
        r[2] = (0x80 or (q.dns[2].toInt() and 0x01)).toByte()   // QR=1, conserva RD
        r[3] = 0x83.toByte()                                    // RA=1, RCODE=3
        r[6] = 0; r[7] = 0; r[8] = 0; r[9] = 0; r[10] = 0; r[11] = 0   // sin answers
        return wrap(q, r)
    }

    /** Envuelve una carga DNS en un paquete IPv4/UDP de vuelta hacia la app. */
    fun wrap(q: DnsQuery, dnsPayload: ByteArray): ByteArray {
        val total = 20 + 8 + dnsPayload.size
        val p = ByteArray(total)
        p[0] = 0x45; p[8] = 64; p[9] = 17
        p[2] = (total shr 8).toByte(); p[3] = total.toByte()
        System.arraycopy(q.dstIp, 0, p, 12, 4)     // origen = el "servidor DNS" falso
        System.arraycopy(q.srcIp, 0, p, 16, 4)     // destino = la app
        val ck = checksum(p, 20)
        p[10] = (ck shr 8).toByte(); p[11] = ck.toByte()
        p[20] = (q.dstPort shr 8).toByte(); p[21] = q.dstPort.toByte()
        p[22] = (q.srcPort shr 8).toByte(); p[23] = q.srcPort.toByte()
        val ul = 8 + dnsPayload.size
        p[24] = (ul shr 8).toByte(); p[25] = ul.toByte()   // checksum UDP = 0 (válido en IPv4)
        System.arraycopy(dnsPayload, 0, p, 28, dnsPayload.size)
        return p
    }

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    private fun checksum(b: ByteArray, len: Int): Int {
        var sum = 0
        var i = 0
        while (i < len) { sum += u16(b, i); i += 2 }
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv() and 0xFFFF
    }
}
