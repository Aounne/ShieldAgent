package com.shieldagent2

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.system.OsConstants
import android.util.Log
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * VPN local: solo captura las consultas DNS (ruta /32 hacia un DNS virtual).
 * El resto del tráfico NO pasa por la app. Nada sale a servidores propios.
 */
class ShieldVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.shieldagent.START"
        const val ACTION_STOP = "com.shieldagent.STOP"
        private const val CHANNEL_ID = "shield_channel"
        private const val NOTIF_ID = 1
        private const val VIRTUAL_CLIENT = "10.111.222.1"
        private const val VIRTUAL_DNS = "10.111.222.2"
        private const val UPSTREAM_DNS = "1.1.1.1"   // DNS normal (UDP). Con la opción DoH activada se usa Doh.kt
        /** true = si el usuario cierra la app desde recientes, se desactiva ShieldAgent. */
        private const val STOP_ON_TASK_REMOVED = true

        @Volatile var isRunning = false
    }

    private var tun: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private var pool: ExecutorService? = null
    private lateinit var blocklist: Blocklist
    @Volatile private var active = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopShield()
        } else {
            startShield()
        }
        return START_NOT_STICKY   // si el sistema lo mata, NO se reinicia solo
    }

    private fun startShield() {
        if (active) return
        startInForeground()
        blocklist = Blocklist.get(this)
        History.init(this)
        Doh.enabled = getSharedPreferences("shield", MODE_PRIVATE).getBoolean("doh", Doh.DEFAULT)

        tun = Builder()
            .setSession("ShieldAgent")
            .addAddress(VIRTUAL_CLIENT, 32)
            .addDnsServer(VIRTUAL_DNS)
            .addRoute(VIRTUAL_DNS, 32)             // solo el DNS entra al túnel
            .addDisallowedApplication(packageName) // las consultas de ShieldAgent salen directo
            .setBlocking(true)
            .establish() ?: run { stopShield(); return }

        active = true
        isRunning = true
        pool = Executors.newFixedThreadPool(8)
        reader = Thread({ loop(tun!!) }, "shield-reader").also { it.start() }
    }

    private fun loop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        try {
            while (active) {
                val n = input.read(buf)
                if (n <= 0) continue
                val q = DnsPacket.parse(buf, n) ?: continue
                pool?.execute { handle(q, output) }
            }
        } catch (e: Exception) {
            if (active) Log.e("Shield", "loop", e)
        }
    }

    /** Todo el trabajo de una consulta va en un hilo auxiliar: primero se identifica la app
     *  (mientras la consulta sigue esperando respuesta) y después se responde. */
    private fun handle(q: DnsQuery, output: FileOutputStream) {
        try {
            val app = ownerOf(q)
            val isBlocked = blocklist.isBlocked(q.qname)
            Stats.record(q.qname, isBlocked, app)
            val resp = if (isBlocked) DnsPacket.nxdomain(q) else forward(q)
            if (resp != null) synchronized(output) { output.write(resp) }
        } catch (e: Exception) {
            if (active) Log.w("Shield", "consulta falló", e)
        }
    }

    private val labels = java.util.concurrent.ConcurrentHashMap<Int, String>()

    /** Qué app pidió el dominio (Android 10+). Si no se puede saber: "Desconocida". */
    private fun ownerOf(q: DnsQuery): String {
        if (Build.VERSION.SDK_INT < 29) return "Desconocida"
        return try {
            val cm = getSystemService(ConnectivityManager::class.java)
            val uid = cm.getConnectionOwnerUid(
                OsConstants.IPPROTO_UDP,
                InetSocketAddress(InetAddress.getByAddress(q.srcIp), q.srcPort),
                InetSocketAddress(InetAddress.getByAddress(q.dstIp), q.dstPort)
            )
            if (uid == Process.INVALID_UID) "Desconocida" else appLabel(uid)
        } catch (e: Exception) {
            "Desconocida"
        }
    }

    private fun appLabel(uid: Int): String = labels.getOrPut(uid) {
        val pm = packageManager
        val pkg = pm.getPackagesForUid(uid)?.firstOrNull()
        if (pkg != null) {
            try { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() } catch (e: Exception) { pkg }
        } else {
            pm.getNameForUid(uid) ?: "uid $uid"
        }
    }

    /** Con DoH activado, la consulta viaja cifrada. Si falla, cae al DNS normal para no dejarte sin internet. */
    private fun forward(q: DnsQuery): ByteArray? {
        if (Doh.enabled) {
            try {
                return DnsPacket.wrap(q, Doh.query(q.dns))
            } catch (e: Exception) {
                Log.w("Shield", "DoH falló, uso DNS normal", e)
            }
        }
        return forwardUdp(q)
    }

    private fun forwardUdp(q: DnsQuery): ByteArray? = try {
        DatagramSocket().use { s ->
            s.soTimeout = 3000
            s.send(DatagramPacket(q.dns, q.dns.size, InetAddress.getByName(UPSTREAM_DNS), 53))
            val rb = ByteArray(4096)
            val rp = DatagramPacket(rb, rb.size)
            s.receive(rp)
            DnsPacket.wrap(q, rb.copyOf(rp.length))
        }
    } catch (e: Exception) { Log.w("Shield", "reenvío DNS falló", e); null }

    /** Restaura el estado original del móvil: cerrar el túnel basta, Android quita la VPN. */
    private fun stopShield() {
        active = false
        isRunning = false
        try { tun?.close() } catch (_: Exception) {}
        tun = null
        pool?.shutdownNow(); pool = null
        reader?.interrupt(); reader = null
        History.flush()                                         // el total diario sí se conserva
        Stats.clear()                                           // el registro no sobrevive a la sesión
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() { stopShield() }                    // el usuario apagó la VPN desde Ajustes
    override fun onDestroy() { stopShield(); super.onDestroy() }
    override fun onTaskRemoved(rootIntent: Intent?) {
        // En una TV el sistema limpia "recientes" por su cuenta y no es el usuario cerrando la app: no se apaga.
        val tv = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK) ==
            android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
        if (STOP_ON_TASK_REMOVED && !tv) stopShield()
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "ShieldAgent", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, ShieldVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("ShieldAgent activo")
            .setContentText("Bloqueando anuncios en todas tus apps")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Desactivar", stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }
}
