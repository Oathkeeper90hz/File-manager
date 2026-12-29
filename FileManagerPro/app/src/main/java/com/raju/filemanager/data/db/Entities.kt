package com.raju.filemanager.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pinned_items")
data class PinnedItemEntity(
    @PrimaryKey val path: String,
    val displayName: String,
    val isDirectory: Boolean,
    val sortOrder: Int = 0,
    val pinnedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_icons")
data class CustomIconEntity(
    @PrimaryKey val path: String,
    val glyphKey: String,
    val tintArgb: Long
)

@Entity(tableName = "vault_items")
data class VaultItemEntity(
    @PrimaryKey val id: String,
    val blobFileName: String,
    val originalName: String,
    val extension: String,
    val mimeType: String,
    val virtualParentPath: String,
    val isDirectory: Boolean,
    val originalPublicPath: String,
    val sizeBytes: Long,
    val isEncrypted: Boolean,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "history_items")
data class HistoryItemEntity(
    @PrimaryKey val path: String,
    val displayName: String,
    val isDirectory: Boolean,
    val mimeType: String,
    val accessedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "folder_sort_prefs")
data class FolderSortEntity(
    @PrimaryKey val folderPath: String,
    val sortBy: String,
    val ascending: Boolean,
    val foldersFirst: Boolean,
    val viewMode: String
)
