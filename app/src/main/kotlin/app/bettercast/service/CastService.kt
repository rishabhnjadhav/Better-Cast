package app.bettercast.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.bettercast.R
import app.bettercast.net.LocalAddress
import app.bettercast.net.NetworkFinder
import app.bettercast.server.MediaServer
import app.bettercast.ui.MainActivity
import app.bettercast.upnp.SsdpAdvertiser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

/** Foreground service that owns the HTTP server, SSDP advertising and the power/Wi-Fi locks. */
class CastService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var server: MediaServer? = null
    private var ssdp: SsdpAdvertiser? = null
    private var currentIp: String? = null
    private var discovery = DiscoveryStatus.Off
    private var monitor: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    @Volatile private var stopped = false
    private var lastNotificationText: String? = null
    private var lastBytes = 0L
    private var lastRateNanos = 0L
    private var throughputBps = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // Socket teardown (incl. SSDP byebye) must not run on the main thread.
            scope.launch { shutdown(null); finishService() }
            return START_NOT_STICKY
        }
        stopped = false // a fresh start request on a reused service instance
        ensureChannel()
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification(getString(R.string.notif_starting)),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        scope.launch {
            // Socket work stays off the main thread; an unexpected error must not crash the app.
            try { startCast() } catch (e: Exception) {
                Log.e(TAG, "start failed", e); fail(getString(R.string.err_start))
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        shutdown(null)
        scope.cancel()
        super.onDestroy()
    }

    @Synchronized
    private fun startCast() {
        if (stopped || server != null) return
        val addr = NetworkFinder.find(this)
            ?: return fail(getString(R.string.err_no_network))
        acquireLocks()
        val prefs = getSharedPreferences("server", Context.MODE_PRIVATE)
        val uuid = prefs.getString("uuid", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("uuid", it).apply() }
        val srv = MediaServer(CastRuntime.library, uuid, "Better Cast (${Build.MODEL})", SERVER_HEADER, log = { Log.w(TAG, it) })
        val port = try {
            srv.start(prefs.getInt("port", 8200))
        } catch (e: IOException) {
            return fail(getString(R.string.err_bind))
        }
        prefs.edit().putInt("port", port).apply() // stable port: TVs cache the device location
        server = srv
        currentIp = addr.ip
        startDiscovery(addr, uuid)
        publish()
        lastBytes = 0L; lastRateNanos = System.nanoTime(); throughputBps = 0L
        monitor = scope.launch {
            var tick = 0
            while (isActive) {
                delay(1000)
                try {
                    if (++tick % 5 == 0) checkNetwork(uuid)
                    publish()
                } catch (e: Exception) {
                    Log.w(TAG, "monitor tick failed", e) // keep the loop alive; the next tick retries
                }
            }
        }
    }

    /** Wi-Fi changes are detected by polling every 5 s (also covers hotspot mode). */
    @Synchronized
    private fun checkNetwork(uuid: String) {
        if (stopped || server == null) return
        val addr = NetworkFinder.find(this)
        if (addr == null) {
            if (currentIp != null) {
                ssdp?.stop(); ssdp = null; currentIp = null; discovery = DiscoveryStatus.Off
            }
        } else if (addr.ip != currentIp || ssdp == null || ssdp?.alive == false) {
            currentIp = addr.ip
            startDiscovery(addr, uuid)
        }
    }

    @Synchronized
    private fun startDiscovery(addr: LocalAddress, uuid: String) {
        ssdp?.stop(); ssdp = null
        val srv = server ?: return
        val adv = SsdpAdvertiser(uuid, SERVER_HEADER, addr.iface) { "http://$currentIp:${srv.port}/description.xml" }
        discovery = try { adv.start(); ssdp = adv; DiscoveryStatus.Active } catch (e: IOException) { DiscoveryStatus.Unavailable }
    }

    @Synchronized
    private fun publish() {
        val srv = server ?: return
        val ip = currentIp
        val url = ip?.let { "http://$it:${srv.port}/" }
        val bytes = srv.bytesServed.get()
        val now = System.nanoTime()
        val instant = (bytes - lastBytes) * 1_000_000_000L / maxOf(1L, now - lastRateNanos)
        throughputBps = (throughputBps + instant) / 2 // light smoothing so the readout does not flicker
        lastBytes = bytes; lastRateNanos = now
        CastRuntime.state.value = CastState(
            running = true, ip = ip, port = srv.port, httpUrl = url, discovery = discovery,
            activeStreams = srv.activeStreams.get(), bytesServed = bytes, throughputBps = throughputBps,
            error = if (ip == null) getString(R.string.notif_waiting) else null,
        )
        val text = url ?: getString(R.string.notif_waiting)
        if (text != lastNotificationText) { // avoid re-posting an identical notification every second
            lastNotificationText = text
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
        }
    }

    private fun fail(message: String) {
        shutdown(message); finishService()
    }

    /** Leaves foreground and stops the service on the main thread, unless a new start arrived meanwhile. */
    private fun finishService() {
        Handler(Looper.getMainLooper()).post {
            if (stopped) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    /** Idempotent: the first call wins, so a later onDestroy cannot wipe an error shown to the user. */
    @Synchronized
    private fun shutdown(error: String?) {
        if (stopped) return
        stopped = true
        monitor?.cancel(); monitor = null
        runCatching { ssdp?.stop() }; ssdp = null
        runCatching { server?.stop() }; server = null
        releaseLocks()
        currentIp = null
        lastNotificationText = null
        CastRuntime.state.value = CastState(error = error)
    }

    private fun acquireLocks() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BetterCast:serve").apply { setReferenceCounted(false); acquire() }
        val wm = applicationContext.getSystemService(WifiManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        wifiLock = wm.createWifiLock(mode, "BetterCast:wifi").apply { setReferenceCounted(false); acquire() }
        multicastLock = wm.createMulticastLock("BetterCast:multicast").apply { setReferenceCounted(false); acquire() }
    }

    private fun releaseLocks() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }; wakeLock = null
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }; wifiLock = null
        runCatching { multicastLock?.takeIf { it.isHeld }?.release() }; multicastLock = null
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, CastService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_cast)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, getString(R.string.notif_stop), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val ACTION_STOP = "app.bettercast.action.STOP"
        private const val CHANNEL_ID = "cast"
        private const val NOTIF_ID = 1
        private const val TAG = "BetterCast"
        private const val SERVER_HEADER = "Android UPnP/1.0 BetterCast/2.0"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, CastService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, CastService::class.java).setAction(ACTION_STOP))
        }
    }
}
