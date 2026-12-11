package com.stickered.app.ui.animated

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.stickered.app.data.PackRepository
import com.stickered.app.data.StickerPack
import com.stickered.app.media.AnimatedEncoder
import com.stickered.app.media.FrameSource
import com.stickered.app.media.FrameSourceFactory
import com.stickered.app.media.StickerEncoder
import com.stickered.app.studio.StickerDraftFactory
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

data class AnimatedUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val durationMs: Long = 0L,
    val trimStart: Long = 0L,
    val trimEnd: Long = 0L,
    val fitMode: StickerEncoder.FitMode = StickerEncoder.FitMode.FIT,
    val margin: Int = 16,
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
    }

    fun setFit(mode: StickerEncoder.FitMode) {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(fitMode = mode)
        schedulePreview()
    }

    fun setMargin(margin: Int) {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(margin = margin.coerceIn(0, 96))
        schedulePreview()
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
                val result = withContext(Dispatchers.Default) { buildPreview(src, snapshot) }
                if (generation != previewGeneration) return@launch
                _state.value = _state.value.copy(
                    previewFrames = result.frames,
                    estimatedBytes = result.estimateBytes,
                    previewLoading = false,
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                if (generation == previewGeneration) {
                    _state.value = _state.value.copy(previewLoading = false)
                }
            }
        }
    }

    private data class PreviewResult(val frames: List<Bitmap>, val estimateBytes: Long)

    private suspend fun buildPreview(source: FrameSource, state: AnimatedUiState): PreviewResult =
        sourceMutex.withLock {
            val duration = state.selectedMs
            val frameCount = PREVIEW_FRAMES
            val frames = ArrayList<Bitmap>(frameCount)
            val sampleBytes = ArrayList<Int>(8)
            val targetFrames = ((duration / 1000.0) * 15).roundToInt().coerceAtLeast(2)

            for (index in 0 until frameCount) {
                currentCoroutineContext().ensureActive()
                val time = state.trimStart + duration * index / frameCount
                val frame = source.frameAt(time) ?: continue
                val rendered = StickerEncoder.fitToCanvas(
                    source = frame,
                    marginPx = state.margin,
                    mode = state.fitMode,
                )
                if (rendered !== frame) frame.recycle()
                if (index % 6 == 0) {
                    StickerEncoder.encodeAnimationFrame(rendered, 78)?.let { sampleBytes += it.size }
                }
                val scaled = Bitmap.createScaledBitmap(rendered, PREVIEW_SIZE, PREVIEW_SIZE, true)
                rendered.recycle()
                frames += scaled
            }

            val average = if (sampleBytes.isEmpty()) 0.0 else sampleBytes.average()
            val estimate = if (average <= 0.0) 0L else (average * targetFrames).toLong() + 4096L
            PreviewResult(frames, estimate)
        }

    fun resetResult() {
        if (_state.value.encoding) return
        clearResult()
    }

    fun close() {
        loadJob?.cancel()
        encodeJob?.cancel()
        previewJob?.cancel()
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
