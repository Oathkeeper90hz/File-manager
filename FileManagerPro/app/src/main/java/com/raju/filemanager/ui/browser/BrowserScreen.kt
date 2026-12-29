package com.raju.filemanager.ui.browser

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.raju.filemanager.data.db.CustomIconEntity
import com.raju.filemanager.data.fs.AnalyzerEntry
import com.raju.filemanager.data.fs.BatchRenameSpec
import com.raju.filemanager.data.fs.FileItem
import com.raju.filemanager.data.fs.RenamePreviewItem
import com.raju.filemanager.data.fs.SearchFilter
import com.raju.filemanager.data.fs.SortConfig
import com.raju.filemanager.data.fs.StorageVolumeInfo
import com.raju.filemanager.data.fs.formatCompactDate
import com.raju.filemanager.data.fs.formatSize
import com.raju.filemanager.data.prefs.IconPackStyle
import com.raju.filemanager.data.prefs.ViewLayoutMode
import com.raju.filemanager.ui.components.FileThumbnailOrIcon
import com.raju.filemanager.ui.dialogs.*
import com.raju.filemanager.ui.theme.LocalFmColors
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DirectoryBrowserScreen(
    state: BrowserUiState,
    volumes: List<StorageVolumeInfo>,
    pinnedPaths: Set<String>,
    customIcons: Map<String, CustomIconEntity>,
    iconPack: IconPackStyle,
    showHidden: Boolean,
    onOpenDrawer: () -> Unit,
    onNavigateHome: () -> Unit,
    onOpenDirectory: (String) -> Unit,
    onOpenFile: (item: FileItem, siblings: List<FileItem>) -> Unit,
    onToggleAnalyzer: () -> Unit,
    onNavigateUp: () -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onRunSearch: (SearchFilter) -> Unit,
    onApplySortView: (SortConfig, Boolean, Boolean) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelect: () -> Unit,
    onClearSelect: () -> Unit,
    onTogglePin: (FileItem) -> Unit,
    onCopyOrCut: (isCut: Boolean) -> Unit,
    onPaste: () -> Unit,
    onDeleteSelected: () -> Unit,
    onMoveToVault: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    onRenameSingle: (oldPath: String, newName: String) -> Unit,
    onPreviewBatchRename: (List<FileItem>, BatchRenameSpec) -> List<RenamePreviewItem>,
    onApplyBatchRename: (List<RenamePreviewItem>) -> Unit,
    onUndoBatchRename: () -> Unit,
    onCompressZip: (String) -> Unit,
    onSaveCustomIcon: (path: String, glyph: String, tint: Long) -> Unit,
    onResetCustomIcon: (path: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGlobalIconPack: () -> Unit
) {
    val fm = LocalFmColors.current
    val context = LocalContext.current
    val selectionMode = state.selectedPaths.isNotEmpty()

    var overflowOpen by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showSearchFilterDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showRenameSingleDialog by remember { mutableStateOf<FileItem?>(null) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPropertiesItem by remember { mutableStateOf<FileItem?>(null) }
    var showCustomIconItem by remember { mutableStateOf<FileItem?>(null) }

    val displayedItems: List<FileItem> = remember(state.items, state.analyzerEntries, state.analyzerMode) {
        if (state.analyzerMode) state.analyzerEntries.map { it.item } else state.items
    }
    val selectedItems = remember(displayedItems, state.selectedPaths) {
        displayedItems.filter { it.path in state.selectedPaths }
    }

    val matchingVolume = remember(state.currentPath, volumes) {
        volumes.firstOrNull { state.currentPath.startsWith(it.rootPath) }
    }
    val topTitle = when {
        state.categoryTitle != null -> state.categoryTitle
        matchingVolume != null && state.currentPath == matchingVolume.rootPath -> matchingVolume.label
        state.currentPath.isNotBlank() -> File(state.currentPath).name.ifBlank { "Storage" }
        else -> "Files"
    }
    val isInSubfolder = matchingVolume != null && state.currentPath != matchingVolume.rootPath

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
            if (selectionMode) {
                IconButton(onClick = onClearSelect) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancel Selection", tint = Color.White)
                }
                Text(
                    "${state.selectedPaths.size} selected",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onSelectAll) {
                    Icon(Icons.Filled.SelectAll, contentDescription = "Select All", tint = Color.White)
                }
                IconButton(onClick = onInvertSelect) {
                    Icon(Icons.Filled.FlipToFront, contentDescription = "Invert Selection", tint = Color.White)
                }
            } else if (state.searchActive) {
                IconButton(onClick = { onToggleSearch(false) }) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Search", tint = Color.White)
                }
                TextField(
                    value = state.searchFilter.query,
                    onValueChange = { q -> onRunSearch(state.searchFilter.copy(query = q)) },
                    placeholder = {
                        Text(
                            if (state.searchFilter.globalRecursive) "Global search..." else "Search in folder...",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 14.sp
                        )
                    },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color.White,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showSearchFilterDialog = true }) {
                    Icon(Icons.Filled.FilterList, contentDescription = "Search Filters", tint = Color(0xFF4FC3F7))
                }
            } else {
                IconButton(onClick = onOpenDrawer) {
                    Icon(Icons.Filled.Menu, contentDescription = "Menu", tint = Color.White)
                }
                Text(
                    topTitle,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
                IconButton(onClick = { onToggleSearch(true) }) {
                    Icon(Icons.Filled.Search, contentDescription = "Search", tint = Color.White)
                }
                IconButton(onClick = { showSortDialog = true }) {
                    Icon(Icons.Filled.Tune, contentDescription = "Sort & View", tint = Color.White)
                }
                Box {
                    IconButton(onClick = { overflowOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = Color.White)
                    }
                    DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                        if (state.currentPath.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("New Folder") },
                                leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null) },
                                onClick = { overflowOpen = false; showNewFolderDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("New File") },
                                leadingIcon = { Icon(Icons.Filled.NoteAdd, null) },
                                onClick = { overflowOpen = false; showNewFileDialog = true }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Select All") },
                            leadingIcon = { Icon(Icons.Filled.SelectAll, null) },
                            onClick = { overflowOpen = false; onSelectAll() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (showHidden) "Hide Dotfiles" else "Show Dotfiles") },
                            leadingIcon = { Icon(Icons.Filled.Visibility, null) },
                            onClick = {
                                overflowOpen = false
                                onApplySortView(state.sortConfig, false, !showHidden)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Change Icon Pack") },
                            leadingIcon = { Icon(Icons.Filled.Palette, null) },
                            onClick = { overflowOpen = false; onOpenGlobalIconPack() }
                        )
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            leadingIcon = { Icon(Icons.Filled.Settings, null) },
                            onClick = { overflowOpen = false; onOpenSettings() }
                        )
                    }
                }
            }
        }

        if (state.currentPath.isNotBlank()) {
            BreadcrumbAnalyzerBar(
                currentPath = state.currentPath,
                volume = matchingVolume,
                usedPercent = state.volumeUsedPercent,
                analyzerMode = state.analyzerMode,
                analyzerCalculating = state.analyzerCalculating,
                showUpArrow = isInSubfolder,
                onHome = onNavigateHome,
                onOpenPath = onOpenDirectory,
                onToggleAnalyzer = onToggleAnalyzer,
                onUp = onNavigateUp
            )
            HorizontalDivider(color = fm.dividerColor, thickness = 0.75.dp)
        }

        if (state.clipboard != null && state.currentPath.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${state.clipboard.paths.size} item(s) ready to ${if (state.clipboard.isCut) "Move" else "Copy"}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Button(
                    onClick = onPaste,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                ) { Text("Paste Here", fontSize = 12.sp) }
            }
        }

        if (state.lastRenameUndo != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x22009688))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Batch rename applied (${state.lastRenameUndo.pairs.size} files)", fontSize = 12.sp)
                TextButton(onClick = onUndoBatchRename) { Text("UNDO", fontWeight = FontWeight.Bold) }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (state.analyzerMode) {
                if (state.analyzerEntries.isEmpty() && !state.analyzerCalculating) {
                    EmptyFolderPlaceholder()
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(state.analyzerEntries, key = { it.item.path }) { entry ->
                            val selected = entry.item.path in state.selectedPaths
                            val isPinned = entry.item.path in pinnedPaths
                            SwipeRightToPinContainer(
                                isPinned = isPinned,
                                onTogglePin = { onTogglePin(entry.item) }
                            ) {
                                AnalyzerFileRow(
                                    entry = entry,
                                    selected = selected,
                                    isPinned = isPinned,
                                    iconPack = iconPack,
                                    customIcon = customIcons[entry.item.path],
                                    onClick = {
                                        if (selectionMode) onToggleSelect(entry.item.path)
                                        else if (entry.item.isDirectory) onOpenDirectory(entry.item.path)
                                        else onOpenFile(entry.item, displayedItems)
                                    },
                                    onLongClick = { onToggleSelect(entry.item.path) }
                                )
                            }
                            HorizontalDivider(color = fm.dividerColor, thickness = 0.5.dp)
                        }
                    }
                }
            } else if (state.items.isEmpty()) {
                EmptyFolderPlaceholder()
            } else if (state.sortConfig.viewMode.columns > 1) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(state.sortConfig.viewMode.columns),
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.items, key = { it.path }) { item ->
                        val selected = item.path in state.selectedPaths
                        val isPinned = item.path in pinnedPaths
                        GridFileCell(
                            item = item,
                            selected = selected,
                            isPinned = isPinned,
                            iconPack = iconPack,
                            customIcon = customIcons[item.path],
                            onClick = {
                                if (selectionMode) onToggleSelect(item.path)
                                else if (item.isDirectory) onOpenDirectory(item.path)
                                else onOpenFile(item, state.items)
                            },
                            onLongClick = { onToggleSelect(item.path) }
                        )
                    }
                }
            } else {
                val compact = state.sortConfig.viewMode == ViewLayoutMode.COMPACT_LIST
                LazyColumn(Modifier.fillMaxSize()) {
                    items(state.items, key = { it.path }) { item ->
                        val selected = item.path in state.selectedPaths
                        val isPinned = item.path in pinnedPaths
                        SwipeRightToPinContainer(
                            isPinned = isPinned,
                            onTogglePin = { onTogglePin(item) }
                        ) {
                            StandardFileRow(
                                item = item,
                                compact = compact,
                                selected = selected,
                                isPinned = isPinned,
                                iconPack = iconPack,
                                customIcon = customIcons[item.path],
                                onClick = {
                                    if (selectionMode) onToggleSelect(item.path)
                                    else if (item.isDirectory) onOpenDirectory(item.path)
                                    else onOpenFile(item, state.items)
                                },
                                onLongClick = { onToggleSelect(item.path) }
                            )
                        }
                        HorizontalDivider(color = fm.dividerColor, thickness = 0.5.dp)
                    }
                }
            }
        }

        if (selectionMode) {
            MultiSelectBottomBar(
                selectedItems = selectedItems,
                pinnedPaths = pinnedPaths,
                onCopy = { onCopyOrCut(false) },
                onMove = { onCopyOrCut(true) },
                onRename = {
                    if (selectedItems.size == 1) showRenameSingleDialog = selectedItems.first()
                    else showBatchRenameDialog = true
                },
                onDelete = { showDeleteConfirm = true },
                onMoveToVault = onMoveToVault,
                onPinToggle = { selectedItems.forEach(onTogglePin); onClearSelect() },
                onShare = {
                    shareFiles(context, selectedItems)
                    onClearSelect()
                },
                onCompress = { showCompressDialog = true },
                onChangeIcon = {
                    selectedItems.firstOrNull()?.let { showCustomIconItem = it }
                },
                onProperties = {
                    selectedItems.firstOrNull()?.let { showPropertiesItem = it }
                }
            )
        }
    }

    if (showSortDialog) {
        SortAndViewDialog(
            current = state.sortConfig,
            showHidden = showHidden,
            onApply = onApplySortView,
            onDismiss = { showSortDialog = false }
        )
    }
    if (showSearchFilterDialog) {
        SearchFilterDialog(
            current = state.searchFilter,
            onApply = onRunSearch,
            onDismiss = { showSearchFilterDialog = false }
        )
    }
    if (showNewFolderDialog) {
        SingleTextInputDialog(
            title = "New Folder",
            label = "Folder name",
            onConfirm = onCreateFolder,
            onDismiss = { showNewFolderDialog = false }
        )
    }
    if (showNewFileDialog) {
        SingleTextInputDialog(
            title = "New File",
            label = "File name (e.g. notes.txt)",
            onConfirm = onCreateFile,
            onDismiss = { showNewFileDialog = false }
        )
    }
    showRenameSingleDialog?.let { item ->
        SingleTextInputDialog(
            title = "Rename",
            label = "New name",
            initialValue = item.name,
            confirmLabel = "Rename",
            onConfirm = { newName -> onRenameSingle(item.path, newName) },
            onDismiss = { showRenameSingleDialog = null }
        )
    }
    if (showBatchRenameDialog && selectedItems.size >= 2) {
        BatchRenameDialog(
            selectedItems = selectedItems,
            previewBuilder = { spec -> onPreviewBatchRename(selectedItems, spec) },
            onApply = { previews ->
                showBatchRenameDialog = false
                onApplyBatchRename(previews)
            },
            onDismiss = { showBatchRenameDialog = false }
        )
    }
    if (showCompressDialog) {
        SingleTextInputDialog(
            title = "Compress to ZIP",
            label = "Archive name",
            initialValue = (selectedItems.firstOrNull()?.name?.substringBeforeLast('.') ?: "archive") + ".zip",
            confirmLabel = "Compress",
            onConfirm = onCompressZip,
            onDismiss = { showCompressDialog = false }
        )
    }
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${selectedItems.size} item(s)?", fontWeight = FontWeight.Bold) },
            text = { Text("Selected files/folders will be permanently removed from storage.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                    onClick = { showDeleteConfirm = false; onDeleteSelected() }
                ) { Text("Delete", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }
    showPropertiesItem?.let { item ->
        FilePropertiesDialog(item = item, onDismiss = { showPropertiesItem = null })
    }
    showCustomIconItem?.let { item ->
        CustomItemIconDialog(
            itemName = item.name,
            existing = customIcons[item.path],
            onSave = { glyph, tint ->
                showCustomIconItem = null
                onSaveCustomIcon(item.path, glyph, tint)
            },
            onReset = {
                showCustomIconItem = null
                onResetCustomIcon(item.path)
            },
            onDismiss = { showCustomIconItem = null }
        )
    }
}

@Composable
private fun BreadcrumbAnalyzerBar(
    currentPath: String,
    volume: StorageVolumeInfo?,
    usedPercent: Int,
    analyzerMode: Boolean,
    analyzerCalculating: Boolean,
    showUpArrow: Boolean,
    onHome: () -> Unit,
    onOpenPath: (String) -> Unit,
    onToggleAnalyzer: () -> Unit,
    onUp: () -> Unit
) {
    val fm = LocalFmColors.current
    val scrollState = rememberScrollState()

    val crumbs = remember(currentPath, volume) {
        if (volume == null) emptyList()
        else {
            val rel = currentPath.removePrefix(volume.rootPath).trim('/')
            val segs = if (rel.isEmpty()) emptyList() else rel.split('/')
            val list = mutableListOf(volume.label to volume.rootPath)
            var acc = volume.rootPath
            for (s in segs) {
                acc = "$acc/$s"
                list.add(s to acc)
            }
            list
        }
    }

    LaunchedEffect(crumbs.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(fm.breadcrumbBg)
            .height(42.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Home,
                contentDescription = "Home",
                tint = fm.subtitleText,
                modifier = Modifier
                    .size(20.dp)
                    .clickable(onClick = onHome)
            )
            crumbs.forEachIndexed { idx, (label, path) ->
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = fm.subtitleText,
                    modifier = Modifier.size(16.dp)
                )
                if (idx == 0) {
                    Icon(
                        if (volume?.isRemovable == true) Icons.Filled.SdCard else Icons.Filled.Storage,
                        contentDescription = null,
                        tint = fm.subtitleText,
                        modifier = Modifier.size(15.dp).padding(end = 3.dp)
                    )
                }
                Text(
                    label,
                    fontSize = 12.5.sp,
                    fontWeight = if (idx == crumbs.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (idx == crumbs.lastIndex) MaterialTheme.colorScheme.onSurface else fm.subtitleText,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onOpenPath(path) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        Spacer(Modifier.width(6.dp))

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(if (analyzerMode) MaterialTheme.colorScheme.primary else Color.Transparent)
                .border(
                    1.dp,
                    if (analyzerMode) MaterialTheme.colorScheme.primary else fm.subtitleText.copy(alpha = 0.5f),
                    RoundedCornerShape(16.dp)
                )
                .clickable(onClick = onToggleAnalyzer)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (analyzerCalculating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.6.dp,
                    color = if (analyzerMode) Color.White else MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    Icons.Filled.PieChart,
                    contentDescription = "Storage Analyzer",
                    tint = if (analyzerMode) Color.White else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                "$usedPercent% USED",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (analyzerMode) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }

        if (showUpArrow) {
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onUp, modifier = Modifier.size(30.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardReturn,
                    contentDescription = "Up one level",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SwipeRightToPinContainer(
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    content: @Composable () -> Unit
) {
    val fm = LocalFmColors.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(isPinned) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (triggered) onTogglePin()
                        triggered = false
                        scope.launch {
                            offsetX.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 400f))
                        }
                    },
                    onDragCancel = {
                        triggered = false
                        scope.launch { offsetX.animateTo(0f) }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        val next = (offsetX.value + dragAmount).coerceIn(0f, 180f)
                        scope.launch { offsetX.snapTo(next) }
                        if (next >= 110f && !triggered) {
                            triggered = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } else if (next < 90f && triggered) {
                            triggered = false
                        }
                    }
                )
            }
    ) {
        if (offsetX.value > 4f) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(if (isPinned) Color(0xFF455A64) else fm.pinTeal)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.PushPin, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isPinned) "Unpin" else "Pin Forever",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .background(MaterialTheme.colorScheme.surface)
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StandardFileRow(
    item: FileItem,
    compact: Boolean,
    selected: Boolean,
    isPinned: Boolean,
    iconPack: IconPackStyle,
    customIcon: CustomIconEntity?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val fm = LocalFmColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileThumbnailOrIcon(item, iconPack, customIcon, size = if (compact) 32.dp else 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.name,
                    fontSize = if (compact) 13.5.sp else 14.5.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isPinned) {
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = fm.pinTeal, modifier = Modifier.size(13.dp))
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                if (item.isDirectory) "${item.childCount} items" else formatSize(item.sizeBytes),
                fontSize = 11.5.sp,
                color = fm.subtitleText,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(8.dp))
        if (selected) {
            Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        } else {
            Text(
                formatCompactDate(item.lastModifiedMs),
                fontSize = 11.5.sp,
                color = fm.subtitleText
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AnalyzerFileRow(
    entry: AnalyzerEntry,
    selected: Boolean,
    isPinned: Boolean,
    iconPack: IconPackStyle,
    customIcon: CustomIconEntity?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val fm = LocalFmColors.current
    val totalSafe = entry.totalSizeBytes.coerceAtLeast(1L).toFloat()
    val directFraction = (entry.directFilesBytes / totalSafe).coerceIn(0f, 1f) * entry.ratioInCurrentDir
    val subFraction = (entry.subfolderBytes / totalSafe).coerceIn(0f, 1f) * entry.ratioInCurrentDir

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 3.dp)
        ) {
            if (directFraction > 0.002f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(directFraction.coerceIn(0f, 1f))
                        .background(fm.analyzerDirectBlue)
                )
            }
            if (subFraction > 0.002f) {
                val remSpace = (1f - directFraction).coerceAtLeast(0.001f)
                val relSub = (subFraction / remSpace).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(relSub)
                        .background(fm.analyzerSubGreen)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileThumbnailOrIcon(entry.item, iconPack, customIcon, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entry.item.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPinned) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.PushPin, null, tint = fm.pinTeal, modifier = Modifier.size(13.dp))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    if (entry.item.isDirectory) "${entry.recursiveFileCount} items (${formatSize(entry.totalSizeBytes)})"
                    else formatSize(entry.totalSizeBytes),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                String.format(Locale.US, "%.2f%%", entry.percentOfStorage),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridFileCell(
    item: FileItem,
    selected: Boolean,
    isPinned: Boolean,
    iconPack: IconPackStyle,
    customIcon: CustomIconEntity?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val fm = LocalFmColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            FileThumbnailOrIcon(item, iconPack, customIcon, size = 56.dp)
            if (isPinned) {
                Icon(
                    Icons.Filled.PushPin,
                    null,
                    tint = fm.pinTeal,
                    modifier = Modifier.align(Alignment.TopEnd).size(14.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(item.name, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            if (item.isDirectory) "${item.childCount} items" else formatSize(item.sizeBytes),
            fontSize = 10.sp,
            color = fm.subtitleText,
            maxLines = 1
        )
    }
}

@Composable
private fun MultiSelectBottomBar(
    selectedItems: List<FileItem>,
    pinnedPaths: Set<String>,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onMoveToVault: () -> Unit,
    onPinToggle: () -> Unit,
    onShare: () -> Unit,
    onCompress: () -> Unit,
    onChangeIcon: () -> Unit,
    onProperties: () -> Unit
) {
    val fm = LocalFmColors.current
    var moreMenu by remember { mutableStateOf(false) }

    Surface(
        color = fm.topBarBg,
        tonalElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(60.dp)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionBarBtn(Icons.Filled.ContentCopy, "Copy", onCopy)
            @Suppress("DEPRECATION")
            ActionBarBtn(Icons.Filled.DriveFileMove, "Move", onMove)
            ActionBarBtn(
                Icons.Filled.DriveFileRenameOutline,
                if (selectedItems.size >= 2) "Bulk Ren" else "Rename",
                onRename
            )
            ActionBarBtn(Icons.Filled.Lock, "Vault", onMoveToVault)
            ActionBarBtn(Icons.Filled.Delete, "Delete", onDelete)
            Box {
                ActionBarBtn(Icons.Filled.MoreHoriz, "More") { moreMenu = true }
                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                    val allPinned = selectedItems.isNotEmpty() && selectedItems.all { it.path in pinnedPaths }
                    DropdownMenuItem(
                        text = { Text(if (allPinned) "Unpin" else "Pin Forever") },
                        leadingIcon = { Icon(Icons.Filled.PushPin, null) },
                        onClick = { moreMenu = false; onPinToggle() }
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = { Icon(Icons.Filled.Share, null) },
                        onClick = { moreMenu = false; onShare() }
                    )
                    DropdownMenuItem(
                        text = { Text("Compress (ZIP)") },
                        leadingIcon = { Icon(Icons.Filled.FolderZip, null) },
                        onClick = { moreMenu = false; onCompress() }
                    )
                    if (selectedItems.size == 1) {
                        DropdownMenuItem(
                            text = { Text("Change Icon") },
                            leadingIcon = { Icon(Icons.Filled.Palette, null) },
                            onClick = { moreMenu = false; onChangeIcon() }
                        )
                        DropdownMenuItem(
                            text = { Text("Properties") },
                            leadingIcon = { Icon(Icons.Filled.Info, null) },
                            onClick = { moreMenu = false; onProperties() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionBarBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = Color.White, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun EmptyFolderPlaceholder() {
    val fm = LocalFmColors.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.FolderOpen, null, tint = fm.subtitleText, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(8.dp))
            Text("Folder is empty", color = fm.subtitleText, fontSize = 14.sp)
        }
    }
}

private fun shareFiles(context: android.content.Context, items: List<FileItem>) {
    val files = items.filter { !it.isDirectory && it.vaultId == null }.map { File(it.path) }
    if (files.isEmpty()) {
        Toast.makeText(context, "Select non-folder public files to share", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = items.first().mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(Intent.createChooser(intent, "Share files"))
    }
}
