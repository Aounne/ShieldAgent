package com.shieldagent2

import android.content.SharedPreferences
import java.util.Calendar

/** Tema y saludos de temporada. Todo se decide con la fecha del teléfono; no usa internet. */
object Seasonal {
    class Greeting(val title: String, val message: String, val key: String)

    /** Todo diciembre: tema navideño por defecto (el usuario puede apagarlo con el chip 🎄). */
    fun isDecember(): Boolean = Calendar.getInstance().get(Calendar.MONTH) == Calendar.DECEMBER

    /** Saludo del día (25/12 o 01/01) si todavía no se mostró este año. Se muestra una sola vez. */
    fun dueGreeting(prefs: SharedPreferences): Greeting? {
        val c = Calendar.getInstance()
        val year = c.get(Calendar.YEAR)
        val month = c.get(Calendar.MONTH)
        val day = c.get(Calendar.DAY_OF_MONTH)
        val g = when {
            month == Calendar.DECEMBER && day == 25 -> Greeting(
                "¡Feliz Navidad! 🎄",
                "Gracias por cuidar tu privacidad con ShieldAgent. Que pases una Navidad en paz… y sin anuncios.\n\n— NathLabs",
                "greeted_xmas_$year"
            )
            month == Calendar.JANUARY && day == 1 -> Greeting(
                "¡Feliz Año Nuevo! 🎆",
                "Que $year venga con más privacidad y menos anuncios.\n\n— NathLabs",
                "greeted_ny_$year"
            )
            else -> return null
        }
        return if (prefs.getBoolean(g.key, false)) null else g
    }
}
