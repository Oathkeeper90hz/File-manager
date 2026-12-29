package com.raju.filemanager

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.raju.filemanager.data.db.AppDatabase
import com.raju.filemanager.data.fs.FileSystemRepository
import com.raju.filemanager.data.fs.StorageAnalyzerUseCase
import com.raju.filemanager.data.prefs.PreferencesManager
import com.raju.filemanager.data.vault.VaultAuthManager
import com.raju.filemanager.data.vault.VaultCryptoEngine
import com.raju.filemanager.data.vault.VaultRepository
import com.raju.filemanager.service.media.VaultThumbFetcher
import com.raju.filemanager.service.transfer.HighSpeedTransferEngine
import java.io.File

class FileManagerApp : Application(), ImageLoaderFactory {

    lateinit var db: AppDatabase
        private set
    lateinit var prefs: PreferencesManager
        private set
    lateinit var fsRepo: FileSystemRepository
        private set
    lateinit var analyzerUseCase: StorageAnalyzerUseCase
        private set
    lateinit var vaultCrypto: VaultCryptoEngine
        private set
    lateinit var vaultAuth: VaultAuthManager
        private set
    lateinit var vaultRepo: VaultRepository
        private set
    lateinit var transferEngine: HighSpeedTransferEngine
        private set

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.getInstance(this)
        prefs = PreferencesManager(this)
        fsRepo = FileSystemRepository(this, db)
        analyzerUseCase = StorageAnalyzerUseCase()
        vaultCrypto = VaultCryptoEngine()
        vaultAuth = VaultAuthManager(this)
        vaultRepo = VaultRepository(this, db, vaultCrypto)
        transferEngine = HighSpeedTransferEngine(this, fsRepo)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_thumb_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(VideoFrameDecoder.Factory())
                add(VaultThumbFetcher.Factory(this@FileManagerApp, vaultCrypto))
            }
            .crossfade(false)
            .build()
    }
}
