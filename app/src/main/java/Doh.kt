package com.shieldagent2

import java.net.HttpURLConnection
import java.net.URL

/**
 * DNS sobre HTTPS (RFC 8484) hacia Cloudflare (1.1.1.1).
 * Las consultas viajan cifradas, así que quien comparte tu red (wifi pública, operador)
 * no ve qué dominios pedís. Se usa la dirección IP para no depender de resolver un nombre.
 * El tráfico de ShieldAgent no pasa por su propia VPN, así que esto sale directo.
 */
object Doh {
    /** Valor inicial de la opción. Cambialo a true cuando lo hayas probado en tus teléfonos. */
    const val DEFAULT = false

    private const val ENDPOINT = "https://1.1.1.1/dns-query"
    private const val MAX_RESPONSE = 65_535

    @Volatile var enabled = DEFAULT

    /** Bloquea el hilo. Devuelve la respuesta DNS tal cual o lanza una excepción si algo falla. */
    fun query(dns: ByteArray): ByteArray {
        val c = URL(ENDPOINT).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 4_000
        c.readTimeout = 4_000
        c.setRequestProperty("Content-Type", "application/dns-message")
        c.setRequestProperty("Accept", "application/dns-message")
        c.setFixedLengthStreamingMode(dns.size)
        c.outputStream.use { it.write(dns) }
        val code = c.responseCode
        if (code != 200) {
            c.errorStream?.close()
            error("DoH HTTP $code")
        }
        val body = c.inputStream.use { it.readBytes() }
        if (body.size < 12 || body.size > MAX_RESPONSE) error("respuesta DoH inválida")
        if (body[0] != dns[0] || body[1] != dns[1]) error("la respuesta no corresponde a la consulta")
        return body
    }
}
