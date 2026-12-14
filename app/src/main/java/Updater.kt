package com.shieldagent2

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Buscar y descargar actualizaciones desde un archivo version.json que vos publicás.
 * - Solo https.
 * - El APK se verifica con su huella SHA-256 antes de ofrecer instalarlo.
 * - Android además rechaza cualquier APK que no esté firmado con la MISMA clave que la app instalada.
 * - No se envía ningún dato del usuario: es un simple GET.
 */
object Updater {
    /** URL de tu version.json. CAMBIALA por la tuya (tiene que ser https). */
    const val UPDATE_JSON_URL = "https://raw.githubusercontent.com/Aounne/ShieldAgent/main/version.json."

    private const val MAX_APK_BYTES = 100L * 1024 * 1024

    class Info(
        val versionCode: Long,
        val versionName: String,
        val apkUrl: String,
        val sha256: String,
        val notes: String
    )

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "ShieldAgent")
        if (c.responseCode !in 200..299) {
            val code = c.responseCode
            c.disconnect()
            error("HTTP $code")
        }
        return c
    }

    /** Bloquea el hilo: llamarlo desde un hilo auxiliar. */
    fun fetchInfo(): Info {
        require(UPDATE_JSON_URL.startsWith("https://")) { "La URL de actualización debe ser https" }
        val conn = open(UPDATE_JSON_URL)
        try {
            if (conn.contentLength > 65_536) error("version.json demasiado grande")
            val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val apk = j.getString("apkUrl")
            require(apk.startsWith("https://")) { "apkUrl debe ser https" }
            val sha = j.getString("sha256").trim().lowercase()
            require(sha.length == 64) { "sha256 inválido" }
            return Info(j.getLong("versionCode"), j.getString("versionName"), apk, sha, j.optString("notes", ""))
        } finally {
            conn.disconnect()
        }
    }

    /** Bloquea el hilo: llamarlo desde un hilo auxiliar. [onProgress] recibe 0..100. */
    fun download(context: Context, info: Info, onProgress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }                 // limpia descargas viejas
        val out = File(dir, "ShieldAgent-${info.versionName}.apk")
        val conn = open(info.apkUrl)
        try {
            val total = conn.contentLengthLong
            if (total > MAX_APK_BYTES) error("Archivo demasiado grande")
            val md = MessageDigest.getInstance("SHA-256")
            var done = 0L
            var last = -1
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        done += n
                        if (done > MAX_APK_BYTES) error("Archivo demasiado grande")
                        md.update(buf, 0, n)
                        output.write(buf, 0, n)
                        if (total > 0) {
                            val p = (done * 100 / total).toInt()
                            if (p != last) { last = p; onProgress(p) }
                        }
                    }
                }
            }
            val hash = md.digest().joinToString("") { "%02x".format(it) }
            if (hash != info.sha256) {
                out.delete()
                error("La descarga no coincide con la huella SHA-256 publicada")
            }
            return out
        } finally {
            conn.disconnect()
        }
    }

    /** Abre el instalador del sistema: el usuario confirma la instalación. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
