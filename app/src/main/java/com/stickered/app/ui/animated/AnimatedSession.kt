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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

data class AnimatedUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val durationMs: Long = 0L,
    val trimStart: Long = 0L,
    val trimEnd: Long = 0L,
    val fitMode: StickerEncoder.FitMode = StickerEncoder.FitMode.FIT,
    val margin: Int = 16,
    val thumbs: List<Bitmap> = emptyList(),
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

    init {
        reload()
    }

    fun reload() {
        loadJob?.cancel()
        runCatching { source?.close() }
        source = null
        _state.value = AnimatedUiState(loading = true)
        loadJob = scope.launch {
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
                    fitMode = StickerEncoder.FitMode.FIT,
                    margin = 16,
                )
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
    }

    fun setFit(mode: StickerEncoder.FitMode) {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(fitMode = mode)
    }

    fun setMargin(margin: Int) {
        if (_state.value.encoding) return
        clearResult()
        _state.value = _state.value.copy(margin = margin.coerceIn(0, 96))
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
        _state.value = _state.value.copy(
            encoding = true,
            progress = 0f,
            progressLabel = "Preparing",
            error = null,
        )
        encodeJob = scope.launch {
            try {
                val encoder = AnimatedEncoder(src)
                val result = encoder.encode(
                    AnimatedEncoder.Options(
                        startMs = state.trimStart,
                        endMs = state.trimEnd,
                        fitMode = state.fitMode,
                        margin = state.margin,
                    ),
                ) { fraction, label ->
                    _state.value = _state.value.copy(progress = fraction, progressLabel = label)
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

    fun resetResult() {
        if (_state.value.encoding) return
        clearResult()
    }

    fun close() {
        loadJob?.cancel()
        encodeJob?.cancel()
        runCatching { source?.close() }
        source = null
        // Bitmaps are dropped (not recycled) so a still-running Compose frame cannot hit a recycled bitmap.
    }

    private fun clearResult() {
        _state.value = _state.value.copy(result = null, resultPreview = null, warning = null, error = null)
    }

    private companion object {
        const val MAX_WINDOW_MS = 10_000L
    }
}
