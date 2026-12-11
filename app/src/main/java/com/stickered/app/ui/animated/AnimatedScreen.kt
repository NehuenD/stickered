package com.stickered.app.ui.animated

import com.stickered.app.ui.i18n.tr

import com.stickered.app.ui.i18n.AppText

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickered.app.core.formatBytes
import com.stickered.app.core.formatTimecode
import com.stickered.app.data.ANIMATED_LIMIT_BYTES
import com.stickered.app.data.MAX_ANIMATION_MS
import com.stickered.app.media.StickerEncoder
import com.stickered.app.ui.AppViewModel
import com.stickered.app.ui.Route
import com.stickered.app.ui.components.BudgetMeter
import com.stickered.app.ui.components.Checkerboard
import com.stickered.app.ui.components.Pill
import com.stickered.app.ui.components.ProgressBanner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
                PreviewPlayer(state)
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
}

@Composable
private fun PreviewPlayer(state: AnimatedUiState) {
    val frames = state.previewFrames
    var playing by remember { mutableStateOf(true) }
    var index by remember { mutableIntStateOf(0) }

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
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clip(RoundedCornerShape(18.dp)),
            ) {
                Checkerboard(Modifier.fillMaxSize(), cell = 12.dp)
                if (current != null) {
                    Image(
                        bitmap = current.asImageBitmap(),
                        contentDescription = tr("Animation preview"),
                        modifier = Modifier.fillMaxSize(),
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

