package com.raju.filemanager.ui.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.raju.filemanager.data.db.HistoryItemEntity
import com.raju.filemanager.data.db.PinnedItemEntity
import com.raju.filemanager.data.fs.StorageVolumeInfo
import com.raju.filemanager.data.fs.formatCompactDate
import com.raju.filemanager.data.fs.formatSize
import com.raju.filemanager.ui.theme.LocalFmColors

@Composable
fun AppNavigationDrawerContent(
    volumes: List<StorageVolumeInfo>,
    pinnedItems: List<PinnedItemEntity>,
    historyItems: List<HistoryItemEntity>,
    hideVaultShortcut: Boolean,
    onNavigateHome: () -> Unit,
    onOpenPath: (path: String, isDir: Boolean) -> Unit,
    onUnpin: (String) -> Unit,
    onReorderPinned: (fromIndex: Int, toIndex: Int) -> Unit,
    onClearHistory: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val fm = LocalFmColors.current
    var selectedTab by remember { mutableIntStateOf(0) }

    ModalDrawerSheet(
        modifier = Modifier.width(305.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(fm.topBarBg)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DrawerTabButton(
                    icon = Icons.Filled.Home,
                    selected = selectedTab == 0,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTab = 0 }
                )
                DrawerTabButton(
                    icon = Icons.Filled.Star,
                    selected = selectedTab == 1,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTab = 1 }
                )
                DrawerTabButton(
                    icon = Icons.Filled.History,
                    selected = selectedTab == 2,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedTab = 2 }
                )
            }
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    item {
                        DrawerRowItem(
                            icon = Icons.Filled.Home,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "Home",
                            subtitle = "Dashboard & Categories",
                            onClick = onNavigateHome
                        )
                    }

                    itemsIndexed(volumes) { _, vol ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPath(vol.rootPath, true) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (vol.isRemovable) Icons.Filled.SdCard else Icons.Filled.Storage,
                                    contentDescription = vol.label,
                                    tint = if (vol.isRemovable) Color(0xFF00897B) else Color(0xFF1976D2),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    vol.label,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${vol.usedPercent}%",
                                    fontSize = 12.sp,
                                    color = fm.subtitleText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { vol.usedPercent / 100f },
                                color = Color(0xFF1E88E5),
                                trackColor = fm.dividerColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 36.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "${formatSize(vol.usedBytes)} / ${formatSize(vol.totalBytes)}",
                                fontSize = 11.sp,
                                color = fm.subtitleText,
                                modifier = Modifier.padding(start = 36.dp)
                            )
                        }
                    }

                    if (pinnedItems.isNotEmpty()) {
                        item {
                            HorizontalDivider(color = fm.dividerColor, modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                "PINNED FAVORITES",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = fm.subtitleText,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                        itemsIndexed(pinnedItems, key = { _, it -> it.path }) { _, pin ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPath(pin.path, pin.isDirectory) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (pin.isDirectory) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                                    contentDescription = null,
                                    tint = if (pin.isDirectory) fm.folderClassicGold else Color(0xFF607D8B),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    pin.displayName,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = "Pinned",
                                    tint = fm.pinTeal,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    if (!hideVaultShortcut) {
                        item {
                            HorizontalDivider(color = fm.dividerColor, modifier = Modifier.padding(vertical = 4.dp))
                            DrawerRowItem(
                                icon = Icons.Filled.Lock,
                                iconTint = fm.vaultAccent,
                                title = "Private Vault",
                                subtitle = "Biometric & encrypted space",
                                onClick = onOpenVault
                            )
                        }
                    }
                }
            }

            1 -> {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Pinned Favorites (${pinnedItems.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(16.dp)
                    )
                    if (pinnedItems.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "Swipe right on any file or folder to pin it forever.",
                                fontSize = 13.sp,
                                color = fm.subtitleText
                            )
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(pinnedItems, key = { _, it -> it.path }) { idx, pin ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenPath(pin.path, pin.isDirectory) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (pin.isDirectory) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                                        contentDescription = null,
                                        tint = if (pin.isDirectory) fm.folderClassicGold else Color(0xFF607D8B),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pin.displayName, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(pin.path, fontSize = 10.sp, color = fm.subtitleText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (idx > 0) {
                                        IconButton(onClick = { onReorderPinned(idx, idx - 1) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    if (idx < pinnedItems.lastIndex) {
                                        IconButton(onClick = { onReorderPinned(idx, idx + 1) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    IconButton(onClick = { onUnpin(pin.path) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.Close, contentDescription = "Unpin", tint = fm.subtitleText, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Recent History", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        if (historyItems.isNotEmpty()) {
                            TextButton(onClick = onClearHistory) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear", fontSize = 12.sp)
                            }
                        }
                    }
                    if (historyItems.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                            Text("No recent folders or files yet.", fontSize = 13.sp, color = fm.subtitleText)
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(historyItems, key = { _, it -> it.path }) { _, h ->
                                DrawerRowItem(
                                    icon = if (h.isDirectory) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                                    iconTint = if (h.isDirectory) fm.folderClassicGold else Color(0xFF607D8B),
                                    title = h.displayName,
                                    subtitle = formatCompactDate(h.accessedAtMs),
                                    onClick = { onOpenPath(h.path, h.isDirectory) }
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = fm.dividerColor)
        DrawerRowItem(
            icon = Icons.Filled.Settings,
            iconTint = fm.subtitleText,
            title = "Settings & Appearance",
            subtitle = "Theme, Icon Pack, SD Card, Vault",
            onClick = onOpenSettings
        )
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun DrawerTabButton(
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(4.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Color.White else Color.White.copy(alpha = 0.55f),
            modifier = Modifier.size(22.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(if (selected) Color(0xFF4FC3F7) else Color.Transparent)
        )
    }
}

@Composable
private fun DrawerRowItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val fm = LocalFmColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, fontSize = 11.sp, color = fm.subtitleText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
