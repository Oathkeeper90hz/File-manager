package com.raju.filemanager.data.vault

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.provider.MediaStore
import com.raju.filemanager.data.db.AppDatabase
import com.raju.filemanager.data.db.VaultItemEntity
import com.raju.filemanager.data.fs.FileItem
import com.raju.filemanager.data.fs.guessMimeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

class VaultRepository(
    private val context: Context,
    private val db: AppDatabase,
    val crypto: VaultCryptoEngine
) {
    private val vaultRootDir: File by lazy {
        File(context.filesDir, "private_vault").apply {
            mkdirs()
            ensureNoMedia(this)
        }
    }

    val blobsDir: File by lazy {
        File(vaultRootDir, "blobs").apply {
            mkdirs()
            ensureNoMedia(this)
        }
    }

    private fun ensureNoMedia(dir: File) {
        val nm = File(dir, ".nomedia")
        if (!nm.exists()) runCatching { nm.createNewFile() }
    }

    fun getBlobFile(blobFileName: String): File = File(blobsDir, blobFileName)

    fun observeFolder(virtualParentPath: String): Flow<List<FileItem>> =
        db.vaultDao().observeByParent(virtualParentPath).map { list ->
            list.map { it.toFileItem() }
        }

    suspend fun searchVault(query: String): List<FileItem> = withContext(Dispatchers.IO) {
        db.vaultDao().searchByName("%${query.trim()}%").map { it.toFileItem() }
    }

    suspend fun createVaultFolder(parentVirtualPath: String, folderName: String): Result<VaultItemEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = folderName.trim().replace("/", "")
                require(clean.isNotEmpty()) { "Folder name cannot be empty" }
                val entity = VaultItemEntity(
                    id = UUID.randomUUID().toString(),
                    blobFileName = "",
                    originalName = clean,
                    extension = "",
                    mimeType = "inode/directory",
                    virtualParentPath = parentVirtualPath,
                    isDirectory = true,
                    originalPublicPath = "",
                    sizeBytes = 0L,
                    isEncrypted = false
                )
                db.vaultDao().upsert(entity)
                entity
            }
        }

    suspend fun createVaultTextFile(
        parentVirtualPath: String,
        fileName: String,
        content: String,
        encrypt: Boolean
    ): Result<VaultItemEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = fileName.trim().replace("/", "")
            require(clean.isNotEmpty()) { "File name cannot be empty" }
            val id = UUID.randomUUID().toString()
            val blobName = "${UUID.randomUUID().toString().replace("-", "")}.bin"
            val blobFile = getBlobFile(blobName)
            val bytes = content.toByteArray(Charsets.UTF_8)
            if (encrypt) {
                crypto.encryptBytes(bytes, blobFile)
            } else {
                blobFile.writeBytes(bytes)
            }
            val entity = VaultItemEntity(
                id = id,
                blobFileName = blobName,
                originalName = clean,
                extension = clean.substringAfterLast('.', ""),
                mimeType = guessMimeType(clean),
                virtualParentPath = parentVirtualPath,
                isDirectory = false,
                originalPublicPath = "",
                sizeBytes = bytes.size.toLong(),
                isEncrypted = encrypt
            )
            db.vaultDao().upsert(entity)
            entity
        }
    }

    suspend fun readVaultText(vaultId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = db.vaultDao().getById(vaultId) ?: throw IllegalStateException("Vault file not found")
            val bytes = crypto.decryptAllToMemory(getBlobFile(entity.blobFileName), entity.isEncrypted, maxBytes = 8 * 1024 * 1024)
            String(bytes, Charsets.UTF_8)
        }
    }

    suspend fun writeVaultText(vaultId: String, newText: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = db.vaultDao().getById(vaultId) ?: throw IllegalStateException("Vault file not found")
            val blob = getBlobFile(entity.blobFileName)
            val bytes = newText.toByteArray(Charsets.UTF_8)
            if (entity.isEncrypted) {
                crypto.encryptBytes(bytes, blob)
            } else {
                blob.writeBytes(bytes)
            }
            db.vaultDao().updateSize(vaultId, bytes.size.toLong())
        }
    }

    suspend fun movePublicItemsToVault(
        sourcePaths: List<String>,
        targetVirtualParent: String,
        encrypt: Boolean,
        onProgress: (done: Int, total: Int, name: String) -> Unit = { _, _, _ -> }
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            val total = sourcePaths.size
            for ((idx, srcPath) in sourcePaths.withIndex()) {
                val srcFile = File(srcPath)
                if (!srcFile.exists()) continue
                onProgress(idx, total, srcFile.name)
                if (srcFile.isDirectory) {
                    count += movePublicFolderRecursive(srcFile, targetVirtualParent, encrypt)
                } else {
                    if (moveSinglePublicFile(srcFile, targetVirtualParent, encrypt)) count++
                }
            }
            onProgress(total, total, "Done")
            count
        }
    }

    private suspend fun movePublicFolderRecursive(
        folder: File,
        parentVirtualPath: String,
        encrypt: Boolean
    ): Int {
        createVaultFolder(parentVirtualPath, folder.name)
        val childVirtualPath = joinVirtualPath(parentVirtualPath, folder.name)
        var moved = 0
        folder.listFiles().orEmpty().forEach { child ->
            moved += if (child.isDirectory) {
                movePublicFolderRecursive(child, childVirtualPath, encrypt)
            } else {
                if (moveSinglePublicFile(child, childVirtualPath, encrypt)) 1 else 0
            }
        }
        if (folder.listFiles().isNullOrEmpty()) {
            folder.delete()
            purgeFromMediaStore(folder.absolutePath)
        }
        return moved
    }

    private suspend fun moveSinglePublicFile(
        srcFile: File,
        virtualParent: String,
        encrypt: Boolean
    ): Boolean {
        val id = UUID.randomUUID().toString()
        val blobName = "${UUID.randomUUID().toString().replace("-", "")}.bin"
        val blobFile = getBlobFile(blobName)
        val originalSize = srcFile.length()

        if (encrypt) {
            crypto.encryptFile(srcFile, blobFile)
        } else {
            if (!srcFile.renameTo(blobFile)) {
                FileInputStream(srcFile).use { input ->
                    FileOutputStream(blobFile).use { output ->
                        input.channel.transferTo(0, input.channel.size(), output.channel)
                    }
                }
            }
        }

        val entity = VaultItemEntity(
            id = id,
            blobFileName = blobName,
            originalName = srcFile.name,
            extension = srcFile.extension,
            mimeType = guessMimeType(srcFile.name),
            virtualParentPath = virtualParent,
            isDirectory = false,
            originalPublicPath = srcFile.absolutePath,
            sizeBytes = originalSize,
            isEncrypted = encrypt
        )
        db.vaultDao().upsert(entity)

        if (srcFile.exists()) {
            srcFile.delete()
        }
        purgeFromMediaStore(srcFile.absolutePath)
        return true
    }

    suspend fun unhideItems(
        vaultIds: List<String>,
        customDestDirPath: String? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var restored = 0
            val toScan = mutableListOf<String>()
            for (id in vaultIds) {
                val entity = db.vaultDao().getById(id) ?: continue
                if (entity.isDirectory) {
                    val dirVirtual = joinVirtualPath(entity.virtualParentPath, entity.originalName)
                    val destFolder = File(
                        customDestDirPath ?: Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS
                        ).absolutePath,
                        entity.originalName
                    ).apply { mkdirs() }
                    val children = db.vaultDao().listByParent(dirVirtual)
                    for (c in children) {
                        val sub = unhideItems(listOf(c.id), destFolder.absolutePath).getOrDefault(0)
                        restored += sub
                    }
                    db.vaultDao().deleteById(entity.id)
                } else {
                    val destFile = resolveRestoreTarget(entity, customDestDirPath)
                    destFile.parentFile?.mkdirs()
                    val blobFile = getBlobFile(entity.blobFileName)
                    if (blobFile.exists()) {
                        if (entity.isEncrypted) {
                            crypto.decryptFile(blobFile, destFile)
                        } else {
                            FileInputStream(blobFile).use { input ->
                                FileOutputStream(destFile).use { output ->
                                    input.channel.transferTo(0, input.channel.size(), output.channel)
                                }
                            }
                        }
                        blobFile.delete()
                    }
                    db.vaultDao().deleteById(entity.id)
                    toScan.add(destFile.absolutePath)
                    restored++
                }
            }
            if (toScan.isNotEmpty()) {
                MediaScannerConnection.scanFile(context, toScan.toTypedArray(), null, null)
            }
            restored
        }
    }

    private fun resolveRestoreTarget(entity: VaultItemEntity, customDestDirPath: String?): File {
        val baseTarget = when {
            !customDestDirPath.isNullOrBlank() -> File(customDestDirPath, entity.originalName)
            entity.originalPublicPath.isNotBlank() -> File(entity.originalPublicPath)
            else -> File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                entity.originalName
            )
        }
        if (!baseTarget.exists()) return baseTarget
        val parent = baseTarget.parentFile ?: return baseTarget
        val stem = baseTarget.nameWithoutExtension
        val ext = baseTarget.extension
        var i = 1
        while (true) {
            val candidate = File(parent, if (ext.isNotEmpty()) "${stem}_restored_$i.$ext" else "${stem}_restored_$i")
            if (!candidate.exists()) return candidate
            i++
        }
    }

    suspend fun deleteVaultItems(vaultIds: List<String>) = withContext(Dispatchers.IO) {
        for (id in vaultIds) {
            val entity = db.vaultDao().getById(id) ?: continue
            if (entity.isDirectory) {
                val prefix = joinVirtualPath(entity.virtualParentPath, entity.originalName)
                val sub = db.vaultDao().listSubtree(prefix, "$prefix/%")
                for (child in sub) {
                    if (!child.isDirectory && child.blobFileName.isNotBlank()) {
                        getBlobFile(child.blobFileName).delete()
                    }
                    db.vaultDao().deleteById(child.id)
                }
            } else if (entity.blobFileName.isNotBlank()) {
                getBlobFile(entity.blobFileName).delete()
            }
            db.vaultDao().deleteById(entity.id)
        }
    }

    suspend fun renameVaultItem(id: String, newName: String) = withContext(Dispatchers.IO) {
        val clean = newName.trim().replace("/", "")
        if (clean.isEmpty()) return@withContext
        val ext = clean.substringAfterLast('.', "")
        db.vaultDao().rename(id, clean, ext)
    }

    suspend fun moveVaultItems(ids: List<String>, newParentVirtualPath: String) = withContext(Dispatchers.IO) {
        for (id in ids) {
            db.vaultDao().moveParent(id, newParentVirtualPath)
        }
    }

    suspend fun copyVaultItems(ids: List<String>, targetVirtualParent: String) = withContext(Dispatchers.IO) {
        for (id in ids) {
            val orig = db.vaultDao().getById(id) ?: continue
            if (orig.isDirectory) continue
            val newId = UUID.randomUUID().toString()
            val newBlobName = "${UUID.randomUUID().toString().replace("-", "")}.bin"
            val srcBlob = getBlobFile(orig.blobFileName)
            val dstBlob = getBlobFile(newBlobName)
            if (srcBlob.exists()) {
                srcBlob.copyTo(dstBlob, overwrite = true)
            }
            db.vaultDao().upsert(
                orig.copy(
                    id = newId,
                    blobFileName = newBlobName,
                    virtualParentPath = targetVirtualParent,
                    addedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    private fun purgeFromMediaStore(publicPath: String) {
        runCatching {
            val resolver = context.contentResolver
            val uris = listOf(
                MediaStore.Files.getContentUri("external"),
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            )
            for (u in uris) {
                runCatching {
                    resolver.delete(u, "${MediaStore.MediaColumns.DATA} = ?", arrayOf(publicPath))
                }
            }
            MediaScannerConnection.scanFile(context, arrayOf(publicPath), null, null)
        }
    }

    fun joinVirtualPath(parent: String, childName: String): String {
        val cleanParent = parent.trimEnd('/')
        return if (cleanParent.isEmpty()) "/$childName" else "$cleanParent/$childName"
    }

    private fun VaultItemEntity.toFileItem(): FileItem = FileItem(
        name = originalName,
        path = if (isDirectory) joinVirtualPath(virtualParentPath, originalName) else "vault://$id",
        isDirectory = isDirectory,
        sizeBytes = sizeBytes,
        lastModifiedMs = addedAtMs,
        extension = extension,
        mimeType = mimeType,
        isHidden = false,
        vaultId = id,
        vaultBlobPath = if (blobFileName.isNotBlank()) getBlobFile(blobFileName).absolutePath else null,
        isVaultEncrypted = isEncrypted
    )
}
