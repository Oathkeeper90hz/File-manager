package com.raju.filemanager.service.ftp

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
import android.os.Environment
import android.os.IBinder
import com.raju.filemanager.MainActivity
import com.raju.filemanager.R
import com.raju.filemanager.data.fs.formatSize
import com.raju.filemanager.data.fs.guessMimeType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder

data class WifiServerState(
    val running: Boolean = false,
    val url: String = "",
    val port: Int = 8080
)

object WifiServerStateHolder {
    val state = MutableStateFlow(WifiServerState())
}

class LocalWifiServerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null

    override fun onCreate() {
        super.onCreate()
        val ch = NotificationChannel(CHANNEL_ID, "Access from PC Server", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServer()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startServer()
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startServer() {
        if (serverSocket != null) return
        val ip = detectLocalIp() ?: "127.0.0.1"
        val url = "http://$ip:$PORT"

        val notif = buildNotification(url)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        val ss = runCatching { ServerSocket(PORT, 32, InetAddress.getByName("0.0.0.0")) }.getOrNull() ?: return
        ss.reuseAddress = true
        serverSocket = ss
        WifiServerStateHolder.state.value = WifiServerState(running = true, url = url, port = PORT)

        scope.launch {
            while (isActive && !ss.isClosed) {
                val client = runCatching { ss.accept() }.getOrNull() ?: break
                launch { handleHttp(client) }
            }
        }
    }

    private fun stopServer() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        WifiServerStateHolder.state.value = WifiServerState(running = false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun handleHttp(socket: Socket) {
        socket.soTimeout = 30_000
        try {
            val input = BufferedInputStream(socket.getInputStream(), 32 * 1024)
            val output = BufferedOutputStream(socket.getOutputStream(), 64 * 1024)
            val reqLine = readLine(input) ?: return
            val parts = reqLine.split(" ")
            if (parts.size < 2) return
            val rawTarget = parts[1]

            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
            }

            val root = Environment.getExternalStorageDirectory()
            val qIdx = rawTarget.indexOf('?')
            val route = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
            val query = if (qIdx >= 0) rawTarget.substring(qIdx + 1) else ""
            val pathParam = query.split("&").firstOrNull { it.startsWith("path=") }
                ?.substringAfter("path=")
                ?.let { URLDecoder.decode(it, "UTF-8") }
                .orEmpty()

            val targetFile = if (pathParam.isBlank()) root else File(pathParam)
            if (!targetFile.canonicalPath.startsWith(root.canonicalPath)) {
                sendHtml(output, 403, "<h3>Access denied</h3>")
                return
            }

            if (route == "/download" && targetFile.isFile) {
                sendFile(output, targetFile)
            } else if (targetFile.isDirectory) {
                sendDirectoryHtml(output, targetFile, root)
            } else {
                sendHtml(output, 404, "<h3>Not found</h3>")
            }
        } catch (_: Exception) {
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun sendDirectoryHtml(out: OutputStream, dir: File, root: File) {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>")
        sb.append("<title>File Manager+ PC Access</title>")
        sb.append("<style>body{font-family:sans-serif;background:#121212;color:#eee;padding:16px}a{color:#4fc3f7;text-decoration:none}tr:hover{background:#1e1e1e}table{width:100%;border-collapse:collapse}td,th{padding:10px;border-bottom:1px solid #2c2c2c;text-align:left}</style>")
        sb.append("</head><body><h2>File Manager+ — ${escapeHtml(dir.absolutePath)}</h2>")
        if (dir.canonicalPath != root.canonicalPath && dir.parentFile != null) {
            val upEnc = URLEncoder.encode(dir.parentFile!!.absolutePath, "UTF-8")
            sb.append("<p><a href='/?path=$upEnc'>⬆ Parent Folder</a></p>")
        }
        sb.append("<table><tr><th>Name</th><th>Size</th></tr>")
        val items = dir.listFiles().orEmpty()
            .filter { !it.name.startsWith(".") }
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        for (f in items) {
            val enc = URLEncoder.encode(f.absolutePath, "UTF-8")
            val href = if (f.isDirectory) "/?path=$enc" else "/download?path=$enc"
            val icon = if (f.isDirectory) "📁" else "📄"
            val sz = if (f.isDirectory) "Folder" else formatSize(f.length())
            sb.append("<tr><td><a href='$href'>$icon ${escapeHtml(f.name)}</a></td><td>$sz</td></tr>")
        }
        sb.append("</table></body></html>")
        sendHtml(out, 200, sb.toString())
    }

    private fun sendFile(out: OutputStream, file: File) {
        val mime = guessMimeType(file.name)
        val safeFileName = file.name.replace('"', '_')
        val hdr = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: $mime\r\n" +
            "Content-Length: ${file.length()}\r\n" +
            "Content-Disposition: attachment; filename=\"$safeFileName\"\r\n" +
            "Connection: close\r\n\r\n"
        out.write(hdr.toByteArray(Charsets.UTF_8))
        FileInputStream(file).use { fis ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = fis.read(buf)
                if (r <= 0) break
                out.write(buf, 0, r)
            }
        }
        out.flush()
    }

    private fun sendHtml(out: OutputStream, code: Int, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val hdr = "HTTP/1.1 $code OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(hdr.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun readLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        while (true) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
        }
        return baos.toString("UTF-8")
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun detectLocalIp(): String? {
        return runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (ifaces.hasMoreElements()) {
                val nif = ifaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val a = addrs.nextElement()
                    if (a is Inet4Address && !a.isLoopbackAddress) {
                        val ip = a.hostAddress
                        if (ip != null && !ip.startsWith("127.")) return ip
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun buildNotification(url: String): Notification {
        val openPi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 1, Intent(this, LocalWifiServerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_transfer)
            .setContentTitle("Access from PC Active")
            .setContentText("Open $url in your PC browser")
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_stat_transfer),
                    "Stop",
                    stopPi
                ).build()
            )
            .build()
    }

    override fun onDestroy() {
        runCatching { serverSocket?.close() }
        WifiServerStateHolder.state.value = WifiServerState(running = false)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val PORT = 8080
        const val ACTION_START = "com.raju.filemanager.wifi.START"
        const val ACTION_STOP = "com.raju.filemanager.wifi.STOP"
        private const val CHANNEL_ID = "fm_wifi_server"
        private const val NOTIF_ID = 7002

        fun start(context: Context) {
            context.startForegroundService(Intent(context, LocalWifiServerService::class.java).apply { action = ACTION_START })
        }

        fun stop(context: Context) {
            context.startService(Intent(context, LocalWifiServerService::class.java).apply { action = ACTION_STOP })
        }
    }
}
