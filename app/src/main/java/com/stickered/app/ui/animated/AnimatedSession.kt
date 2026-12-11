package com.stickered.app.ui.animated

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.stickered.app.data.PackRepository
import com.stickered.app.data.StickerPack
import com.stickered.app.media.AnimatedEncoder
import com.stickered.app.media.FrameSource
import com.stickered.app.media.FrameSourceFactory
import com.stickered.app.media.ImageOps
import com.stickered.app.media.StickerEncoder
import com.stickered.app.studio.ImageOverlay
import com.stickered.app.studio.StickerRenderer
import com.stickered.app.studio.StickerDraftFactory
import com.stickered.app.studio.TextLayer
import com.stickered.app.studio.textLayerDefaultSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import java.util.UUID

data class AnimatedUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val durationMs: Long = 0L,
    val trimStart: Long = 0L,
    val trimEnd: Long = 0L,
    val fitMode: StickerEncoder.FitMode = StickerEncoder.FitMode.FIT,
    val margin: Int = 16,
    val contentScale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val previewOffsetX: Float = 0f,
    val previewOffsetY: Float = 0f,
    val previewScale: Float = 1f,
    val imageOverlays: List<ImageOverlay> = emptyList(),
    val textLayers: List<TextLayer> = emptyList(),
    val selectedImageId: String? = null,
    val selectedTextId: String? = null,
    val overlayLoading: Boolean = false,
    val thumbs: List<Bitmap> = emptyList(),
    val previewFrames: List<Bitmap> = emptyList(),
    val previewLoading: Boolean = false,
    val estimatedBytes: Long = 0L,
    val encoding: Boolean = false,
    val progress: Float = 0f,
    val progressLabel: String = "",
    val result: AnimatedEncoder.Result? = null,
    val resultPreview: Bitmap? = null,
    val warning: String? = null,
) {
    val selectedMs: Long get() = (trimEnd - trimStart).coerceAtLeast(0L)
    val selectedImage: ImageOverlay? get() = imageOverlays.firstOrNull { it.id == selectedImageId }
    val selectedText: TextLayer? get() = textLayers.firstOrNull { it.id == selectedTextId }
    val hasSelection: Boolean get() = selectedImageId != null || selectedTextId != null
}

class AnimatedSession(
    private val scope: CoroutineScope,
    private val context: Context,
    private val uri: Uri,
    private val mimeType: String,
    val packId: String,
    val packName: String,
    private val repository: PackRepository,
    private val defaultEmoji: String,
) {

    private val _state = MutableStateFlow(AnimatedUiState())
    val state: StateFlow<AnimatedUiState> = _state.asStateFlow()

    private var source: FrameSource? = null
    private var loadJob: Job? = null
    private var encodeJob: Job? = null
    private var previewJob: Job? = null
    private var previewGeneration = 0
    private var estimateJob: Job? = null
    private var estimateGeneration = 0
    private val sourceMutex = Mutex()

    init {
        reload()
    }

    fun reload() {
        loadJob?.cancel()
        encodeJob?.cancel()
        previewJob?.cancel()
        val oldSource = source
        source = null
        _state.value = AnimatedUiState(loading = true)
        loadJob = scope.launch {
            sourceMutex.withLock {
                runCatching { oldSource?.close() }
            }
            try {
                val opened = withContext(Dispatchers.IO) {
                    FrameSourceFactory.open(context, uri, mimeType)
                }
                runCatching { source?.close() }
                source = opened
                val duration = opened.durationMs.coerceAtLeast(200L)
                val times = listOf(0.0, 0.25, 0.5, 0.75, 1.0).map { (duration * it).toLong() }
                val thumbs = withContext(Dispatchers.Default) {
                    times.mapNotNull { time ->
                        val frame = opened.frameAt(time) ?: return@mapNotNull null
                        val scaled = StickerDraftFactory.downscale(frame, 220)
                        if (scaled !== frame) frame.recycle()
                        scaled
                    }
                }
                _state.value = AnimatedUiState(
                    loading = false,
                    durationMs = duration,
                    trimStart = 0L,
                    trimEnd = minOf(duration, 3000L).coerceAtLeast(minOf(duration, 400L)),
                    thumbs = thumbs,
                    previewFrames = thumbs,
                    fitMode = StickerEncoder.FitMode.FIT,
                    margin = 16,
                )
                schedulePreview(immediate = true)
                scheduleEstimate()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _state.value = AnimatedUiState(
                    loading = false,
                    error = t.message ?: "Could not read this media",
                )
            }
        }
    }

    fun setTrim(start: Long, end: Long) {
        val state = _state.value
        if (state.encoding) return
        val duration = state.durationMs
        var s = start.coerceIn(0L, (duration - 150L).coerceAtLeast(0L))
        val lowestEnd = (s + 150L).coerceAtMost(duration)
        var e = end.coerceIn(lowestEnd, duration)
        if (e - s > MAX_WINDOW_MS) {
            e = s + MAX_WINDOW_MS
        }
        if (e > duration) {
            e = duration
            s = (e - MAX_WINDOW_MS).coerceAtLeast(0L)
        }
        clearResult()
        _state.value = _state.value.copy(trimStart = s, trimEnd = e)
        schedulePreview()
        scheduleEstimate()
    }

    fun setFit(mode: StickerEncoder.FitMode) {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(fitMode = mode)
        schedulePreview()
        scheduleEstimate()
    }

    fun setMargin(margin: Int) {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(margin = margin.coerceIn(0, 96))
        schedulePreview()
        scheduleEstimate()
    }

    fun setContentScale(scale: Float) {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(contentScale = scale.coerceIn(0.4f, 3f))
        schedulePreview()
        scheduleEstimate()
    }

    fun panBase(deltaX: Float, deltaY: Float) {
        if (_state.value.encoding) return
        clearResult()
        val state = _state.value
        val nextX = (state.offsetX + deltaX).coerceIn(-320f, 320f)
        val nextY = (state.offsetY + deltaY).coerceIn(-320f, 320f)
        _state.value = state.copy(offsetX = nextX, offsetY = nextY)
        schedulePreview()
        scheduleEstimate()
    }

    fun resetFraming() {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(
            fitMode = StickerEncoder.FitMode.FIT,
            margin = 16,
            contentScale = 1f,
            offsetX = 0f,
            offsetY = 0f,
        )
        schedulePreview()
        scheduleEstimate()
    }

    fun centerBase() {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(offsetX = 0f, offsetY = 0f)
        schedulePreview()
        scheduleEstimate()
    }

    fun fillFrame() {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(
            fitMode = StickerEncoder.FitMode.CROP,
            margin = 0,
            contentScale = 1f,
            offsetX = 0f,
            offsetY = 0f,
        )
        schedulePreview()
        scheduleEstimate()
    }

    fun clearSelection() {
        _state.value = _state.value.copy(selectedImageId = null, selectedTextId = null)
    }

    fun selectImage(id: String) {
        _state.value = _state.value.copy(selectedImageId = id, selectedTextId = null)
    }

    fun selectText(id: String) {
        _state.value = _state.value.copy(selectedTextId = id, selectedImageId = null)
    }

    fun addText(defaultText: String) {
        clearResult()
        val layer = TextLayer(
            id = UUID.randomUUID().toString(),
            text = defaultText,
            x = 0.5f,
            y = 0.5f,
            sizePx = textLayerDefaultSize(defaultText),
            color = 0xFFFFFFFF.toInt(),
            strokeColor = 0xFF171614.toInt(),
            strokeWidth = 6f,
        )
        _state.value = _state.value.copy(
            textLayers = _state.value.textLayers + layer,
            selectedTextId = layer.id,
            selectedImageId = null,
        )
        scheduleEstimate()
    }

    fun addEmoji(emoji: String) {
        clearResult()
        val layer = TextLayer(
            id = UUID.randomUUID().toString(),
            text = emoji,
            x = 0.5f,
            y = 0.5f,
            sizePx = 150f,
            color = 0xFFFFFFFF.toInt(),
            strokeWidth = 0f,
            bold = false,
        )
        _state.value = _state.value.copy(
            textLayers = _state.value.textLayers + layer,
            selectedTextId = layer.id,
            selectedImageId = null,
        )
        scheduleEstimate()
    }

    fun updateTextLayer(layer: TextLayer) {
        clearResult()
        _state.value = _state.value.copy(
            textLayers = _state.value.textLayers.map { if (it.id == layer.id) layer else it },
        )
        scheduleEstimate()
    }

    fun deleteTextLayer(id: String) {
        clearResult()
        _state.value = _state.value.copy(
            textLayers = _state.value.textLayers.filterNot { it.id == id },
            selectedTextId = null,
        )
        scheduleEstimate()
    }

    fun addImageOverlay(uri: Uri) {
        clearResult()
        scope.launch {
            _state.value = _state.value.copy(overlayLoading = true)
            try {
                val bitmap = withContext(Dispatchers.IO) { ImageOps.loadBitmap(context, uri, 700) }
                val layer = ImageOverlay(id = UUID.randomUUID().toString(), bitmap = bitmap)
                _state.value = _state.value.copy(
                    imageOverlays = _state.value.imageOverlays + layer,
                    selectedImageId = layer.id,
                    selectedTextId = null,
                    overlayLoading = false,
                )
                scheduleEstimate()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _state.value = _state.value.copy(
                    overlayLoading = false,
                    error = "Could not open that image: ${t.message ?: "unknown error"}",
                )
            }
        }
    }

    fun updateImageOverlay(layer: ImageOverlay) {
        clearResult()
        _state.value = _state.value.copy(
            imageOverlays = _state.value.imageOverlays.map { if (it.id == layer.id) layer else it },
        )
        scheduleEstimate()
    }

    fun deleteImageOverlay(id: String) {
        clearResult()
        _state.value = _state.value.copy(
            imageOverlays = _state.value.imageOverlays.filterNot { it.id == id },
            selectedImageId = null,
        )
        scheduleEstimate()
    }

    fun nudgeSelectedLayer(deltaX: Float, deltaY: Float) {
        val state = _state.value
        val dx = deltaX / 512f
        val dy = deltaY / 512f
        val image = state.selectedImage
        val text = state.selectedText
        when {
            image != null -> updateImageOverlay(
                image.copy(
                    centerX = (image.centerX + dx).coerceIn(0f, 1f),
                    centerY = (image.centerY + dy).coerceIn(0f, 1f),
                ),
            )
            text != null -> updateTextLayer(
                text.copy(
                    x = (text.x + dx).coerceIn(0f, 1f),
                    y = (text.y + dy).coerceIn(0f, 1f),
                ),
            )
            else -> panBase(deltaX, deltaY)
        }
    }

    fun transformPreview(deltaX: Float, deltaY: Float, zoom: Float) {
        if (_state.value.encoding) return
        val state = _state.value
        val zoomFactor = zoom.coerceIn(0.5f, 2f)
        val image = state.selectedImage
        val text = state.selectedText
        when {
            image != null -> {
                updateImageOverlay(
                    image.copy(
                        centerX = (image.centerX + deltaX / 512f).coerceIn(0f, 1f),
                        centerY = (image.centerY + deltaY / 512f).coerceIn(0f, 1f),
                        scale = (image.scale * zoomFactor).coerceIn(0.08f, 2.5f),
                    ),
                )
            }
            text != null -> {
                updateTextLayer(
                    text.copy(
                        x = (text.x + deltaX / 512f).coerceIn(0f, 1f),
                        y = (text.y + deltaY / 512f).coerceIn(0f, 1f),
                        sizePx = (text.sizePx * zoomFactor).coerceIn(12f, 280f),
                    ),
                )
            }
            else -> {
                clearResult()
                _state.value = state.copy(
                    offsetX = (state.offsetX + deltaX).coerceIn(-320f, 320f),
                    offsetY = (state.offsetY + deltaY).coerceIn(-320f, 320f),
                    contentScale = (state.contentScale * zoomFactor).coerceIn(0.4f, 3f),
                )
                schedulePreview()
                scheduleEstimate()
            }
        }
    }

    fun encode() {
        val src = source ?: return
        val state = _state.value
        if (state.encoding || state.loading) return
        if (state.selectedMs < 150L) {
            _state.value = state.copy(error = "Select at least a fraction of a second")
            return
        }
        clearResult()
        previewJob?.cancel()
        estimateJob?.cancel()
        _state.value = _state.value.copy(
            encoding = true,
            progress = 0f,
            progressLabel = "Preparing",
            error = null,
        )
        encodeJob = scope.launch {
            try {
                val encoder = AnimatedEncoder(src)
                val result = sourceMutex.withLock {
                    encoder.encode(
                        AnimatedEncoder.Options(
                            startMs = state.trimStart,
                            endMs = state.trimEnd,
                            fitMode = state.fitMode,
                            margin = state.margin,
                            contentScale = state.contentScale,
                            offsetX = state.offsetX,
                            offsetY = state.offsetY,
                            imageOverlays = state.imageOverlays,
                            textLayers = state.textLayers,
                        ),
                    ) { fraction, label ->
                        _state.value = _state.value.copy(progress = fraction, progressLabel = label)
                    }
                }
                val preview = withContext(Dispatchers.Default) { StickerEncoder.decode(result.bytes) }
                _state.value = _state.value.copy(
                    encoding = false,
                    progress = 1f,
                    progressLabel = "Done",
                    result = result,
                    resultPreview = preview,
                    warning = if (result.overLimit) {
                        "Still over 500 KB. Trim a shorter window or crop harder."
                    } else {
                        null
                    },
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _state.value = _state.value.copy(
                    encoding = false,
                    error = t.message ?: "Encoding failed",
                )
            }
        }
    }

    suspend fun addToPack(): Result<StickerPack> = runCatching {
        val result = _state.value.result ?: throw IllegalStateException("Encode the clip first")
        if (result.overLimit) throw IllegalStateException("This animation is still over 500 KB")
        repository.addSticker(packId, result.bytes, listOf(defaultEmoji), "")
    }

    // ------------------------------------------------------------------ live preview + size estimate

    private fun schedulePreview(immediate: Boolean = false) {
        previewJob?.cancel()
        val generation = ++previewGeneration
        previewJob = scope.launch {
            if (!immediate) delay(300)
            val snapshot = _state.value
            val src = source ?: return@launch
            if (snapshot.selectedMs < 150L) return@launch
            _state.value = _state.value.copy(previewLoading = true)
            try {
                val frames = withContext(Dispatchers.Default) { buildPreview(src, snapshot) }
                if (generation != previewGeneration) return@launch
                _state.value = _state.value.copy(
                    previewFrames = frames,
                    previewLoading = false,
                    previewOffsetX = snapshot.offsetX,
                    previewOffsetY = snapshot.offsetY,
                    previewScale = snapshot.contentScale,
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                if (generation == previewGeneration) {
                    _state.value = _state.value.copy(previewLoading = false)
                }
            }
        }
    }

    private suspend fun buildPreview(source: FrameSource, state: AnimatedUiState): List<Bitmap> =
        sourceMutex.withLock {
            val duration = state.selectedMs
            val frames = ArrayList<Bitmap>(PREVIEW_FRAMES)
            for (index in 0 until PREVIEW_FRAMES) {
                currentCoroutineContext().ensureActive()
                val time = state.trimStart + duration * index / PREVIEW_FRAMES
                val frame = source.frameAt(time) ?: continue
                val rendered = StickerEncoder.fitToCanvas(
                    source = frame,
                    marginPx = state.margin,
                    mode = state.fitMode,
                    contentScale = state.contentScale,
                    offsetX = state.offsetX,
                    offsetY = state.offsetY,
                )
                if (rendered !== frame) frame.recycle()
                val scaled = Bitmap.createScaledBitmap(rendered, PREVIEW_SIZE, PREVIEW_SIZE, true)
                rendered.recycle()
                frames += scaled
            }
            frames
        }

    private fun scheduleEstimate() {
        estimateJob?.cancel()
        val generation = ++estimateGeneration
        estimateJob = scope.launch {
            delay(400)
            val snapshot = _state.value
            val src = source ?: return@launch
            if (snapshot.selectedMs < 150L) return@launch
            try {
                val estimate = withContext(Dispatchers.Default) { buildEstimate(src, snapshot) }
                if (generation != estimateGeneration) return@launch
                _state.value = _state.value.copy(estimatedBytes = estimate)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }
    }

    private suspend fun buildEstimate(source: FrameSource, state: AnimatedUiState): Long =
        sourceMutex.withLock {
            val samples = ArrayList<Int>(6)
            val targetFrames = ((state.selectedMs / 1000.0) * 15).roundToInt().coerceAtLeast(2)
            val sampleCount = 5
            for (index in 0 until sampleCount) {
                currentCoroutineContext().ensureActive()
                val time = state.trimStart + state.selectedMs * index / sampleCount
                val frame = source.frameAt(time) ?: continue
                val rendered = StickerEncoder.fitToCanvas(
                    source = frame,
                    marginPx = state.margin,
                    mode = state.fitMode,
                    contentScale = state.contentScale,
                    offsetX = state.offsetX,
                    offsetY = state.offsetY,
                )
                if (rendered !== frame) frame.recycle()
                StickerRenderer.drawOverlays(
                    canvas = android.graphics.Canvas(rendered),
                    images = state.imageOverlays,
                    texts = state.textLayers,
                )
                StickerEncoder.encodeAnimationFrame(rendered, 78)?.let { samples += it.size }
                rendered.recycle()
            }
            val average = if (samples.isEmpty()) 0.0 else samples.average()
            if (average <= 0.0) 0L else (average * targetFrames).toLong() + 4096L
        }

    fun resetResult() {
        if (_state.value.encoding) return
        clearResult()
    }

    fun close() {
        loadJob?.cancel()
        encodeJob?.cancel()
        previewJob?.cancel()
        estimateJob?.cancel()
        val oldSource = source
        source = null
        scope.launch {
            sourceMutex.withLock {
                runCatching { oldSource?.close() }
            }
        }
        // Bitmaps are dropped (not recycled) so a still-running Compose frame cannot hit a recycled bitmap.
    }

    private fun clearResult() {
        _state.value = _state.value.copy(result = null, resultPreview = null, warning = null, error = null)
    }

    private companion object {
        const val MAX_WINDOW_MS = 10_000L
        const val PREVIEW_SIZE = 220
        const val PREVIEW_FRAMES = 30
    }
}
