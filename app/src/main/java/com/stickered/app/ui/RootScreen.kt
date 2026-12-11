package com.stickered.app.ui

import com.stickered.app.ui.i18n.AppText

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickered.app.data.StickerPack
import com.stickered.app.ui.animated.AnimatedScreen
import com.stickered.app.ui.components.LoadingOverlay
import com.stickered.app.ui.home.HomeScreen
import com.stickered.app.ui.i18n.LocalStrings
import com.stickered.app.ui.i18n.stringsFor
import com.stickered.app.ui.inbox.InboxScreen
import com.stickered.app.ui.pack.PackScreen
import com.stickered.app.ui.settings.SettingsSheet
import com.stickered.app.ui.studio.StudioScreen
import com.stickered.app.ui.theme.StickeredTheme
import com.stickered.app.whatsapp.WhatsAppTarget

@Composable
fun StickeredRoot(app: AppViewModel) {
    val routes by app.routes.collectAsStateWithLifecycle()
    val settings by app.settings.collectAsStateWithLifecycle()
    val message by app.message.collectAsStateWithLifecycle()
    val busy by app.busy.collectAsStateWithLifecycle()
    val prompt by app.whatsappPrompt.collectAsStateWithLifecycle()
    val padPrompt by app.padPrompt.collectAsStateWithLifecycle()
    val targets by app.whatsappTargets.collectAsStateWithLifecycle()
    val whatsAppError by app.whatsAppError.collectAsStateWithLifecycle()
    val strings = stringsFor(settings.language)
    val snackbar = remember { SnackbarHostState() }
    var showSettings by remember { mutableStateOf(false) }
    var pendingWhatsApp by remember { mutableStateOf<WhatsAppLaunchRequest?>(null) }

    // WhatsApp's AddThirdPartyStickerPackActivity requires startActivityForResult and
    // checks getCallingActivity(); launching from an ActivityResult launcher satisfies it.
    val whatsAppLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        app.onWhatsAppResult(result.resultCode, result.data, pendingWhatsApp)
        pendingWhatsApp = null
    }

    LaunchedEffect(Unit) {
        app.whatsAppLaunches.collect { request ->
            pendingWhatsApp = request
            runCatching { whatsAppLauncher.launch(request.intent) }
                .onFailure {
                    pendingWhatsApp = null
                    app.notify("Could not open WhatsApp's sticker importer. Update WhatsApp and try again.")
                }
        }
    }

    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        snackbar.showSnackbar(strings.t(current.text))
        app.clearMessage(current.id)
    }

    BackHandler(enabled = routes.size > 1) { app.back() }

    CompositionLocalProvider(LocalStrings provides strings) {
        StickeredTheme(themeMode = settings.themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(Modifier.fillMaxSize()) {
                when (val route = routes.last()) {
                    is Route.Home -> HomeScreen(app) { showSettings = true }
                    is Route.Pack -> PackScreen(app, route.packId)
                    is Route.Studio -> StudioScreen(app, route)
                    is Route.Animated -> AnimatedScreen(app, route)
                    is Route.Inbox -> InboxScreen(app)
                }

                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(16.dp),
                )

                busy?.let { LoadingOverlay(it) }
            }
        }

        if (showSettings) {
            SettingsSheet(app) { showSettings = false }
        }

        prompt?.let { pack ->
            WhatsAppChooserDialog(
                packName = pack.name,
                targets = targets,
                onPick = { target -> app.addToWhatsApp(pack, target.packageName) },
                onDismiss = { app.dismissWhatsAppPrompt() },
            )
        }

        whatsAppError?.let { error ->
            WhatsAppErrorDialog(
                error = error,
                onRetryWithCopies = { app.addCopiesAndRetry() },
                onDismiss = { app.dismissWhatsAppError() },
            )
        }

        padPrompt?.let { pack ->
            PadPackDialog(
                pack = pack,
                onConfirm = { app.padAndSend() },
                onDismiss = { app.dismissPadPrompt() },
            )
        }
    }
    }
}

@Composable
private fun PadPackDialog(
    pack: StickerPack,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val message = if (pack.stickers.size == 1) {
        strings.t(
            "Only 1 sticker here. WhatsApp needs at least 3, so 2 identical copies will be added when you send. You can replace the copies with real stickers later.",
        )
    } else {
        strings.t(
            "Only 2 stickers here. WhatsApp needs at least 3, so 1 identical copy will be added when you send. You can replace it with a real sticker later.",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { AppText("WhatsApp needs 3 stickers") },
        text = {
            AppText(
                message,
                translate = false,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { AppText("Add copies and send") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { AppText("Cancel") }
        },
    )
}

@Composable
private fun WhatsAppErrorDialog(
    error: WhatsAppError,
    onRetryWithCopies: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { AppText("WhatsApp rejected this pack") },
        text = {
            Column {
                AppText(
                    error.message,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (error.canAddCopies) {
                    Spacer(Modifier.height(8.dp))
                    AppText(
                        "WhatsApp may still need 3 stickers. You can add copies and try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onRetryWithCopies) {
                        AppText("Add copies and retry")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { AppText("Close") }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString(error.message))
                    onDismiss()
                },
            ) { AppText("Copy") }
        },
    )
}

@Composable
private fun WhatsAppChooserDialog(
    packName: String,
    targets: List<WhatsAppTarget>,
    onPick: (WhatsAppTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { AppText("Send to which WhatsApp?") },
        text = {
            androidx.compose.foundation.layout.Column {
                AppText(
                    "Both WhatsApp apps are installed. Pick the one that should receive \u201C$packName\u201D.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                targets.forEach { target ->
                    TextButton(
                        onClick = { onPick(target) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { AppText(target.label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { AppText("Cancel") }
        },
    )
}
