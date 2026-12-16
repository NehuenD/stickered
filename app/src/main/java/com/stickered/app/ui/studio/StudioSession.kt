package com.stickered.app.ui.studio

import android.graphics.Bitmap
import com.stickered.app.data.ANIMATED_LIMIT_BYTES
import com.stickered.app.data.AppSettings
import com.stickered.app.data.PackRepository
import com.stickered.app.data.PackType
import com.stickered.app.data.STATIC_LIMIT_BYTES
import com.stickered.app.data.StickerPack
import com.stickered.app.media.ImageOps
import com.stickered.app.media.StickerEncoder
import com.stickered.app.studio.CutoutEngine
import com.stickered.app.studio.StickerDraftFactory
import com.stickered.app.studio.StickerRenderer
import com.stickered.app.studio.StudioDraft
import com.stickered.app.studio.StudioStyle
import com.stickered.app.studio.TextLayer
import com.stickered.app.studio.textLayerDefaultSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max

enum class StudioTool { CUTOUT, OUTLINE, TEXT, ADJUST }

data class StudioUiState(
    val draft: StudioDraft,
    val style: StudioStyle,
    val preview: Bitmap? = null,
    val tool: StudioTool = StudioTool.CUTOUT,
    val busyLabel: String? = null,
    val engineLabel: String? = null,
    val estimatedBytes: Int = 0,
    val brushRadius: Int = 26,
    val brushRestore: Boolean = false,
    val selectedTextId: String? = null,
    val revision: Int = 0,
    val dirty: Boolean = false,
) {
    val selectedText: TextLayer? get() = style.textLayers.firstOrNull { it.id == selectedTextId }
}

/**
 * One editing session. Owned by AppViewModel so it survives rotation and is released
 * deterministically when the studio closes (bitmaps are recycled).
 */
class StudioSession(
    private val scope: CoroutineScope,
    private val repository: PackRepository,
    val packId: String,
    private val packType: PackType,
    seed: Bitmap,
    private val replaceStickerId: String?,
    private val preserveEmojis: List<String>,
    private val preserveAccessibility: String,
    defaults: AppSettings,
    private val defaultEmoji: String = "\uD83D\uDE42",
) {

    private val initialDraft: StudioDraft
    private val initialStyle: StudioStyle
    private var renderJob: Job? = null
    private var renderGeneration = 0
    private var estimateJob: Job? = null
    private var estimateGeneration = 0
    private val artMutex = Mutex()
    private var cachedArt: Bitmap? = null
    private var cachedArtKey: String? = null

    init {
        val working = StickerDraftFactory.downscale(seed, StudioDraft.MAX_WORKING_DIMENSION)
        initialDraft = StudioDraft.fromPixels(
            width = working.width,
            height = working.height,
            pixels = ImageOps.toPixels(working),
        )
        initialStyle = StudioStyle(
            margin = defaults.marginSafe,
            fitMode = StickerEncoder.FitMode.FIT,
            outlineEnabled = defaults.outlineEnabled,
            outlineWidth = defaults.outlineSafe,
            outlineColor = defaults.outlineColor.toInt(),
        )
    }

    private val _state = MutableStateFlow(StudioUiState(draft = initialDraft, style = initialStyle))
    val state: StateFlow<StudioUiState> = _state.asStateFlow()

    val limitBytes: Int
        get() = if (packType == PackType.ANIMATED) ANIMATED_LIMIT_BYTES else STATIC_LIMIT_BYTES

    init {
        schedulePreview(immediate = true)
        scheduleEstimate(immediate = true)
    }

    fun setTool(tool: StudioTool) {
        _state.value = _state.value.copy(tool = tool)
    }

    fun setBrushRestore(restore: Boolean) {
        _state.value = _state.value.copy(brushRestore = restore)
    }

    fun setBrushRadius(radius: Int) {
        _state.value = _state.value.copy(brushRadius = radius.coerceIn(6, 90))
    }

    fun updateStyle(transform: (StudioStyle) -> StudioStyle) {
        _state.value = _state.value.copy(style = transform(_state.value.style), dirty = true)
        schedulePreview()
        scheduleEstimate()
    }

    fun rotateClockwise() {
        _state.value = _state.value.copy(
            draft = _state.value.draft.rotatedClockwise(),
            dirty = true,
            revision = _state.value.revision + 1,
        )
        schedulePreview()
        scheduleEstimate()
    }

    fun flipHorizontal() {
        _state.value = _state.value.copy(
            draft = _state.value.draft.flippedHorizontally(),
            dirty = true,
            revision = _state.value.revision + 1,
        )
        schedulePreview()
        scheduleEstimate()
    }

    fun resetMask() {
        _state.value.draft.manualMask.fill(0)
        _state.value = _state.value.copy(revision = _state.value.revision + 1, dirty = true)
        schedulePreview()
        scheduleEstimate()
    }

    fun clearCutout() {
        val draft = _state.value.draft
        _state.value = _state.value.copy(
            draft = StudioDraft(width = draft.width, height = draft.height, pixels = draft.pixels),
            engineLabel = null,
            dirty = true,
            revision = _state.value.revision + 1,
        )
        schedulePreview()
        scheduleEstimate()
    }

    fun paint(normalizedX: Float, normalizedY: Float, restore: Boolean) {
        val state = _state.value
        val draft = state.draft
        val radius = (state.brushRadius / 512f) * max(draft.width, draft.height)
        val cx = normalizedX * draft.width
        val cy = normalizedY * draft.height
        val value: Byte = if (restore) 2 else 1
        val r = radius.toInt().coerceAtLeast(2)
        val left = (cx - r).toInt().coerceAtLeast(0)
        val right = (cx + r).toInt().coerceAtMost(draft.width - 1)
        val top = (cy - r).toInt().coerceAtLeast(0)
        val bottom = (cy + r).toInt().coerceAtMost(draft.height - 1)
        val rSquared = (r * r).toFloat()
        for (y in top..bottom) {
            for (x in left..right) {
                val dx = x - cx
                val dy = y - cy
                if (dx * dx + dy * dy <= rSquared) {
                    draft.manualMask[y * draft.width + x] = value
                }
            }
        }
        _state.value = state.copy(revision = state.revision + 1, dirty = true)
        schedulePreview()
        scheduleEstimate()
    }

    fun applyCutout() {
        val snapshot = _state.value
        if (snapshot.busyLabel != null) return
        scope.launch {
            _state.value = _state.value.copy(busyLabel = "Finding the subject\u2026")
            val source = withContext(Dispatchers.Default) {
                ImageOps.fromPixels(snapshot.draft.pixels, snapshot.draft.width, snapshot.draft.height)
            }
            try {
                val result = withContext(Dispatchers.Default) { CutoutEngine.cutout(source) }
                val draft = snapshot.draft
                _state.value = _state.value.copy(
                    draft = StudioDraft(
                        width = draft.width,
                        height = draft.height,
                        pixels = draft.pixels,
                        cutoutAlpha = result.alpha,
                    ),
                    engineLabel = result.engine + (result.warning?.let { " \u00b7 $it" } ?: ""),
                    busyLabel = null,
                    dirty = true,
                    revision = _state.value.revision + 1,
                )
            } catch (t: Throwable) {
                _state.value = _state.value.copy(
                    busyLabel = null,
                    engineLabel = t.message ?: "Cutout failed",
                )
            } finally {
                if (!source.isRecycled) source.recycle()
            }
            schedulePreview()
        scheduleEstimate()
        }
    }

    fun addText(defaultText: String = "Your text") {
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
            style = _state.value.style.copy(textLayers = _state.value.style.textLayers + layer),
            selectedTextId = layer.id,
            tool = StudioTool.TEXT,
            dirty = true,
        )
        schedulePreview(immediate = true)
        scheduleEstimate()
    }

    fun updateText(layer: TextLayer) {
        _state.value = _state.value.copy(
            style = _state.value.style.copy(
                textLayers = _state.value.style.textLayers.map { if (it.id == layer.id) layer else it },
            ),
            dirty = true,
        )
        schedulePreview(immediate = true)
        scheduleEstimate()
    }

    fun selectText(id: String?) {
        _state.value = _state.value.copy(selectedTextId = id)
    }

    fun deleteText(id: String) {
        _state.value = _state.value.copy(
            style = _state.value.style.copy(textLayers = _state.value.style.textLayers.filterNot { it.id == id }),
            selectedTextId = null,
            dirty = true,
        )
        schedulePreview(immediate = true)
        scheduleEstimate()
    }

    fun moveSelectedText(x: Float, y: Float) {
        val layer = _state.value.selectedText ?: return
        updateText(layer.copy(x = x.coerceIn(0.04f, 0.96f), y = y.coerceIn(0.06f, 0.94f)))
    }

    fun resetAdjustments() {
        _state.value = _state.value.copy(
            style = _state.value.style.copy(
                margin = 16,
                fitMode = StickerEncoder.FitMode.FIT,
                contentScale = 1f,
                offsetX = 0f,
                offsetY = 0f,
                trimEdges = false,
            ),
            dirty = true,
        )
        schedulePreview()
        scheduleEstimate()
    }

    suspend fun save(): Result<StickerPack> = runCatching {
        if (packType == PackType.ANIMATED) {
            throw IllegalArgumentException("Animated packs need video stickers, not still images")
        }
        val snapshot = _state.value
        val rendered = withContext(Dispatchers.Default) {
            StickerRenderer.compose(snapshot.draft, snapshot.style)
        }
        val bytes = try {
            withContext(Dispatchers.Default) { StickerEncoder.encodeStatic(rendered) }
        } finally {
            rendered.recycle()
        }
        val emojis = preserveEmojis.ifEmpty { listOf(defaultEmoji) }
        withContext(Dispatchers.IO) {
            if (replaceStickerId != null) {
                repository.replaceStickerBytes(packId, replaceStickerId, bytes)
            } else {
                repository.addSticker(packId, bytes, emojis, preserveAccessibility)
            }
        }
    }

    fun close() {
        renderJob?.cancel()
        estimateJob?.cancel()
    }

    /** Redraws the preview. Text-only edits hit the cached artwork and finish almost instantly. */
    private fun schedulePreview(immediate: Boolean = false) {
        renderJob?.cancel()
        val generation = ++renderGeneration
        renderJob = scope.launch {
            delay(if (immediate) 8L else 70L)
            val snapshot = _state.value
            val art = ensureArtwork(snapshot)
            val bitmap = withContext(Dispatchers.Default) {
                StickerRenderer.copyWithText(art, snapshot.style.textLayers)
            }
            if (generation != renderGeneration) return@launch
            _state.value = _state.value.copy(preview = bitmap)
        }
    }

    /** Size readout is intentionally debounced: WebP compression is far heavier than drawing. */
    private fun scheduleEstimate(immediate: Boolean = false) {
        estimateJob?.cancel()
        val generation = ++estimateGeneration
        estimateJob = scope.launch {
            delay(if (immediate) 0L else 450L)
            val snapshot = _state.value
            val art = ensureArtwork(snapshot)
            val full = withContext(Dispatchers.Default) {
                StickerRenderer.copyWithText(art, snapshot.style.textLayers)
            }
            val size = withContext(Dispatchers.Default) {
                StickerEncoder.quickSizeEstimate(full)
            }
            full.recycle()
            if (generation != estimateGeneration) return@launch
            _state.value = _state.value.copy(estimatedBytes = size)
        }
    }

    private fun artworkKey(snapshot: StudioUiState): String {
        val s = snapshot.style
        return "${snapshot.revision}|${s.margin}|${s.fitMode}|${s.contentScale}|${s.offsetX}|${s.offsetY}|" +
            "${s.trimEdges}|${s.outlineEnabled}|${s.outlineWidth}|${s.outlineColor}|" +
            "${s.shadowEnabled}|${s.shadowColor}|${s.shadowOffset}"
    }

    /** Cached 512 artwork without text; rebuilt only when pixels or non-text style change. */
    private suspend fun ensureArtwork(snapshot: StudioUiState): Bitmap = artMutex.withLock {
        val key = artworkKey(snapshot)
        val existing = cachedArt
        if (existing != null && cachedArtKey == key && !existing.isRecycled) {
            existing
        } else {
            val art = withContext(Dispatchers.Default) {
                StickerRenderer.composeArtwork(snapshot.draft, snapshot.style)
            }
            // Only cache if this artwork still matches the current state; a stale job finishing
            // late must never overwrite newer base artwork for subsequent text edits.
            if (artworkKey(_state.value) == key) {
                cachedArt = art
                cachedArtKey = key
            }
            art
        }
    }
}
