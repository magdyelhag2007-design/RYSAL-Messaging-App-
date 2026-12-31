package com.example.data.local

import android.content.Context
import java.io.File

data class CachedDiskItem(
    val path: String,
    val name: String,
    val category: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

data class StorageReport(
    val voiceBytes: Long,
    val databaseBytes: Long,
    val otherCacheBytes: Long,
    val largeItems: List<CachedDiskItem>
) {
    val totalBytes: Long get() = voiceBytes + databaseBytes + otherCacheBytes
}

/**
 * Real on-device storage scanner and selective cleanup utility.
 */
object StorageManager {
    fun scan(context: Context): StorageReport {
        val voiceDir = File(context.cacheDir, "voice_notes")
        var voiceBytes = 0L
        val items = mutableListOf<CachedDiskItem>()

        if (voiceDir.exists()) {
            voiceDir.walkTopDown().filter { it.isFile }.forEach { f ->
                val len = f.length()
                voiceBytes += len
                items.add(
                    CachedDiskItem(
                        path = f.absolutePath,
                        name = f.name,
                        category = "صوتية",
                        sizeBytes = len,
                        lastModifiedMs = f.lastModified()
                    )
                )
            }
        }

        val dbFile = context.getDatabasePath("rysal_local_cache.db")
        val walFile = File(dbFile.path + "-wal")
        val shmFile = File(dbFile.path + "-shm")
        val dbBytes = listOf(dbFile, walFile, shmFile).filter { it.exists() }.sumOf { it.length() }

        var otherCache = 0L
        context.cacheDir.walkTopDown().filter { it.isFile && !it.absolutePath.startsWith(voiceDir.absolutePath) }.forEach { f ->
            val len = f.length()
            otherCache += len
            if (len > 4096) {
                items.add(
                    CachedDiskItem(
                        path = f.absolutePath,
                        name = f.name,
                        category = "ذاكرة مؤقتة",
                        sizeBytes = len,
                        lastModifiedMs = f.lastModified()
                    )
                )
            }
        }

        return StorageReport(
            voiceBytes = voiceBytes,
            databaseBytes = dbBytes,
            otherCacheBytes = otherCache,
            largeItems = items.sortedByDescending { it.sizeBytes }.take(50)
        )
    }

    fun deleteItems(context: Context, paths: Collection<String>): Long {
        val safeRoot = context.cacheDir.canonicalPath + File.separator
        var freed = 0L
        paths.forEach { rawPath ->
            try {
                val f = File(rawPath)
                if (f.exists() && f.canonicalPath.startsWith(safeRoot)) {
                    val sz = f.length()
                    if (f.delete()) freed += sz
                }
            } catch (_: Exception) {
            }
        }
        return freed
    }

    fun clearVoiceCache(context: Context): Long {
        val voiceDir = File(context.cacheDir, "voice_notes")
        if (!voiceDir.exists()) return 0L
        var freed = 0L
        voiceDir.walkBottomUp().filter { it.isFile }.forEach { f ->
            val sz = f.length()
            if (f.delete()) freed += sz
        }
        return freed
    }
}
