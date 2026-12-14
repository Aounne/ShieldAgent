package com.shieldagent2

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Envío OPCIONAL de dominios a la lista comunitaria (un formulario de Google).
 * - Se envían TODOS los dominios bloqueados a mano, y solo cuando el usuario lo elige al desactivar.
 * - No se envía nombre, correo, apps ni ningún identificador: únicamente los dominios.
 * - Si las dos constantes de abajo no están configuradas, la opción no aparece en la app.
 */
object Contributor {
    /** Dirección de envío del formulario: https://docs.google.com/forms/d/e/<ID>/formResponse */
    const val FORM_URL = "https://docs.google.com/forms/d/e/1FAIpQLSclYvNjsEBudrWcM0-o7Yt6xOt4J8PB-Ivfo8M3aU-e5Tm-tg/formResponse"

    /** Campo del formulario donde van los dominios (por ejemplo entry.123456789). */
    const val FIELD = "entry.1166358972"

    private const val CHUNK = 100   // dominios por envío; si hay más, se mandan varios envíos
    private val DOMAIN = Regex("^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$")

    fun isConfigured(): Boolean =
        FORM_URL.startsWith("https://") && !FORM_URL.contains("TU_ID_DE_FORMULARIO") &&
            FIELD.startsWith("entry.") && FIELD != "entry.0000000000"

    /** Deja solo nombres de dominio válidos (sin IPs, rutas ni duplicados). */
    fun clean(domains: List<String>): List<String> =
        domains.map { it.trim().lowercase().trimEnd('.') }
            .filter { DOMAIN.matches(it) }
            .distinct()

    /** Bloquea el hilo: llamarlo desde un hilo auxiliar. Lanza una excepción si falla. */
    fun submit(domains: List<String>) {
        require(isConfigured()) { "El formulario no está configurado" }
        domains.chunked(CHUNK).forEach { post(it) }
    }

    private fun post(domains: List<String>) {
        val body = FIELD + "=" + URLEncoder.encode(domains.joinToString("\n"), "UTF-8")
        val c = URL(FORM_URL).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            c.setRequestProperty("User-Agent", "ShieldAgent")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code !in 200..399) error("HTTP $code")
        } finally {
            c.disconnect()
        }
    }
}
