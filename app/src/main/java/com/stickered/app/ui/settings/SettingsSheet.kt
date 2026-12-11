package com.stickered.app.ui.settings

import com.stickered.app.ui.i18n.AppText

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickered.app.BuildConfig
import com.stickered.app.core.formatBytes
import com.stickered.app.data.AppLanguage
import com.stickered.app.data.ThemeMode
import com.stickered.app.ui.AppViewModel
import com.stickered.app.ui.components.BudgetMeter
import com.stickered.app.ui.components.Pill
import com.stickered.app.ui.components.SwitchRow
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(app: AppViewModel, onDismiss: () -> Unit) {
    val settings by app.settings.collectAsStateWithLifecycle()
    val storage by app.storageBytes.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var publisher by remember { mutableStateOf(settings.publisher) }
    var emoji by remember { mutableStateOf(settings.defaultEmoji) }

    LaunchedEffect(Unit) { app.refreshStorage() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
        ) {
            AppText("Settings", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            AppText(
                "Defaults apply to new stickers and batch imports.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))

            AppText("Language", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { language ->
                    FilterChip(
                        selected = settings.language == language,
                        onClick = { app.updateSettings { it.copy(language = language) } },
                        label = {
                            AppText(
                                when (language) {
                                    AppLanguage.ES_AR -> "Español (Argentina)"
                                    AppLanguage.EN -> "English"
                                },
                            )
                        },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            AppText(
                "The app updates immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(22.dp))
            AppText("Identity", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = publisher,
                onValueChange = {
                    publisher = it.take(128)
                    app.updateSettings { s -> s.copy(publisher = publisher) }
                },
                label = { AppText("Publisher name") },
                supportingText = { AppText("Used for new packs. Shown in WhatsApp's pack info.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(22.dp))
            AppText("Default sticker look", style = MaterialTheme.typography.titleSmall)
            SwitchRow(
                title = "Contrast outline",
                subtitle = "Keeps stickers legible on dark wallpapers.",
                checked = settings.outlineEnabled,
                onCheckedChange = { app.updateSettings { s -> s.copy(outlineEnabled = it) } },
            )
            if (settings.outlineEnabled) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppText("Outline width", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(112.dp))
                    Slider(
                        value = settings.outlineWidth.toFloat(),
                        onValueChange = { app.updateSettings { s -> s.copy(outlineWidth = it.roundToInt()) } },
                        valueRange = 2f..18f,
                        steps = 15,
                        modifier = Modifier.weight(1f),
                    )
                    AppText("${settings.outlineWidth}px", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(42.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText("Safe margin", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(112.dp))
                Slider(
                    value = settings.margin.toFloat(),
                    onValueChange = { app.updateSettings { s -> s.copy(margin = it.roundToInt()) } },
                    valueRange = 0f..96f,
                    modifier = Modifier.weight(1f),
                )
                AppText("${settings.margin}px", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(42.dp))
            }
            SwitchRow(
                title = "Auto-remove backgrounds",
                subtitle = "Runs ML Kit cutout on every batch import. Slower, but tidy.",
                checked = settings.autoCutout,
                onCheckedChange = { app.updateSettings { s -> s.copy(autoCutout = it) } },
            )
            OutlinedTextField(
                value = emoji,
                onValueChange = {
                    emoji = it.take(8)
                    if (emoji.isNotBlank()) app.updateSettings { s -> s.copy(defaultEmoji = emoji) }
                },
                label = { AppText("Default emoji") },
                supportingText = { AppText("WhatsApp requires at least one emoji per sticker.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(22.dp))
            AppText("Appearance", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { app.updateSettings { s -> s.copy(themeMode = mode) } },
                        label = {
                            AppText(
                                when (mode) {
                                    ThemeMode.SYSTEM -> "System"
                                    ThemeMode.LIGHT -> "Light"
                                    ThemeMode.DARK -> "Dark"
                                },
                            )
                        },
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            AppText("Storage", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        AppText("Sticker library", style = MaterialTheme.typography.bodyMedium)
                        AppText(formatBytes(storage), style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { app.cleanupFiles() }, modifier = Modifier.weight(1f)) {
                            AppText("Clear temp")
                        }
                        OutlinedButton(onClick = { app.clearInbox() }, modifier = Modifier.weight(1f)) {
                            AppText("Clear inbox")
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText("Stickered", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Pill("v${BuildConfig.VERSION_NAME}", container = Color(0xFF171614), content = Color.White)
            }
            Spacer(Modifier.height(8.dp))
            AppText(
                "Every pack is served to WhatsApp through the official ContentProvider contract. " +
                    "Nothing leaves your phone. Keep Stickered installed or your packs disappear from the sticker tray.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            BudgetMeter(
                usedBytes = storage,
                limitBytes = 250L * 1024 * 1024,
                label = "Local library",
            )
            Spacer(Modifier.height(14.dp))
            AppText(
                "Sticker caps: 3\u201330 per pack \u00b7 512\u00d7512 \u00b7 100 KB static / 500 KB animated \u00b7 10 s max",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(40.dp))
        }
    }
}
