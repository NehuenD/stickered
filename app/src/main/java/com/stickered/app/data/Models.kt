package com.stickered.app.data

import kotlinx.serialization.Serializable

/** Static packs accept only single-frame WebP; animated packs accept only multi-frame WebP. */
@Serializable
enum class PackType { STATIC, ANIMATED }

@Serializable
data class Sticker(
    val id: String,
    val fileName: String,
    val emojis: List<String> = listOf("\uD83D\uDE42"),
    val accessibilityText: String = "",
    /** Reserved for WhatsApp sticker sounds (.opus / .m4a). Not exposed in v1. */
    val soundFileName: String? = null,
)

@Serializable
data class StickerPack(
    val identifier: String,
    val name: String,
    val publisher: String,
    val type: PackType = PackType.STATIC,
    val trayFileName: String? = null,
    val imageDataVersion: Int = 1,
    val avoidCache: Boolean = false,
    val stickers: List<Sticker> = emptyList(),
    val createdAt: Long = 0L,
    val accentIndex: Int = 0,
    /** imageDataVersion that was last handed to WhatsApp. -1 means never. */
    val lastSyncedVersion: Int = -1,
) {
    val isAnimated: Boolean get() = type == PackType.ANIMATED
    val isReady: Boolean get() = stickers.size >= MIN_PACK
    val needsSync: Boolean get() = lastSyncedVersion != imageDataVersion
    val countLabel: String get() = "${stickers.size}/$MAX_PACK"

    fun sticker(stickerId: String): Sticker? = stickers.firstOrNull { it.id == stickerId }

    fun withVersionBump(): StickerPack = copy(imageDataVersion = imageDataVersion + 1)
}

@Serializable
data class PackDocument(
    val schema: Int = 1,
    val packs: List<StickerPack> = emptyList(),
)

const val TRAY_FILE_NAME = "tray.webp"

const val CANVAS_SIZE = 512
const val MIN_PACK = 3
const val MAX_PACK = 30

const val STATIC_LIMIT_BYTES = 100 * 1024
const val ANIMATED_LIMIT_BYTES = 500 * 1024
const val TRAY_LIMIT_BYTES = 50 * 1024

const val MAX_ANIMATION_MS = 10_000
const val MIN_FRAME_MS = 8

const val MAX_TEXT_CHARS = 128
const val MAX_EMOJIS = 3
const val STATIC_A11Y_LIMIT = 125
const val ANIMATED_A11Y_LIMIT = 255

/** Die-cut accent colors used for pack cards and chips. */
val PACK_ACCENTS: List<Long> = listOf(
    0xFFD7FF3C,
    0xFFFF7A59,
    0xFF9B8CFF,
    0xFF5BE0C8,
    0xFFFFC93C,
    0xFF8CD3FF,
    0xFFFF9BC8,
    0xFFB9F27C,
)

fun StickerPack.accentColor(): Long = PACK_ACCENTS[accentIndex.coerceIn(0, PACK_ACCENTS.lastIndex)]
