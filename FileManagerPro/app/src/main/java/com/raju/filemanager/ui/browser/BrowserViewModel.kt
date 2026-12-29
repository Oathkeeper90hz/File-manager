package com.raju.filemanager.ui.browser

import android.app.Application
import android.os.StatFs
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.raju.filemanager.FileManagerApp
import com.raju.filemanager.data.db.CustomIconEntity
import com.raju.filemanager.data.db.FolderSortEntity
import com.raju.filemanager.data.db.HistoryItemEntity
import com.raju.filemanager.data.db.PinnedItemEntity
import com.raju.filemanager.data.fs.AnalyzerEntry
import com.raju.filemanager.data.fs.BatchRenameSpec
import com.raju.filemanager.data.fs.BatchRenameUndoRecord
import com.raju.filemanager.data.fs.FileItem
import com.raju.filemanager.data.fs.RenamePreviewItem
import com.raju.filemanager.data.fs.SearchFilter
import com.raju.filemanager.data.fs.SortConfig
import com.raju.filemanager.data.prefs.SortField
import com.raju.filemanager.data.prefs.ViewLayoutMode
import com.raju.filemanager.service.transfer.TransferForegroundService
import com.raju.filemanager.service.transfer.TransferOpType
import com.raju.filemanager.service.transfer.TransferRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class ClipboardTransfer(
    val paths: List<String>,
    val isCut: Boolean
)

data class BrowserUiState(
    val currentPath: String = "",
    val categoryKey: String? = null,
    val categoryTitle: String? = null,
    val volumeUsedPercent: Int = 0,
    val items: List<FileItem> = emptyList(),
    val analyzerMode: Boolean = false,
    val analyzerCalculating: Boolean = false,
    val analyzerEntries: List<AnalyzerEntry> = emptyList(),
    val loading: Boolean = false,
    val sortConfig: SortConfig = SortConfig(),
    val searchActive: Boolean = false,
    val searchFilter: SearchFilter = SearchFilter(),
    val selectedPaths: Set<String> = emptySet(),
    val clipboard: ClipboardTransfer? = null,
    val lastRenameUndo: BatchRenameUndoRecord? = null,
    val message: String? = null
)

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FileManagerApp
    private val fsRepo = app.fsRepo
    private val db = app.db
    private val prefs = app.prefs
    private val analyzerUseCase = app.analyzerUseCase

    private val _state = MutableStateFlow(BrowserUiState())
    val state: StateFlow<BrowserUiState> = _state

    private var analyzerJob: Job? = null
    private var loadJob: Job? = null

    fun openDirectory(path: String, keepAnalyzerMode: Boolean = _state.value.analyzerMode) {
        val dir = File(path)
        if (!dir.exists()) return
        analyzerJob?.cancel()
        loadJob?.cancel()

        loadJob = viewModelScope.launch {
            val userPrefs = prefs.prefsFlow.first()
            val folderOverride = db.folderSortDao().getForFolder(path)
            val sortCfg = if (folderOverride != null) {
                SortConfig(
                    field = runCatching { SortField.valueOf(folderOverride.sortBy) }.getOrDefault(userPrefs.sortField),
                    ascending = folderOverride.ascending,
                    foldersFirst = folderOverride.foldersFirst,
                    viewMode = runCatching { ViewLayoutMode.valueOf(folderOverride.viewMode) }.getOrDefault(userPrefs.viewMode)
                )
            } else {
                SortConfig(userPrefs.sortField, userPrefs.sortAscending, userPrefs.foldersFirst, userPrefs.viewMode)
            }

            val pct = computeVolumePercent(path)
            _state.update {
                it.copy(
                    currentPath = path,
                    categoryKey = null,
                    categoryTitle = null,
                    volumeUsedPercent = pct,
                    sortConfig = sortCfg,
                    selectedPaths = emptySet(),
                    searchActive = false,
                    searchFilter = SearchFilter(),
                    analyzerMode = keepAnalyzerMode,
                    loading = !keepAnalyzerMode
                )
            }

            db.historyDao().upsert(
                HistoryItemEntity(
                    path = path,
                    displayName = dir.name.ifBlank { "Storage" },
                    isDirectory = true,
                    mimeType = "inode/directory"
                )
            )

            if (keepAnalyzerMode) {
                startAnalyzer(path, userPrefs.showHiddenFiles)
            } else {
                val list = fsRepo.listDirectory(path, userPrefs.showHiddenFiles, sortCfg)
                _state.update { it.copy(items = list, loading = false) }
            }
        }
    }

    fun openCategory(categoryKey: String, title: String) {
        analyzerJob?.cancel()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val userPrefs = prefs.prefsFlow.first()
            val sortCfg = SortConfig(userPrefs.sortField, userPrefs.sortAscending, userPrefs.foldersFirst, userPrefs.viewMode)
            _state.update {
                it.copy(
                    currentPath = "",
                    categoryKey = categoryKey,
                    categoryTitle = title,
                    analyzerMode = false,
                    selectedPaths = emptySet(),
                    searchActive = false,
                    searchFilter = SearchFilter(),
                    sortConfig = sortCfg,
                    loading = true
                )
            }
            val list = fsRepo.sortItems(fsRepo.loadCategoryFiles(categoryKey), sortCfg)
            _state.update { it.copy(items = list, loading = false) }
        }
    }

    fun refresh() {
        val st = _state.value
        if (st.categoryKey != null) {
            openCategory(st.categoryKey, st.categoryTitle ?: "")
        } else if (st.currentPath.isNotBlank()) {
            if (st.searchActive) runSearch(st.searchFilter)
            else openDirectory(st.currentPath, st.analyzerMode)
        }
    }

    fun toggleAnalyzerMode() {
        val st = _state.value
        if (st.currentPath.isBlank()) return
        val next = !st.analyzerMode
        _state.update { it.copy(analyzerMode = next, selectedPaths = emptySet()) }
        if (next) {
            viewModelScope.launch {
                val showHidden = prefs.prefsFlow.first().showHiddenFiles
                startAnalyzer(st.currentPath, showHidden)
            }
        } else {
            analyzerJob?.cancel()
            openDirectory(st.currentPath, keepAnalyzerMode = false)
        }
    }

    private fun startAnalyzer(dirPath: String, showHidden: Boolean) {
        analyzerJob?.cancel()
        _state.update { it.copy(analyzerCalculating = true, analyzerEntries = emptyList()) }
        analyzerJob = viewModelScope.launch {
            analyzerUseCase.analyzeDirectory(dirPath, showHidden).collect { snapshot ->
                _state.update { it.copy(analyzerEntries = snapshot) }
            }
            _state.update { it.copy(analyzerCalculating = false) }
        }
    }

    fun navigateUp(): Boolean {
        val st = _state.value
        if (st.categoryKey != null) return false
        val volumes = fsRepo.getStorageVolumes().map { it.rootPath }.toSet()
        if (st.currentPath in volumes) return false
        val parent = File(st.currentPath).parentFile?.absolutePath ?: return false
        openDirectory(parent, keepAnalyzerMode = st.analyzerMode)
        return true
    }

    fun toggleSearchBar(active: Boolean) {
        _state.update { it.copy(searchActive = active, searchFilter = if (active) it.searchFilter else SearchFilter()) }
        if (!active) refresh()
    }

    fun runSearch(filter: SearchFilter) {
        val st = _state.value
        _state.update { it.copy(searchFilter = filter, loading = true) }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val showHidden = prefs.prefsFlow.first().showHiddenFiles
            val results = if (st.categoryKey != null) {
                val all = fsRepo.loadCategoryFiles(st.categoryKey)
                val q = filter.query.trim().lowercase()
                fsRepo.sortItems(
                    all.filter { q.isEmpty() || it.name.lowercase().contains(q) },
                    st.sortConfig
                )
            } else {
                fsRepo.searchFiles(st.currentPath, filter, showHidden, st.sortConfig)
            }
            _state.update { it.copy(items = results, loading = false) }
        }
    }

    fun applySortAndView(config: SortConfig, thisFolderOnly: Boolean, showHidden: Boolean) {
        viewModelScope.launch {
            prefs.setShowHiddenFiles(showHidden)
            if (thisFolderOnly && _state.value.currentPath.isNotBlank()) {
                db.folderSortDao().upsert(
                    FolderSortEntity(
                        folderPath = _state.value.currentPath,
                        sortBy = config.field.name,
                        ascending = config.ascending,
                        foldersFirst = config.foldersFirst,
                        viewMode = config.viewMode.name
                    )
                )
            } else {
                prefs.setGlobalSort(config.field, config.ascending, config.foldersFirst, config.viewMode)
                if (_state.value.currentPath.isNotBlank()) {
                    db.folderSortDao().deleteForFolder(_state.value.currentPath)
                }
            }
            _state.update { it.copy(sortConfig = config) }
            refresh()
        }
    }

    fun toggleSelection(path: String) {
        _state.update { s ->
            val next = if (path in s.selectedPaths) s.selectedPaths - path else s.selectedPaths + path
            s.copy(selectedPaths = next)
        }
    }

    fun selectAll() {
        val allPaths = if (_state.value.analyzerMode) {
            _state.value.analyzerEntries.map { it.item.path }
        } else {
            _state.value.items.map { it.path }
        }
        _state.update { it.copy(selectedPaths = allPaths.toSet()) }
    }

    fun invertSelection() {
        val allPaths = if (_state.value.analyzerMode) {
            _state.value.analyzerEntries.map { it.item.path }.toSet()
        } else {
            _state.value.items.map { it.path }.toSet()
        }
        _state.update { it.copy(selectedPaths = allPaths - it.selectedPaths) }
    }

    fun clearSelection() {
        _state.update { it.copy(selectedPaths = emptySet()) }
    }

    fun copySelectedToClipboard(isCut: Boolean) {
        val paths = _state.value.selectedPaths.toList()
        if (paths.isEmpty()) return
        _state.update {
            it.copy(
                clipboard = ClipboardTransfer(paths, isCut),
                selectedPaths = emptySet(),
                message = "${paths.size} item(s) ready to ${if (isCut) "Move" else "Copy"}. Navigate & tap Paste."
            )
        }
    }

    fun pasteIntoCurrentDir() {
        val clip = _state.value.clipboard ?: return
        val dest = _state.value.currentPath
        if (dest.isBlank()) return
        viewModelScope.launch {
            val sdUri = prefs.prefsFlow.first().sdCardTreeUri
            TransferForegroundService.enqueue(
                app,
                TransferRequest(
                    opType = if (clip.isCut) TransferOpType.MOVE else TransferOpType.COPY,
                    sourcePaths = clip.paths,
                    destDirPath = dest,
                    sdTreeUri = sdUri
                )
            )
            _state.update { it.copy(clipboard = null) }
        }
    }

    fun deleteSelected() {
        val paths = _state.value.selectedPaths.toList()
        if (paths.isEmpty()) return
        viewModelScope.launch {
            val sdUri = prefs.prefsFlow.first().sdCardTreeUri
            TransferForegroundService.enqueue(
                app,
                TransferRequest(
                    opType = TransferOpType.DELETE,
                    sourcePaths = paths,
                    destDirPath = "",
                    sdTreeUri = sdUri
                )
            )
            _state.update { it.copy(selectedPaths = emptySet()) }
        }
    }

    fun extractZipFile(zipPath: String) {
        val dest = File(File(zipPath).parentFile, File(zipPath).nameWithoutExtension).absolutePath
        viewModelScope.launch {
            val sdUri = prefs.prefsFlow.first().sdCardTreeUri
            TransferForegroundService.enqueue(
                app,
                TransferRequest(
                    opType = TransferOpType.EXTRACT,
                    sourcePaths = listOf(zipPath),
                    destDirPath = dest,
                    sdTreeUri = sdUri
                )
            )
        }
    }

    fun compressSelected(zipFileName: String) {
        val paths = _state.value.selectedPaths.toList()
        val destDir = _state.value.currentPath
        if (paths.isEmpty() || destDir.isBlank()) return
        val finalName = if (zipFileName.endsWith(".zip", true)) zipFileName else "$zipFileName.zip"
        viewModelScope.launch {
            val res = fsRepo.compressToZip(paths, File(destDir, finalName).absolutePath)
            _state.update {
                it.copy(
                    selectedPaths = emptySet(),
                    message = res.fold(
                        onSuccess = { f -> "Created ${f.name}" },
                        onFailure = { e -> "ZIP failed: ${e.message}" }
                    )
                )
            }
            refresh()
        }
    }

    fun createNewFolder(name: String) {
        val parent = _state.value.currentPath
        if (parent.isBlank()) return
        viewModelScope.launch {
            val sdUri = prefs.prefsFlow.first().sdCardTreeUri
            val res = fsRepo.createFolder(parent, name, sdUri)
            _state.update { s -> s.copy(message = res.exceptionOrNull()?.message ?: "Folder created") }
            refresh()
        }
    }

    fun createNewFile(name: String) {
        val parent = _state.value.currentPath
        if (parent.isBlank()) return
        viewModelScope.launch {
            val sdUri = prefs.prefsFlow.first().sdCardTreeUri
            val res = fsRepo.createEmptyFile(parent, name, "", sdUri)
            _state.update { s -> s.copy(message = res.exceptionOrNull()?.message ?: "File created") }
            refresh()
        }
    }

    fun renameSingle(oldPath: String, newName: String) {
        viewModelScope.launch {
            val sdUri = prefs.prefsFlow.first().sdCardTreeUri
            val res = fsRepo.renameSingle(oldPath, newName, sdUri)
            _state.update {
                it.copy(
                    selectedPaths = emptySet(),
                    message = res.exceptionOrNull()?.message ?: "Renamed to $newName"
                )
            }
            refresh()
        }
    }

    fun previewBatchRename(items: List<FileItem>, spec: BatchRenameSpec): List<RenamePreviewItem> =
        fsRepo.previewBatchRename(items, spec)

    fun applyBatchRename(previews: List<RenamePreviewItem>) {
        viewModelScope.launch {
            val sdUri = prefs.prefsFlow.first().sdCardTreeUri
            val res = fsRepo.applyBatchRename(previews, sdUri)
            res.onSuccess { undo ->
                _state.update {
                    it.copy(
                        selectedPaths = emptySet(),
                        lastRenameUndo = undo,
                        message = "Renamed ${undo.pairs.size} item(s). Tap Undo to revert."
                    )
                }
                refresh()
            }.onFailure { err ->
                _state.update { it.copy(message = "Batch rename failed: ${err.message}") }
            }
        }
    }

    fun undoLastBatchRename() {
        val undo = _state.value.lastRenameUndo ?: return
        viewModelScope.launch {
            val res = fsRepo.undoBatchRename(undo)
            _state.update {
                it.copy(
                    lastRenameUndo = null,
                    message = "Reverted ${res.getOrDefault(0)} item(s)"
                )
            }
            refresh()
        }
    }

    fun togglePin(item: FileItem, onFeedback: (String) -> Unit = {}) {
        viewModelScope.launch {
            val existing = db.pinnedDao().getByPath(item.path)
            if (existing != null) {
                db.pinnedDao().deleteByPath(item.path)
                onFeedback("Unpinned ${item.name}")
            } else {
                val order = db.pinnedDao().nextSortOrder()
                db.pinnedDao().upsert(
                    PinnedItemEntity(
                        path = item.path,
                        displayName = item.name,
                        isDirectory = item.isDirectory,
                        sortOrder = order
                    )
                )
                onFeedback("Pinned ${item.name} forever")
            }
        }
    }

    fun moveSelectedToVault(onDone: (Int) -> Unit) {
        val paths = _state.value.selectedPaths.toList()
        if (paths.isEmpty()) return
        viewModelScope.launch {
            val encrypt = prefs.prefsFlow.first().vaultEncryptFiles
            val res = app.vaultRepo.movePublicItemsToVault(paths, "/", encrypt)
            val moved = res.getOrDefault(0)
            _state.update {
                it.copy(
                    selectedPaths = emptySet(),
                    message = "Moved $moved file(s) to Private Vault (purged from Gallery/MediaStore)"
                )
            }
            refresh()
            onDone(moved)
        }
    }

    fun saveCustomIcon(path: String, glyphKey: String, tintArgb: Long) {
        viewModelScope.launch {
            db.customIconDao().upsert(CustomIconEntity(path, glyphKey, tintArgb))
            _state.update { it.copy(selectedPaths = emptySet(), message = "Custom icon saved") }
        }
    }

    fun resetCustomIcon(path: String) {
        viewModelScope.launch {
            db.customIconDao().deleteByPath(path)
            _state.update { it.copy(selectedPaths = emptySet(), message = "Reset to default icon") }
        }
    }

    fun recordFileAccess(item: FileItem) {
        viewModelScope.launch {
            db.historyDao().upsert(
                HistoryItemEntity(
                    path = item.path,
                    displayName = item.name,
                    isDirectory = item.isDirectory,
                    mimeType = item.mimeType
                )
            )
        }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    private fun computeVolumePercent(path: String): Int {
        return runCatching {
            val sf = StatFs(path)
            val total = sf.totalBytes.coerceAtLeast(1L)
            val used = (total - sf.availableBytes).coerceAtLeast(0L)
            ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        }.getOrDefault(0)
    }
}
