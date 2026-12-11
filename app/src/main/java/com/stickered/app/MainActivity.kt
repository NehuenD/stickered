package com.stickered.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.stickered.app.ui.AppViewModel
import com.stickered.app.ui.Route
import com.stickered.app.ui.StickeredRoot
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { StickeredRoot(appViewModel) }
        if (savedInstanceState == null) {
            handleShareIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        appViewModel.refreshTargets()
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) return
        val uris = extractStreams(intent)
        if (uris.isEmpty()) return
        lifecycleScope.launch {
            val added = appViewModel.intakeShared(uris, intent.type)
            if (added > 0) appViewModel.navigate(Route.Inbox)
        }
        // Consume the intent so a recreation does not import the same share again.
        intent.action = null
        intent.removeExtra(Intent.EXTRA_STREAM)
        intent.clipData = null
    }

    @Suppress("DEPRECATION")
    private fun extractStreams(intent: Intent): List<Uri> {
        val single = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        val multiple = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        val fromClip = intent.clipData?.let { clip ->
            (0 until clip.itemCount).mapNotNull { index -> clip.getItemAt(index).uri }
        }.orEmpty()
        return buildList {
            if (single != null) add(single)
            multiple?.let { addAll(it) }
            fromClip.forEach { uri -> if (none { it == uri }) add(uri) }
        }.distinct().filter { it.scheme != null }
    }
}
