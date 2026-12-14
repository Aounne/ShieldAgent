package com.shieldagent2

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Lista de dominios = lista base: la del APK (assets/blocklist.txt) o, si es más nueva, la descargada con "Actualizar lista"
 *                   + dominios guardados por el usuario (filesDir/mis_dominios.txt)
 *                   + bloqueos y permisos manuales pendientes (SharedPreferences privadas).
 * Todo se guarda únicamente en el teléfono.
 */
class Blocklist private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("shield", Context.MODE_PRIVATE)
    private val savedFile = File(context.filesDir, "mis_dominios.txt")
    @Volatile private var listed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile private var allowed: Set<String> = prefs.getStringSet("allowed", emptySet())!!.toSet()
    @Volatile private var userBlocked: Set<String> = prefs.getStringSet("blocked", emptySet())!!.toSet()

    companion object {
        @Volatile private var inst: Blocklist? = null
        fun get(c: Context): Blocklist = inst ?: synchronized(this) {
            inst ?: Blocklist(c.applicationContext).also { inst = it }
        }
    }

    init {
        listed = loadAll()
    }

    private fun loadAll(): MutableSet<String> {
        val s: MutableSet<String> = ConcurrentHashMap.newKeySet()
        val downloaded = ListUpdater.downloadedFile(context)
        // La lista descargada es la lista completa: si es más nueva que la del APK, la reemplaza.
        if (downloaded.exists() && prefs.getLong("listVersion", 0L) > ListUpdater.ASSET_LIST_VERSION) {
            downloaded.bufferedReader().useLines { loadInto(s, it) }
        } else {
            context.assets.open("blocklist.txt").bufferedReader().useLines { loadInto(s, it) }
        }
        if (savedFile.exists()) savedFile.bufferedReader().useLines { loadInto(s, it) }
        return s
    }

    /** Vuelve a leer todas las listas (después de descargar una nueva). Se puede llamar desde un hilo auxiliar. */
    fun reload() {
        listed = loadAll()
    }

    private fun loadInto(target: MutableSet<String>, lines: Sequence<String>) {
        lines.map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { target.add(it) }
    }

    /** Bloquea el dominio y sus subdominios (a.b.ads.com -> ads.com). La lista blanca gana. */
    fun isBlocked(domain: String): Boolean {
        val l = listed
        var d = norm(domain)
        while (true) {
            if (d in allowed) return false
            if (d in l || d in userBlocked) return true
            val dot = d.indexOf('.')
            if (dot < 0) return false
            d = d.substring(dot + 1)
        }
    }

    /** ¿Ya está cubierto por la lista (base, descargada o guardada)? */
    private fun inList(domain: String): Boolean {
        val l = listed
        var d = norm(domain)
        while (true) {
            if (d in l) return true
            val dot = d.indexOf('.')
            if (dot < 0) return false
            d = d.substring(dot + 1)
        }
    }

    /** Dominios que el usuario bloqueó a mano y que todavía no figuran en la lista. */
    fun pendingManual(): List<String> = userBlocked.filter { !inList(it) }.sorted()

    /** Pasa los bloqueos manuales a la lista guardada. Devuelve cuántos dominios agregó. */
    fun savePending(): Int {
        val pending = pendingManual()
        if (pending.isNotEmpty()) {
            val header = if (savedFile.exists()) "" else "# Dominios agregados por el usuario desde ShieldAgent\n"
            savedFile.appendText(header + pending.joinToString("\n", postfix = "\n"))
            listed.addAll(pending)
        }
        userBlocked = emptySet()     // lo pendiente ya quedó en la lista (o ya estaba en ella)
        save()
        return pending.size
    }

    fun allow(domain: String) {
        val d = norm(domain)
        allowed = allowed + d; userBlocked = userBlocked - d; save()
    }

    fun block(domain: String) {
        val d = norm(domain)
        userBlocked = userBlocked + d; allowed = allowed - d; save()
    }

    private fun norm(d: String) = d.lowercase().trimEnd('.')

    private fun save() {
        prefs.edit().putStringSet("allowed", allowed).putStringSet("blocked", userBlocked).apply()
    }
}
