package id.rhf.os.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import id.rhf.os.MainActivity
import id.rhf.os.linux.Bootstrap
import id.rhf.os.linux.InstallHub
import id.rhf.os.linux.InstallProgress
import id.rhf.os.linux.LinuxConfig
import id.rhf.os.linux.TOTAL_STAGES
import id.rhf.os.terminal.SessionHub
import kotlin.concurrent.thread

/**
 * Foreground service. Dua peran:
 * 1. Menjalankan instalasi rootfs di latar (notifikasi dengan bar, persen, dan tahap n/5).
 * 2. Menjaga proses (dan shell Linux di dalamnya) tetap hidup saat app diminimalkan.
 */
class RhfService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var lastNotifKey: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                InstallHub.requestCancel()
                SessionHub.closeAll()
                stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                InstallHub.requestCancel()
                return START_NOT_STICKY
            }
            ACTION_INSTALL -> {
                createChannels()
                startForeground(NOTIFICATION_ID, installNotification(InstallHub.progress))
                startInstall()
                // Jika proses dimatikan sistem saat memasang, intent dikirim ulang dan unduhan dilanjutkan.
                return START_REDELIVER_INTENT
            }
            else -> {
                createChannels()
                val n = if (InstallHub.running.get()) installNotification(InstallHub.progress) else shellNotification()
                startForeground(NOTIFICATION_ID, n)
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        releaseLocks()
        SessionHub.closeAll()
        super.onDestroy()
    }

    // ---- instalasi ----

    private fun startInstall() {
        if (!InstallHub.running.compareAndSet(false, true)) return
        InstallHub.begin()
        acquireLocks()
        thread(name = "rhf-bootstrap") {
            var ok = false
            try {
                val text = assets.open("rootfs-config.json").bufferedReader().use { it.readText() }
                val cfg = LinuxConfig.parse(text)
                val b = Bootstrap(
                    applicationContext,
                    cfg,
                    log = { InstallHub.log(it) },
                    onProgress = { p ->
                        InstallHub.setProgress(p)
                        notifyProgress(p)
                    },
                    isCancelled = { InstallHub.cancelled },
                )
                b.install()
                ok = true
            } catch (t: Throwable) {
                InstallHub.fail(t.message ?: t.javaClass.simpleName)
            } finally {
                releaseLocks()
                InstallHub.finish()
            }
            main.post { onInstallEnded(ok) }
        }
    }

    private fun onInstallEnded(ok: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        if (ok) {
            startForeground(NOTIFICATION_ID, shellNotification())
            nm.notify(RESULT_ID, resultNotification("Instalasi selesai", "Kali Linux siap. Ketuk untuk membuka terminal."))
        } else {
            stopForeground(true)
            val msg = InstallHub.error ?: "tidak diketahui"
            nm.notify(
                RESULT_ID,
                resultNotification("Instalasi berhenti", "$msg. Buka app lalu tekan tombol untuk melanjutkan unduhan."),
            )
            stopSelf()
        }
    }

    private fun notifyProgress(p: InstallProgress) {
        val key = "${p.stage}|${p.label}|${p.percent}"
        if (key == lastNotifKey) return
        lastNotifKey = key
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, installNotification(p))
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        try {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rhfos:install").apply {
                setReferenceCounted(false)
                acquire(WAKE_TIMEOUT_MS)
            }
            val wm = applicationContext.getSystemService(WifiManager::class.java)
            wifiLock = wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "rhfos:install")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: SecurityException) {
            InstallHub.log("    peringatan: wake lock ditolak (${e.message})")
        }
    }

    private fun releaseLocks() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
            wifiLock?.takeIf { it.isHeld }?.release()
        } catch (e: RuntimeException) {
            // sudah dilepas
        }
        wakeLock = null
        wifiLock = null
    }

    // ---- notifikasi ----

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Layanan RHF-OS", NotificationManager.IMPORTANCE_LOW),
        )
        nm.createNotificationChannel(
            NotificationChannel(RESULT_CHANNEL_ID, "Hasil instalasi RHF-OS", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    private fun openIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun serviceIntent(action: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, RhfService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun installNotification(p: InstallProgress?): Notification {
        val pct = p?.percent
        val stage = p?.stage ?: 1
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("RHF-OS: memasang Kali Linux")
            .setContentText(p?.notifText() ?: "[1/$TOTAL_STAGES] mempersiapkan")
            .setSubText("Tahap $stage/$TOTAL_STAGES")
            .setProgress(100, pct ?: 0, pct == null)
            .setContentIntent(openIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_delete, "Batalkan", serviceIntent(ACTION_CANCEL, 1))
            .build()
    }

    private fun shellNotification(): Notification = Notification.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_manage)
        .setContentTitle("RHF-OS aktif")
        .setContentText("Lingkungan Linux berjalan di latar belakang")
        .setContentIntent(openIntent())
        .setOngoing(true)
        .addAction(android.R.drawable.ic_delete, "Hentikan", serviceIntent(ACTION_STOP, 0))
        .build()

    private fun resultNotification(title: String, text: String): Notification =
        Notification.Builder(this, RESULT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openIntent())
            .setAutoCancel(true)
            .build()

    companion object {
        const val ACTION_STOP = "id.rhf.os.action.STOP"
        const val ACTION_CANCEL = "id.rhf.os.action.CANCEL_INSTALL"
        const val ACTION_INSTALL = "id.rhf.os.action.INSTALL"
        private const val CHANNEL_ID = "rhf_service"
        private const val RESULT_CHANNEL_ID = "rhf_result"
        private const val NOTIFICATION_ID = 1
        private const val RESULT_ID = 2
        private const val WAKE_TIMEOUT_MS = 3L * 60L * 60L * 1000L
    }
}
