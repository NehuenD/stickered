package com.stickered.app.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import com.stickered.app.data.CANVAS_SIZE
import com.stickered.app.data.STATIC_LIMIT_BYTES
import com.stickered.app.data.TRAY_LIMIT_BYTES
import java.io.ByteArrayOutputStream

/**
 * Fits artwork on the 512x512 transparent canvas and squeezes it under WhatsApp's
 * hard byte limits with a quality search plus a content-shrink fallback.
 */
object StickerEncoder {

    enum class FitMode { FIT, CROP }

    private val QUALITY_LADDER = intArrayOf(92, 86, 80, 73, 66, 58, 50, 42, 34, 26, 18)
    private val TRAY_QUALITY_LADDER = intArrayOf(95, 88, 80, 70, 60, 48, 36, 24)

    fun fitToCanvas(
        source: Bitmap,
        marginPx: Int = 16,
        mode: FitMode = FitMode.FIT,
        contentScale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
    ): Bitmap {
        val canvasBitmap = Bitmap.createBitmap(CANVAS_SIZE, CANVAS_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        val margin = marginPx.coerceIn(0, CANVAS_SIZE / 2 - 8)
        val inner = (CANVAS_SIZE - margin * 2).toFloat()

        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)

        val baseScale = when (mode) {
            FitMode.FIT -> minOf(inner / srcW, inner / srcH)
            FitMode.CROP -> maxOf(inner / srcW, inner / srcH)
        }
        val scale = baseScale * contentScale.coerceIn(0.05f, 4f)
        val drawW = srcW * scale
        val drawH = srcH * scale
        val centerX = CANVAS_SIZE / 2f + offsetX
        val centerY = CANVAS_SIZE / 2f + offsetY
        val dst = RectF(centerX - drawW / 2f, centerY - drawH / 2f, centerX + drawW / 2f, centerY + drawH / 2f)

        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (mode == FitMode.CROP) {
            canvas.save()
            canvas.clipRect(margin.toFloat(), margin.toFloat(), (CANVAS_SIZE - margin).toFloat(), (CANVAS_SIZE - margin).toFloat())
            canvas.drawBitmap(source, null, dst, paint)
            canvas.restore()
        } else {
            canvas.drawBitmap(source, null, dst, paint)
        }
        return canvasBitmap
    }

    /** Encodes a 512x512 bitmap under [limitBytes], preserving alpha. */
    fun encodeStatic(bitmap: Bitmap, limitBytes: Int = STATIC_LIMIT_BYTES): ByteArray {
        var working = ensureCanvasSize(bitmap)
        var best: ByteArray? = null
        repeat(7) {
            val encoded = encodePass(working)
            if (best == null || encoded.size < best!!.size) best = encoded
            val info = inspectWebp(encoded)
            val needsAlpha = bitmapHasTransparency(working)
            val validSize = encoded.size <= limitBytes
            val validImage = info != null &&
                info.width == CANVAS_SIZE &&
                info.height == CANVAS_SIZE &&
                (!needsAlpha || info.hasAlpha)
            if (validSize && validImage) return encoded
            working = shrinkOnCanvas(working, 0.88f)
        }
        return best ?: encodeLossless(ensureCanvasSize(bitmap))
    }

    /** Encodes a single animation frame; alpha is verified and lossless is used as fallback. */
    fun encodeAnimationFrame(bitmap: Bitmap, quality: Int): ByteArray? {
        val candidate = compress(ensureCanvasSize(bitmap), quality, lossless = false)
        if (!bitmapHasTransparency(bitmap)) return candidate
        val info = inspectWebp(candidate)
        if (info?.hasAlpha == true) return candidate
        val lossless = compress(ensureCanvasSize(bitmap), 100, lossless = true)
        return inspectWebp(lossless)?.let { if (it.hasAlpha) lossless else candidate } ?: candidate
    }

    fun makeTray(source: Bitmap): ByteArray {
        val content = ensureCanvasSize(source)
        var overallBest: ByteArray? = null
        for (size in intArrayOf(96, 72, 64, 48)) {
            val tray = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(tray)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            canvas.drawBitmap(content, null, RectF(0f, 0f, size.toFloat(), size.toFloat()), paint)
            var best: ByteArray? = null
            for (quality in TRAY_QUALITY_LADDER) {
                val bytes = compress(tray, quality, lossless = false)
                if (best == null || bytes.size < best!!.size) best = bytes
                if (bytes.size <= TRAY_LIMIT_BYTES) return bytes
            }
            val lossless = compress(tray, 100, lossless = true)
            val candidate = if (lossless.size < (best?.size ?: Int.MAX_VALUE)) lossless else best
            if (candidate != null && (overallBest == null || candidate.size < overallBest!!.size)) {
                overallBest = candidate
            }
            if (candidate != null && candidate.size <= TRAY_LIMIT_BYTES) return candidate
        }
        return overallBest ?: compress(content, 100, lossless = true)
    }

    /** Fast preview of the export size, used by the studio's live budget meter. */
    fun quickSizeEstimate(bitmap: Bitmap): Int = compress(ensureCanvasSize(bitmap), 80, lossless = false).size

    fun decode(bytes: ByteArray): Bitmap? {
        val options = android.graphics.BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val direct = runCatching {
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull()
        if (direct != null) return direct
        val still = webpFirstFrameStill(bytes) ?: return null
        return runCatching {
            android.graphics.BitmapFactory.decodeByteArray(still, 0, still.size, options)
        }.getOrNull()
    }

    fun ensureCanvasSize(bitmap: Bitmap): Bitmap {
        if (bitmap.width == CANVAS_SIZE && bitmap.height == CANVAS_SIZE) return bitmap
        return fitToCanvas(bitmap, marginPx = 0, mode = FitMode.FIT)
    }

    private fun encodePass(canvasReady: Bitmap): ByteArray {
        val needsAlpha = bitmapHasTransparency(canvasReady)
        var bestAlphaSafe: ByteArray? = null
        for (quality in QUALITY_LADDER) {
            val bytes = compress(canvasReady, quality, lossless = false)
            val info = inspectWebp(bytes) ?: continue
            if (info.width != CANVAS_SIZE || info.height != CANVAS_SIZE) continue
            if (needsAlpha && !info.hasAlpha) continue
            if (bestAlphaSafe == null || bytes.size < bestAlphaSafe!!.size) bestAlphaSafe = bytes
            if (bytes.size <= STATIC_LIMIT_BYTES) return bytes
        }
        if (needsAlpha) {
            val lossless = compress(canvasReady, 100, lossless = true)
            val info = inspectWebp(lossless)
            if (info?.hasAlpha == true) {
                if (bestAlphaSafe == null || lossless.size < bestAlphaSafe!!.size) bestAlphaSafe = lossless
            }
        }
        return bestAlphaSafe ?: compress(canvasReady, 100, lossless = true)
    }

    private fun encodeLossless(bitmap: Bitmap): ByteArray = compress(bitmap, 100, lossless = true)

    private fun compress(bitmap: Bitmap, quality: Int, lossless: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val format = if (lossless) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
            bitmap.compress(format, quality.coerceIn(0, 100), out)
        } else {
            @Suppress("DEPRECATION")
            bitmap.compress(Bitmap.CompressFormat.WEBP, if (lossless) 100 else quality.coerceIn(0, 100), out)
        }
        return out.toByteArray()
    }

    private fun shrinkOnCanvas(source: Bitmap, factor: Float): Bitmap {
        val out = Bitmap.createBitmap(CANVAS_SIZE, CANVAS_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val size = CANVAS_SIZE * factor
        val left = (CANVAS_SIZE - size) / 2f
        canvas.drawBitmap(
            source,
            null,
            RectF(left, left, left + size, left + size),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
        return out
    }

    fun bitmapHasTransparency(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        val stepX = (bitmap.width / 96).coerceAtLeast(1)
        val stepY = (bitmap.height / 96).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (Color.alpha(bitmap.getPixel(x, y)) < 250) return true
                x += stepX
            }
            y += stepY
        }
        return false
    }
}
