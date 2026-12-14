package com.shieldagent2

import android.content.Context
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Historial de anuncios bloqueados: SOLO un número por día (por ejemplo "2026-12-09" -> 412).
 * No guarda dominios, ni apps, ni horas, y nunca sale del teléfono.
 * De esos números salen el resumen del día, el ranking de semanas, el de meses y el total del año.
 * El usuario puede borrarlo cuando quiera desde la pantalla de estadísticas.
 */
object History {
    private const val KEEP_DAYS = 800L          // alcanza para comparar con el año anterior
    private const val FLUSH_EVERY = 25
    private const val FLUSH_MS = 30_000L

    private var prefs: android.content.SharedPreferences? = null
    private val days = ConcurrentHashMap<String, Long>()
    private var pending = 0
    private var lastFlush = 0L

    private val DIAS = arrayOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom")
    private val MESES = arrayOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
        "agosto", "septiembre", "octubre", "noviembre", "diciembre")

    @Synchronized
    fun init(c: Context) {
        if (prefs != null) return
        val p = c.applicationContext.getSharedPreferences("history", Context.MODE_PRIVATE)
        prefs = p
        val limit = LocalDate.now().minusDays(KEEP_DAYS)
        val old = ArrayList<String>()
        for ((k, v) in p.all) {
            val d = try { LocalDate.parse(k) } catch (e: Exception) { null }
            val n = v as? Long
            if (d == null || n == null) { old.add(k); continue }
            if (d.isBefore(limit)) old.add(k) else days[k] = n
        }
        if (old.isNotEmpty()) p.edit().apply { old.forEach { remove(it) } }.apply()
        lastFlush = System.currentTimeMillis()
    }

    /** Suma un anuncio bloqueado hoy. Rápido: solo escribe a disco cada tanto. */
    @Synchronized
    fun add() {
        if (prefs == null) return
        val k = LocalDate.now().toString()
        days[k] = (days[k] ?: 0L) + 1
        pending++
        if (pending >= FLUSH_EVERY || System.currentTimeMillis() - lastFlush > FLUSH_MS) flush()
    }

    @Synchronized
    fun flush() {
        val p = prefs ?: return
        val e = p.edit()
        for ((k, v) in days) e.putLong(k, v)
        e.apply()
        pending = 0
        lastFlush = System.currentTimeMillis()
    }

    @Synchronized
    fun clear() {
        days.clear()
        prefs?.edit()?.clear()?.apply()
        pending = 0
    }

    private fun of(d: LocalDate): Long = days[d.toString()] ?: 0L

    private fun sum(from: LocalDate, to: LocalDate): Long {
        var t = 0L
        var d = from
        while (!d.isAfter(to)) { t += of(d); d = d.plusDays(1) }
        return t
    }

    private fun earlier(a: LocalDate, b: LocalDate): LocalDate = if (a.isAfter(b)) b else a

    private fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private fun fmt(n: Long): String = NumberFormat.getIntegerInstance(Locale("es", "UY")).format(n)

    private fun bar(v: Long, max: Long): String {
        if (v <= 0 || max <= 0) return ""
        return "█".repeat(maxOf(1, (v * 10 / max).toInt()))
    }

    private fun medal(pos: Int) = when (pos) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "  $pos." }

    @Synchronized
    fun report(): String {
        val today = LocalDate.now()
        val sb = StringBuilder()
        val weekStart = monday(today)

        sb.append("Hoy: ${fmt(of(today))}\n")
        sb.append("Esta semana: ${fmt(sum(weekStart, today))}\n")
        sb.append("Este mes: ${fmt(sum(today.withDayOfMonth(1), today))}\n")
        sb.append("Este año: ${fmt(sum(today.withDayOfYear(1), today))}\n")

        // Últimos 7 días
        sb.append("\nÚLTIMOS 7 DÍAS\n")
        val last7 = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val max7 = last7.maxOf { of(it) }
        for (d in last7) {
            val v = of(d)
            sb.append("${DIAS[d.dayOfWeek.value - 1]} ${d.dayOfMonth}/${d.monthValue}  ${bar(v, max7).padEnd(10)} ${fmt(v)}\n")
        }

        // Ranking de semanas (las últimas 8, de la que más bloqueó a la que menos)
        sb.append("\nRANKING DE SEMANAS (últimas 8)\n")
        val weeks = (0..7).map { weekStart.minusWeeks(it.toLong()) }
            .map { it to sum(it, earlier(it.plusDays(6), today)) }
            .sortedByDescending { it.second }
        weeks.forEachIndexed { i, (start, total) ->
            val tag = if (start == weekStart) " (actual)" else ""
            sb.append("${medal(i + 1)} semana del ${start.dayOfMonth}/${start.monthValue}$tag · ${fmt(total)}\n")
        }

        // Ranking de meses del año en curso
        sb.append("\nRANKING DE MESES ${today.year}\n")
        val months = (1..today.monthValue).map { m ->
            val first = LocalDate.of(today.year, m, 1)
            m to sum(first, earlier(first.plusMonths(1).minusDays(1), today))
        }.sortedByDescending { it.second }
        months.forEachIndexed { i, (m, total) ->
            sb.append("${medal(i + 1)} ${MESES[m - 1]} · ${fmt(total)}\n")
        }

        // Total anual
        sb.append("\nTOTAL ${today.year}: ${fmt(sum(today.withDayOfYear(1), today))} anuncios bloqueados\n")
        val prev = sum(LocalDate.of(today.year - 1, 1, 1), LocalDate.of(today.year - 1, 12, 31))
        if (prev > 0) sb.append("Total ${today.year - 1}: ${fmt(prev)}\n")
        return sb.toString()
    }

    @Synchronized
    fun isEmpty(): Boolean = days.isEmpty()
}
