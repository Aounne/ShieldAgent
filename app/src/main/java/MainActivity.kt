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
    }

    private lateinit var root: LinearLayout
    private lateinit var title: TextView
    private lateinit var sun: TextView
    private lateinit var moon: TextView
    private lateinit var tree: TextView
    private lateinit var search: EditText
    private lateinit var credit: TextView
    private lateinit var status: TextView
    private lateinit var counters: TextView
    private lateinit var toggle: Button
    private lateinit var viewMode: Button
    private lateinit var list: ListView
    private lateinit var feedback: Button
    private lateinit var updateBtn: Button
    private lateinit var autoCheck: CheckBox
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

        // Tema guardado: 0 = seguir al sistema, 1 = claro, 2 = oscuro
        dark = when (prefs.getInt("theme", 0)) {
            1 -> false
            2 -> true
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }

        xmas = Seasonal.isDecember() && !prefs.getBoolean("xmasOff", false)

        title = TextView(this).apply { text = "ShieldAgent"; textSize = 22f; setTypeface(typeface, android.graphics.Typeface.BOLD) }
        sun = TextView(this).apply { text = "☀️"; textSize = 20f; gravity = Gravity.CENTER; setPadding(dp(12), dp(6), dp(12), dp(6)) }
        moon = TextView(this).apply { text = "🌙"; textSize = 20f; gravity = Gravity.CENTER; setPadding(dp(12), dp(6), dp(12), dp(6)) }
        tree = TextView(this).apply {
            text = "🎄"; textSize = 20f; gravity = Gravity.CENTER; setPadding(dp(12), dp(6), dp(12), dp(6))
            visibility = if (Seasonal.isDecember()) View.VISIBLE else View.GONE
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(title, LinearLayout.LayoutParams(0, -2, 1f))
            addView(tree); addView(sun); addView(moon)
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
        feedback = Button(this).apply { text = "Comentarios" }
        updateBtn = Button(this).apply { text = "Buscar actualización" }
        autoCheck = CheckBox(this).apply {
            text = "Buscar actualizaciones al abrir la app (usa internet)"
            isChecked = prefs.getBoolean("autoCheck", false)
            setOnCheckedChangeListener { _, c -> prefs.edit().putBoolean("autoCheck", c).apply() }
        }
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(updateBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) })
            addView(feedback, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4) })
        }

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(12))
            addView(header)
            addView(status); addView(counters)
            addView(toggle, rowParams()); addView(viewMode, rowParams()); addView(search, rowParams())
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
            addView(footer, rowParams())
            addView(autoCheck, rowParams())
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

        sun.setOnClickListener { setDark(false) }
        moon.setOnClickListener { setDark(true) }
        toggle.setOnClickListener {
            if (ShieldVpnService.isRunning) confirmStop() else requestStart()
        }
        tree.setOnClickListener {
            xmas = !xmas
            prefs.edit().putBoolean("xmasOff", !xmas).apply()
            applyTheme(); render()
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
        feedback.setOnClickListener { confirmFeedback() }
        updateBtn.setOnClickListener { checkUpdates(silent = false) }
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
        if (prefs.getBoolean("autoCheck", false) &&
            System.currentTimeMillis() - prefs.getLong("lastCheck", 0L) > 24L * 60 * 60 * 1000
        ) checkUpdates(silent = true)
    }

    override fun onResume() {
        super.onResume()
        Stats.listener = { scheduleRender() }
        render()
    }

    override fun onPause() { Stats.listener = null; super.onPause() }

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
        styleButton(feedback, p.button, p.buttonText)
        styleButton(updateBtn, p.button, p.buttonText)
        autoCheck.setTextColor(p.subtle)
        autoCheck.buttonTintList = ColorStateList.valueOf(p.accent)
        styleChip(tree, xmas)
        styleChip(sun, !dark)
        styleChip(moon, dark)
        list.divider = ColorDrawable(p.divider)
        list.dividerHeight = 1
        val controller = WindowCompat.getInsetsController(window, root)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }

    private fun styleButton(b: Button, bg: Int, fg: Int) {
        b.background = GradientDrawable().apply { setColor(bg); cornerRadius = dp(12).toFloat() }
        b.setTextColor(fg)
        b.isAllCaps = false
    }

    /** El modo activo (sol, luna o árbol) se marca con un borde del color de acento. */
    private fun styleChip(v: TextView, selected: Boolean) {
        v.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            if (selected) { setColor(pal.button); setStroke(dp(2), pal.accent) } else setColor(Color.TRANSPARENT)
        }
    }

    private fun builder() = AlertDialog.Builder(
        this,
        if (dark) android.R.style.Theme_DeviceDefault_Dialog_Alert
        else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
    )

    // ---------------------------------------------------------- comentarios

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
