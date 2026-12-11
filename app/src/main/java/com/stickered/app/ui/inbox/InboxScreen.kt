package com.stickered.app.ui.inbox

import com.stickered.app.ui.i18n.tr

import com.stickered.app.ui.i18n.AppText

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickered.app.core.formatBytes
import com.stickered.app.data.InboxItem
import com.stickered.app.data.PackType
import com.stickered.app.data.StickerPack
import com.stickered.app.media.FrameSourceFactory
import com.stickered.app.studio.StickerDraftFactory
import com.stickered.app.ui.AppViewModel
import com.stickered.app.ui.components.Checkerboard
import com.stickered.app.ui.components.DashedPanel
import com.stickered.app.ui.components.Pill
import com.stickered.app.ui.components.ProgressBanner
import com.stickered.app.ui.components.StickerThumb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun InboxScreen(app: AppViewModel) {
    val items by app.inbox.collectAsStateWithLifecycle()
    val packs by app.packs.collectAsStateWithLifecycle()
    val progress by app.importProgress.collectAsStateWithLifecycle()

    val photos = items.filterNot { it.isVideo }
    val videos = items.filter { it.isVideo }
    var photoDest by remember { mutableStateOf<String?>(null) }
    var videoDest by remember { mutableStateOf<String?>(null) }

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
                AppText("Inbox", style = MaterialTheme.typography.titleLarge)
                AppText(
                    "${items.size} shared ${if (items.size == 1) "item" else "items"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (items.isNotEmpty()) {
                TextButton(onClick = { app.clearInbox() }) {
                    Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    AppText("Clear")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (progress.active) {
                item { ProgressBanner(progress.title, progress.detail, progress.fraction) }
            }

            if (items.isEmpty()) {
                item {
                    Spacer(Modifier.height(30.dp))
                    DashedPanel(
                        Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                    ) {
                        Box(
                            Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Inbox, null, modifier = Modifier.size(28.dp), tint = Color(0xFF171614))
                        }
                        Spacer(Modifier.height(16.dp))
                        AppText("Inbox empty", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        AppText(
                            "Share photos or videos to Stickered from Gallery, Chrome or any app to collect them here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (photos.isNotEmpty()) {
                item {
                    InboxSectionHeader("Photos", photos.size, Icons.Rounded.PhotoLibrary)
                }
                item {
                    DestinationRow(
                        packs = packs.filter { it.type == PackType.STATIC },
                        selected = photoDest,
                        autoLabel = "Auto: Shared stickers",
                        onSelect = { photoDest = it },
                    )
                }
                items(photos, key = { it.id }) { item ->
                    InboxRow(app, item) { app.removeInboxItem(item) }
                }
                item {
                    Button(
                        onClick = { app.importInbox(photos, photoDest) },
                        enabled = !progress.active,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (progress.active) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            AppText("Import ${photos.size} ${if (photos.size == 1) "photo" else "photos"}")
                        }
                    }
                }
            }

            if (videos.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    InboxSectionHeader("Videos & GIFs", videos.size, Icons.Rounded.Movie)
                }
                item {
                    DestinationRow(
                        packs = packs.filter { it.type == PackType.ANIMATED },
                        selected = videoDest,
                        autoLabel = "Auto: Shared motion",
                        onSelect = { videoDest = it },
                    )
                }
                items(videos, key = { it.id }) { item ->
                    InboxRow(app, item) { app.removeInboxItem(item) }
                }
                item {
                    Button(
                        onClick = { app.importInbox(videos, videoDest) },
                        enabled = !progress.active,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Movie, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        AppText("Import ${videos.size} ${if (videos.size == 1) "clip" else "clips"}")
                    }
                }
            }

            item {
                AppText(
                    "Items are copied into Stickered while importing. Imports are removed from the inbox automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Spacer(Modifier.height(40.dp).navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun InboxSectionHeader(title: String, count: Int, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        AppText(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Pill("$count", container = MaterialTheme.colorScheme.surfaceVariant)
    }
}

@Composable
private fun DestinationRow(
    packs: List<StickerPack>,
    selected: String?,
    autoLabel: String,
    onSelect: (String?) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { AppText(autoLabel) },
        )
        packs.forEach { pack ->
            FilterChip(
                selected = selected == pack.identifier,
                onClick = { onSelect(pack.identifier) },
                label = { AppText(pack.name, maxLines = 1, overflow = TextOverflow.Ellipsis, translate = false) },
            )
        }
    }
}

@Composable
private fun InboxRow(app: AppViewModel, item: InboxItem, onRemove: () -> Unit) {
    val file = app.inboxStore.fileFor(item)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                Checkerboard(Modifier.fillMaxSize(), cell = 8.dp)
                if (item.isVideo) {
                    VideoThumbnail(file)
                } else {
                    StickerThumb(
                        file = file,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF171614).copy(alpha = 0.7f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    AppText(
                        item.mimeType.substringAfter('/').uppercase().take(4),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                AppText(
                    item.displayName.ifBlank {
                        if (item.isVideo) tr("Shared clip") else tr("Shared photo")
                    },
                    translate = false,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AppText(
                    "${formatBytes(file.length())} \u00b7 ${item.mimeType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Delete, contentDescription = tr("Remove"), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun VideoThumbnail(file: java.io.File) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val source = FrameSourceFactory.open(context, Uri.fromFile(file), "video/*")
                try {
                    source.frameAt(source.durationMs / 4)
                } finally {
                    source.close()
                }
            }.getOrNull()?.let { StickerDraftFactory.downscale(it, 160) }
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Movie, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
