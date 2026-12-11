package com.stickered.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class InboxItem(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val displayName: String = "",
    val addedAt: Long = 0L,
) {
    val isVideo: Boolean get() = mimeType.startsWith("video/")
}

/** Durable intake area for media shared into the app from other apps. */
class InboxStore(context: Context) {

    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "inbox")
    private val manifest = File(appContext.filesDir, "inbox.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _items = MutableStateFlow<List<InboxItem>>(emptyList())
    val items: StateFlow<List<InboxItem>> = _items.asStateFlow()

    init {
        dir.mkdirs()
        _items.value = runCatching {
            if (manifest.exists()) json.decodeFromString<List<InboxItem>>(manifest.readText()) else emptyList()
        }.getOrDefault(emptyList()).filter { fileFor(it).exists() }
    }

    fun fileFor(item: InboxItem): File = File(dir, item.fileName)

    /** Copies a shared content Uri into app storage. Returns null for unreadable / oversized input. */
    suspend fun intake(uri: Uri, mimeType: String?, displayName: String? = null): InboxItem? =
        withContext(Dispatchers.IO) {
            val mime = mimeType?.takeIf { it.startsWith("image/") || it.startsWith("video/") }
                ?: guessMime(displayName, uri)
                ?: return@withContext null
            val extension = extensionFor(mime, displayName)
            val fileName = "${UUID.randomUUID()}.$extension"
            val destination = File(dir, fileName)
            val copied = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_INTAKE_BYTES) throw IllegalStateException("File is too large")
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: return@withContext null
            }
            if (copied.isFailure) {
                destination.delete()
                return@withContext null
            }
            if (!destination.exists() || destination.length() == 0L) {
                destination.delete()
                return@withContext null
            }

            val item = InboxItem(
                id = UUID.randomUUID().toString(),
                fileName = fileName,
                mimeType = mime,
                displayName = displayName.orEmpty(),
                addedAt = System.currentTimeMillis(),
            )
            persist(_items.value + item)
            item
        }

    suspend fun intakeFile(file: File, mimeType: String): InboxItem? = withContext(Dispatchers.IO) {
        val extension = extensionFor(mimeType, file.name)
        val fileName = "${UUID.randomUUID()}.$extension"
        val destination = File(dir, fileName)
        if (!runCatching { file.copyTo(destination, overwrite = true) }.isSuccess) return@withContext null
        val item = InboxItem(
            id = UUID.randomUUID().toString(),
            fileName = fileName,
            mimeType = mimeType,
            displayName = file.name,
            addedAt = System.currentTimeMillis(),
        )
        persist(_items.value + item)
        item
    }

    fun remove(item: InboxItem) {
        fileFor(item).delete()
        persist(_items.value - item)
    }

    fun clear() {
        _items.value.forEach { fileFor(it).delete() }
        persist(emptyList())
    }

    private fun persist(items: List<InboxItem>) {
        runCatching { manifest.writeText(json.encodeToString(items)) }
        _items.value = items
    }

    private fun extensionFor(mime: String, name: String?): String {
        name?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
            ?.let { return it }
        return when {
            mime == "image/gif" -> "gif"
            mime == "image/png" -> "png"
            mime == "image/jpeg" -> "jpg"
            mime == "image/webp" -> "webp"
            mime == "video/mp4" -> "mp4"
            mime == "video/quicktime" -> "mov"
            mime.startsWith("video/") -> "mp4"
            else -> "img"
        }
    }

    private fun guessMime(name: String?, uri: Uri): String? {
        val fromName = name?.substringAfterLast('.', "")?.lowercase()
        return when (fromName) {
            "gif" -> "image/gif"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "heic", "heif" -> "image/heic"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            else -> appContext.contentResolver.getType(uri)
        }
    }

    private companion object {
        const val MAX_INTAKE_BYTES = 96L * 1024 * 1024
    }
}
