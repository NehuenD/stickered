package com.stickered.app.data

import android.content.Context
import android.net.Uri
import com.stickered.app.core.sanitizeIdentifier
import com.stickered.app.core.sanitizePackName
import com.stickered.app.media.StickerEncoder
import com.stickered.app.media.inspectWebp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class PackException(message: String) : IllegalArgumentException(message)

/** All mutations funnel through one mutex so the provider never observes a half-written pack. */
class PackRepository(
    private val context: Context,
    private val store: PackStore,
    val settings: SettingsStore,
) {

    val packs = store.packs
    private val mutex = Mutex()

    private val authority: String get() = "${context.packageName}.stickercontentprovider"

    suspend fun createPack(
        name: String,
        type: PackType,
        accentIndex: Int = (0 until PACK_ACCENTS.size).random(),
    ): StickerPack = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cleanName = sanitizePackName(name).ifBlank { "Untitled pack" }
            val identifier = sanitizeIdentifier("pack_${System.currentTimeMillis()}")
            val pack = StickerPack(
                identifier = identifier,
                name = cleanName.take(MAX_TEXT_CHARS),
                publisher = settings.value.publisher.ifBlank { "Stickered" }.take(MAX_TEXT_CHARS),
                type = type,
                createdAt = System.currentTimeMillis(),
                accentIndex = accentIndex,
                trayFileName = null,
            )
            store.newPackFolder(identifier)
            val next = store.currentPacks().filterNot { it.identifier == identifier } + pack
            store.save(next)
            notifyProvider()
            pack
        }
    }

    suspend fun renamePack(identifier: String, name: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val pack = store.pack(identifier) ?: throw PackException("Pack not found")
            val clean = sanitizePackName(name).ifBlank { pack.name }
            store.save(store.currentPacks().map { if (it.identifier == identifier) it.copy(name = clean) else it })
            notifyProvider()
        }
    }

    suspend fun setAccent(identifier: String, accentIndex: Int) = withContext(Dispatchers.IO) {
        mutex.withLock {
            store.save(store.currentPacks().map { if (it.identifier == identifier) it.copy(accentIndex = accentIndex) else it })
        }
    }

    suspend fun deletePack(identifier: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            store.save(store.currentPacks().filterNot { it.identifier == identifier })
            store.deletePackFiles(identifier)
            notifyProvider()
        }
    }

    suspend fun duplicatePack(identifier: String): StickerPack? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val original = store.pack(identifier) ?: return@withLock null
            val newId = sanitizeIdentifier("pack_${System.currentTimeMillis()}")
            val newPack = original.copy(
                identifier = newId,
                name = "${original.name} copy".take(MAX_TEXT_CHARS),
                imageDataVersion = 1,
                lastSyncedVersion = -1,
                createdAt = System.currentTimeMillis(),
                stickers = original.stickers.map { it.copy(id = UUID.randomUUID().toString()) },
            )
            val sourceDir = store.packDir(original.identifier)
            val targetDir = store.newPackFolder(newId)
            sourceDir.listFiles()?.forEach { file ->
                runCatching { file.copyTo(File(targetDir, file.name), overwrite = true) }
            }
            store.save(store.currentPacks() + newPack)
            notifyProvider()
            newPack
        }
    }

    /**
     * Adds an already-encoded 512x512 WebP. Validates dimensions, animation type, duration and byte cap
     * before touching the pack, then regenerates the tray icon when the pack has none.
     */
    suspend fun addSticker(
        packId: String,
        bytes: ByteArray,
        emojis: List<String>,
        accessibilityText: String = "",
    ): StickerPack = withContext(Dispatchers.IO) {
        mutex.withLock {
            val pack = store.pack(packId) ?: throw PackException("Pack not found")
            if (pack.stickers.size >= MAX_PACK) throw PackException("A pack can hold at most $MAX_PACK stickers")
            validateStickerBytes(bytes, pack.type)

            val dir = store.packDir(packId).also { it.mkdirs() }
            val fileName = nextStickerFileName(dir)
            val staging = store.stagingFile("webp")
            staging.writeBytes(bytes)
            if (!store.commit(staging, File(dir, fileName))) {
                staging.delete()
                throw PackException("Could not write sticker file")
            }

            val sticker = Sticker(
                id = UUID.randomUUID().toString(),
                fileName = fileName,
                emojis = cleanEmojis(emojis),
                accessibilityText = clampAccessibility(accessibilityText, pack.type),
            )
            var updated = pack.copy(stickers = pack.stickers + sticker).withVersionBump()

            val trayMissing = updated.trayFileName == null || !store.trayFile(updated).exists()
            if (trayMissing) {
                val decoded = StickerEncoder.decode(bytes)
                val trayBytes = decoded?.let {
                    try {
                        StickerEncoder.makeTray(it)
                    } finally {
                        it.recycle()
                    }
                }
                if (trayBytes != null) {
                    val trayStaging = store.stagingFile("webp")
                    trayStaging.writeBytes(trayBytes)
                    if (store.commit(trayStaging, File(dir, TRAY_FILE_NAME))) {
                        updated = updated.copy(trayFileName = TRAY_FILE_NAME)
                    } else {
                        trayStaging.delete()
                    }
                }
            }

            store.save(store.currentPacks().map { if (it.identifier == packId) updated else it })
            notifyProvider()
            updated
        }
    }

    suspend fun deleteSticker(packId: String, stickerId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val pack = store.pack(packId) ?: return@withLock
            val sticker = pack.sticker(stickerId) ?: return@withLock
            // Update metadata first so WhatsApp never sees a sticker whose file is already gone.
            val updated = pack.copy(stickers = pack.stickers.filterNot { it.id == stickerId }).withVersionBump()
            store.save(store.currentPacks().map { if (it.identifier == packId) updated else it })
            store.stickerFile(pack, sticker).delete()
            notifyProvider()
        }
    }

    /**
     * WhatsApp refuses packs with fewer than 3 stickers. Some sticker apps "solve" this by
     * silently duplicating entries; we make that explicit here so a 1-2 sticker pack can still
     * be handed off. Existing stickers are copied to new file names and keep their emoji/alt text.
     */
    suspend fun padPackToMinimum(packId: String): StickerPack = withContext(Dispatchers.IO) {
        mutex.withLock {
            val pack = store.pack(packId) ?: throw PackException("Pack not found")
            if (pack.stickers.isEmpty()) throw PackException("Add at least one sticker first")
            if (pack.stickers.size >= MIN_PACK) return@withLock pack

            val dir = store.packDir(packId).also { it.mkdirs() }
            val source = pack.stickers.first()
            val sourceFile = store.stickerFile(pack, source)
            if (!sourceFile.exists()) throw PackException("Sticker file is missing")

            val additions = ArrayList<Sticker>()
            while (pack.stickers.size + additions.size < MIN_PACK) {
                val fileName = nextStickerFileName(dir)
                val destination = File(dir, fileName)
                val copied = runCatching { sourceFile.copyTo(destination, overwrite = false) }.isSuccess
                if (!copied) throw PackException("Could not copy sticker")
                additions += source.copy(id = UUID.randomUUID().toString(), fileName = fileName)
            }

            val updated = pack.copy(stickers = pack.stickers + additions).withVersionBump()
            store.save(store.currentPacks().map { if (it.identifier == packId) updated else it })
            notifyProvider()
            updated
        }
    }

    suspend fun updateStickerMeta(
        packId: String,
        stickerId: String,
        emojis: List<String>,
        accessibilityText: String,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val pack = store.pack(packId) ?: return@withLock
            val updated = pack.copy(
                stickers = pack.stickers.map {
                    if (it.id == stickerId) it.copy(
                        emojis = cleanEmojis(emojis),
                        accessibilityText = clampAccessibility(accessibilityText, pack.type),
                    ) else it
                },
                imageDataVersion = pack.imageDataVersion + 1,
            )
            store.save(store.currentPacks().map { if (it.identifier == packId) updated else it })
            notifyProvider()
        }
    }

    suspend fun swapStickers(packId: String, firstId: String, secondId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val pack = store.pack(packId) ?: return@withLock
            val list = pack.stickers.toMutableList()
            val a = list.indexOfFirst { it.id == firstId }
            val b = list.indexOfFirst { it.id == secondId }
            if (a < 0 || b < 0 || a == b) return@withLock
            val tmp = list[a]
            list[a] = list[b]
            list[b] = tmp
            val updated = pack.copy(stickers = list).withVersionBump()
            store.save(store.currentPacks().map { if (it.identifier == packId) updated else it })
            notifyProvider()
        }
    }

    suspend fun setTrayFromSticker(packId: String, stickerId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val pack = store.pack(packId) ?: throw PackException("Pack not found")
            val sticker = pack.sticker(stickerId) ?: throw PackException("Sticker not found")
            val source = StickerEncoder.decode(store.stickerFile(pack, sticker).readBytes())
                ?: throw PackException("Sticker could not be decoded")
            val trayBytes = try {
                StickerEncoder.makeTray(source)
            } finally {
                source.recycle()
            }
            val staging = store.stagingFile("webp")
            staging.writeBytes(trayBytes)
            val destination = File(store.packDir(packId), TRAY_FILE_NAME)
            if (!store.commit(staging, destination)) {
                staging.delete()
                throw PackException("Could not write tray icon")
            }
            val updated = pack.copy(trayFileName = TRAY_FILE_NAME).withVersionBump()
            store.save(store.currentPacks().map { if (it.identifier == packId) updated else it })
            notifyProvider()
        }
    }

    /** Replaces an existing sticker's image in place (used by "Open in studio"). */
    suspend fun replaceStickerBytes(packId: String, stickerId: String, bytes: ByteArray): StickerPack =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val pack = store.pack(packId) ?: throw PackException("Pack not found")
                val sticker = pack.sticker(stickerId) ?: throw PackException("Sticker not found")
                validateStickerBytes(bytes, pack.type)
                val staging = store.stagingFile("webp")
                staging.writeBytes(bytes)
                if (!store.commit(staging, store.stickerFile(pack, sticker))) {
                    staging.delete()
                    throw PackException("Could not replace sticker")
                }
                val updated = pack.withVersionBump()
                store.save(store.currentPacks().map { if (it.identifier == packId) updated else it })
                notifyProvider()
                updated
            }
        }

    suspend fun markSynced(packId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val pack = store.pack(packId) ?: return@withLock
            store.save(
                store.currentPacks().map {
                    if (it.identifier == packId) it.copy(lastSyncedVersion = it.imageDataVersion) else it
                },
            )
        }
    }

    suspend fun storageBytes(): Long = withContext(Dispatchers.IO) {
        store.stickersDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun cleanup() = withContext(Dispatchers.IO) {
        store.cleanupStaging()
    }

    fun updatePublisher(publisher: String) {
        settings.update { it.copy(publisher = publisher.take(MAX_TEXT_CHARS)) }
    }

    fun packDir(identifier: String): File = store.packDir(identifier)

    fun stickerFile(pack: StickerPack, sticker: Sticker): File = store.stickerFile(pack, sticker)

    fun trayFile(pack: StickerPack): File = store.trayFile(pack)

    fun validateStickerBytes(bytes: ByteArray, type: PackType) {
        val info = inspectWebp(bytes) ?: throw PackException("That file is not a valid WebP image")
        if (info.width != CANVAS_SIZE || info.height != CANVAS_SIZE) {
            throw PackException("Stickers must be 512 x 512 (got ${info.width} x ${info.height})")
        }
        if (type == PackType.ANIMATED) {
            if (!info.animated || info.frameCount < 2) {
                throw PackException("This is an animated pack, but the sticker has only one frame")
            }
            if (info.totalDurationMs > MAX_ANIMATION_MS) {
                throw PackException("Animated stickers may last at most 10 seconds")
            }
            if (info.frameDurationsMs.any { it < MIN_FRAME_MS }) {
                throw PackException("Every animation frame must show for at least 8 ms")
            }
            if (bytes.size > ANIMATED_LIMIT_BYTES) throw PackException("Animated sticker exceeds 500 KB")
        } else {
            if (info.animated || info.frameCount > 1) {
                throw PackException("This is a static pack, but the sticker is animated")
            }
            if (bytes.size > STATIC_LIMIT_BYTES) throw PackException("Sticker exceeds 100 KB")
        }
    }

    private fun nextStickerFileName(dir: File): String {
        val pattern = Regex("^s_(\\d+)\\.webp$")
        val highest = dir.listFiles().orEmpty()
            .mapNotNull { pattern.find(it.name)?.groupValues?.get(1)?.toIntOrNull() }
            .maxOrNull() ?: 0
        return "s_%03d.webp".format(highest + 1)
    }

    private fun cleanEmojis(emojis: List<String>): List<String> =
        emojis.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_EMOJIS)

    private fun clampAccessibility(text: String, type: PackType): String {
        val limit = if (type == PackType.ANIMATED) ANIMATED_A11Y_LIMIT else STATIC_A11Y_LIMIT
        return text.trim().take(limit)
    }

    private fun notifyProvider() {
        runCatching {
            context.contentResolver.notifyChange(Uri.parse("content://$authority/metadata"), null)
        }
    }
}
