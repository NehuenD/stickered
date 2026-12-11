package com.stickered.app.data

import android.graphics.BitmapFactory
import com.stickered.app.media.inspectWebp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class IssueLevel { BLOCKER, WARNING }

data class ValidationIssue(val level: IssueLevel, val message: String)

data class StickerCheck(
    val stickerId: String,
    val fileName: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val animated: Boolean,
    val frameCount: Int,
    val durationMs: Long,
    val emojis: List<String>,
    val issues: List<ValidationIssue>,
) {
    val hasBlocker: Boolean get() = issues.any { it.level == IssueLevel.BLOCKER }
}

data class PackHealth(
    val packId: String,
    val issues: List<ValidationIssue>,
    val stickers: List<StickerCheck>,
    val totalBytes: Long,
    val trayBytes: Long,
    val trayWidth: Int,
    val trayHeight: Int,
) {
    val ready: Boolean get() = issues.none { it.level == IssueLevel.BLOCKER } && stickers.none { it.hasBlocker }
    val blockers: List<ValidationIssue> get() = issues.filter { it.level == IssueLevel.BLOCKER }
    val warnings: List<ValidationIssue> get() = issues.filter { it.level == IssueLevel.WARNING }
}

/** Mirrors the checks in WhatsApp/stickers StickerPackValidator. */
object PackValidator {

    private val IDENTIFIER_PATTERN = Regex("^[A-Za-z0-9_.\\- ]+$")

    suspend fun inspect(store: PackStore, pack: StickerPack): PackHealth = withContext(Dispatchers.IO) {
        val issues = ArrayList<ValidationIssue>()
        val checks = ArrayList<StickerCheck>(pack.stickers.size)

        fun blocker(message: String) {
            issues += ValidationIssue(IssueLevel.BLOCKER, message)
        }
        fun warn(message: String) {
            issues += ValidationIssue(IssueLevel.WARNING, message)
        }

        if (pack.name.isBlank()) blocker("Pack name is empty")
        if (pack.name.length > MAX_TEXT_CHARS) blocker("Pack name is longer than 128 characters")
        if (pack.publisher.isBlank()) blocker("Publisher name is empty")
        if (pack.publisher.length > MAX_TEXT_CHARS) blocker("Publisher name is longer than 128 characters")
        if (pack.identifier.isBlank()) {
            blocker("Pack identifier is empty")
        } else {
            if (pack.identifier.length > MAX_TEXT_CHARS) blocker("Pack identifier is longer than 128 characters")
            if (!IDENTIFIER_PATTERN.matches(pack.identifier)) blocker("Pack identifier has unsupported characters")
            if (pack.identifier.contains("..")) blocker("Pack identifier cannot contain '..'")
        }

        if (pack.stickers.isEmpty()) {
            blocker("Add at least one sticker")
        } else if (pack.stickers.size < MIN_PACK) {
            warn(
                "WhatsApp normally requires at least 3 stickers. Some WhatsApp versions accept fewer; if this pack is rejected, add copies.",
            )
        }
        if (pack.stickers.size > MAX_PACK) blocker("A pack can hold at most $MAX_PACK stickers")

        var total = 0L
        var trayBytes = 0L
        var trayWidth = 0
        var trayHeight = 0

        // Tray icon
        val trayFile = store.trayFile(pack)
        if (pack.trayFileName.isNullOrBlank()) {
            blocker("Pack has no tray icon yet")
        } else if (!trayFile.exists()) {
            blocker("Tray icon file is missing")
        } else {
            trayBytes = trayFile.length()
            if (trayBytes > TRAY_LIMIT_BYTES) blocker("Tray icon exceeds 50 KB")
            val trayInfo = runCatching { inspectWebp(trayFile.readBytes()) }.getOrNull()
            if (trayInfo == null) {
                blocker("Tray icon is not a readable WebP")
            } else {
                trayWidth = trayInfo.width
                trayHeight = trayInfo.height
                if (trayInfo.animated || trayInfo.frameCount > 1) blocker("Tray icon must be static")
                if (trayWidth !in 24..512 || trayHeight !in 24..512) {
                    blocker("Tray icon must be between 24 and 512 px")
                }
            }
        }

        for (sticker in pack.stickers) {
            val file = store.stickerFile(pack, sticker)
            val stickerIssues = ArrayList<ValidationIssue>()
            fun stickerBlocker(message: String) {
                stickerIssues += ValidationIssue(IssueLevel.BLOCKER, message)
            }

            var width = 0
            var height = 0
            var animated = false
            var frames = 1
            var duration = 0L

            if (!file.exists()) {
                stickerBlocker("File is missing")
            } else {
                val size = file.length()
                total += size
                val info = runCatching { inspectWebp(file.readBytes()) }.getOrNull()
                if (info == null) {
                    stickerBlocker("Not a readable WebP file")
                } else {
                    width = info.width
                    height = info.height
                    animated = info.animated
                    frames = info.frameCount
                    duration = info.totalDurationMs

                    if (width != CANVAS_SIZE || height != CANVAS_SIZE) {
                        stickerBlocker("Must be 512 x 512 (is ${width} x ${height})")
                    }
                    if (pack.isAnimated) {
                        if (!info.animated || info.frameCount < 2) stickerBlocker("Pack is animated, sticker is static")
                        if (info.totalDurationMs > MAX_ANIMATION_MS) stickerBlocker("Longer than 10 seconds")
                        if (info.frameDurationsMs.any { it < MIN_FRAME_MS }) stickerBlocker("A frame is shorter than 8 ms")
                        if (size > ANIMATED_LIMIT_BYTES) stickerBlocker("Exceeds 500 KB")
                    } else {
                        if (info.animated || info.frameCount > 1) stickerBlocker("Pack is static, sticker is animated")
                        if (size > STATIC_LIMIT_BYTES) stickerBlocker("Exceeds 100 KB")
                    }
                }
            }

            if (sticker.emojis.isEmpty()) stickerBlocker("Assign at least one emoji")
            if (sticker.emojis.size > MAX_EMOJIS) stickerBlocker("At most 3 emojis per sticker")

            val a11yLimit = if (pack.isAnimated) ANIMATED_A11Y_LIMIT else STATIC_A11Y_LIMIT
            if (sticker.accessibilityText.length > a11yLimit) {
                stickerBlocker("Alt text is longer than $a11yLimit characters")
            }

            checks += StickerCheck(
                stickerId = sticker.id,
                fileName = sticker.fileName,
                sizeBytes = if (file.exists()) file.length() else 0,
                width = width,
                height = height,
                animated = animated,
                frameCount = frames,
                durationMs = duration,
                emojis = sticker.emojis,
                issues = stickerIssues,
            )
        }

        if (pack.stickers.any { it.soundFileName != null }) {
            warn("Sticker sounds are not supported by this build")
        }

        PackHealth(
            packId = pack.identifier,
            issues = issues,
            stickers = checks,
            totalBytes = total,
            trayBytes = trayBytes,
            trayWidth = trayWidth,
            trayHeight = trayHeight,
        )
    }

    fun decodeBounds(file: File): Pair<Int, Int>? {
        if (!file.exists()) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
    }
}
