package com.stickered.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Single source of truth for pack metadata on disk.
 *
 * Layout:
 * filesDir/packs.json
 * filesDir/stickers/<packId>/{tray.webp,s_001.webp,...}
 * filesDir/staging/            (encode workspace)
 * filesDir/inbox/              (content shared into the app)
 */
class PackStore private constructor(context: Context) {

    private val appContext: Context = context.applicationContext

    val rootDir: File = appContext.filesDir
    val packsFile: File = File(rootDir, "packs.json")
    private val backupFile: File = File(rootDir, "packs.json.bak")
    val stickersDir: File = File(rootDir, "stickers")
    val stagingDir: File = File(rootDir, "staging")
    val inboxDir: File = File(rootDir, "inbox")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        prettyPrint = false
    }

    private val _packs = MutableStateFlow<List<StickerPack>>(emptyList())
    val packs: StateFlow<List<StickerPack>> = _packs.asStateFlow()

    private var loadedStamp: Long = -1L

    init {
        stickersDir.mkdirs()
        stagingDir.mkdirs()
        inboxDir.mkdirs()
        synchronized(this) {
            _packs.value = readDocument().packs
            loadedStamp = stamp()
        }
    }

    fun currentPacks(): List<StickerPack> {
        ensureFresh()
        return _packs.value
    }

    fun pack(identifier: String): StickerPack? = currentPacks().firstOrNull { it.identifier == identifier }

    fun packDir(identifier: String): File = File(stickersDir, identifier)

    fun stickerFile(pack: StickerPack, sticker: Sticker): File = File(packDir(pack.identifier), sticker.fileName)

    fun trayFile(pack: StickerPack): File = File(packDir(pack.identifier), pack.trayFileName ?: TRAY_FILE_NAME)

    fun newPackFolder(identifier: String): File = File(stickersDir, identifier).also { it.mkdirs() }

    fun stagingFile(extension: String = "webp"): File {
        stagingDir.mkdirs()
        return File(stagingDir, "stage_${System.nanoTime()}.$extension")
    }

    @Synchronized
    fun save(packs: List<StickerPack>) {
        val document = PackDocument(schema = 1, packs = packs)
        val payload = json.encodeToString(PackDocument.serializer(), document)

        val temp = File(rootDir, "packs.json.tmp")
        temp.writeText(payload)

        if (packsFile.exists()) {
            runCatching { packsFile.copyTo(backupFile, overwrite = true) }
        }
        val moved = runCatching {
            java.nio.file.Files.move(
                temp.toPath(),
                packsFile.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE,
            )
        }.isSuccess
        if (!moved && !temp.renameTo(packsFile)) {
            packsFile.delete()
            if (!temp.renameTo(packsFile)) {
                // Last resort: direct write so the provider never sees a missing manifest.
                packsFile.writeText(payload)
                temp.delete()
            }
        }
        loadedStamp = stamp()
        _packs.value = packs
    }

    /** Re-reads the manifest if another component (or a crash) touched it. */
    @Synchronized
    fun ensureFresh() {
        if (stamp() == loadedStamp) return
        _packs.value = readDocument().packs
        loadedStamp = stamp()
    }

    @Synchronized
    fun reload() {
        _packs.value = readDocument().packs
        loadedStamp = stamp()
    }

    fun deletePackFiles(identifier: String) {
        packDir(identifier).deleteRecursively()
    }

    fun cleanupStaging(keepNewest: Boolean = false) {
        if (!keepNewest) {
            stagingDir.listFiles()?.forEach { it.delete() }
        } else {
            stagingDir.listFiles()
                ?.sortedBy { it.lastModified() }
                ?.dropLast(2)
                ?.forEach { it.delete() }
        }
    }

    /** Moves a fully-written staging file into the pack folder. */
    fun commit(staging: File, destination: File): Boolean {
        destination.parentFile?.mkdirs()
        val atomic = runCatching {
            java.nio.file.Files.move(
                staging.toPath(),
                destination.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE,
            )
        }.isSuccess
        if (atomic) return true
        if (destination.exists()) destination.delete()
        if (staging.renameTo(destination)) return true
        return runCatching {
            staging.copyTo(destination, overwrite = true)
            staging.delete()
            destination.exists()
        }.getOrDefault(false)
    }

    private fun stamp(): Long {
        val a = if (packsFile.exists()) packsFile.lastModified() else 0L
        val b = if (packsFile.exists()) packsFile.length() else 0L
        return a * 31 + b
    }

    private fun readDocument(): PackDocument {
        if (!packsFile.exists()) return PackDocument()
        val text = runCatching { packsFile.readText() }.getOrNull().orEmpty()
        if (text.isBlank()) return PackDocument()
        return runCatching { json.decodeFromString(PackDocument.serializer(), text) }
            .recoverCatching {
                val backupText = runCatching { backupFile.readText() }.getOrNull().orEmpty()
                json.decodeFromString(PackDocument.serializer(), backupText)
            }
            .getOrElse {
                runCatching { packsFile.copyTo(File(rootDir, "packs.corrupt.${System.currentTimeMillis()}.json")) }
                PackDocument()
            }
    }

    companion object {
        @Volatile
        private var instance: PackStore? = null

        fun get(context: Context): PackStore =
            instance ?: synchronized(this) {
                instance ?: PackStore(context).also { instance = it }
            }
    }
}
