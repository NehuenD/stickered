package com.stickered.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.IOException

/** EXIF-aware bitmap loading and simple pixel transforms for the studio. */
object ImageOps {

    fun loadBitmap(context: Context, uri: Uri, maxDimension: Int = 1280): Bitmap {
        val resolver = context.contentResolver

        // Bounds pass: decodeStream intentionally returns null with inJustDecodeBounds,
        // so only a missing stream / missing dimensions is an error.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri) ?: throw IOException("Cannot open image")
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }

        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) throw IOException("Unsupported image format")

        var sample = 1
        while (longest / (sample * 2) >= maxDimension) sample *= 2

        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = try {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: throw IOException("Cannot decode image")
        } catch (e: IOException) {
            throw e
        } catch (t: Throwable) {
            throw IOException("Cannot decode image", t)
        }
        if (decoded.width <= 0 || decoded.height <= 0) throw IOException("Cannot decode image")

        val rotated = applyExif(context, uri, decoded)
        val dims = maxOf(rotated.width, rotated.height)
        if (dims <= maxDimension) return rotated
        val ratio = maxDimension.toFloat() / dims.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            rotated,
            (rotated.width * ratio).toInt().coerceAtLeast(1),
            (rotated.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== rotated) rotated.recycle()
        return scaled
    }

    private fun applyExif(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f); matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f); matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return bitmap
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun flip(bitmap: Bitmap, horizontal: Boolean): Bitmap {
        val matrix = Matrix().apply { postScale(if (horizontal) -1f else 1f, if (horizontal) 1f else -1f) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** Crops away fully transparent borders; useful after background removal. */
    fun trimTransparent(bitmap: Bitmap, padding: Int = 4, threshold: Int = 8): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 1 || h <= 1) return bitmap
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val alpha = (pixels[row + x] ushr 24) and 0xFF
                if (alpha > threshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return bitmap
        if (minX == 0 && minY == 0 && maxX == w - 1 && maxY == h - 1) return bitmap

        val left = (minX - padding).coerceAtLeast(0)
        val top = (minY - padding).coerceAtLeast(0)
        val right = (maxX + padding + 1).coerceAtMost(w)
        val bottom = (maxY + padding + 1).coerceAtMost(h)
        return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
    }

    fun toPixels(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels
    }

    fun fromPixels(pixels: IntArray, width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}
