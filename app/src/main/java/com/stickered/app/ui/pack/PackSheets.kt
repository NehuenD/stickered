package com.stickered.app.ui.pack

import com.stickered.app.ui.i18n.tr

import com.stickered.app.ui.i18n.AppText

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stickered.app.core.formatBytes
import com.stickered.app.core.formatDuration
import com.stickered.app.data.ANIMATED_A11Y_LIMIT
import com.stickered.app.data.ANIMATED_LIMIT_BYTES
import com.stickered.app.data.IssueLevel
import com.stickered.app.data.MAX_ANIMATION_MS
import com.stickered.app.data.MAX_EMOJIS
import com.stickered.app.data.PackHealth
import com.stickered.app.data.STATIC_A11Y_LIMIT
import com.stickered.app.data.STATIC_LIMIT_BYTES
import com.stickered.app.data.Sticker
import com.stickered.app.data.StickerCheck
import com.stickered.app.data.StickerPack
import com.stickered.app.ui.AppViewModel
import com.stickered.app.ui.components.BudgetMeter
import com.stickered.app.ui.components.Checkerboard
import com.stickered.app.ui.components.ConfirmDialog
import com.stickered.app.ui.components.Pill
import com.stickered.app.ui.components.StickerThumb
import com.stickered.app.ui.i18n.LocalStrings

private val EMOJI_CHOICES = listOf(
    "\uD83D\uDE00", "\uD83D\uDE02", "\uD83D\uDE0D", "\uD83D\uDE0E", "\uD83D\uDE31", "\uD83D\uDE2D",
    "\uD83D\uDE21", "\uD83D\uDE24", "\uD83E\uDD73", "\uD83E\uDD14", "\uD83D\uDE09", "\uD83D\uDE18",
    "\uD83D\uDC4D", "\uD83D\uDC4E", "\uD83D\uDC4F", "\uD83D\uDE4F", "\uD83D\uDCAA", "\uD83E\uDD1D",
    "\u2764\uFE0F", "\uD83D\uDD25", "\u2728", "\uD83C\uDF89", "\uD83D\uDCAF", "\uD83D\uDC40",
    "\uD83D\uDC36", "\uD83D\uDC31", "\uD83C\uDF55", "\u2615", "\uD83C\uDF08", "\uD83D\uDE80",
    "\uD83D\uDCB8", "\uD83E\uDD2F", "\uD83D\uDE44", "\uD83D\uDCA9", "\uD83D\uDC7B", "\uD83E\uDD21",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerDetailSheet(
    app: AppViewModel,
    pack: StickerPack,
    sticker: Sticker,
    checker: StickerCheck?,
    onDismiss: () -> Unit,
    onReplace: () -> Unit,
) {
    var showEmoji by remember { mutableStateOf(false) }
    var showAlt by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val strings = LocalStrings.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    AppText("Sticker detail", style = MaterialTheme.typography.headlineSmall)
                    AppText(
                        sticker.fileName,
                        translate = false,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Pill(
                    if (pack.isAnimated) "ANIMATED" else "STATIC",
                    container = Color(0xFF171614),
                    content = Color.White,
                )
            }
            Spacer(Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                ) {
                    Checkerboard(Modifier.fillMaxSize(), cell = 14.dp)
                    StickerThumb(
                        file = app.stickerFile(pack, sticker),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        contentDescription = tr("Sticker preview"),
                    )
                    if (pack.isAnimated) {
                        Row(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF171614).copy(alpha = 0.75f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            AppText(
                                "${formatDuration(checker?.durationMs ?: 0L)} \u00b7 ${checker?.frameCount ?: 0} frames",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(
                    formatBytes(checker?.sizeBytes ?: 0L),
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Pill(
                    "${checker?.width ?: 0}\u00d7${checker?.height ?: 0}",
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Pill(
                    if (pack.isAnimated) "max 500 KB" else "max 100 KB",
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(20.dp))
            BudgetMeter(
                usedBytes = checker?.sizeBytes ?: 0L,
                limitBytes = if (pack.isAnimated) ANIMATED_LIMIT_BYTES.toLong() else STATIC_LIMIT_BYTES.toLong(),
                label = "File size",
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(22.dp))
            DetailSection(
                title = "Emojis",
                value = if (sticker.emojis.isEmpty()) {
                    strings.t("None - WhatsApp needs at least one")
                } else {
                    sticker.emojis.joinToString("  ")
                },
                action = "Edit",
                onAction = { showEmoji = true },
            )
            Spacer(Modifier.height(12.dp))
            DetailSection(
                title = "Accessibility text",
                value = sticker.accessibilityText.ifBlank { strings.t("No description") },
                action = "Edit",
                onAction = { showAlt = true },
                supporting = "Up to ${if (pack.isAnimated) ANIMATED_A11Y_LIMIT else STATIC_A11Y_LIMIT} characters. Used by screen readers in WhatsApp.",
            )

            if (checker != null && checker.issues.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        checker.issues.forEach { issue ->
                            Row {
                                Icon(Icons.Rounded.Warning, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                AppText(issue.message, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            if (!pack.isAnimated) {
                OutlinedButton(
                    onClick = onReplace,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    AppText("Replace image")
                }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(
                onClick = { app.setTrayFromSticker(pack, sticker) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                AppText("Use as tray icon")
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                AppText("Delete sticker")
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (showEmoji) {
        EmojiDialog(
            initial = sticker.emojis,
            onDismiss = { showEmoji = false },
            onSave = { emojis ->
                app.updateStickerMeta(pack, sticker, emojis, sticker.accessibilityText)
                showEmoji = false
            },
        )
    }

    if (showAlt) {
        AltTextDialog(
            initial = sticker.accessibilityText,
            limit = if (pack.isAnimated) ANIMATED_A11Y_LIMIT else STATIC_A11Y_LIMIT,
            onDismiss = { showAlt = false },
            onSave = { text ->
                app.updateStickerMeta(pack, sticker, sticker.emojis, text)
                showAlt = false
            },
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete this sticker?",
            message = "It will be removed from the pack immediately.",
            onConfirm = {
                app.deleteSticker(pack, sticker)
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun DetailSection(
    title: String,
    value: String,
    action: String,
    onAction: () -> Unit,
    supporting: String? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            AppText(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            AppText(value, style = MaterialTheme.typography.bodyLarge, translate = false)
            if (supporting != null) {
                Spacer(Modifier.height(2.dp))
                AppText(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(onClick = onAction) { AppText(action) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmojiDialog(
    initial: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    var selected by remember { mutableStateOf(initial.take(MAX_EMOJIS)) }
    var custom by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { AppText("Emojis") },
        text = {
            Column {
                AppText(
                    "WhatsApp needs 1 to $MAX_EMOJIS emojis for every sticker. They power search and suggestions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    selected.forEach { emoji ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.clickable { selected = selected - emoji },
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppText(emoji, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Rounded.Close, null, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                    if (selected.isEmpty()) {
                        Pill("Nothing selected", container = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    EMOJI_CHOICES.forEach { emoji ->
                        Surface(
                            modifier = Modifier
                                .padding(2.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selected = if (selected.contains(emoji)) {
                                        selected - emoji
                                    } else {
                                        (selected + emoji).take(MAX_EMOJIS)
                                    }
                                },
                            color = if (selected.contains(emoji)) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                Color.Transparent
                            },
                        ) {
                            AppText(
                                emoji,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(7.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it.take(8) },
                        label = { AppText("Custom emoji") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            if (custom.isNotBlank()) {
                                selected = (selected + custom.trim()).distinct().take(MAX_EMOJIS)
                                custom = ""
                            }
                        },
                    ) { AppText("Add") }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selected) },
                enabled = selected.isNotEmpty(),
            ) { AppText("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { AppText("Cancel") } },
    )
}

@Composable
private fun AltTextDialog(
    initial: String,
    limit: Int,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial.take(limit)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { AppText("Accessibility text") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(limit) },
                    minLines = 3,
                    label = { AppText("Describe the sticker") },
                    supportingText = { AppText("${text.length}/$limit") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(text.trim()) }) { AppText("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { AppText("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackDoctorSheet(
    pack: StickerPack,
    health: PackHealth?,
    authority: String,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    AppText("Pack doctor", style = MaterialTheme.typography.headlineSmall)
                    AppText(
                        if (health?.ready == true) "Everything checks out" else "${health?.blockers?.size ?: 0} blocker(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(buildReport(pack, health, authority)))
                    },
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    AppText("Copy")
                }
            }
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (health?.ready == true) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (health?.ready == true) Icons.Rounded.Check else Icons.Rounded.Warning,
                                null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            AppText(
                                if (health?.ready == true) {
                                    "This pack can be imported by WhatsApp right now."
                                } else {
                                    "WhatsApp will reject this pack until every blocker is fixed."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                health?.issues?.forEach { issue ->
                    item {
                        IssueRow(issue.level, issue.message)
                    }
                }

                item {
                    DoctorSection("Tray icon") {
                        DoctorLine("File", pack.trayFileName ?: "missing")
                        DoctorLine("Size", formatBytes(health?.trayBytes ?: 0L) + " / 50 KB")
                        DoctorLine("Dimensions", "${health?.trayWidth ?: 0} \u00d7 ${health?.trayHeight ?: 0} (24\u2013512 allowed)")
                    }
                }

                item {
                    DoctorSection("Stickers (${pack.stickers.size}/30)") {
                        DoctorLine("Type", if (pack.isAnimated) "Animated, 500 KB cap, 10 s max" else "Static, 100 KB cap")
                        DoctorLine("Total size", formatBytes(health?.totalBytes ?: 0L))
                    }
                }

                items(health?.stickers.orEmpty(), key = { it.stickerId }) { sticker ->
                    StickerDoctorRow(sticker)
                }

                item {
                    DoctorSection("WhatsApp handoff") {
                        DoctorLine("Authority", authority, monospace = true)
                        DoctorLine("Action", "com.whatsapp.intent.action.ENABLE_STICKER_PACK", monospace = true)
                        DoctorLine("Data version", "v${pack.imageDataVersion}")
                        DoctorLine(
                            "Last sent",
                            if (pack.lastSyncedVersion < 0) "never" else "v${pack.lastSyncedVersion}",
                        )
                        Spacer(Modifier.height(6.dp))
                        AppText(
                            "Bump happens automatically on every add, delete, reorder, tray or alt-text change. " +
                                "WhatsApp re-fetches assets when the version changes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                item {
                    DoctorSection("Rules") {
                        DoctorLine("Pack size", "3 to 30 stickers")
                        DoctorLine("Canvas", "exactly 512 \u00d7 512 px")
                        DoctorLine("Static", "\u2264 100 KB, single frame")
                        DoctorLine("Animated", "\u2264 500 KB, \u2264 10 s, frames \u2265 8 ms")
                        DoctorLine("Emojis", "1 to 3 per sticker")
                        DoctorLine("Alt text", "125 static / 255 animated chars")
                        DoctorLine("Max animation", "${MAX_ANIMATION_MS / 1000} seconds")
                    }
                }
            }
        }
    }
}

@Composable
private fun IssueRow(level: IssueLevel, message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (level == IssueLevel.BLOCKER) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp)) {
            Icon(
                if (level == IssueLevel.BLOCKER) Icons.Rounded.Warning else Icons.Rounded.Info,
                null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            AppText(message, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DoctorSection(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            AppText(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun DoctorLine(label: String, value: String, monospace: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        AppText(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AppText(
            value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun StickerDoctorRow(sticker: StickerCheck) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (sticker.hasBlocker) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText(sticker.fileName, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f), translate = false)
                AppText(formatBytes(sticker.sizeBytes), style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(4.dp))
            val meta = if (sticker.animated) {
                "${sticker.frameCount} frames \u00b7 ${formatDuration(sticker.durationMs)}"
            } else {
                "static"
            }
            AppText(
                "${sticker.width}\u00d7${sticker.height} \u00b7 $meta \u00b7 ${sticker.emojis.joinToString(" ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (sticker.emojis.isEmpty()) {
                AppText("No emoji assigned", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            sticker.issues.forEach { issue ->
                Spacer(Modifier.height(3.dp))
                AppText("\u2022 ${issue.message}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun buildReport(pack: StickerPack, health: PackHealth?, authority: String): String = buildString {
    appendLine("Stickered pack report")
    appendLine("name: ${pack.name}")
    appendLine("identifier: ${pack.identifier}")
    appendLine("authority: $authority")
    appendLine("type: ${pack.type}")
    appendLine("version: ${pack.imageDataVersion} (last sent: ${pack.lastSyncedVersion})")
    appendLine("stickers: ${pack.stickers.size}")
    appendLine("total: ${formatBytes(health?.totalBytes ?: 0L)}")
    appendLine("ready: ${health?.ready == true}")
    health?.issues?.forEach { appendLine("issue: ${it.level} - ${it.message}") }
    health?.stickers?.forEach { s ->
        appendLine("sticker ${s.fileName}: ${s.width}x${s.height} ${s.sizeBytes}B frames=${s.frameCount} dur=${s.durationMs}")
        s.issues.forEach { appendLine("  issue: ${it.message}") }
    }
}
