package com.stickered.app.ui.studio

import com.stickered.app.ui.i18n.tr

import com.stickered.app.ui.i18n.AppText
import com.stickered.app.ui.i18n.LocalStrings

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stickered.app.core.formatBytes
import com.stickered.app.data.PackType
import com.stickered.app.media.StickerEncoder
import com.stickered.app.studio.TextLayer
import com.stickered.app.ui.AppViewModel
import com.stickered.app.ui.Route
import com.stickered.app.ui.components.BudgetMeter
import com.stickered.app.ui.components.Checkerboard
import com.stickered.app.ui.components.ConfirmDialog
import com.stickered.app.ui.components.Pill
import com.stickered.app.ui.components.SwitchRow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SWATCHES = listOf(
    0xFFFFFFFF, 0xFF171614, 0xFFD7FF3C, 0xFFFF7A59,
    0xFF3D5AFE, 0xFF5BE0C8, 0xFFFF9BC8, 0xFFFFC93C,
).map { it.toInt() }

@Composable
fun StudioScreen(app: AppViewModel, route: Route.Studio) {
    val packs by app.packs.collectAsStateWithLifecycle()
    val queue by app.studioQueue.collectAsStateWithLifecycle()
    val session = app.studioSession
    val pack = packs.firstOrNull { it.identifier == route.packId }

    if (pack == null) {
        StudioUnavailable(app, "Pack not found", "It may have been deleted.")
        return
    }

    if (session == null || session.packId != route.packId) {
        val pending = queue
        if (pending != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    AppText(
                        "Opening photo ${pending.index + 1} of ${pending.total}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { app.cancelStudioQueue() }) { AppText("Cancel") }
                }
            }
        } else {
            StudioUnavailable(app, "Studio closed", "Pick an image again to start a sticker.")
        }
        return
    }

    val state by session.state.collectAsStateWithLifecycle()
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmAutoFinish by remember { mutableStateOf(false) }
    val currentQueue = queue

    val requestClose: () -> Unit = {
        if (!saving) {
            if (state.dirty || currentQueue != null) confirmDiscard = true else app.back()
        }
    }
    BackHandler { requestClose() }

    fun save() {
        if (saving) return
        saving = true
        scope.launch {
            val result = session.save()
            saving = false
            result.onSuccess {
                if (currentQueue != null) {
                    app.advanceStudioQueue(saved = true)
                } else {
                    app.notify(if (route.replaceStickerId != null) "Sticker replaced" else "Sticker added")
                    if (app.routes.value.lastOrNull() is Route.Studio) app.back()
                }
            }.onFailure {
                app.notify(it.message ?: "Could not save the sticker")
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = requestClose, enabled = !saving) {
                Icon(Icons.Rounded.Close, contentDescription = tr("Close studio"))
            }
            Column(Modifier.weight(1f)) {
                AppText(
                    when {
                        route.replaceStickerId != null -> "Replace image"
                        currentQueue != null -> "Photo ${currentQueue.index + 1} of ${currentQueue.total}"
                        else -> "Sticker studio"
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
                AppText(
                    pack.name,
                    translate = false,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = { save() }, enabled = !saving) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    AppText(
                        if (currentQueue != null && currentQueue.index + 1 < currentQueue.total) "Save & next"
                        else "Save",
                    )
                }
            }
        }

        if (currentQueue != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppText(
                    "${currentQueue.saved} saved" + if (currentQueue.failed > 0) " \u00b7 ${currentQueue.failed} skipped" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { app.skipStudioQueue() }) { AppText("Skip") }
                TextButton(onClick = { confirmAutoFinish = true }) { AppText("Auto-add rest") }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill(
                "\u2248 ${formatBytes(state.estimatedBytes.toLong())}",
                container = if (state.estimatedBytes > session.limitBytes) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                content = if (state.estimatedBytes > session.limitBytes) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
            )
            Spacer(Modifier.width(8.dp))
            AppText(
                if (state.estimatedBytes > session.limitBytes) {
                    "Over ${formatBytes(session.limitBytes.toLong())} - quality drops automatically on save"
                } else {
                    "Auto-compressed to fit WhatsApp"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val side = if (maxWidth < maxHeight) maxWidth else maxHeight
            Box(
                Modifier
                    .size(side)
                    .clip(RoundedCornerShape(26.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(26.dp)),
            ) {
                Checkerboard(Modifier.fillMaxSize(), cell = 15.dp)
                val preview = state.preview
                if (preview != null) {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = tr("Sticker preview"),
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(state.tool, state.selectedTextId, state.brushRestore, state.brushRadius) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        handleStudioDrag(
                                            offset.x / size.width.toFloat(),
                                            offset.y / size.height.toFloat(),
                                            start = true,
                                            state = state,
                                            vm = session,
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        handleStudioDrag(
                                            change.position.x / size.width.toFloat(),
                                            change.position.y / size.height.toFloat(),
                                            start = false,
                                            state = state,
                                            vm = session,
                                        )
                                    },
                                )
                            },
                    )
                } else {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }

                if (state.busyLabel != null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(12.dp))
                                AppText(state.busyLabel ?: "", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                if (state.tool == StudioTool.TEXT && state.selectedText != null) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF171614).copy(alpha = 0.7f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        AppText(
                            "Drag the text to place it",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        StudioToolbar(
            tool = state.tool,
            onTool = { session.setTool(it) },
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 306.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .imePadding()
                    .navigationBarsPadding(),
            ) {
                when (state.tool) {
                    StudioTool.CUTOUT -> CutoutPanel(
                        state = state,
                        onCutout = { session.applyCutout() },
                        onReset = { session.resetMask() },
                        onClearCutout = { session.clearCutout() },
                        onBrushMode = { session.setBrushRestore(it) },
                        onBrushRadius = { session.setBrushRadius(it) },
                    )

                    StudioTool.OUTLINE -> OutlinePanel(
                        state = state,
                        onUpdate = { session.updateStyle(it) },
                    )

                    StudioTool.TEXT -> TextPanel(
                        state = state,
                        onAdd = { session.addText(strings.t("Your text")) },
                        onSelect = { session.selectText(it) },
                        onUpdate = { session.updateText(it) },
                        onDelete = { session.deleteText(it) },
                    )

                    StudioTool.ADJUST -> AdjustPanel(
                        state = state,
                        onUpdate = { session.updateStyle(it) },
                        onRotate = { session.rotateClockwise() },
                        onFlip = { session.flipHorizontal() },
                        onReset = { session.resetAdjustments() },
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (confirmDiscard) {
        val pending = currentQueue
        ConfirmDialog(
            title = if (pending != null) "Discard this photo?" else "Discard changes?",
            message = if (pending != null) {
                if (pending.remaining > 0) {
                    "This photo and the ${pending.remaining} remaining photo(s) will be discarded."
                } else {
                    "This photo will be discarded."
                }
            } else {
                "Your edits to this sticker will be lost."
            },
            confirmLabel = "Discard",
            onConfirm = {
                if (currentQueue != null) app.cancelStudioQueue() else app.back()
            },
            onDismiss = { confirmDiscard = false },
        )
    }

    if (confirmAutoFinish) {
        val pending = currentQueue
        ConfirmDialog(
            title = "Auto-add the rest?",
            message = "This photo and ${pending?.remaining ?: 0} more will be converted with your default look, without opening the editor.",
            confirmLabel = "Auto-add",
            destructive = false,
            onConfirm = { app.autoFinishStudioQueue() },
            onDismiss = { confirmAutoFinish = false },
        )
    }
}

@Composable
private fun StudioUnavailable(app: AppViewModel, title: String, message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AppText(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            AppText(message, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { app.back() }) { AppText("Go back") }
        }
    }
}

private fun handleStudioDrag(
    x: Float,
    y: Float,
    start: Boolean,
    state: StudioUiState,
    vm: StudioSession,
) {
    when (state.tool) {
        StudioTool.CUTOUT -> vm.paint(x, y, state.brushRestore)
        StudioTool.TEXT -> if (state.selectedText != null) vm.moveSelectedText(x, y)
        else -> Unit
    }
}

@Composable
private fun StudioToolbar(tool: StudioTool, onTool: (StudioTool) -> Unit) {
    val items = listOf(
        StudioTool.CUTOUT to "Cutout",
        StudioTool.OUTLINE to "Outline",
        StudioTool.TEXT to "Text",
        StudioTool.ADJUST to "Adjust",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { (item, label) ->
            val selected = tool == item
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onTool(item) },
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Column(
                    Modifier.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(item.icon, null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.height(3.dp))
                    AppText(label, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private val StudioTool.icon
    get() = when (this) {
        StudioTool.CUTOUT -> Icons.Rounded.AutoAwesome
        StudioTool.OUTLINE -> Icons.Rounded.BorderColor
        StudioTool.TEXT -> Icons.Rounded.TextFields
        StudioTool.ADJUST -> Icons.Rounded.Tune
    }

@Composable
private fun CutoutPanel(
    state: StudioUiState,
    onCutout: () -> Unit,
    onReset: () -> Unit,
    onClearCutout: () -> Unit,
    onBrushMode: (Boolean) -> Unit,
    onBrushRadius: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = onCutout, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            AppText(if (state.draft.isCutOut) "Run cutout again" else "Remove background")
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onReset) { AppText("Reset brush") }
    }
    if (state.engineLabel != null) {
        Spacer(Modifier.height(6.dp))
        AppText(
            state.engineLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (state.draft.isCutOut) {
        TextButton(onClick = onClearCutout) { AppText("Undo cutout") }
    }

    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !state.brushRestore,
            onClick = { onBrushMode(false) },
            label = { AppText("Erase") },
        )
        FilterChip(
            selected = state.brushRestore,
            onClick = { onBrushMode(true) },
            label = { AppText("Restore") },
        )
        Spacer(Modifier.weight(1f))
        AppText(
            "Brush ${state.brushRadius}px",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Slider(
        value = state.brushRadius.toFloat(),
        onValueChange = { onBrushRadius(it.roundToInt()) },
        valueRange = 6f..90f,
    )
    AppText(
        if (state.brushRestore) {
            "Paint over areas to bring them back."
        } else {
            "Paint on the preview to erase leftovers. AI cutout works best on people and single objects."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutlinePanel(
    state: StudioUiState,
    onUpdate: ((com.stickered.app.studio.StudioStyle) -> com.stickered.app.studio.StudioStyle) -> Unit,
) {
    SwitchRow(
        title = "Die-cut outline",
        subtitle = "White edge keeps stickers readable on any wallpaper.",
        checked = state.style.outlineEnabled,
        onCheckedChange = { enabled -> onUpdate { it.copy(outlineEnabled = enabled) } },
    )
    if (state.style.outlineEnabled) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppText("Width", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(64.dp))
            Slider(
                value = state.style.outlineWidth.toFloat(),
                onValueChange = { onUpdate { style -> style.copy(outlineWidth = it.roundToInt()) } },
                valueRange = 2f..18f,
                steps = 15,
                modifier = Modifier.weight(1f),
            )
            AppText("${state.style.outlineWidth}px", style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(4.dp))
        AppText("Color", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        ColorRow(
            selected = state.style.outlineColor,
            onSelect = { color -> onUpdate { it.copy(outlineColor = color) } },
        )
    }
    Spacer(Modifier.height(6.dp))
    SwitchRow(
        title = "Drop shadow",
        subtitle = "A soft offset silhouette behind the sticker.",
        checked = state.style.shadowEnabled,
        onCheckedChange = { enabled -> onUpdate { it.copy(shadowEnabled = enabled) } },
    )
    if (state.style.shadowEnabled) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppText("Offset", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(64.dp))
            Slider(
                value = state.style.shadowOffset.toFloat(),
                onValueChange = { onUpdate { style -> style.copy(shadowOffset = it.roundToInt()) } },
                valueRange = 0f..24f,
                modifier = Modifier.weight(1f),
            )
            AppText("${state.style.shadowOffset}px", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextPanel(
    state: StudioUiState,
    onAdd: () -> Unit,
    onSelect: (String?) -> Unit,
    onUpdate: (TextLayer) -> Unit,
    onDelete: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppText("Text layers", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Button(onClick = onAdd) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            AppText("Add text")
        }
    }
    if (state.style.textLayers.isEmpty()) {
        Spacer(Modifier.height(10.dp))
        AppText(
            "Add a caption to the sticker. Drag it on the preview to position it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        state.style.textLayers.forEachIndexed { index, layer ->
            FilterChip(
                selected = state.selectedTextId == layer.id,
                onClick = { onSelect(layer.id) },
                label = { AppText("Text ${index + 1}") },
            )
        }
    }

    val layer = state.selectedText
    if (layer == null) {
        Spacer(Modifier.height(8.dp))
        AppText(
            "Select a text layer to edit it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = layer.text,
        onValueChange = { onUpdate(layer.copy(text = it.take(120))) },
        label = { AppText("Caption") },
        modifier = Modifier.fillMaxWidth(),
        minLines = 1,
        maxLines = 3,
    )
    SliderRow(
        label = "Size",
        value = layer.sizePx,
        valueRange = 16f..180f,
        display = "${layer.sizePx.roundToInt()}",
        onChange = { onUpdate(layer.copy(sizePx = it)) },
    )
    SliderRow(
        label = "Rotation",
        value = layer.rotation,
        valueRange = -180f..180f,
        display = "${layer.rotation.roundToInt()}\u00b0",
        onChange = { onUpdate(layer.copy(rotation = it)) },
    )
    Spacer(Modifier.height(2.dp))
    AppText("Fill", style = MaterialTheme.typography.labelMedium)
    Spacer(Modifier.height(5.dp))
    ColorRow(selected = layer.color, onSelect = { onUpdate(layer.copy(color = it)) })
    Spacer(Modifier.height(8.dp))
    AppText("Stroke", style = MaterialTheme.typography.labelMedium)
    Spacer(Modifier.height(5.dp))
    ColorRow(selected = layer.strokeColor, onSelect = { onUpdate(layer.copy(strokeColor = it)) })
    SliderRow(
        label = "Stroke",
        value = layer.strokeWidth,
        valueRange = 0f..18f,
        display = "${layer.strokeWidth.roundToInt()}px",
        onChange = { onUpdate(layer.copy(strokeWidth = it)) },
    )
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = layer.bold,
            onClick = { onUpdate(layer.copy(bold = !layer.bold)) },
            label = { Icon(Icons.Rounded.FormatBold, null, modifier = Modifier.size(16.dp)) },
        )
        FilterChip(
            selected = layer.italic,
            onClick = { onUpdate(layer.copy(italic = !layer.italic)) },
            label = { Icon(Icons.Rounded.FormatItalic, null, modifier = Modifier.size(16.dp)) },
        )
        FilterChip(
            selected = layer.uppercase,
            onClick = { onUpdate(layer.copy(uppercase = !layer.uppercase)) },
            label = { AppText("AA") },
        )
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { onDelete(layer.id) }) {
            Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            AppText("Remove")
        }
    }
}

@Composable
private fun AdjustPanel(
    state: StudioUiState,
    onUpdate: ((com.stickered.app.studio.StudioStyle) -> com.stickered.app.studio.StudioStyle) -> Unit,
    onRotate: () -> Unit,
    onFlip: () -> Unit,
    onReset: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = state.style.fitMode == StickerEncoder.FitMode.FIT,
            onClick = { onUpdate { it.copy(fitMode = StickerEncoder.FitMode.FIT) } },
            label = { AppText("Fit with padding") },
        )
        FilterChip(
            selected = state.style.fitMode == StickerEncoder.FitMode.CROP,
            onClick = { onUpdate { it.copy(fitMode = StickerEncoder.FitMode.CROP) } },
            label = { AppText("Crop to square") },
        )
    }
    SliderRow(
        label = "Zoom",
        value = state.style.contentScale * 100f,
        valueRange = 40f..200f,
        display = "${(state.style.contentScale * 100).roundToInt()}%",
        onChange = { onUpdate { style -> style.copy(contentScale = it / 100f) } },
    )
    SliderRow(
        label = "Margin",
        value = state.style.margin.toFloat(),
        valueRange = 0f..96f,
        display = "${state.style.margin}px",
        onChange = { onUpdate { style -> style.copy(margin = it.roundToInt()) } },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onRotate, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.RotateRight, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            AppText("Rotate")
        }
        OutlinedButton(onClick = onFlip, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Flip, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            AppText("Flip")
        }
        OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            AppText("Reset")
        }
    }
    SwitchRow(
        title = "Trim transparent edges",
        subtitle = "Removes empty space left by background removal.",
        checked = state.style.trimEdges,
        onCheckedChange = { trim -> onUpdate { it.copy(trimEdges = trim) } },
    )
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppText(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(64.dp))
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onChange,
            valueRange = valueRange,
            modifier = Modifier.weight(1f),
        )
        AppText(display, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(50.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorRow(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SWATCHES.forEach { color ->
            val isSelected = selected == color
            Box(
                Modifier
                    .size(if (isSelected) 34.dp else 28.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        shape = CircleShape,
                    )
                    .clickable { onSelect(color) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        Icons.Rounded.Check,
                        null,
                        tint = if (color == 0xFFFFFFFF.toInt()) Color.Black else Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}
