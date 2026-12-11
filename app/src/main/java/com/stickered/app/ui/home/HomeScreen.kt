package com.stickered.app.ui.home

import com.stickered.app.ui.i18n.tr

import com.stickered.app.ui.i18n.AppText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickered.app.core.formatBytes
import com.stickered.app.data.MIN_PACK
import com.stickered.app.data.PACK_ACCENTS
import com.stickered.app.data.PackType
import com.stickered.app.data.StickerPack
import com.stickered.app.data.accentColor
import com.stickered.app.ui.AppViewModel
import com.stickered.app.ui.Route
import com.stickered.app.ui.components.AccentSwatches
import com.stickered.app.ui.components.BottomSpacer
import com.stickered.app.ui.components.ConfirmDialog
import com.stickered.app.ui.components.DashedPanel
import com.stickered.app.ui.components.DieCutSticker
import com.stickered.app.ui.components.PaperDots
import com.stickered.app.ui.components.Pill
import com.stickered.app.ui.components.ProgressBanner
import com.stickered.app.ui.components.SectionHeader
import com.stickered.app.ui.components.StatChip

@Composable
fun HomeScreen(app: AppViewModel, onOpenSettings: () -> Unit) {
    val packs by app.packs.collectAsStateWithLifecycle()
    val inbox by app.inbox.collectAsStateWithLifecycle()
    val storage by app.storageBytes.collectAsStateWithLifecycle()
    val progress by app.importProgress.collectAsStateWithLifecycle()

    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<StickerPack?>(null) }
    var deleteTarget by remember { mutableStateOf<StickerPack?>(null) }

    val stickerCount = packs.sumOf { it.stickers.size }

    LaunchedEffect(packs) { app.refreshStorage() }

    Box(Modifier.fillMaxSize()) {
        PaperDots(Modifier.fillMaxSize())
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                BrandRow(
                    inboxCount = inbox.size,
                    onOpenInbox = { app.navigate(Route.Inbox) },
                    onOpenSettings = onOpenSettings,
                )
            }
            item {
                Column {
                    AppText(
                        "Stick it.",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(6.dp))
                    AppText(
                        "Turn photos, videos and questionable screenshots into stickers for your chats.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatChip("${packs.size} ${if (packs.size == 1) "pack" else "packs"}")
                        StatChip("$stickerCount stickers")
                        StatChip(formatBytes(storage))
                    }
                }
            }

            if (progress.active) {
                item {
                    ProgressBanner(
                        title = progress.title,
                        detail = progress.detail,
                        fraction = progress.fraction,
                    )
                }
            }

            if (inbox.isNotEmpty()) {
                item {
                    InboxBanner(count = inbox.size) { app.navigate(Route.Inbox) }
                }
            }

            item {
                Surface(
                    onClick = { showCreate = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Color(0xFF171614))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            AppText("New pack", style = MaterialTheme.typography.titleLarge)
                            AppText(
                                "Static stickers or animated clips",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.66f),
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f))
                    }
                }
            }

            item {
                SectionHeader(
                    title = if (packs.isEmpty()) "Your packs" else "Your packs",
                    trailing = if (packs.isEmpty()) null else "${packs.size} total",
                )
            }

            if (packs.isEmpty()) {
                item {
                    EmptyPacks {
                        showCreate = true
                    }
                }
            } else {
                items(
                    count = (packs.size + 1) / 2,
                    key = { index -> packs[index * 2].identifier },
                ) { rowIndex ->
                    val start = rowIndex * 2
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val first = packs[start]
                        PackCard(
                            pack = first,
                            index = start,
                            app = app,
                            modifier = Modifier.weight(1f),
                            onOpen = { app.navigate(Route.Pack(first.identifier)) },
                            onRename = { renameTarget = first },
                            onDelete = { deleteTarget = first },
                        )
                        val second = packs.getOrNull(start + 1)
                        if (second != null) {
                            PackCard(
                                pack = second,
                                index = start + 1,
                                app = app,
                                modifier = Modifier.weight(1f),
                                onOpen = { app.navigate(Route.Pack(second.identifier)) },
                                onRename = { renameTarget = second },
                                onDelete = { deleteTarget = second },
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            item { BottomSpacer() }
        }
    }

    if (showCreate) {
        CreatePackDialog(
            onDismiss = { showCreate = false },
            onCreate = { name, type, accent ->
                showCreate = false
                app.createPack(name, type, accent)
            },
        )
    }

    renameTarget?.let { pack ->
        com.stickered.app.ui.components.TextPromptDialog(
            title = "Rename pack",
            label = "Pack name",
            initial = pack.name,
            onConfirm = { app.renamePack(pack, it) },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { pack ->
        ConfirmDialog(
            title = "Delete \u201C${pack.name}\u201D?",
            message = "This removes the pack and all its stickers from this device. Packs already added to WhatsApp will stop working.",
            onConfirm = { app.deletePack(pack) },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun BrandRow(inboxCount: Int, onOpenInbox: () -> Unit, onOpenSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.secondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFF171614),
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        AppText(
            "Stickered",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black,
        )
        Spacer(Modifier.weight(1f))
        Box {
            IconButton(onClick = onOpenInbox) {
                Icon(Icons.Rounded.Inbox, contentDescription = tr("Inbox"))
            }
            if (inboxCount > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary),
                    contentAlignment = Alignment.Center,
                ) {
                    AppText(
                        inboxCount.coerceAtMost(9).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF171614),
                    )
                }
            }
        }
        IconButton(onClick = onOpenSettings) {
            Icon(Icons.Rounded.Settings, contentDescription = tr("Settings"))
        }
    }
}

@Composable
private fun InboxBanner(count: Int, onOpen: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Inbox, null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                AppText("$count shared ${if (count == 1) "item" else "items"} waiting", style = MaterialTheme.typography.titleSmall)
                AppText(
                    "Turn them into stickers in one go.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
                )
            }
            TextButton(onClick = onOpen) { AppText("Open") }
        }
    }
}

@Composable
private fun PackCard(
    pack: StickerPack,
    index: Int,
    app: AppViewModel,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val accent = Color(pack.accentColor())
    val preview = app.packFile(pack)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
        ),
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.clickable(onClick = onOpen)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(accent.copy(alpha = 0.42f)),
            ) {
                PaperDots(Modifier.fillMaxSize())
                DieCutSticker(
                    file = preview,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxHeight()
                        .padding(vertical = 16.dp)
                        .aspectRatio(1f),
                    rotation = if (index % 2 == 0) -3f else 3f,
                    padding = 6.dp,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Pill(
                        text = if (pack.isAnimated) "ANIMATED" else "STATIC",
                        container = Color(0xFF171614).copy(alpha = 0.82f),
                        content = Color.White,
                        modifier = Modifier.align(Alignment.Top),
                    )
                    Box {
                        IconButton(
                            onClick = { menu = true },
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF171614).copy(alpha = 0.55f)),
                        ) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = tr("Pack actions"),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { AppText("Add to WhatsApp") },
                                leadingIcon = { Icon(Icons.Rounded.Share, null) },
                                onClick = { menu = false; app.requestWhatsApp(pack) },
                            )
                            DropdownMenuItem(
                                text = { AppText("Rename") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                onClick = { menu = false; onRename() },
                            )
                            DropdownMenuItem(
                                text = { AppText("Duplicate") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                onClick = { menu = false; app.duplicatePack(pack) },
                            )
                            DropdownMenuItem(
                                text = { AppText("Delete") },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                onClick = { menu = false; onDelete() },
                            )
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                AppText(
                    pack.name,
                    translate = false,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(
                        "${pack.stickers.size}/30",
                        container = if (pack.stickers.isNotEmpty()) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f)
                        },
                        content = MaterialTheme.colorScheme.onSurface,
                    )
                    if (pack.stickers.isEmpty()) {
                        Pill(
                            "Empty",
                            container = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f),
                            content = MaterialTheme.colorScheme.onSurface,
                        )
                    } else if (pack.stickers.size < MIN_PACK) {
                        Pill(
                            "Mini pack",
                            container = MaterialTheme.colorScheme.surfaceVariant,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (pack.needsSync) {
                        Pill("Re-sync", container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPacks(onCreate: () -> Unit) {
    DashedPanel(
        Modifier
            .fillMaxWidth()
            .height(250.dp),
    ) {
        Box(
            Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(28.dp), tint = Color(0xFF171614))
        }
        Spacer(Modifier.height(16.dp))
        AppText("No packs yet", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        AppText(
            "Your first masterpiece is one photo away.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onCreate) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            AppText("Create a pack")
        }
    }
}

@Composable
private fun CreatePackDialog(
    onDismiss: () -> Unit,
    onCreate: (String, PackType, Int) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(PackType.STATIC) }
    var accent by remember { mutableIntStateOf(PACK_ACCENTS.indices.random()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { AppText("New pack") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(128) },
                    label = { AppText("Pack name") },
                    placeholder = { AppText("Reaction Pack") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                AppText("Sticker type", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == PackType.STATIC,
                        onClick = { type = PackType.STATIC },
                        label = { AppText("Static") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Image, null, Modifier.size(FilterChipDefaults.IconSize))
                        },
                    )
                    FilterChip(
                        selected = type == PackType.ANIMATED,
                        onClick = { type = PackType.ANIMATED },
                        label = { AppText("Animated") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Movie, null, Modifier.size(FilterChipDefaults.IconSize))
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                AppText(
                    if (type == PackType.STATIC) {
                        "Photos and still images. Each sticker is under 100 KB."
                    } else {
                        "Videos and GIFs, max 10 seconds. Each sticker is under 500 KB."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))
                AppText("Card color", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(10.dp))
                AccentSwatches(selected = accent, onSelect = { accent = it })
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.ifBlank { "Untitled pack" }, type, accent) },
                colors = ButtonDefaults.buttonColors(),
            ) { AppText("Create pack") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { AppText("Cancel") }
        },
    )
}
