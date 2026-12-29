package com.raju.filemanager.ui.home

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.raju.filemanager.data.fs.InstalledAppInfo
import com.raju.filemanager.data.fs.RemoteServerBookmark
import com.raju.filemanager.data.fs.formatSize
import com.raju.filemanager.data.prefs.AppThemeMode
import com.raju.filemanager.service.ftp.LocalWifiServerService
import com.raju.filemanager.service.ftp.WifiServerStateHolder
import com.raju.filemanager.ui.theme.LocalFmColors
import java.io.File

private data class DashboardTile(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconColor: Color,
    val badgeBg: Color,
    val onClick: () -> Unit
)

@Composable
fun HomeDashboardScreen(
    homeState: HomeUiState,
    themeMode: AppThemeMode,
    hideVaultShortcut: Boolean,
    downloadsPath: String,
    onOpenDrawer: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIconPack: () -> Unit,
    onRequestStoragePerms: () -> Unit,
    onOpenDirectory: (String) -> Unit,
    onOpenCategory: (key: String, title: String) -> Unit,
    onOpenApps: () -> Unit,
    onOpenCloud: () -> Unit,
    onOpenRemote: () -> Unit,
    onOpenPcAccess: () -> Unit
) {
    val fm = LocalFmColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val mainVol = homeState.volumes.firstOrNull { !it.isRemovable }
    val sdVol = homeState.volumes.firstOrNull { it.isRemovable }

    fun statSubtitle(key: String): String {
        val s = homeState.stats[key] ?: return "Calculating..."
        return if (!s.loaded) "Calculating..." else "${formatSize(s.totalBytes)} (${s.itemCount})"
    }

    val tiles = listOf(
        DashboardTile(
            key = "main",
            title = "Main storage",
            subtitle = mainVol?.let { "${formatSize(it.usedBytes)} / ${formatSize(it.totalBytes)}" } ?: "Internal",
            icon = Icons.Filled.Storage,
            iconColor = Color(0xFF1976D2),
            badgeBg = Color(0xFFE3F2FD),
            onClick = { mainVol?.let { onOpenDirectory(it.rootPath) } }
        ),
        DashboardTile(
            key = "sd",
            title = "SD card",
            subtitle = sdVol?.let { "${formatSize(it.usedBytes)} / ${formatSize(it.totalBytes)}" } ?: "Not detected",
            icon = Icons.Filled.SdCard,
            iconColor = Color(0xFF00897B),
            badgeBg = Color(0xFFE0F2F1),
            onClick = {
                if (sdVol != null) onOpenDirectory(sdVol.rootPath) else onOpenSettings()
            }
        ),
        DashboardTile(
            key = "downloads",
            title = "Downloads",
            subtitle = statSubtitle("downloads"),
            icon = Icons.Filled.Download,
            iconColor = Color(0xFF00ACC1),
            badgeBg = Color(0xFFE0F7FA),
            onClick = { onOpenDirectory(downloadsPath) }
        ),
        DashboardTile(
            key = "images",
            title = "Images",
            subtitle = statSubtitle("images"),
            icon = Icons.Filled.Image,
            iconColor = Color(0xFF8E24AA),
            badgeBg = Color(0xFFF3E5F5),
            onClick = { onOpenCategory("images", "Images") }
        ),
        DashboardTile(
            key = "audio",
            title = "Audio",
            subtitle = statSubtitle("audio"),
            icon = Icons.Filled.MusicNote,
            iconColor = Color(0xFF43A047),
            badgeBg = Color(0xFFE8F5E9),
            onClick = { onOpenCategory("audio", "Audio") }
        ),
        DashboardTile(
            key = "videos",
            title = "Videos",
            subtitle = statSubtitle("videos"),
            icon = Icons.Filled.Movie,
            iconColor = Color(0xFFE53935),
            badgeBg = Color(0xFFFFEBEE),
            onClick = { onOpenCategory("videos", "Videos") }
        ),
        DashboardTile(
            key = "documents",
            title = "Documents",
            subtitle = statSubtitle("documents"),
            icon = Icons.Filled.Description,
            iconColor = Color(0xFF1E88E5),
            badgeBg = Color(0xFFE3F2FD),
            onClick = { onOpenCategory("documents", "Documents") }
        ),
        DashboardTile(
            key = "apps",
            title = "Apps",
            subtitle = statSubtitle("apps"),
            icon = Icons.Filled.Android,
            iconColor = Color(0xFF2E7D32),
            badgeBg = Color(0xFFE8F5E9),
            onClick = onOpenApps
        ),
        DashboardTile(
            key = "new_files",
            title = "New files",
            subtitle = statSubtitle("new_files"),
            icon = Icons.Filled.Schedule,
            iconColor = Color(0xFF546E7A),
            badgeBg = Color(0xFFECEFF1),
            onClick = { onOpenCategory("new_files", "New files") }
        ),
        DashboardTile(
            key = "cloud",
            title = "Cloud",
            subtitle = "WebDAV & Mounts",
            icon = Icons.Filled.Cloud,
            iconColor = Color(0xFF039BE5),
            badgeBg = Color(0xFFE1F5FE),
            onClick = onOpenCloud
        ),
        DashboardTile(
            key = "remote",
            title = "Remote",
            subtitle = "SMB / FTP / SFTP",
            icon = Icons.Filled.Dns,
            iconColor = Color(0xFF5C6BC0),
            badgeBg = Color(0xFFE8EAF6),
            onClick = onOpenRemote
        ),
        DashboardTile(
            key = "pc_access",
            title = "Access from PC",
            subtitle = "Wi-Fi / Hotspot",
            icon = Icons.Filled.Laptop,
            iconColor = Color(0xFF2E7D32),
            badgeBg = Color(0xFFE8F5E9),
            onClick = onOpenPcAccess
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(fm.topBarBg)
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenDrawer) {
                Icon(Icons.Filled.Menu, contentDescription = "Menu", tint = fm.topBarContent)
            }
            Text(
                "File Manager+",
                color = fm.topBarContent,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).padding(start = 6.dp)
            )
            IconButton(onClick = onCycleTheme) {
                Icon(
                    imageVector = when (themeMode) {
                        AppThemeMode.LIGHT -> Icons.Filled.LightMode
                        AppThemeMode.DARK -> Icons.Filled.DarkMode
                        AppThemeMode.AMOLED -> Icons.Filled.Brightness2
                        AppThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                    },
                    contentDescription = "Switch Theme",
                    tint = fm.topBarContent
                )
            }
            if (!hideVaultShortcut) {
                IconButton(onClick = onOpenVault) {
                    Icon(Icons.Filled.Lock, contentDescription = "Private Vault", tint = Color(0xFF4DB6AC))
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = fm.topBarContent)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        leadingIcon = { Icon(Icons.Filled.Settings, null) },
                        onClick = { menuExpanded = false; onOpenSettings() }
                    )
                    DropdownMenuItem(
                        text = { Text("Customize Icons") },
                        leadingIcon = { Icon(Icons.Filled.Palette, null) },
                        onClick = { menuExpanded = false; onOpenIconPack() }
                    )
                    DropdownMenuItem(
                        text = { Text("Storage Permissions") },
                        leadingIcon = { Icon(Icons.Filled.Security, null) },
                        onClick = { menuExpanded = false; onRequestStoragePerms() }
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(tiles, key = { it.key }) { tile ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(0.75.dp, fm.dividerColor, RoundedCornerShape(12.dp))
                        .clickable(onClick = tile.onClick)
                        .padding(vertical = 14.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (fm.isDark) tile.iconColor.copy(alpha = 0.2f) else tile.badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tile.icon,
                            contentDescription = tile.title,
                            tint = tile.iconColor,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        tile.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        tile.subtitle,
                        fontSize = 10.5.sp,
                        color = fm.subtitleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun AppsManagerScreen(
    state: HomeUiState,
    onBack: () -> Unit,
    onToggleSystem: (Boolean) -> Unit,
    onExtractApk: (InstalledAppInfo) -> Unit
) {
    val fm = LocalFmColors.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(state.apps, query) {
        if (query.isBlank()) state.apps
        else state.apps.filter { it.appName.contains(query, true) || it.packageName.contains(query, true) }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(fm.topBarBg)
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("Installed Apps (${filtered.size})", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                Text("System", color = Color.White, fontSize = 12.sp)
                Spacer(Modifier.width(4.dp))
                Switch(checked = state.includeSystemApps, onCheckedChange = onToggleSystem)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Filter apps...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(10.dp)
        )

        if (state.loadingApps) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(filtered, key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Android, null, tint = Color(0xFF3DDC84), modifier = Modifier.size(36.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.appName, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${app.packageName} • v${app.versionName}", fontSize = 11.sp, color = fm.subtitleText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatSize(app.apkSizeBytes), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { onExtractApk(app) }) {
                            Icon(Icons.Filled.Download, contentDescription = "Extract APK")
                        }
                        IconButton(onClick = {
                            runCatching {
                                val f = File(app.apkPath)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/vnd.android.package-archive"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Share ${app.appName} APK"))
                            }.onFailure {
                                Toast.makeText(context, "Extract APK first to share", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share APK")
                        }
                    }
                    HorizontalDivider(color = fm.dividerColor, thickness = 0.5.dp)
                }
            }
        }
    }
}

@Composable
fun RemoteConnectionsScreen(
    title: String,
    defaultProtocol: String,
    state: HomeUiState,
    onBack: () -> Unit,
    onAddBookmark: (label: String, protocol: String, host: String, port: Int, user: String, pass: String, path: String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onTestBookmark: (RemoteServerBookmark) -> Unit
) {
    val fm = LocalFmColors.current
    var showAdd by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(fm.topBarBg)
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = { showAdd = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Add Location", tint = Color.White)
            }
        }

        if (state.remoteTestStatus.isNotBlank()) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Text(state.remoteTestStatus, modifier = Modifier.padding(12.dp), fontSize = 12.sp)
            }
        }

        if (state.remoteBookmarks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.CloudQueue, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(52.dp))
                    Text("No $title mounts configured yet.", color = fm.subtitleText, textAlign = TextAlign.Center)
                    Button(onClick = { showAdd = true }) { Text("Add $defaultProtocol Location") }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.remoteBookmarks, key = { it.id }) { bm ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(bm.label, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("${bm.protocol}://${bm.host}:${bm.port}${bm.remotePath}", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = fm.subtitleText)
                            }
                            TextButton(onClick = { onTestBookmark(bm) }) { Text("Test") }
                            IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var label by remember { mutableStateOf("") }
        var protocol by remember { mutableStateOf(defaultProtocol) }
        var host by remember { mutableStateOf("") }
        var port by remember {
            mutableStateOf(
                when (defaultProtocol) {
                    "WEBDAV" -> "443"
                    "SMB" -> "445"
                    "SFTP" -> "22"
                    else -> "21"
                }
            )
        }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var path by remember { mutableStateOf("/") }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Remote / Cloud Location") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WEBDAV", "SMB", "FTP", "SFTP").forEach { proto ->
                            FilterChip(
                                selected = protocol == proto,
                                onClick = {
                                    protocol = proto
                                    port = when (proto) {
                                        "WEBDAV" -> "443"
                                        "SMB" -> "445"
                                        "SFTP" -> "22"
                                        else -> "21"
                                    }
                                },
                                label = { Text(proto, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Display Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / IP") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c.isDigit() } }, label = { Text("Port") }, singleLine = true, modifier = Modifier.width(84.dp))
                    }
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username (optional)") }, singleLine = true)
                    OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password (optional)") }, singleLine = true)
                    OutlinedTextField(value = path, onValueChange = { path = it }, label = { Text("Remote Path") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    enabled = host.isNotBlank(),
                    onClick = {
                        onAddBookmark(label, protocol, host, port.toIntOrNull() ?: 21, user, pass, path)
                        showAdd = false
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AccessFromPcScreen(onBack: () -> Unit) {
    val fm = LocalFmColors.current
    val context = LocalContext.current
    val serverState by WifiServerStateHolder.state.collectAsState()

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(fm.topBarBg)
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("Access from PC", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Filled.Laptop,
                contentDescription = null,
                tint = if (serverState.running) Color(0xFF43A047) else fm.subtitleText,
                modifier = Modifier.size(72.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                if (serverState.running) "Local Wi-Fi File Server Running" else "Share Main Storage Over Wi-Fi / Hotspot",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (serverState.running) "Open this address in any PC browser on the same Wi-Fi or hotspot:"
                else "Start the built-in local HTTP server to browse and download phone files from your PC with zero cloud or cables.",
                color = fm.subtitleText,
                textAlign = TextAlign.Center,
                fontSize = 13.sp
            )
            if (serverState.running) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        serverState.url,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    if (serverState.running) LocalWifiServerService.stop(context)
                    else LocalWifiServerService.start(context)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (serverState.running) Color(0xFFD32F2F) else Color(0xFF2E7D32)
                )
            ) {
                Text(if (serverState.running) "Stop Server" else "Start Service", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
