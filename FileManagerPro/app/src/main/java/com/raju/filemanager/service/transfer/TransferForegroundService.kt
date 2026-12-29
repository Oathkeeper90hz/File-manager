package com.raju.filemanager.service.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.raju.filemanager.FileManagerApp
import com.raju.filemanager.MainActivity
import com.raju.filemanager.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class TransferForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var transferJob: Job? = null
    private var notifJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val engine: HighSpeedTransferEngine
        get() = (application as FileManagerApp).transferEngine

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                engine.setPaused(true)
                updateNotif(TransferStateHolder.state.value)
                return START_STICKY
            }
            ACTION_RESUME -> {
                engine.setPaused(false)
                updateNotif(TransferStateHolder.state.value)
                return START_STICKY
            }
            ACTION_CANCEL -> {
                engine.cancel()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val op = runCatching {
                    TransferOpType.valueOf(intent.getStringExtra(EXTRA_OP) ?: "COPY")
                }.getOrDefault(TransferOpType.COPY)
                val sources = intent.getStringArrayListExtra(EXTRA_SOURCES).orEmpty()
                val dest = intent.getStringExtra(EXTRA_DEST).orEmpty()
                val sdUri = intent.getStringExtra(EXTRA_SD_URI).orEmpty()

                startAsForeground(buildNotif(TransferStateHolder.state.value.copy(active = true, opType = op)))
                acquireWakeLock()

                notifJob?.cancel()
                notifJob = scope.launch {
                    while (isActive) {
                        val st = TransferStateHolder.state.value
                        if (st.active) updateNotif(st)
                        delay(500L)
                    }
                }

                transferJob?.cancel()
                transferJob = scope.launch {
                    try {
                        engine.execute(TransferRequest(op, sources, dest, sdUri))
                    } finally {
                        notifJob?.cancel()
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun createChannel() {
        val ch = NotificationChannel(
            CHANNEL_ID,
            "File Transfers",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live progress for high-speed file copy, move, delete, and extract"
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun buildNotif(st: TransferProgressState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeIntent = Intent(this, TransferForegroundService::class.java).apply {
            action = if (st.paused) ACTION_RESUME else ACTION_PAUSE
        }
        val pauseResumePi = PendingIntent.getService(
            this, 1, pauseResumeIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelIntent = Intent(this, TransferForegroundService::class.java).apply { action = ACTION_CANCEL }
        val cancelPi = PendingIntent.getService(
            this, 2, cancelIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pct = (st.progressFraction * 100f).toInt()
        val title = "${st.opType.label} (${st.filesDone}/${st.filesTotal}) • $pct%"
        val text = String.format(
            Locale.US,
            "%s • %.1f MB/s%s",
            st.currentFileName.ifBlank { st.statusMessage },
            st.speedMBps,
            if (st.paused) " [PAUSED]" else ""
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_transfer)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, pct, st.filesTotal == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_stat_transfer),
                    if (st.paused) "Resume" else "Pause",
                    pauseResumePi
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_stat_transfer),
                    "Cancel",
                    cancelPi
                ).build()
            )
            .build()
    }

    private fun updateNotif(st: TransferProgressState) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotif(st))
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FileManagerPro::TransferWL")
            }
            wakeLock?.acquire(2 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
    }

    override fun onDestroy() {
        notifJob?.cancel()
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.raju.filemanager.transfer.START"
        const val ACTION_PAUSE = "com.raju.filemanager.transfer.PAUSE"
        const val ACTION_RESUME = "com.raju.filemanager.transfer.RESUME"
        const val ACTION_CANCEL = "com.raju.filemanager.transfer.CANCEL"
        const val EXTRA_OP = "op"
        const val EXTRA_SOURCES = "sources"
        const val EXTRA_DEST = "dest"
        const val EXTRA_SD_URI = "sd_uri"
        private const val CHANNEL_ID = "fm_transfer_channel"
        private const val NOTIF_ID = 7001

        fun enqueue(context: Context, request: TransferRequest) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_OP, request.opType.name)
                putStringArrayListExtra(EXTRA_SOURCES, ArrayList(request.sourcePaths))
                putExtra(EXTRA_DEST, request.destDirPath)
                putExtra(EXTRA_SD_URI, request.sdTreeUri)
            }
            context.startForegroundService(intent)
        }
    }
}
