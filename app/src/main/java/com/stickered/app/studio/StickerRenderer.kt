package com.stickered.app.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.stickered.app.data.CANVAS_SIZE
import com.stickered.app.media.StickerEncoder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Composes a StudioDraft into the final 512x512 sticker: alpha masks, rotation, transparent
 * trim, canvas fit, die-cut outline/shadow and text layers.
 */
object StickerRenderer {

    private const val SQRT2 = 1.4142135f
    private const val FAR = 1e9f

    fun compose(draft: StudioDraft, style: StudioStyle, includeText: Boolean = true): Bitmap {
        val out = composeArtwork(draft, style)
        if (includeText && style.textLayers.isNotEmpty()) {
            drawTextLayers(Canvas(out), style.textLayers)
        }
        return out
    }

    /** Base artwork only (no text layers); cached by the studio while text is being edited. */
    fun composeArtwork(draft: StudioDraft, style: StudioStyle): Bitmap {
        val raw = buildBaseBitmap(draft)
        val base = if (style.trimEdges) {
            val trimmed = com.stickered.app.media.ImageOps.trimTransparent(raw)
            if (trimmed !== raw) raw.recycle()
            trimmed
        } else {
            raw
        }

        val art = StickerEncoder.fitToCanvas(
            source = base,
            marginPx = style.margin,
            mode = style.fitMode,
            contentScale = style.contentScale,
            offsetX = style.offsetX,
            offsetY = style.offsetY,
        )
        if (!base.isRecycled) base.recycle()

        val out = Bitmap.createBitmap(CANVAS_SIZE, CANVAS_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        if (style.shadowEnabled) {
            val shadow = silhouette(art, style.outlineWidth + 2f, style.shadowColor, 150)
            canvas.drawBitmap(shadow, style.shadowOffset.toFloat(), style.shadowOffset.toFloat(), null)
            shadow.recycle()
        }
        if (style.outlineEnabled && style.outlineWidth > 0) {
            val outline = silhouette(art, style.outlineWidth.toFloat(), style.outlineColor, 255)
            canvas.drawBitmap(outline, 0f, 0f, null)
            outline.recycle()
        }
        canvas.drawBitmap(art, 0f, 0f, null)
        art.recycle()
        return out
    }

    /** Fast path for text edits: copy the cached artwork and redraw only the text on top. */
    fun copyWithText(artwork: Bitmap, textLayers: List<TextLayer>): Bitmap {
        val out = artwork.copy(Bitmap.Config.ARGB_8888, true)
            ?: Bitmap.createBitmap(artwork.width, artwork.height, Bitmap.Config.ARGB_8888).also {
                Canvas(it).drawBitmap(artwork, 0f, 0f, null)
            }
        if (textLayers.isNotEmpty()) {
            drawTextLayers(Canvas(out), textLayers)
        }
        return out
    }

    fun buildBaseBitmap(draft: StudioDraft): Bitmap {
        val n = draft.pixelCount
        val out = IntArray(n)
        val cutout = draft.cutoutAlpha
        val mask = draft.manualMask
        for (i in 0 until n) {
            val px = draft.pixels[i]
            var alpha = (px ushr 24) and 0xFF
            if (cutout != null) {
                alpha = alpha * (cutout[i].toInt() and 0xFF) / 255
            }
            when (mask[i].toInt()) {
                1 -> alpha = 0
                2 -> alpha = (px ushr 24) and 0xFF
            }
            out[i] = (px and 0x00FFFFFF) or (alpha shl 24)
        }
        var bitmap = Bitmap.createBitmap(out, draft.width, draft.height, Bitmap.Config.ARGB_8888)
        if (draft.flipped) {
            val flipped = com.stickered.app.media.ImageOps.flip(bitmap, horizontal = true)
            if (flipped !== bitmap) bitmap.recycle()
            bitmap = flipped
        }
        if (draft.rotation % 360 != 0) {
            val rotated = com.stickered.app.media.ImageOps.rotate(bitmap, draft.rotation)
            if (rotated !== bitmap) bitmap.recycle()
            bitmap = rotated
        }
        return bitmap
    }

    /** Distance-transform flourish: grows the artwork silhouette by [radius] pixels. */
    fun silhouette(src: Bitmap, radius: Float, color: Int, maxAlpha: Int): Bitmap {
        val w = src.width
        val h = src.height
        val n = w * h
        val px = IntArray(n)
        src.getPixels(px, 0, w, 0, 0, w, h)

        val dist = FloatArray(n)
        for (i in 0 until n) {
            dist[i] = if ((px[i] ushr 24) > 16) 0f else FAR
        }

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val i = row + x
                var d = dist[i]
                if (x > 0) d = min(d, dist[i - 1] + 1f)
                if (y > 0) {
                    d = min(d, dist[i - w] + 1f)
                    if (x > 0) d = min(d, dist[i - w - 1] + SQRT2)
                    if (x < w - 1) d = min(d, dist[i - w + 1] + SQRT2)
                }
                dist[i] = d
            }
        }
        for (y in h - 1 downTo 0) {
            val row = y * w
            for (x in w - 1 downTo 0) {
                val i = row + x
                var d = dist[i]
                if (x < w - 1) d = min(d, dist[i + 1] + 1f)
                if (y < h - 1) {
                    d = min(d, dist[i + w] + 1f)
                    if (x < w - 1) d = min(d, dist[i + w + 1] + SQRT2)
                    if (x > 0) d = min(d, dist[i + w - 1] + SQRT2)
                }
                dist[i] = d
            }
        }

        val baseAlpha = Color.alpha(color)
        val out = IntArray(n)
        val edge = radius.coerceAtLeast(0.5f)
        for (i in 0 until n) {
            val coverage = (edge + 0.5f - dist[i]).coerceIn(0f, 1f)
            if (coverage <= 0f) continue
            val a = (coverage * (baseAlpha / 255f) * maxAlpha).toInt().coerceIn(0, 255)
            out[i] = (color and 0x00FFFFFF) or (a shl 24)
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private val typefaceCache = HashMap<Int, Typeface>()

    private fun typeface(bold: Boolean, italic: Boolean): Typeface {
        val key = (if (bold) 1 else 0) or (if (italic) 2 else 0)
        return typefaceCache.getOrPut(key) {
            Typeface.create(
                Typeface.SANS_SERIF,
                when (key) {
                    3 -> Typeface.BOLD_ITALIC
                    1 -> Typeface.BOLD
                    2 -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                },
            )
        }
    }

    fun drawOverlays(canvas: Canvas, images: List<ImageOverlay>, texts: List<TextLayer>) {
        drawImageOverlays(canvas, images)
        drawTextLayers(canvas, texts)
    }

    fun drawImageOverlays(canvas: Canvas, overlays: List<ImageOverlay>) {
        if (overlays.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for (layer in overlays) {
            val bitmap = layer.bitmap
            if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) continue
            val maxSide = CANVAS_SIZE * layer.scale.coerceIn(0.05f, 2f)
            val ratio = maxSide / max(bitmap.width, bitmap.height).toFloat()
            val width = bitmap.width * ratio
            val height = bitmap.height * ratio
            val centerX = layer.centerX * CANVAS_SIZE
            val centerY = layer.centerY * CANVAS_SIZE
            paint.alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).toInt()
            canvas.save()
            canvas.rotate(layer.rotation, centerX, centerY)
            canvas.drawBitmap(
                bitmap,
                null,
                RectF(centerX - width / 2f, centerY - height / 2f, centerX + width / 2f, centerY + height / 2f),
                paint,
            )
            canvas.restore()
        }
    }

    fun drawTextLayers(canvas: Canvas, layers: List<TextLayer>) {        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            isSubpixelText = true
        }
        val measure = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

        for (layer in layers) {
            val text = layer.displayText.trim()
            if (text.isEmpty()) continue
            val lines = text.split("\n").take(4)
            measure.typeface = typeface(layer.bold, layer.italic)

            var size = layer.sizePx.coerceIn(8f, 240f)
            var widest: Float
            do {
                measure.textSize = size
                widest = lines.maxOf { measure.measureText(it) }
                if (widest <= CANVAS_SIZE - 24f) break
                size *= (CANVAS_SIZE - 24f) / widest
                size = size.coerceAtLeast(10f)
                if (size <= 10f) break
            } while (widest > CANVAS_SIZE - 24f)

            paint.typeface = measure.typeface
            paint.textSize = size
            val fm = paint.fontMetrics
            val lineHeight = (fm.descent - fm.ascent) * 1.02f
            val blockHeight = lineHeight * lines.size
            var baseline = layer.y * CANVAS_SIZE - blockHeight / 2f - fm.ascent
            val cx = layer.x * CANVAS_SIZE

            canvas.save()
            if (layer.rotation != 0f) canvas.rotate(layer.rotation, cx, layer.y * CANVAS_SIZE)
            for (line in lines) {
                if (layer.strokeWidth > 0f) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = layer.strokeWidth
                    paint.strokeJoin = Paint.Join.ROUND
                    paint.color = layer.strokeColor
                    canvas.drawText(line, cx, baseline, paint)
                }
                paint.style = Paint.Style.FILL
                paint.color = layer.color
                canvas.drawText(line, cx, baseline, paint)
                baseline += lineHeight
            }
            canvas.restore()
        }
    }
}
