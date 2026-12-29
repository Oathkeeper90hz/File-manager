package com.raju.filemanager.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.raju.filemanager.FileManagerApp
import com.raju.filemanager.data.fs.CategoryStats
import com.raju.filemanager.data.fs.InstalledAppInfo
import com.raju.filemanager.data.fs.RemoteServerBookmark
import com.raju.filemanager.data.fs.StorageVolumeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.Base64
import java.util.UUID

data class HomeUiState(
    val volumes: List<StorageVolumeInfo> = emptyList(),
    val stats: Map<String, CategoryStats> = emptyMap(),
    val apps: List<InstalledAppInfo> = emptyList(),
    val includeSystemApps: Boolean = false,
    val loadingApps: Boolean = false,
    val remoteBookmarks: List<RemoteServerBookmark> = emptyList(),
    val remoteTestStatus: String = ""
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FileManagerApp
    private val fsRepo = app.fsRepo

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state

    init {
        refreshDashboard()
    }

    fun refreshDashboard() {
        viewModelScope.launch {
            val vols = withContext(Dispatchers.IO) { fsRepo.getStorageVolumes() }
            _state.update { it.copy(volumes = vols) }

            val keys = listOf("downloads", "images", "audio", "videos", "documents", "apps", "new_files")
            for (k in keys) {
                launch {
                    val stat = fsRepo.computeCategoryStats(k)
                    _state.update { cur -> cur.copy(stats = cur.stats + (k to stat)) }
                }
            }
        }
    }

    fun loadApps(includeSystem: Boolean = _state.value.includeSystemApps) {
        viewModelScope.launch {
            _state.update { it.copy(loadingApps = true, includeSystemApps = includeSystem) }
            val list = fsRepo.loadInstalledApps(includeSystem)
            _state.update { it.copy(apps = list, loadingApps = false) }
        }
    }

    fun extractApk(info: InstalledAppInfo, onResult: (Result<File>) -> Unit) {
        viewModelScope.launch {
            val res = fsRepo.extractApk(info)
            onResult(res)
        }
    }

    fun addRemoteBookmark(label: String, protocol: String, host: String, port: Int, user: String, pass: String, path: String) {
        val bm = RemoteServerBookmark(
            id = UUID.randomUUID().toString(),
            label = label.ifBlank { "$protocol://$host" },
            protocol = protocol,
            host = host.trim(),
            port = port,
            username = user.trim(),
            password = pass,
            remotePath = path.ifBlank { "/" }
        )
        _state.update { it.copy(remoteBookmarks = it.remoteBookmarks + bm) }
    }

    fun removeRemoteBookmark(id: String) {
        _state.update { it.copy(remoteBookmarks = it.remoteBookmarks.filterNot { b -> b.id == id }) }
    }

    fun testRemoteConnection(bm: RemoteServerBookmark) {
        viewModelScope.launch {
            _state.update { it.copy(remoteTestStatus = "Testing ${bm.protocol}://${bm.host}:${bm.port}...") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (bm.protocol == "WEBDAV") {
                        val scheme = if (bm.port == 443) "https" else "http"
                        val conn = URL("$scheme://${bm.host}:${bm.port}${bm.remotePath}").openConnection() as HttpURLConnection
                        conn.requestMethod = "OPTIONS"
                        conn.connectTimeout = 5000
                        conn.readTimeout = 5000
                        if (bm.username.isNotBlank()) {
                            val auth = Base64.getEncoder().encodeToString("${bm.username}:${bm.password}".toByteArray())
                            conn.setRequestProperty("Authorization", "Basic $auth")
                        }
                        val code = conn.responseCode
                        conn.disconnect()
                        "WebDAV reachable (HTTP $code)"
                    } else {
                        Socket().use { sock ->
                            sock.connect(InetSocketAddress(bm.host, bm.port), 5000)
                        }
                        "${bm.protocol} endpoint ${bm.host}:${bm.port} is reachable!"
                    }
                }.getOrElse { "Connection failed: ${it.message}" }
            }
            _state.update { it.copy(remoteTestStatus = result) }
        }
    }
}
