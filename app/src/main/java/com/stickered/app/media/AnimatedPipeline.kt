package com.stickered.app.media

import com.stickered.app.data.ANIMATED_LIMIT_BYTES
import com.stickered.app.data.CANVAS_SIZE
import com.stickered.app.data.MAX_ANIMATION_MS
import com.stickered.app.data.MIN_FRAME_MS
import com.stickered.app.studio.ImageOverlay
import com.stickered.app.studio.StickerRenderer
import com.stickered.app.studio.TextLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * Video/GIF -> animated WebP with the spec's adaptive ladder:
 * (15fps,75) -> (12,62) -> (10,50) -> (8,40) -> (8,30), stopping at the first pass under 500 KB.
 */
class AnimatedEncoder(private val source: FrameSource) {

    data class Options(
        val startMs: Long,
        val endMs: Long,
        val fitMode: StickerEncoder.FitMode = StickerEncoder.FitMode.FIT,
        val margin: Int = 16,
        val contentScale: Float = 1f,
        val offsetX: Float = 0f,
        val offsetY: Float = 0f,
        val imageOverlays: List<ImageOverlay> = emptyList(),
        val textLayers: List<TextLayer> = emptyList(),
    )

    data class Result(
        val bytes: ByteArray,
        val fps: Int,
        val quality: Int,
        val frameCount: Int,
        val frameDurationMs: Int,
        val durationMs: Long,
        val overLimit: Boolean,
        val passIndex: Int,
    )

    private data class Pass(val fps: Int, val quality: Int)

    // 15fps/75 -> 12/62 -> 10/50 -> 8/40 -> 8/30
    private val passes = listOf(
        Pass(15, 78),
        Pass(12, 64),
        Pass(10, 52),
        Pass(8, 42),
        Pass(8, 32),
        Pass(8, 24),
    )

    suspend fun encode(
        options: Options,
        onProgress: (fraction: Float, label: String) -> Unit = { _, _ -> },
    ): Result = withContext(Dispatchers.Default) {
        val start = options.startMs.coerceAtLeast(0L)
        val end = options.endMs.coerceIn(start + 120L, MAX_ANIMATION_MS.toLong() + start)
        val duration = (end - start).coerceAtMost(MAX_ANIMATION_MS.toLong())
        val margin = options.margin.coerceIn(0, 200)

        var best: Result? = null

        for ((passIndex, pass) in passes.withIndex()) {
            coroutineContext.ensureActive()

            var frameCount = ((duration / 1000.0) * pass.fps).roundToInt().coerceIn(2, 150)
            var frameDuration = (duration / frameCount).toInt().coerceAtLeast(MIN_FRAME_MS)
            if (frameCount.toLong() * frameDuration > MAX_ANIMATION_MS) {
                frameCount = (MAX_ANIMATION_MS / frameDuration).coerceAtLeast(2)
            }
            // Keep every frame at least 8 ms by capping the frame count.
            if (frameDuration < MIN_FRAME_MS) {
                frameDuration = MIN_FRAME_MS
                frameCount = (duration / MIN_FRAME_MS).toInt().coerceAtLeast(2).coerceAtMost(150)
            }

            val frames = ArrayList<AnimatedWebpWriter.Frame>(frameCount)
            val frameStep = duration.toDouble() / frameCount

            for (i in 0 until frameCount) {
                coroutineContext.ensureActive()
                val time = start + (i * frameStep).toLong()
                val sourceFrame = source.frameAt(time)
                if (sourceFrame == null) {
                    onProgress(
                        (passIndex + i.toFloat() / frameCount) / passes.size,
                        "Reading frame ${i + 1}/$frameCount",
                    )
                    continue
                }
                val rendered = StickerEncoder.fitToCanvas(
                    source = sourceFrame,
                    marginPx = margin,
                    mode = options.fitMode,
                    contentScale = options.contentScale,
                    offsetX = options.offsetX,
                    offsetY = options.offsetY,
                )
                if (rendered !== sourceFrame) sourceFrame.recycle()
                if (options.imageOverlays.isNotEmpty() || options.textLayers.isNotEmpty()) {
                    StickerRenderer.drawOverlays(
                        canvas = android.graphics.Canvas(rendered),
                        images = options.imageOverlays,
                        texts = options.textLayers,
                    )
                }

                val encoded = StickerEncoder.encodeAnimationFrame(rendered, pass.quality)
                rendered.recycle()
                if (encoded == null) continue
                val payload = AnimatedWebpWriter.extractFramePayload(encoded) ?: continue
                frames += AnimatedWebpWriter.Frame(payload, frameDuration)

                onProgress(
                    (passIndex + (i + 1f) / frameCount) / passes.size,
                    "Pass ${passIndex + 1}/${passes.size} \u00b7 ${pass.fps} fps \u00b7 frame ${i + 1}/$frameCount",
                )
            }

            if (frames.size < 2) {
                continue
            }

            val muxed = AnimatedWebpWriter.mux(
                width = CANVAS_SIZE,
                height = CANVAS_SIZE,
                frames = frames,
                loopCount = 0,
                hasAlpha = true,
            )
            val info = inspectWebp(muxed)
            if (info == null || info.width != CANVAS_SIZE || info.height != CANVAS_SIZE || info.frameCount < 2) {
                continue
            }

            val result = Result(
                bytes = muxed,
                fps = pass.fps,
                quality = pass.quality,
                frameCount = frames.size,
                frameDurationMs = frameDuration,
                durationMs = frames.size.toLong() * frameDuration,
                overLimit = muxed.size > ANIMATED_LIMIT_BYTES,
                passIndex = passIndex,
            )
            if (best == null || result.bytes.size < best!!.bytes.size) best = result
            if (!result.overLimit) return@withContext result
        }

        best ?: throw IllegalStateException("Could not encode any frames from this media")
    }
}
