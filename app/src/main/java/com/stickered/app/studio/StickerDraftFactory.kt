package com.stickered.app.studio

import android.graphics.Bitmap
import com.stickered.app.data.AppSettings
import com.stickered.app.media.ImageOps
import com.stickered.app.media.StickerEncoder

/** Applies the user's default look to a freshly picked photo (batch import, share intake). */
object StickerDraftFactory {

    suspend fun composeBatch(bitmap: Bitmap, settings: AppSettings): ByteArray {
        val working = downscale(bitmap, StudioDraft.MAX_WORKING_DIMENSION)
        var draft = StudioDraft.fromPixels(
            width = working.width,
            height = working.height,
            pixels = ImageOps.toPixels(working),
        )

        if (settings.autoCutout) {
            runCatching { CutoutEngine.cutout(working) }.getOrNull()?.let { result ->
                if (result.width == draft.width && result.height == draft.height) {
                    draft = StudioDraft(
                        width = draft.width,
                        height = draft.height,
                        pixels = draft.pixels,
                        cutoutAlpha = result.alpha,
                    )
                }
            }
        }

        if (working !== bitmap) working.recycle()

        val style = StudioStyle(
            margin = settings.margin,
            fitMode = StickerEncoder.FitMode.FIT,
            outlineEnabled = settings.outlineEnabled,
            outlineWidth = settings.outlineWidth,
            outlineColor = settings.outlineColor.toInt(),
        )
        val rendered = StickerRenderer.compose(draft, style)
        return try {
            StickerEncoder.encodeStatic(rendered)
        } finally {
            rendered.recycle()
        }
    }

    fun downscale(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }
}
