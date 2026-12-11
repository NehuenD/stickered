package com.stickered.app.ui.animated

import com.stickered.app.ui.i18n.AppText
import com.stickered.app.ui.i18n.LocalStrings
import com.stickered.app.ui.i18n.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickered.app.core.formatBytes
import com.stickered.app.core.formatTimecode
import com.stickered.app.data.ANIMATED_LIMIT_BYTES
import com.stickered.app.data.MAX_ANIMATION_MS
import com.stickered.app.media.StickerEncoder
import com.stickered.app.studio.ImageOverlay
import com.stickered.app.studio.TextLayer
import com.stickered.app.ui.AppViewModel
import com.stickered.app.ui.Route
import com.stickered.app.ui.components.BudgetMeter
import com.stickered.app.ui.components.Checkerboard
import com.stickered.app.ui.components.Pill
import com.stickered.app.ui.components.ProgressBanner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun AnimatedScreen(app: AppViewModel, route: Route.Animated) {
    val packs by app.packs.collectAsStateWithLifecycle()
    val session = app.animatedSession
    val pack = packs.firstOrNull { it.identifier == route.packId }

    if (pack == null || session == null || session.packId != route.packId) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AppText("Nothing loaded", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                AppText("Pick a video or GIF from a pack to start.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { app.back() }) { AppText("Go back") }
            }
        }
        return
    }

    val state by session.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    val strings = LocalStrings.current

    val overlayPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) session.addImageOverlay(uri)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { app.back() }) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = tr("Back"))
            }
            Column(Modifier.weight(1f)) {
                AppText("Animated sticker", style = MaterialTheme.typography.titleLarge)
                AppText(
                    pack.name,
                    translate = false,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Pill("500 KB cap", container = MaterialTheme.colorScheme.surfaceVariant)
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(8.dp))

            if (state.loading) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        AppText("Reading clip\u2026", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            state.error?.let { error ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        AppText(error, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { session.reload() }) { AppText("Try again") }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            if (!state.loading) {
                PreviewPlayer(
                    state = state,
                    onTransform = { deltaX, deltaY, zoom ->
                        session.transformPreview(deltaX, deltaY, zoom)
                    },
                    onResize = { session.setContentScale(it) },
                    onFill = { session.fillFrame() },
                )
                Spacer(Modifier.height(12.dp))

                AnimatedLayerTools(
                    loading = state.overlayLoading,
                    onAddImage = {
                        overlayPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onAddText = { session.addText(strings.t("Your text")) },
                    onAddEmoji = { showEmojiPicker = true },
                )
                Spacer(Modifier.height(10.dp))

                AnimatedLayerStrip(
                    state = state,
                    onSelectVideo = { session.clearSelection() },
                    onSelectImage = { session.selectImage(it) },
                    onSelectText = { session.selectText(it) },
                )
                Spacer(Modifier.height(6.dp))
                AppText(
                    "Drag on the preview to move the selected layer. With nothing selected, you move the video.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))

                AnimatedLayerEditor(
                    state = state,
                    onUpdateImage = { session.updateImageOverlay(it) },
                    onUpdateText = { session.updateTextLayer(it) },
                    onDeleteImage = { session.deleteImageOverlay(it) },
                    onDeleteText = { session.deleteTextLayer(it) },
                    onCenterImage = { layer ->
                        session.updateImageOverlay(layer.copy(centerX = 0.5f, centerY = 0.5f))
                    },
                )
                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            AppText("Trim clip", style = MaterialTheme.typography.titleSmall)
                            AppText(
                                "${formatTimecode(state.selectedMs)} selected",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.durationMs > 160L) {
                            RangeSlider(
                                value = state.trimStart.toFloat()..state.trimEnd.toFloat(),
                                onValueChange = { range ->
                                    session.setTrim(range.start.toLong(), range.endInclusive.toLong())
                                },
                                valueRange = 0f..state.durationMs.toFloat(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            AppText(
                                formatTimecode(state.trimStart),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            AppText(
                                formatTimecode(state.trimEnd),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        AppText(
                            "WhatsApp plays frame 0 first, so start on a clear pose. Max ${MAX_ANIMATION_MS / 1000} s.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        AppText("Framing", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.fitMode == StickerEncoder.FitMode.FIT,
                                onClick = { session.setFit(StickerEncoder.FitMode.FIT) },
                                label = { AppText("Fit with padding") },
                            )
                            FilterChip(
                                selected = state.fitMode == StickerEncoder.FitMode.CROP,
                                onClick = { session.setFit(StickerEncoder.FitMode.CROP) },
                                label = { AppText("Crop to square") },
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppText("Margin", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(64.dp))
                            Slider(
                                value = state.margin.toFloat(),
                                onValueChange = { value -> session.setMargin(value.roundToInt()) },
                                valueRange = 0f..96f,
                                modifier = Modifier.weight(1f),
                            )
                            AppText("${state.margin}px", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppText("Zoom", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(64.dp))
                            Slider(
                                value = state.contentScale,
                                onValueChange = { value -> session.setContentScale(value) },
                                valueRange = 0.4f..3f,
                                modifier = Modifier.weight(1f),
                            )
                            AppText(
                                "${(state.contentScale * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { session.fillFrame() },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            ) { AppText("Fill frame", style = MaterialTheme.typography.labelMedium) }
                            OutlinedButton(
                                onClick = { session.centerBase() },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            ) { AppText("Center", style = MaterialTheme.typography.labelMedium) }
                            OutlinedButton(
                                onClick = { session.resetFraming() },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            ) { AppText("Reset", style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (state.encoding) {
                    ProgressBanner(
                        title = "Encoding animated WebP",
                        detail = state.progressLabel,
                        fraction = state.progress,
                    )
                } else {
                    Button(
                        onClick = { session.encode() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = state.selectedMs >= 150L,
                    ) {
                        Icon(Icons.Rounded.Speed, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        AppText("Encode sticker")
                    }
                    AppText(
                        "Adaptive ladder: 15 fps \u2192 8 fps, quality 78 \u2192 24, stopping under 500 KB.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                state.result?.let { result ->
                    Spacer(Modifier.height(16.dp))
                    ResultCard(
                        state = state,
                        packName = pack.name,
                        adding = adding,
                        onAdd = {
                            if (adding) return@ResultCard
                            adding = true
                            scope.launch {
                                val outcome = session.addToPack()
                                adding = false
                                outcome.onSuccess {
                                    app.notify("Animated sticker added")
                                    if (app.routes.value.lastOrNull() is Route.Animated) app.back()
                                }.onFailure {
                                    app.notify(it.message ?: "Could not add the sticker")
                                }
                            }
                        },
                        onReset = { session.resetResult() },
                    )
                }

                Spacer(Modifier.height(40.dp))
            }
        }
    }

    if (showEmojiPicker) {
        AnimatedEmojiDialog(
            onPick = { emoji ->
                session.addEmoji(emoji)
                showEmojiPicker = false
            },
            onDismiss = { showEmojiPicker = false },
        )
    }
}

@Composable
private fun PreviewPlayer(
    state: AnimatedUiState,
    onTransform: (Float, Float, Float) -> Unit,
    onResize: (Float) -> Unit,
    onFill: () -> Unit,
) {
    val frames = state.previewFrames
    var playing by remember { mutableStateOf(true) }
    var index by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()

    LaunchedEffect(frames, state.selectedMs) { index = 0 }

    LaunchedEffect(frames, playing, state.selectedMs) {
        if (frames.isEmpty() || !playing) return@LaunchedEffect
        val frameDelay = (state.selectedMs / frames.size).coerceAtLeast(40L)
        while (true) {
            delay(frameDelay)
            index = (index + 1) % frames.size
        }
    }

    val current = if (frames.isEmpty()) null else frames[index % frames.size]

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .pointerInput(state.selectedImageId, state.selectedTextId) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val side = size.width.toFloat().coerceAtLeast(1f)
                            onTransform(
                                pan.x * 512f / side,
                                pan.y * 512f / side,
                                gestureZoom,
                            )
                        }
                    },
            ) {
                val sidePx = with(density) { maxWidth.toPx() }
                Checkerboard(Modifier.fillMaxSize(), cell = 12.dp)

                if (current != null) {
                    Image(
                        bitmap = current.asImageBitmap(),
                        contentDescription = tr("Animation preview"),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                translationX = (state.offsetX - state.previewOffsetX) * sidePx / 512f,
                                translationY = (state.offsetY - state.previewOffsetY) * sidePx / 512f,
                                scaleX = if (state.previewScale > 0f) state.contentScale / state.previewScale else 1f,
                                scaleY = if (state.previewScale > 0f) state.contentScale / state.previewScale else 1f,
                            ),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .align(Alignment.Center),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (state.previewLoading) {
                            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.height(8.dp))
                            AppText("Building preview\u2026", style = MaterialTheme.typography.labelSmall)
                        } else {
                            Icon(Icons.Rounded.Movie, null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            AppText("No preview frames", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // Static image layers over the animation.
                state.imageOverlays.forEach { layer ->
                    val bitmap = layer.bitmap
                    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return@forEach
                    val targetMaxPx = sidePx * layer.scale.coerceIn(0.05f, 2f)
                    val ratio = targetMaxPx / max(bitmap.width, bitmap.height).toFloat()
                    val widthDp = with(density) { (bitmap.width * ratio).toDp() }
                    val heightDp = with(density) { (bitmap.height * ratio).toDp() }
                    val selected = state.selectedImageId == layer.id
                    val imageModifier = Modifier
                        .align(Alignment.Center)
                        .offset(
                            x = maxWidth * (layer.centerX - 0.5f),
                            y = maxWidth * (layer.centerY - 0.5f),
                        )
                        .size(widthDp, heightDp)
                        .graphicsLayer(rotationZ = layer.rotation, alpha = layer.opacity)
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = if (selected) {
                            imageModifier.border(1.5.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(6.dp))
                        } else {
                            imageModifier
                        },
                        contentScale = ContentScale.FillBounds,
                    )
                }

                // Static text/emoji layers.
                state.textLayers.forEach { layer ->
                    val text = layer.displayText.trim()
                    if (text.isEmpty()) return@forEach
                    val displayText = text.lines().take(4).joinToString("\n")
                    val fontSize = with(density) { (layer.sizePx * sidePx / 512f).toSp() }
                    val strokePx = layer.strokeWidth * sidePx / 512f
                    val baseStyle = TextStyle(
                        color = Color(layer.color),
                        fontSize = fontSize,
                        fontWeight = if (layer.bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (layer.italic) FontStyle.Italic else FontStyle.Normal,
                        lineHeight = fontSize * 1.02f,
                    )
                    // Match the exporter: shrink single-line text until it fits the canvas.
                    val limitPx = sidePx * 488f / 512f
                    val measured = measurer.measure(displayText, style = baseStyle)
                    val factor = if (measured.size.width > limitPx && measured.size.width > 0) {
                        limitPx / measured.size.width
                    } else {
                        1f
                    }
                    val finalStyle = baseStyle.copy(fontSize = fontSize * factor)
                    val textModifier = Modifier
                        .align(Alignment.Center)
                        .offset(
                            x = maxWidth * (layer.x - 0.5f),
                            y = maxWidth * (layer.y - 0.5f),
                        )
                        .graphicsLayer(rotationZ = layer.rotation)
                    if (strokePx > 0.2f) {
                        AppText(
                            text = displayText,
                            translate = false,
                            modifier = textModifier,
                            style = finalStyle.copy(
                                color = Color(layer.strokeColor),
                                drawStyle = Stroke(width = strokePx),
                            ),
                            textAlign = TextAlign.Center,
                            softWrap = false,
                            maxLines = 4,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
                        )
                    }
                    AppText(
                        text = displayText,
                        translate = false,
                        modifier = textModifier,
                        style = finalStyle,
                        textAlign = TextAlign.Center,
                        softWrap = false,
                        maxLines = 4,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
                    )
                }

                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Pill(
                        formatTimecode(state.selectedMs),
                        container = Color(0xFF171614).copy(alpha = 0.72f),
                        content = Color.White,
                    )
                    if (state.estimatedBytes > 0) {
                        Pill(
                            "\u2248 ${formatBytes(state.estimatedBytes)}",
                            container = Color(0xFF171614).copy(alpha = 0.72f),
                            content = Color.White,
                        )
                    }
                }

                if (frames.isNotEmpty()) {
                    IconButton(
                        onClick = { playing = !playing },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF171614).copy(alpha = 0.62f)),
                    ) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause preview" else "Play preview",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                if (state.previewLoading && current != null) {
                    CircularProgressIndicator(
                        Modifier
                            .align(Alignment.Center)
                            .size(26.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            BudgetMeter(
                usedBytes = state.estimatedBytes,
                limitBytes = ANIMATED_LIMIT_BYTES.toLong(),
                label = "Estimated size",
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText("Video size", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(70.dp))
                Slider(
                    value = state.contentScale,
                    onValueChange = onResize,
                    valueRange = 0.4f..3f,
                    modifier = Modifier.weight(1f),
                )
                AppText(
                    "${(state.contentScale * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.width(44.dp),
                )
                TextButton(onClick = onFill) {
                    AppText("Fill frame", style = MaterialTheme.typography.labelSmall)
                }
            }
            AppText(
                "Pinch the preview to resize the video or the selected layer.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AppText(
                    "Preview \u00b7 ${frames.size} sampled frames",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AppText(
                    "First quality pass",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.estimatedBytes > ANIMATED_LIMIT_BYTES) {
                Spacer(Modifier.height(4.dp))
                AppText(
                    "Estimated over 500 KB. Trim a shorter window or crop harder before encoding.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun AnimatedLayerTools(
    loading: Boolean,
    onAddImage: () -> Unit,
    onAddText: () -> Unit,
    onAddEmoji: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            LayerTool(
                icon = Icons.Rounded.AddPhotoAlternate,
                label = "Add",
                description = "Add image",
                loading = loading,
                onClick = onAddImage,
            )
            LayerTool(
                icon = Icons.Rounded.TextFields,
                label = "Text",
                description = "Add text",
                onClick = onAddText,
            )
            LayerTool(
                icon = Icons.Rounded.EmojiEmotions,
                label = "Emoji",
                description = "Add emoji",
                onClick = onAddEmoji,
            )
        }
    }
}

@Composable
private fun LayerTool(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    description: String,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
            } else {
                Icon(icon, contentDescription = tr(description), modifier = Modifier.size(19.dp))
            }
        }
        Spacer(Modifier.height(5.dp))
        AppText(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun AnimatedLayerStrip(
    state: AnimatedUiState,
    onSelectVideo: () -> Unit,
    onSelectImage: (String) -> Unit,
    onSelectText: (String) -> Unit,
) {
    if (state.imageOverlays.isEmpty() && state.textLayers.isEmpty()) {
        AppText(
            "No layers yet. Add an image, text or emoji.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val strings = LocalStrings.current
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilterChip(
            selected = !state.hasSelection,
            onClick = onSelectVideo,
            label = { AppText("Video") },
        )
        state.imageOverlays.forEachIndexed { index, layer ->
            FilterChip(
                selected = state.selectedImageId == layer.id,
                onClick = { onSelectImage(layer.id) },
                label = { AppText("Image ${index + 1}") },
            )
        }
        state.textLayers.forEachIndexed { index, layer ->
            val content = layer.displayText.trim()
            val label = if (content.isBlank()) {
                strings.t("Text ${index + 1}")
            } else if (content.length > 12) {
                content.take(12) + "\u2026"
            } else {
                content
            }
            FilterChip(
                selected = state.selectedTextId == layer.id,
                onClick = { onSelectText(layer.id) },
                label = { AppText(label, translate = false) },
            )
        }
    }
}

@Composable
private fun AnimatedLayerEditor(
    state: AnimatedUiState,
    onUpdateImage: (ImageOverlay) -> Unit,
    onUpdateText: (TextLayer) -> Unit,
    onDeleteImage: (String) -> Unit,
    onDeleteText: (String) -> Unit,
    onCenterImage: (ImageOverlay) -> Unit,
) {
    val image = state.selectedImage
    val text = state.selectedText

    when {
        image != null -> LayerCard(
            title = "Image",
            onDelete = { onDeleteImage(image.id) },
        ) {
            AnimatedSliderRow(
                label = "Size",
                value = image.scale * 100f,
                valueRange = 10f..200f,
                display = "${(image.scale * 100f).roundToInt()}%",
                onChange = { onUpdateImage(image.copy(scale = it / 100f)) },
            )
            AnimatedSliderRow(
                label = "Rotation",
                value = image.rotation,
                valueRange = -180f..180f,
                display = "${image.rotation.roundToInt()}\u00b0",
                onChange = { onUpdateImage(image.copy(rotation = it)) },
            )
            AnimatedSliderRow(
                label = "Opacity",
                value = image.opacity * 100f,
                valueRange = 10f..100f,
                display = "${(image.opacity * 100f).roundToInt()}%",
                onChange = { onUpdateImage(image.copy(opacity = it / 100f)) },
            )
            TextButton(onClick = { onCenterImage(image) }) {
                AppText("Center")
            }
        }

        text != null -> LayerCard(
            title = "Text",
            onDelete = { onDeleteText(text.id) },
        ) {
            OutlinedTextField(
                value = text.text,
                onValueChange = { onUpdateText(text.copy(text = it.take(140))) },
                label = { AppText("Text") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 1,
                maxLines = 3,
            )
            AnimatedSliderRow(
                label = "Size",
                value = text.sizePx,
                valueRange = 16f..220f,
                display = "${text.sizePx.roundToInt()}",
                onChange = { onUpdateText(text.copy(sizePx = it)) },
            )
            AnimatedSliderRow(
                label = "Rotation",
                value = text.rotation,
                valueRange = -180f..180f,
                display = "${text.rotation.roundToInt()}\u00b0",
                onChange = { onUpdateText(text.copy(rotation = it)) },
            )
            Spacer(Modifier.height(2.dp))
            AppText("Fill", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            AnimatedColorRow(
                selected = text.color,
                onSelect = { onUpdateText(text.copy(color = it)) },
            )
            AnimatedSliderRow(
                label = "Stroke",
                value = text.strokeWidth,
                valueRange = 0f..18f,
                display = "${text.strokeWidth.roundToInt()}px",
                onChange = { onUpdateText(text.copy(strokeWidth = it)) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = text.bold,
                    onClick = { onUpdateText(text.copy(bold = !text.bold)) },
                    label = { AppText("B", style = MaterialTheme.typography.labelLarge) },
                )
                FilterChip(
                    selected = text.italic,
                    onClick = { onUpdateText(text.copy(italic = !text.italic)) },
                    label = { AppText("I", style = MaterialTheme.typography.labelLarge) },
                )
                FilterChip(
                    selected = text.uppercase,
                    onClick = { onUpdateText(text.copy(uppercase = !text.uppercase)) },
                    label = { AppText("AA") },
                )
            }
            TextButton(onClick = { onUpdateText(text.copy(x = 0.5f, y = 0.5f)) }) {
                AppText("Center")
            }
        }

        else -> AppText(
            "Select a layer to edit it. Drag on the preview to move the selected layer; with nothing selected, you pan the video.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LayerCard(
    title: String,
    onDelete: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        AppText("Remove layer")
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun AnimatedSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppText(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(72.dp))
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onChange,
            valueRange = valueRange,
            modifier = Modifier.weight(1f),
        )
        AppText(display, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(52.dp))
    }
}

private val ANIMATED_SWATCHES = listOf(
    0xFFFFFFFF, 0xFF171614, 0xFFD7FF3C, 0xFFFF7A59,
    0xFF3D5AFE, 0xFF5BE0C8, 0xFFFF9BC8, 0xFFFFC93C,
).map { it.toInt() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimatedColorRow(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ANIMATED_SWATCHES.forEach { color ->
            val isSelected = selected == color
            Box(
                Modifier
                    .size(if (isSelected) 32.dp else 26.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        shape = CircleShape,
                    )
                    .clickable { onSelect(color) },
            )
        }
    }
}

private val ANIMATED_EMOJIS = listOf(
    "\uD83D\uDE00", "\uD83D\uDE02", "\uD83D\uDE0D", "\uD83D\uDE0E", "\uD83D\uDE31", "\uD83D\uDE2D",
    "\uD83D\uDE21", "\uD83D\uDE24", "\uD83E\uDD73", "\uD83E\uDD14", "\uD83D\uDE09", "\uD83D\uDE18",
    "\uD83D\uDC4D", "\uD83D\uDC4E", "\uD83D\uDC4F", "\uD83D\uDE4F", "\uD83D\uDCAA", "\uD83E\uDD1D",
    "\u2764\uFE0F", "\uD83D\uDD25", "\u2728", "\uD83C\uDF89", "\uD83D\uDCAF", "\uD83D\uDC40",
    "\uD83D\uDC36", "\uD83D\uDC31", "\uD83C\uDF55", "\u2615", "\uD83C\uDF08", "\uD83D\uDE80",
    "\uD83D\uDCB8", "\uD83E\uDD2F", "\uD83D\uDE44", "\uD83D\uDCA9", "\uD83D\uDC7B", "\uD83E\uDD21",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimatedEmojiDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { AppText("Emoji") },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ANIMATED_EMOJIS.forEach { emoji ->
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPick(emoji) },
                        color = Color.Transparent,
                    ) {
                        AppText(
                            emoji,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(7.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { AppText("Cancel") }
        },
    )
}

@Composable
private fun ResultCard(
    state: AnimatedUiState,
    packName: String,
    adding: Boolean,
    onAdd: () -> Unit,
    onReset: () -> Unit,
) {
    val result = state.result ?: return
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText("Encoded", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Pill(
                    if (result.overLimit) "Over cap" else "Ready",
                    container = if (result.overLimit) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row {
                Box(
                    Modifier
                        .size(110.dp)
                        .clip(RoundedCornerShape(18.dp)),
                ) {
                    Checkerboard(Modifier.fillMaxSize(), cell = 8.dp)
                    state.resultPreview?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = tr("Encoded first frame"),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    AppText(
                        "${result.frameCount} frames \u00b7 ${formatTimecode(result.durationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    AppText(
                        "${result.fps} fps \u00b7 quality ${result.quality} \u00b7 pass ${result.passIndex + 1}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    BudgetMeter(
                        usedBytes = result.bytes.size.toLong(),
                        limitBytes = ANIMATED_LIMIT_BYTES.toLong(),
                        label = "File",
                    )
                }
            }
            state.warning?.let {
                Spacer(Modifier.height(10.dp))
                AppText(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onAdd,
                enabled = !result.overLimit && !adding,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (adding) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    AppText("Add to $packName")
                }
            }
            TextButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                AppText("Re-encode with new settings")
            }
        }
    }
}

