package com.stickered.app.ui.pack

import com.stickered.app.ui.i18n.tr

import com.stickered.app.ui.i18n.AppText

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickered.app.core.formatBytes
import com.stickered.app.core.formatDuration
import com.stickered.app.data.PackHealth
import com.stickered.app.data.MIN_PACK
import com.stickered.app.data.PackType
import com.stickered.app.data.PackValidator
import com.stickered.app.data.Sticker
import com.stickered.app.data.StickerPack
import com.stickered.app.data.accentColor
import com.stickered.app.ui.AppViewModel
import com.stickered.app.ui.Route
import com.stickered.app.ui.components.BottomSpacer
import com.stickered.app.ui.components.Checkerboard
import com.stickered.app.ui.components.ConfirmDialog
import com.stickered.app.ui.components.DashedPanel
import com.stickered.app.ui.components.DieCutSticker
import com.stickered.app.ui.components.Pill
import com.stickered.app.ui.components.ProgressBanner
import com.stickered.app.ui.components.SectionHeader
import com.stickered.app.ui.components.StickerThumb
import com.stickered.app.ui.components.SwitchRow
import com.stickered.app.ui.components.TextPromptDialog
import com.stickered.app.whatsapp.WhatsAppGateway

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackScreen(app: AppViewModel, packId: String) {
    val packs by app.packs.collectAsStateWithLifecycle()
    val progress by app.importProgress.collectAsStateWithLifecycle()
    val settings by app.settings.collectAsStateWithLifecycle()
    val pack = packs.firstOrNull { it.identifier == packId }

    if (pack == null) {
        MissingPack(onBack = { app.back() })
        return
    }

    val context = LocalContext.current
    var health by remember(pack.identifier) { mutableStateOf<PackHealth?>(null) }
    var arrangeMode by remember { mutableStateOf(false) }
    var firstSelected by remember { mutableStateOf<String?>(null) }
    var detailSticker by remember { mutableStateOf<Sticker?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showDoctor by remember { mutableStateOf(false) }
    var pendingReplace by remember { mutableStateOf<Sticker?>(null) }

    val healthKey = "${pack.imageDataVersion}:${pack.stickers.size}:${pack.trayFileName}:${pack.name}:${pack.publisher}"
    LaunchedEffect(pack.identifier, healthKey) {
        health = PackValidator.inspect(app.store, pack)
    }

    val batchPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) app.importImages(pack.identifier, uris)
    }
    val editPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) app.startStudioQueue(pack.identifier, uris)
    }
    val replacePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        val target = pendingReplace
        if (uri != null && target != null) {
            app.openStudio(pack.identifier, uri, replaceStickerId = target.id, sticker = target)
        }
        pendingReplace = null
    }
    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri)
            if (mime?.startsWith("video/") == true || mime == "image/gif") {
                app.openAnimated(pack.identifier, uri)
            } else {
                app.notify("Animated packs accept videos and GIFs only")
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        PackTopBar(
            pack = pack,
            onBack = { app.back() },
            showMenu = showMenu,
            onShowMenu = { showMenu = it },
            onRename = { showRename = true },
            onDuplicate = { app.duplicatePack(pack) },
            onDoctor = { showDoctor = true },
            onDelete = { showDelete = true },
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PackSummaryCard(
                    pack = pack,
                    health = health,
                    app = app,
                    onAddToWhatsApp = { app.requestWhatsApp(pack) },
                    onShowDoctor = { showDoctor = true },
                )
            }

            if (progress.active) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ProgressBanner(progress.title, progress.detail, progress.fraction)
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionHeader(
                        title = "Stickers",
                        trailing = if (arrangeMode) "Tap two to swap" else "${pack.stickers.size}/30",
                        modifier = Modifier.weight(1f),
                    )
                    if (pack.stickers.size > 1) {
                        TextButton(onClick = {
                            arrangeMode = !arrangeMode
                            firstSelected = null
                        }) {
                            AppText(if (arrangeMode) "Done" else "Arrange")
                        }
                    }
                }
            }

            if (pack.stickers.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    DashedPanel(
                        Modifier
                            .fillMaxWidth()
                            .height(210.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(12.dp))
                        AppText("Empty canvas", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        AppText(
                            if (pack.isAnimated) "Add a video or GIF to start. You'll preview the trim and size before encoding."
                            else "Add photos to start. Quick add them as-is, or edit each one in the studio.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        FilledTonalButton(onClick = { showAddSheet = true }) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            AppText("Add stickers")
                        }
                    }
                }
            } else {
                items(pack.stickers, key = { it.id }) { sticker ->
                    val checker = health?.stickers?.firstOrNull { it.stickerId == sticker.id }
                    StickerTile(
                        app = app,
                        pack = pack,
                        sticker = sticker,
                        index = pack.stickers.indexOf(sticker),
                        selected = firstSelected == sticker.id,
                        arrangeMode = arrangeMode,
                        durationMs = checker?.durationMs ?: 0L,
                        hasWarning = checker?.hasBlocker == true,
                        onClick = {
                            if (arrangeMode) {
                                val first = firstSelected
                                if (first == null) {
                                    firstSelected = sticker.id
                                } else if (first != sticker.id) {
                                    val other = pack.stickers.firstOrNull { it.id == first }
                                    if (other != null) app.swapStickers(pack, other, sticker)
                                    firstSelected = null
                                } else {
                                    firstSelected = null
                                }
                            } else {
                                detailSticker = sticker
                            }
                        },
                    )
                }
            }

            item {
                AddTile(
                    animated = pack.isAnimated,
                    onClick = { showAddSheet = true },
                    enabled = pack.stickers.size < 30,
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                PackContractCard(pack)
            }

            item(span = { GridItemSpan(maxLineSpan) }) { BottomSpacer() }
        }
    }

    if (showAddSheet) {
        AddStickerSheet(
            animated = pack.isAnimated,
            autoCutout = settings.autoCutout,
            onToggleAutoCutout = { app.updateSettings { s -> s.copy(autoCutout = !s.autoCutout) } },
            onDismiss = { showAddSheet = false },
            onQuickAdd = {
                showAddSheet = false
                batchPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onEditMany = {
                showAddSheet = false
                editPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onPickVideo = {
                showAddSheet = false
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onOpenInbox = {
                showAddSheet = false
                app.navigate(Route.Inbox)
            },
        )
    }

    detailSticker?.let { sticker ->
        val current = packs.firstOrNull { it.identifier == pack.identifier } ?: pack
        val freshSticker = current.stickers.firstOrNull { it.id == sticker.id }
        if (freshSticker == null) {
            detailSticker = null
        } else {
            StickerDetailSheet(
                app = app,
                pack = current,
                sticker = freshSticker,
                checker = health?.stickers?.firstOrNull { it.stickerId == freshSticker.id },
                onDismiss = { detailSticker = null },
                onReplace = {
                    pendingReplace = freshSticker
                    detailSticker = null
                    replacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
        }
    }

    if (showRename) {
        TextPromptDialog(
            title = "Rename pack",
            label = "Pack name",
            initial = pack.name,
            onConfirm = { app.renamePack(pack, it) },
            onDismiss = { showRename = false },
        )
    }

    if (showDelete) {
        ConfirmDialog(
            title = "Delete \u201C${pack.name}\u201D?",
            message = "This removes ${pack.stickers.size} sticker(s) from this device. If it was added to WhatsApp, it will stop working.",
            onConfirm = { app.deletePack(pack) },
            onDismiss = { showDelete = false },
        )
    }

    if (showDoctor) {
        PackDoctorSheet(
            pack = pack,
            health = health,
            authority = WhatsAppGateway.authority(context),
            onDismiss = { showDoctor = false },
        )
    }
}

@Composable
private fun PackTopBar(
    pack: StickerPack,
    onBack: () -> Unit,
    showMenu: Boolean,
    onShowMenu: (Boolean) -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDoctor: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = tr("Back"))
        }
        Column(Modifier.weight(1f)) {
            AppText(
                pack.name,
                translate = false,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(pack.accentColor())),
                )
                Spacer(Modifier.width(6.dp))
                AppText(
                    if (pack.isAnimated) "Animated pack" else "Static pack",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box {
            IconButton(onClick = { onShowMenu(true) }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = tr("More"))
            }
            androidx.compose.material3.DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { onShowMenu(false) },
            ) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { AppText("Rename") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = { onShowMenu(false); onRename() },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { AppText("Duplicate pack") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                    onClick = { onShowMenu(false); onDuplicate() },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { AppText("Pack doctor") },
                    leadingIcon = { Icon(Icons.Rounded.Info, null) },
                    onClick = { onShowMenu(false); onDoctor() },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { AppText("Delete pack") },
                    leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                    onClick = { onShowMenu(false); onDelete() },
                )
            }
        }
    }
}

@Composable
private fun PackSummaryCard(
    pack: StickerPack,
    health: PackHealth?,
    app: AppViewModel,
    onAddToWhatsApp: () -> Unit,
    onShowDoctor: () -> Unit,
) {
    val ready = health?.ready == true
    val count = pack.stickers.size
    val canPad = count in 1 until MIN_PACK
    val accent = Color(pack.accentColor())
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(accent.copy(alpha = 0.4f)),
                    )
                    DieCutSticker(
                        file = app.packFile(pack) ?: app.trayOrPreviewFile(pack),
                        modifier = Modifier.size(70.dp),
                        rotation = -4f,
                        padding = 5.dp,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(
                            "${pack.stickers.size}/30",
                            container = MaterialTheme.colorScheme.surfaceVariant,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Pill(
                            formatBytes(health?.totalBytes ?: 0L),
                            container = MaterialTheme.colorScheme.surfaceVariant,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    val syncText = when {
                        pack.lastSyncedVersion < 0 -> "Never sent to WhatsApp"
                        pack.imageDataVersion > pack.lastSyncedVersion -> "Changed since last send"
                        else -> "WhatsApp has this version"
                    }
                    AppText(
                        syncText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (pack.imageDataVersion > pack.lastSyncedVersion) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            when {
                health == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    AppText("Checking pack\u2026", style = MaterialTheme.typography.bodySmall)
                }

                ready && canPad -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Warning, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            AppText(
                                "Mini pack: WhatsApp may accept it. If it rejects the pack, add copies.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                ready -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(14.dp), tint = Color(0xFF171614))
                    }
                    Spacer(Modifier.width(8.dp))
                    AppText("Ready for WhatsApp", style = MaterialTheme.typography.labelLarge)
                }

                else -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Warning, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                AppText(
                                    "Fix ${health.blockers.size} issue${if (health.blockers.size == 1) "" else "s"} before sending",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            health.blockers.take(3).forEach { issue ->
                                AppText("\u2022 ${issue.message}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (health.blockers.size > 3) {
                                TextButton(onClick = onShowDoctor) { AppText("See all") }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            androidx.compose.material3.Button(
                onClick = onAddToWhatsApp,
                enabled = ready,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                AppText("Add to WhatsApp")
            }
            if (canPad) {
                Spacer(Modifier.height(2.dp))
                TextButton(
                    onClick = { app.requestCopies(pack) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AppText("Add with copies")
                }
                AppText(
                    "WhatsApp normally needs 3. If it rejects this mini pack, use Add with copies.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!ready && health != null) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onShowDoctor, modifier = Modifier.fillMaxWidth()) {
                    AppText("Open pack doctor")
                }
            }
        }
    }
}

@Composable
private fun StickerTile(
    app: AppViewModel,
    pack: StickerPack,
    sticker: Sticker,
    index: Int,
    selected: Boolean,
    arrangeMode: Boolean,
    durationMs: Long,
    hasWarning: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .aspectRatio(1f)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            Checkerboard(Modifier.fillMaxSize(), cell = 8.dp)
            StickerThumb(
                file = app.stickerFile(pack, sticker),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp),
                contentDescription = "Sticker ${index + 1}",
            )
            if (arrangeMode) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.secondary else Color(0xFF171614).copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AppText(
                        (index + 1).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) Color(0xFF171614) else Color.White,
                    )
                }
            } else {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF171614).copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AppText(
                        (index + 1).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
            if (pack.isAnimated && durationMs > 0) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF171614).copy(alpha = 0.72f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(10.dp))
                        AppText(
                            formatDuration(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
            if (!arrangeMode && hasWarning) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.onError, modifier = Modifier.size(11.dp))
                }
            }
            if (sticker.emojis.isNotEmpty() && !arrangeMode) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    AppText(sticker.emojis.first(), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun AddTile(animated: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .aspectRatio(1f)
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
    ) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                if (animated) Icons.Rounded.Movie else Icons.Rounded.AddPhotoAlternate,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.height(4.dp))
            AppText(
                if (enabled) "Add" else "Full",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PackContractCard(pack: StickerPack) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                AppText("WhatsApp contract", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(8.dp))
            ContractRow("Pack ID", pack.identifier)
            ContractRow("Authority", WhatsAppGateway.authority(context))
            ContractRow("Data version", "v${pack.imageDataVersion}")
            ContractRow("Tray icon", if (pack.trayFileName != null) "tray.webp \u00b7 96 px" else "missing")
        }
    }
}

@Composable
private fun ContractRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        AppText(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AppText(
            value,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun MissingPack(onBack: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AppText("This pack is gone", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            AppText("It may have been deleted.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onBack) { AppText("Go back") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddStickerSheet(
    animated: Boolean,
    autoCutout: Boolean,
    onToggleAutoCutout: () -> Unit,
    onDismiss: () -> Unit,
    onQuickAdd: () -> Unit,
    onEditMany: () -> Unit,
    onPickVideo: () -> Unit,
    onOpenInbox: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 40.dp),
        ) {
            AppText("Add to ${if (animated) "animated" else "static"} pack", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            AppText(
                if (animated) {
                    "You will preview the selected trim and estimated file size before encoding. Frame 0 is what WhatsApp loops on."
                } else {
                    "Quick add converts photos exactly as they are. Edit opens the full studio for each photo you pick."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            if (animated) {
                SheetOption(
                    icon = Icons.Rounded.Movie,
                    title = "Pick a video or GIF",
                    subtitle = "Trim, crop, preview motion and check the size",
                    onClick = onPickVideo,
                )
            } else {
                SheetOption(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = "Quick add photos",
                    subtitle = "No editing - great for memes, screenshots and ready-made art",
                    onClick = onQuickAdd,
                )
                SheetOption(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Edit photos one by one",
                    subtitle = "Pick one or many, then cut out, outline and caption each",
                    onClick = onEditMany,
                )
                Spacer(Modifier.height(2.dp))
                SwitchRow(
                    title = "Remove backgrounds automatically",
                    subtitle = "Applies to quick add. The editor also has a brush for touch-ups.",
                    checked = autoCutout,
                    onCheckedChange = { onToggleAutoCutout() },
                )
                Spacer(Modifier.height(8.dp))
            }

            SheetOption(
                icon = Icons.Rounded.Inbox,
                title = "From inbox",
                subtitle = "Use photos or clips shared into Stickered",
                onClick = onOpenInbox,
            )
            Spacer(Modifier.height(10.dp))
            AppText(
                "A pack needs at least 3 stickers before WhatsApp accepts it.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SheetOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = Color(0xFF171614), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                AppText(title, style = MaterialTheme.typography.titleSmall)
                AppText(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
