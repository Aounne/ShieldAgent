package com.shieldagent2

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Actualiza SOLO la lista de dominios, sin reinstalar la app.
 * - Lee lista/lista.json (versión, dirección de la lista, huella SHA-256, cantidad de dominios).
 * - Solo https. La lista se verifica con su huella antes de usarse.
 * - Es un dato, no código: no necesita permiso para instalar apps, así que sirve también para la versión de Play.
 * - No se envía ningún dato del usuario: son simples GET.
 */
object ListUpdater {
    /** Dirección de tu lista.json (https). */
    const val LIST_JSON_URL = "https://raw.githubusercontent.com/Aounne/ShieldAgent/main/lista/lista.json"

    /** Versión de la lista que viene DENTRO del APK (assets/blocklist.txt). Subila al publicar un APK con lista más nueva. */
    const val ASSET_LIST_VERSION = 1L

    private const val MAX_BYTES = 30L * 1024 * 1024
    private val DOMAIN = Regex("^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$")

    class Info(val listVersion: Long, val url: String, val sha256: String, val domains: Long)

    fun downloadedFile(c: Context) = File(c.filesDir, "lista_descargada.txt")

    /** Versión de lista que el teléfono tiene en uso (la del APK o la descargada, la mayor). */
    fun installedVersion(c: Context): Long =
        maxOf(ASSET_LIST_VERSION, c.getSharedPreferences("shield", Context.MODE_PRIVATE).getLong("listVersion", 0L))

    private fun open(url: String): HttpURLConnection {
        require(url.startsWith("https://")) { "La dirección debe ser https" }
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "ShieldAgent")
        val code = c.responseCode
        if (code !in 200..299) {
            c.disconnect()
            error("HTTP $code")
        }
        return c
    }

    /** Bloquea el hilo: llamarlo desde un hilo auxiliar. */
    fun fetchInfo(): Info {
        val conn = open(LIST_JSON_URL)
        try {
            if (conn.contentLength > 65_536) error("lista.json demasiado grande")
            val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val sha = j.getString("sha256").trim().lowercase()
            require(sha.length == 64) { "sha256 inválido" }
            return Info(j.getLong("listVersion"), j.getString("url"), sha, j.optLong("domains", 0L))
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Bloquea el hilo. Descarga, verifica y deja la lista lista para usar.
     * La huella se calcula ignorando los saltos de línea de Windows (\r), así no depende de cómo guarde el archivo Git.
     */
    fun download(c: Context, info: Info) {
        val tmp = File(c.filesDir, "lista_descargada.tmp")
        val conn = open(info.url)
        try {
            if (conn.contentLengthLong > MAX_BYTES) error("Archivo demasiado grande")
            val md = MessageDigest.getInstance("SHA-256")
            var total = 0L
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) error("Archivo demasiado grande")
                        output.write(buf, 0, n)
                        for (i in 0 until n) if (buf[i] != '\r'.code.toByte()) md.update(buf[i])
                    }
                }
            }
            val hash = md.digest().joinToString("") { "%02x".format(it) }
            if (hash != info.sha256) error("La lista no coincide con la huella SHA-256 publicada")

            // Control de sanidad: tiene que parecer una lista de dominios.
            var lines = 0
            var valid = 0
            tmp.bufferedReader().useLines { seq ->
                seq.map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .forEach { lines++; if (DOMAIN.matches(it)) valid++ }
            }
            if (valid < 1000 || valid * 100L < lines * 95L) error("El archivo no parece una lista de dominios")

            val dest = downloadedFile(c)
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) error("No se pudo guardar la lista")
            c.getSharedPreferences("shield", Context.MODE_PRIVATE).edit()
                .putLong("listVersion", info.listVersion).apply()
        } finally {
            conn.disconnect()
            tmp.delete()
        }
    }
}
