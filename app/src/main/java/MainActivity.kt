package com.shieldagent2

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

private class Palette(
    val bg: Int, val text: Int, val subtle: Int,
    val button: Int, val buttonText: Int, val divider: Int,
    val accent: Int, val onAccent: Int, val footer: Int
)

private val GOLD = 0xFFD4AF37.toInt()
private val LIGHT = Palette(
    0xFFF1F1EF.toInt(), 0xFF1B1B1B.toInt(), 0xFF5F5F5F.toInt(),
    0xFFE0DED8.toInt(), 0xFF1B1B1B.toInt(), 0xFFD0CEC8.toInt(),
    GOLD, 0xFF111111.toInt(), 0xFF555555.toInt()
)
private val DARK = Palette(
    0xFF111111.toInt(), 0xFFEDEDED.toInt(), 0xFF9A9A9A.toInt(),
    0xFF2A2A2A.toInt(), 0xFFEDEDED.toInt(), 0xFF2E2E2E.toInt(),
    GOLD, 0xFF111111.toInt(), 0xFF7A7A7A.toInt()
)
// Tema navideño (todo diciembre): crema y verde en claro; verde muy oscuro en oscuro; acento rojo.
private val XMAS_LIGHT = Palette(
    0xFFF7F2EA.toInt(), 0xFF1E2A22.toInt(), 0xFF4F6355.toInt(),
    0xFFDCE8DC.toInt(), 0xFF1B3A26.toInt(), 0xFFCBD9CB.toInt(),
    0xFFC62828.toInt(), 0xFFFFFFFF.toInt(), 0xFF55655A.toInt()
)
private val XMAS_DARK = Palette(
    0xFF0D1712.toInt(), 0xFFEFF5EF.toInt(), 0xFF9DB5A3.toInt(),
    0xFF1F3A2A.toInt(), 0xFFEFF5EF.toInt(), 0xFF22382B.toInt(),
    0xFFE53935.toInt(), 0xFFFFFFFF.toInt(), 0xFF6F8575.toInt()
)

class MainActivity : ComponentActivity() {

    companion object {
        /** Correo al que llegan los comentarios. CAMBIALO por el tuyo. */
        private const val FEEDBACK_EMAIL = "natanielfrias98@gmail.com"

        /** Enlace público de tu Google Form de calificación (el que termina en /viewform). Si lo dejás así, el botón no aparece. */
        private const val RATING_URL = "https://docs.google.com/forms/d/e/1FAIpQLSdr9fJm0_BdHKXZ4_X8BvneuBpHEWcEXDNwZE3JGRtDNCLi1Q/viewform"
        /** Página del proyecto: "Acerca de ShieldAgent" lleva acá. */
        private const val GITHUB_URL = "https://github.com/Aounne/ShieldAgent"
        private fun ratingConfigured() = !RATING_URL.contains("TU_ID_DE_FORMULARIO")
    }

    private lateinit var root: LinearLayout
    private lateinit var title: TextView
    private lateinit var menuBtn: TextView
    private lateinit var search: EditText
    private lateinit var credit: TextView
    private lateinit var status: TextView
    private lateinit var counters: TextView
    private lateinit var toggle: Button
    private lateinit var viewMode: Button
    private lateinit var list: ListView
    private val isTv: Boolean by lazy {
        (resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    }
    private var listChecking = false
    private var checking = false

    private val prefs by lazy { getSharedPreferences("shield", MODE_PRIVATE) }
    private var dark = false
    private var xmas = false
    private val pal: Palette get() = when {
        xmas && dark -> XMAS_DARK
        xmas -> XMAS_LIGHT
        dark -> DARK
        else -> LIGHT
    }

    private val ui = Handler(Looper.getMainLooper())
    private var refreshPending = false
    private var byApp = false
    private var shown: List<Stats.Entry> = emptyList()
    private var shownApps: List<Stats.AppStat> = emptyList()
    private var shownDomains: List<Stats.AppDomain> = emptyList()
    private var selectedApp: String? = null      // si no es null: se muestran los dominios de esa app

    private val vpnPermission = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { if (it.resultCode == Activity.RESULT_OK) startShield() }

    private val notifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun rowParams() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        History.init(this)

        // Tema guardado: 0 = seguir al sistema, 1 = claro, 2 = oscuro
        dark = when (prefs.getInt("theme", 0)) {
            1 -> false
            2 -> true
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
        }

        xmas = Seasonal.isDecember() && !prefs.getBoolean("xmasOff", false)

        title = TextView(this).apply { text = "ShieldAgent"; textSize = 22f; setTypeface(typeface, android.graphics.Typeface.BOLD) }
        menuBtn = TextView(this).apply {
            text = "⋮"; textSize = 26f; gravity = Gravity.CENTER
            setPadding(dp(14), dp(2), dp(14), dp(2))
            contentDescription = "Menú"
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(menuBtn)
            addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        }

        status = TextView(this).apply { textSize = 20f; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(4)) }
        counters = TextView(this).apply { textSize = 16f; gravity = Gravity.CENTER }
        toggle = Button(this)
        viewMode = Button(this)
        search = EditText(this).apply {
            hint = "Buscar app o dominio…"
            setSingleLine(true)
            textSize = 15f
            setPadding(dp(14), dp(10), dp(14), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { render() }
            })
        }
        list = ListView(this)
        credit = TextView(this).apply { text = "Desarrollado por NathLabs"; textSize = 12f; gravity = Gravity.CENTER }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(12))
            addView(header)
            addView(status); addView(counters)
            addView(toggle, rowParams()); addView(viewMode, rowParams()); addView(search, rowParams())
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
            addView(credit, rowParams())
        }
        setContentView(root)

        // Respeta la barra de estado, la de navegación y las muescas de pantalla.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or
                        WindowInsetsCompat.Type.ime()          // sube el contenido cuando se abre el teclado
            )
            v.setPadding(bars.left + dp(16), bars.top + dp(24), bars.right + dp(16), bars.bottom + dp(12))
            insets
        }

        menuBtn.setOnClickListener { showMenu() }
        toggle.setOnClickListener {
            if (ShieldVpnService.isRunning) confirmStop() else requestStart()
        }
        viewMode.setOnClickListener {
            if (selectedApp != null) selectedApp = null else byApp = !byApp
            search.setText("")
            render()
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (selectedApp != null) { selectedApp = null; search.setText(""); render() }
                else { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
            }
        })
        list.setOnItemClickListener { _, _, pos, _ ->
            when {
                selectedApp != null -> shownDomains.getOrNull(pos)?.let { toggleDomain(it.domain) }
                byApp -> shownApps.getOrNull(pos)?.let { selectedApp = it.app; search.setText(""); render() }
                else -> shown.getOrNull(pos)?.let { askChange(it) }
            }
        }

        applyTheme()

        // Saludo de Navidad (25/12) o Año Nuevo (01/01): una sola vez por año.
        Seasonal.dueGreeting(prefs)?.let { g ->
            prefs.edit().putBoolean(g.key, true).apply()
            builder().setTitle(g.title).setMessage(g.message).setPositiveButton("¡Gracias!", null).show()
        }

        // Búsqueda automática (solo si el usuario la activó), como máximo una vez cada 24 h.
        if (BuildConfig.UPDATER && prefs.getBoolean("autoCheck", false) &&
            System.currentTimeMillis() - prefs.getLong("lastCheck", 0L) > 24L * 60 * 60 * 1000
        ) checkUpdates(silent = true)
    }

    override fun onResume() {
        super.onResume()
        Stats.listener = { scheduleRender() }
        render()
    }

    override fun onPause() { Stats.listener = null; History.flush(); super.onPause() }

    // ---------------------------------------------------------------- tema

    private fun setDark(value: Boolean) {
        dark = value
        prefs.edit().putInt("theme", if (value) 2 else 1).apply()
        applyTheme()
        render()
    }

    private fun applyTheme() {
        val p = pal
        window.setBackgroundDrawable(ColorDrawable(p.bg))
        root.setBackgroundColor(p.bg)
        title.setTextColor(p.text)
        title.text = if (xmas) "🎄 ShieldAgent" else "ShieldAgent"
        search.setTextColor(p.text)
        search.setHintTextColor(p.subtle)
        search.background = GradientDrawable().apply { setColor(p.button); cornerRadius = dp(12).toFloat() }
        credit.setTextColor(p.footer)
        status.setTextColor(p.text)
        counters.setTextColor(p.subtle)
        styleButton(toggle, p.accent, p.onAccent)
        styleButton(viewMode, p.button, p.buttonText)
        menuBtn.setTextColor(p.text)
        styleChip(menuBtn, false)
        list.divider = ColorDrawable(p.divider)
        list.selector = GradientDrawable().apply { setColor(Color.TRANSPARENT); setStroke(dp(3), p.accent); cornerRadius = dp(8).toFloat() }
        list.dividerHeight = 1
        val controller = WindowCompat.getInsetsController(window, root)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }

    /** Fondo con borde de acento cuando el botón tiene el foco (control remoto de la TV, teclado). */
    private fun focusable(normal: Int, selectedBorder: Boolean = false): StateListDrawable {
        fun shape(border: Boolean) = GradientDrawable().apply {
            setColor(normal); cornerRadius = dp(12).toFloat()
            if (border) setStroke(dp(3), pal.accent)
            else if (selectedBorder) setStroke(dp(2), pal.accent)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(true))
            addState(intArrayOf(android.R.attr.state_pressed), shape(true))
            addState(intArrayOf(), shape(false))
        }
    }

    private fun styleButton(b: Button, bg: Int, fg: Int) {
        b.background = focusable(bg)
        b.isFocusable = true
        b.setTextColor(fg)
        b.isAllCaps = false
    }

    /** El modo activo (sol, luna o árbol) se marca con un borde del color de acento. */
    private fun styleChip(v: TextView, selected: Boolean) {
        v.isFocusable = true
        v.background = focusable(if (selected) pal.button else Color.TRANSPARENT, selectedBorder = selected)
    }

    private fun builder() = AlertDialog.Builder(
        this,
        if (dark) android.R.style.Theme_DeviceDefault_Dialog_Alert
        else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
    )

    // ---------------------------------------------------------- comentarios

    /** Abre el formulario de calificación (1 a 5 estrellas) en el navegador. No se envía nada desde la app. */
    private fun openRating() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(RATING_URL)))
        } catch (e: Exception) {
            Toast.makeText(this, "No hay un navegador para abrir el formulario", Toast.LENGTH_LONG).show()
        }
    }

    /** Abre la app de correo del usuario con un borrador. Nada se envía solo. */
    private fun confirmFeedback() {
        builder()
            .setTitle("Enviar comentarios")
            .setMessage(
                "Se abrirá tu app de correo con un borrador para que cuentes qué pasó o qué mejorarías. " +
                        "Solo incluye la versión de ShieldAgent, la de Android y el modelo del teléfono. " +
                        "No incluye tus dominios ni tus apps. Vos decidís si lo enviás."
            )
            .setPositiveButton("Continuar") { _, _ -> sendFeedback() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun sendFeedback() {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (e: Exception) { "?" }
        val body = "Contanos qué pasó o qué mejorarías:\n\n\n\n" +
                "---- Datos técnicos (podés borrarlos) ----\n" +
                "ShieldAgent: $version\n" +
                "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
                "Modelo: ${Build.MANUFACTURER} ${Build.MODEL}\n"
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, "ShieldAgent: comentarios")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "No encontré una app de correo en este teléfono", Toast.LENGTH_LONG).show()
        }
    }

    // ------------------------------------------------------------ desactivar

    /** Al desactivar: si hay bloqueos manuales que no están en la lista, ofrece guardarlos y compartirlos. */
    private fun confirmStop() {
        val bl = Blocklist.get(this)
        val pending = bl.pendingManual()
        if (pending.isEmpty()) { stopShield(); return }
        val preview = pending.take(15).joinToString("\n") +
                if (pending.size > 15) "\n… y ${pending.size - 15} más" else ""
        val dialog = builder()
            .setTitle("Guardar ${pending.size} dominios en la lista")
            .setMessage("Bloqueaste a mano estos dominios, que no están en la lista:\n\n$preview")
            .setPositiveButton("Guardar y desactivar") { _, _ -> saveAndStop(bl) }
            .setNegativeButton("Solo desactivar") { _, _ -> stopShield() }
        if (Contributor.isConfigured()) {
            dialog.setNeutralButton("Guardar y compartir…") { _, _ -> explainShare(bl, pending) }
        }
        dialog.show()
    }

    private fun saveAndStop(bl: Blocklist) {
        val n = bl.savePending()
        Toast.makeText(this, "$n dominios agregados a la lista", Toast.LENGTH_LONG).show()
        stopShield()
    }

    /** Aviso claro de qué se envía. Un solo paso: se envían TODOS los bloqueados a mano. */
    private fun explainShare(bl: Blocklist, pending: List<String>) {
        builder()
            .setTitle("Compartir ${pending.size} dominios")
            .setMessage(
                "Se enviarán TODOS los dominios que bloqueaste a mano a la lista comunitaria de NathLabs, " +
                        "para que las próximas versiones ya los traigan y nadie tenga que bloquearlos uno por uno.\n\n" +
                        "No se envía tu nombre, tu correo, tus apps ni ningún identificador. " +
                        "Google, que aloja el formulario, puede ver tu dirección IP.\n\n" +
                        "Además se guardan en tu teléfono."
            )
            .setPositiveButton("Enviar y desactivar") { _, _ ->
                val all = Contributor.clean(pending)
                saveAndStop(bl)
                if (all.isNotEmpty()) share(all)
            }
            .setNegativeButton("Atrás") { _, _ -> confirmStop() }
            .show()
    }

    private fun share(domains: List<String>) {
        Thread {
            val ok = try { Contributor.submit(domains); true } catch (e: Exception) { false }
            runOnUiThread {
                Toast.makeText(
                    this,
                    if (ok) "Gracias: se enviaron ${domains.size} dominios a la lista comunitaria"
                    else "No se pudo enviar. Tus dominios quedaron guardados en tu lista.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }.start()
    }

    /** Cambia el estado de un dominio al instante (sin diálogo): bloqueado <-> permitido. */
    private fun toggleDomain(domain: String) {
        val bl = Blocklist.get(this)
        if (bl.isBlocked(domain)) {
            bl.allow(domain)
            Toast.makeText(this, "Permitido: $domain", Toast.LENGTH_SHORT).show()
        } else {
            bl.block(domain)
            Toast.makeText(this, "Bloqueado: $domain", Toast.LENGTH_SHORT).show()
        }
        render()
    }

    private fun askChange(e: Stats.Entry) {
        val bl = Blocklist.get(this)
        val blockedNow = bl.isBlocked(e.domain)      // estado actual, no el de cuando se registró
        builder()
            .setTitle(e.domain)
            .setMessage(
                "Pedido por: ${e.app}\n\n" +
                        if (blockedNow) "Está bloqueado. ¿Permitirlo?" else "Está permitido. ¿Bloquearlo?"
            )
            .setPositiveButton(if (blockedNow) "Permitir" else "Bloquear") { _, _ ->
                if (blockedNow) {
                    bl.allow(e.domain)
                    Toast.makeText(this, "Permitido: ${e.domain}", Toast.LENGTH_SHORT).show()
                } else {
                    bl.block(e.domain)
                    Toast.makeText(
                        this,
                        "Bloqueado: ${e.domain}. Si la app ya lo tenía cargado, cerrala y abrila de nuevo.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                render()                              // refleja el cambio al instante
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ------------------------------------------------------------ servicio

    /** Evita redibujar por cada consulta DNS: máximo ~2 veces por segundo. */
    private fun scheduleRender() {
        if (refreshPending) return
        refreshPending = true
        ui.postDelayed({ refreshPending = false; render() }, 500)
    }

    private fun requestStart() {
        val intent = VpnService.prepare(this)
        if (intent != null) vpnPermission.launch(intent) else startShield()
    }

    private fun startShield() {
        startForegroundService(Intent(this, ShieldVpnService::class.java).setAction(ShieldVpnService.ACTION_START))
        ui.postDelayed({ render() }, 400)
        maybeShowSamsungTip()
    }

    private fun stopShield() {
        startService(Intent(this, ShieldVpnService::class.java).setAction(ShieldVpnService.ACTION_STOP))
        ui.postDelayed({ render() }, 400)
    }

    /** One UI suele "dormir" las apps en segundo plano. Un aviso, una sola vez, en Samsung. */
    private fun maybeShowSamsungTip() {
        if (!Build.MANUFACTURER.equals("samsung", ignoreCase = true)) return
        if (prefs.getBoolean("samsungTipShown", false)) return
        prefs.edit().putBoolean("samsungTipShown", true).apply()
        builder()
            .setTitle("Consejo para Samsung")
            .setMessage(
                "Para que One UI no suspenda ShieldAgent en segundo plano, entrá a Ajustes > Batería > " +
                        "Límites de uso en segundo plano y agregalo a \"Apps que nunca se suspenden\"."
            )
            .setPositiveButton("Abrir info de la app") { _, _ ->
                try {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                    )
                } catch (e: Exception) { /* sin acción */ }
            }
            .setNegativeButton("Ahora no", null)
            .show()
    }

    // ------------------------------------------------------------------ menú ⋮

    private fun showMenu() {
        val pm = PopupMenu(this, menuBtn)
        val m = pm.menu
        m.add(0, 1, 0, "🎨 Diseño")
        m.add(0, 2, 1, "📊 Estadísticas")
        m.add(0, 3, 2, "🔄 Actualizar lista de bloqueo")
        m.add(0, 4, 3, "🔒 Cifrar consultas DNS (DoH)").apply {
            isCheckable = true; isChecked = prefs.getBoolean("doh", Doh.DEFAULT)
        }
        // El actualizador de la app solo existe en la versión experimental (GitHub), no en la de Play.
        if (BuildConfig.UPDATER) {
            m.add(0, 5, 4, "⬆️ Buscar actualización")
            m.add(0, 6, 5, "Buscar al abrir la app (usa internet)").apply {
                isCheckable = true; isChecked = prefs.getBoolean("autoCheck", false)
            }
        }
        m.add(0, 7, 6, "📖 Guía de uso")
        if (ratingConfigured()) m.add(0, 8, 7, "⭐ Calificar")
        m.add(0, 9, 8, "✉️ Comentarios")
        m.add(0, 10, 9, "ℹ️ Acerca de ShieldAgent")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> showDesign()
                2 -> showHistory()
                3 -> checkList()
                4 -> {
                    val on = !prefs.getBoolean("doh", Doh.DEFAULT)
                    prefs.edit().putBoolean("doh", on).apply()
                    Doh.enabled = on
                    Toast.makeText(
                        this,
                        if (on) "DNS cifrado activado" else "DNS cifrado desactivado",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                5 -> checkUpdates(silent = false)
                6 -> {
                    val on = !prefs.getBoolean("autoCheck", false)
                    prefs.edit().putBoolean("autoCheck", on).apply()
                }
                7 -> showGuide()
                8 -> openRating()
                9 -> confirmFeedback()
                10 -> showAbout()
            }
            true
        }
        pm.show()
    }

    private fun showDesign() {
        val items = ArrayList<String>()
        items.add("☀️ Claro")
        items.add("🌙 Oscuro")
        items.add("📱 Automático (como el sistema)")
        if (Seasonal.isDecember()) {
            items.add(if (xmas) "🎄 Tema navideño: activado (tocá para apagar)" else "🎄 Tema navideño: apagado (tocá para activar)")
        }
        builder()
            .setTitle("Diseño")
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    0 -> setDark(false)
                    1 -> setDark(true)
                    2 -> setAutoTheme()
                    3 -> toggleXmas()
                }
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun setAutoTheme() {
        prefs.edit().putInt("theme", 0).apply()
        dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        applyTheme(); render()
    }

    private fun toggleXmas() {
        xmas = !xmas
        prefs.edit().putBoolean("xmasOff", !xmas).apply()
        applyTheme(); render()
    }

    private fun showGuide() {
        val tv = TextView(this).apply {
            setTextColor(pal.text)
            textSize = 14f
            setPadding(dp(20), dp(12), dp(20), dp(12))
            text = "1. Tocá “Activar ShieldAgent” y aceptá el permiso de VPN. Es una VPN local: tu tráfico no pasa por ningún servidor nuestro.\n\n" +
                    "2. Con la protección activa, la lista muestra cada dominio que piden tus apps: 🚫 bloqueado, ✅ permitido.\n\n" +
                    "3. Tocá un dominio para bloquearlo o permitirlo. Si una app deja de funcionar, buscá su 🚫 más reciente y permitilo.\n\n" +
                    "4. “Ver” alterna entre dominios y apps. En la vista por app, tocá una app para ver sus dominios y bloquear o permitir cada uno.\n\n" +
                    "5. El cuadro de búsqueda filtra por nombre de app o por dominio.\n\n" +
                    "6. Al desactivar, ShieldAgent te ofrece guardar lo que bloqueaste a mano y, si querés, compartirlo con la lista comunitaria (solo se envían los dominios).\n\n" +
                    "7. En el menú ⋮ están las estadísticas, la actualización de la lista, el DNS cifrado y el diseño.\n\n" +
                    "8. DNS cifrado (DoH): normalmente, cuando una app quiere conectarse, la pregunta “¿cuál es la dirección de este sitio?” viaja en texto plano. " +
                    "Con DoH viaja cifrada hacia Cloudflare, así quien comparte tu red (wifi público, operador) no ve qué dominios pedís. " +
                    "No te vuelve anónimo (Cloudflare sí ve las consultas) y no bloquea más anuncios; el bloqueo funciona igual. " +
                    "Está apagado por defecto: actívalo en el menú ⋮ si usás redes ajenas. Si falla, ShieldAgent vuelve solo al DNS normal para no dejarte sin internet.\n\n" +
                    "Si una app que ya estaba abierta sigue mostrando un anuncio recién bloqueado, cerrala y abrila de nuevo.\n" +
                    "En Samsung y otras marcas, desactivá la optimización de batería para ShieldAgent: si no, el sistema puede apagar el filtro."
        }
        builder()
            .setTitle("Guía de uso")
            .setView(android.widget.ScrollView(this).apply { addView(tv) })
            .setPositiveButton("Entendido", null)
            .show()
    }

    private fun showAbout() {
        val (_, name) = currentVersion()
        builder()
            .setTitle("Acerca de ShieldAgent")
            .setMessage(
                "ShieldAgent $name\n\n" +
                        "Bloqueador de anuncios y rastreadores para Android, con la privacidad primero.\n\n" +
                        "Desarrollado por NathLabs.\n" +
                        "Código abierto bajo licencia GPL-3.0."
            )
            .setPositiveButton("Ver en GitHub") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)))
                } catch (e: Exception) {
                    Toast.makeText(this, "No hay un navegador para abrir $GITHUB_URL", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    // ------------------------------------------------------------ estadísticas

    private fun showHistory() {
        History.flush()
        val tv = TextView(this).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = 13f
            setTextColor(pal.text)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            text = if (History.isEmpty()) "Todavía no hay datos.\nActivá ShieldAgent y volvé en un rato." else History.report()
        }
        val scroll = android.widget.ScrollView(this).apply { addView(tv) }
        builder()
            .setTitle("Anuncios bloqueados")
            .setView(scroll)
            .setPositiveButton("Cerrar", null)
            .setNeutralButton("Borrar historial") { _, _ -> confirmClearHistory() }
            .show()
    }

    private fun confirmClearHistory() {
        builder()
            .setTitle("¿Borrar el historial?")
            .setMessage("Se borran los totales por día, semana, mes y año de este teléfono. No se puede deshacer.")
            .setPositiveButton("Borrar") { _, _ -> History.clear(); Toast.makeText(this, "Historial borrado", Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ------------------------------------------------- actualizar solo la lista

    private fun checkList() {
        if (listChecking) return
        listChecking = true
        Toast.makeText(this, "Buscando lista nueva…", Toast.LENGTH_SHORT).show()
        Thread {
            val info = try { ListUpdater.fetchInfo() } catch (e: Exception) { null }
            runOnUiThread {
                listChecking = false
                if (info == null) {
                    Toast.makeText(this, "No se pudo buscar la lista. Revisá tu conexión.", Toast.LENGTH_LONG).show()
                } else if (info.listVersion > ListUpdater.installedVersion(this)) {
                    val n = if (info.domains > 0) " (${info.domains} dominios)" else ""
                    builder()
                        .setTitle("Lista nueva disponible")
                        .setMessage("Hay una lista de bloqueo más reciente$n. Se descarga sin reinstalar la app y se verifica con SHA-256. Tus bloqueos manuales se conservan.")
                        .setPositiveButton("Descargar") { _, _ -> downloadList(info) }
                        .setNegativeButton("Más tarde", null)
                        .show()
                } else {
                    Toast.makeText(this, "Ya tenés la lista más reciente", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun downloadList(info: ListUpdater.Info) {
        val dialog = builder().setTitle("Descargando lista").setMessage("Un momento…").setCancelable(false).show()
        Thread {
            try {
                ListUpdater.download(this, info)
                Blocklist.get(this).reload()
                runOnUiThread { dialog.dismiss(); Toast.makeText(this, "Lista actualizada ✓", Toast.LENGTH_LONG).show() }
            } catch (e: Exception) {
                runOnUiThread {
                    dialog.dismiss()
                    Toast.makeText(this, "No se pudo actualizar la lista: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    // -------------------------------------------------------- actualizaciones

    private fun currentVersion(): Pair<Long, String> = try {
        val pi = packageManager.getPackageInfo(packageName, 0)
        PackageInfoCompat.getLongVersionCode(pi) to (pi.versionName ?: "?")
    } catch (e: Exception) { 0L to "?" }

    private fun checkUpdates(silent: Boolean) {
        if (checking) return
        checking = true
        if (!silent) Toast.makeText(this, "Buscando actualizaciones…", Toast.LENGTH_SHORT).show()
        Thread {
            val info = try { Updater.fetchInfo() } catch (e: Exception) { null }
            runOnUiThread {
                checking = false
                if (info == null) {
                    if (!silent) Toast.makeText(
                        this, "No se pudo buscar actualizaciones. Revisá tu conexión.", Toast.LENGTH_LONG
                    ).show()
                    return@runOnUiThread
                }
                prefs.edit().putLong("lastCheck", System.currentTimeMillis()).apply()
                val (code, name) = currentVersion()
                if (info.versionCode > code) showUpdateDialog(info)
                else if (!silent) Toast.makeText(this, "Ya tenés la última versión ($name)", Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun showUpdateDialog(info: Updater.Info) {
        builder()
            .setTitle("Nueva versión ${info.versionName}")
            .setMessage(
                (if (info.notes.isNotBlank()) info.notes + "\n\n" else "") +
                        "Al instalar, Android cierra ShieldAgent: después tocá Activar de nuevo."
            )
            .setPositiveButton("Actualizar ahora") { _, _ -> startUpdate(info) }
            .setNegativeButton("Más tarde", null)
            .show()
    }

    private fun startUpdate(info: Updater.Info) {
        if (!packageManager.canRequestPackageInstalls()) {
            builder()
                .setTitle("Permiso necesario")
                .setMessage(
                    "Para instalar la actualización, Android necesita que permitas a ShieldAgent instalar apps. " +
                            "Activalo en la pantalla que se abre y volvé a tocar Actualizar."
                )
                .setPositiveButton("Abrir ajustes") { _, _ ->
                    try {
                        startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                        )
                    } catch (e: Exception) { /* sin acción */ }
                }
                .setNegativeButton("Cancelar", null)
                .show()
            return
        }
        val dialog = builder()
            .setTitle("Descargando ${info.versionName}")
            .setMessage("0%")
            .setCancelable(false)
            .show()
        Thread {
            try {
                val apk = Updater.download(this, info) { p -> runOnUiThread { dialog.setMessage("$p%") } }
                runOnUiThread { dialog.dismiss(); Updater.install(this, apk) }
            } catch (e: Exception) {
                runOnUiThread {
                    dialog.dismiss()
                    Toast.makeText(this, "No se pudo actualizar: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    // -------------------------------------------------------------- pantalla

    private fun adapterFor(rows: List<String>) =
        object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, rows) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(pal.text)
                if (isTv) v.textSize = 20f           // se lee desde el sillón
                return v
            }
        }

    private fun render() {
        val on = ShieldVpnService.isRunning
        val q = search.text.toString().trim().lowercase()
        val sel = selectedApp
        status.text = if (on) "Protección ACTIVA" else "Protección apagada"
        toggle.text = if (on) "Desactivar ShieldAgent" else "Activar ShieldAgent"
        viewMode.text = when {
            sel != null -> "← Volver a la lista de apps"
            byApp -> "Ver: por app (tocá para ver dominios)"
            else -> "Ver: dominios (tocá para ver por app)"
        }
        search.hint = when {
            sel != null -> "Buscar dominio de esta app…"
            byApp -> "Buscar app por nombre…"
            else -> "Buscar app o dominio…"
        }

        val rows: List<String>
        when {
            sel != null -> {
                // Dominios de una app: tocar uno lo bloquea o lo permite al instante.
                val bl = Blocklist.get(this)
                shownDomains = Stats.domainsOf(sel).filter { q.isEmpty() || it.domain.contains(q) }
                rows = shownDomains.map {
                    (if (bl.isBlocked(it.domain)) "🚫 " else "✅ ") + it.domain + "\n   ↳ ${it.count} consultas"
                }
                counters.text = "📱 $sel · ${shownDomains.size} dominios · tocá uno para bloquear o permitir"
            }
            byApp -> {
                shownApps = Stats.snapshotApps().filter { q.isEmpty() || it.app.lowercase().contains(q) }
                rows = shownApps.map { "${it.app}\n   🚫 ${it.blocked}   ✅ ${it.allowed}" }
                counters.text = "Bloqueadas: ${Stats.blockedCount}   ·   Permitidas: ${Stats.allowedCount}"
            }
            else -> {
                shown = Stats.snapshot().filter {
                    q.isEmpty() || it.domain.contains(q) || it.app.lowercase().contains(q)
                }
                // El ícono refleja la regla ACTUAL de cada dominio. Si no hay registro, no se carga la lista.
                val bl = if (shown.isEmpty()) null else Blocklist.get(this)
                rows = shown.map { (if (bl!!.isBlocked(it.domain)) "🚫 " else "✅ ") + it.domain + "\n   ↳ " + it.app }
                counters.text = "Bloqueadas: ${Stats.blockedCount}   ·   Permitidas: ${Stats.allowedCount}"
            }
        }
        // Conserva la posición de la lista al redibujar (si no, saltaría al inicio con cada cambio).
        val idx = list.firstVisiblePosition
        val top = list.getChildAt(0)?.top ?: 0
        list.adapter = adapterFor(rows)
        list.setSelectionFromTop(idx, top)
    }
}