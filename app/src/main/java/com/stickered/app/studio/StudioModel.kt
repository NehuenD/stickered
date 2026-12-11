package com.stickered.app.studio

import com.stickered.app.media.StickerEncoder
import kotlin.math.roundToInt

data class TextLayer(
    val id: String,
    val text: String = "",
    /** Normalized center on the 512 canvas. */
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val sizePx: Float = 64f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val strokeColor: Int = 0xFF171614.toInt(),
    val strokeWidth: Float = 0f,
    val bold: Boolean = true,
    val italic: Boolean = false,
    val rotation: Float = 0f,
    val uppercase: Boolean = false,
) {
    val displayText: String get() = if (uppercase) text.uppercase() else text
}

data class StudioStyle(
    val margin: Int = 16,
    val fitMode: StickerEncoder.FitMode = StickerEncoder.FitMode.FIT,
    val contentScale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val trimEdges: Boolean = false,
    val outlineEnabled: Boolean = true,
    val outlineWidth: Int = 8,
    val outlineColor: Int = 0xFFFFFFFF.toInt(),
    val shadowEnabled: Boolean = false,
    val shadowColor: Int = 0xFF000000.toInt(),
    val shadowOffset: Int = 8,
    val textLayers: List<TextLayer> = emptyList(),
)

/**
 * Working copy of the artwork. Pixel arrays stay mutable for brush edits; geometry changes
 * produce a new draft.
 */
class StudioDraft(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
    val cutoutAlpha: ByteArray? = null,
    val manualMask: ByteArray = ByteArray(width * height),
    val rotation: Int = 0,
    val flipped: Boolean = false,
) {
    val pixelCount: Int get() = width * height
    val isCutOut: Boolean get() = cutoutAlpha != null

    fun rotatedClockwise(): StudioDraft {
        val newW = height
        val newH = width
        val newPixels = IntArray(pixelCount)
        val newCutout = cutoutAlpha?.let { ByteArray(pixelCount) }
        val newMask = ByteArray(pixelCount)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val src = y * width + x
                val dstX = height - 1 - y
                val dstY = x
                val dst = dstY * newW + dstX
                newPixels[dst] = pixels[src]
                newCutout?.set(dst, cutoutAlpha[src])
                newMask[dst] = manualMask[src]
            }
        }
        return StudioDraft(newW, newH, newPixels, newCutout, newMask, (rotation + 90) % 360, flipped)
    }

    fun flippedHorizontally(): StudioDraft {
        val newPixels = IntArray(pixelCount)
        val newCutout = cutoutAlpha?.let { ByteArray(pixelCount) }
        val newMask = ByteArray(pixelCount)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val src = y * width + x
                val dst = y * width + (width - 1 - x)
                newPixels[dst] = pixels[src]
                newCutout?.set(dst, cutoutAlpha[src])
                newMask[dst] = manualMask[src]
            }
        }
        return StudioDraft(width, height, newPixels, newCutout, newMask, rotation, !flipped)
    }

    fun clearMask(): StudioDraft {
        manualMask.fill(0)
        return this
    }

    /** Approximate fraction of pixels that are transparent, used for a subtle warning. */
    fun transparentRatio(): Float {
        var transparent = 0
        val step = (pixelCount / 4000).coerceAtLeast(1)
        var checked = 0
        var i = 0
        while (i < pixelCount) {
            val alpha = (pixels[i] ushr 24) and 0xFF
            val cut = cutoutAlpha?.let { (it[i].toInt() and 0xFF) } ?: 255
            if ((alpha * cut / 255) < 250) transparent++
            checked++
            i += step
        }
        return if (checked == 0) 0f else transparent.toFloat() / checked
    }

    companion object {
        const val MAX_WORKING_DIMENSION = 900

        fun fromPixels(width: Int, height: Int, pixels: IntArray): StudioDraft =
            StudioDraft(width, height, pixels)

        fun safeDimension(px: Int): Int = px.coerceIn(64, MAX_WORKING_DIMENSION)
    }
}

fun Float.clamp01(): Float = this.coerceIn(0f, 1f)

fun textLayerDefaultSize(text: String): Float =
    (96f / (1f + text.length.coerceAtMost(24) * 0.04f)).roundToInt().toFloat().coerceIn(28f, 96f)
