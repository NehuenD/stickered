package com.stickered.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickered.app.ui.animated.AnimatedScreen
import com.stickered.app.ui.components.LoadingOverlay
import com.stickered.app.ui.home.HomeScreen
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
    val targets by app.whatsappTargets.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        snackbar.showSnackbar(current.text)
        app.clearMessage(current.id)
    }

    BackHandler(enabled = routes.size > 1) { app.back() }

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
    }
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
        title = { Text("Send to which WhatsApp?") },
        text = {
            androidx.compose.foundation.layout.Column {
                Text(
                    "Both WhatsApp apps are installed. Pick the one that should receive \u201C$packName\u201D.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                targets.forEach { target ->
                    TextButton(
                        onClick = { onPick(target) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(target.label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
