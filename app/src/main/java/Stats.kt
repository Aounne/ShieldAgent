package com.shieldagent2

/**
 * Contadores y registro de dominios consultados, con la app que los pidió.
 * El registro y los dominios viven solo en memoria: nunca se escriben a disco ni salen del teléfono,
 * y se borran al desactivar ShieldAgent.
 * Lo único que se conserva entre sesiones es el NÚMERO de anuncios bloqueados por día (ver History.kt).
 */
object Stats {
    class Entry(val domain: String, val blocked: Boolean, val app: String)
    class AppStat(val app: String, val blocked: Int, val allowed: Int)
    class AppDomain(val domain: String, val count: Int)

    private const val MAX_ENTRIES = 300
    private const val MAX_DOMAINS_PER_APP = 500
    private val log = ArrayDeque<Entry>()
    private val appCounts = LinkedHashMap<String, IntArray>()   // app -> [bloqueadas, permitidas]
    private val appDomains = LinkedHashMap<String, LinkedHashMap<String, Int>>()   // app -> dominio -> consultas

    @Volatile var blockedCount = 0; private set
    @Volatile var allowedCount = 0; private set
    @Volatile var listener: (() -> Unit)? = null

    @Synchronized
    fun record(domain: String, blocked: Boolean, app: String) {
        if (blocked) { blockedCount++; History.add() } else allowedCount++
        appCounts.getOrPut(app) { IntArray(2) }[if (blocked) 0 else 1]++
        val doms = appDomains.getOrPut(app) { LinkedHashMap() }
        if (doms.containsKey(domain) || doms.size < MAX_DOMAINS_PER_APP) doms[domain] = (doms[domain] ?: 0) + 1
        log.addLast(Entry(domain, blocked, app))
        if (log.size > MAX_ENTRIES) log.removeFirst()
        listener?.invoke()
    }

    /** Más recientes primero. */
    @Synchronized
    fun snapshot(): List<Entry> = log.toList().asReversed()

    /** Apps con más bloqueos primero. */
    @Synchronized
    fun snapshotApps(): List<AppStat> =
        appCounts.map { AppStat(it.key, it.value[0], it.value[1]) }
            .sortedWith(compareByDescending<AppStat> { it.blocked }.thenByDescending { it.allowed })

    /** Dominios que pidió una app en esta sesión, los más consultados primero. */
    @Synchronized
    fun domainsOf(app: String): List<AppDomain> =
        appDomains[app]?.map { AppDomain(it.key, it.value) }
            ?.sortedWith(compareByDescending<AppDomain> { it.count }.thenBy { it.domain })
            ?: emptyList()

    @Synchronized
    fun clear() {
        log.clear(); appCounts.clear(); appDomains.clear(); blockedCount = 0; allowedCount = 0
        listener?.invoke()
    }
}
