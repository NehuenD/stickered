package com.stickered.app.studio

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder

/**
 * One-tap background removal.
 *
 * Tries ML Kit Subject Segmentation (objects, pets, people; model supplied by Play services)
 * and falls back to the bundled Selfie Segmentation model, which works fully offline.
 */
object CutoutEngine {

    data class Result(
        val alpha: ByteArray,
        val width: Int,
        val height: Int,
        val engine: String,
        val warning: String?,
    )

    suspend fun cutout(bitmap: Bitmap): Result = withContext(Dispatchers.Default) {
        var warning: String? = null

        val subject = runCatching { subjectAlpha(bitmap) }
        val subjectMask = subject.getOrNull()
        if (subjectMask != null && coverage(subjectMask) >= 0.005f) {
            return@withContext Result(subjectMask, bitmap.width, bitmap.height, "Subject AI", null)
        }
        if (subjectMask != null) {
            warning = "No clear subject found"
        } else {
            val message = subject.exceptionOrNull()?.message
            warning = when {
                message == null -> "Subject model unavailable"
                message.contains("download", ignoreCase = true) -> "Subject model is still downloading"
                else -> "Subject model unavailable"
            }
        }

        val selfie = runCatching { selfieAlpha(bitmap) }
        val mask = selfie.getOrNull()
            ?: throw IllegalStateException(
                warning?.let { "$it, and person cutout failed too." }
                    ?: "Background removal failed. Try a clearer photo.",
            )
        if (coverage(mask) < 0.005f) {
            throw IllegalStateException("No foreground subject found. Try a clearer photo or use the eraser.")
        }
        Result(mask, bitmap.width, bitmap.height, "Person cutout (offline)", warning)
    }

    /** Fraction of sampled pixels that are confidently foreground. */
    private fun coverage(alpha: ByteArray): Float {
        if (alpha.isEmpty()) return 0f
        val step = (alpha.size / 6000).coerceAtLeast(1)
        var hits = 0
        var checked = 0
        var index = 0
        while (index < alpha.size) {
            if ((alpha[index].toInt() and 0xFF) > 127) hits++
            checked++
            index += step
        }
        return if (checked == 0) 0f else hits.toFloat() / checked
    }

    private fun subjectAlpha(bitmap: Bitmap): ByteArray? {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundConfidenceMask()
            .build()
        val segmenter = SubjectSegmentation.getClient(options)
        return try {
            val result = Tasks.await(segmenter.process(InputImage.fromBitmap(bitmap, 0)))
            val buffer = result.foregroundConfidenceMask ?: return null
            val n = bitmap.width * bitmap.height
            if (buffer.capacity() < n) return null
            val out = ByteArray(n)
            for (i in 0 until n) {
                val confidence = buffer.get(i).coerceIn(0f, 1f)
                out[i] = (smoothstep(confidence) * 255f).toInt().toByte()
            }
            out
        } finally {
            runCatching { segmenter.close() }
        }
    }

    private fun selfieAlpha(bitmap: Bitmap): ByteArray? {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter = Segmentation.getClient(options)
        return try {
            val mask = Tasks.await(segmenter.process(InputImage.fromBitmap(bitmap, 0)))
            val buffer = mask.buffer.order(ByteOrder.nativeOrder())
            val n = bitmap.width * bitmap.height
            val maskPixels = mask.width * mask.height
            if (maskPixels <= 0) return null
            val out = ByteArray(n)
            for (y in 0 until bitmap.height) {
                val my = (y.toLong() * mask.height / bitmap.height).toInt().coerceIn(0, mask.height - 1)
                for (x in 0 until bitmap.width) {
                    val mx = (x.toLong() * mask.width / bitmap.width).toInt().coerceIn(0, mask.width - 1)
                    val index = (my * mask.width + mx) * 4
                    if (index + 3 >= buffer.capacity()) continue
                    val confidence = buffer.getFloat(index).coerceIn(0f, 1f)
                    out[y * bitmap.width + x] = (smoothstep(confidence) * 255f).toInt().toByte()
                }
            }
            out
        } finally {
            runCatching { segmenter.close() }
        }
    }

    private fun smoothstep(value: Float): Float {
        val t = ((value - 0.22f) / (0.62f - 0.22f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
