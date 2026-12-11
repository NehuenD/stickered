package com.stickered.app.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stickered.app.StickeredApp
import com.stickered.app.data.ANIMATED_LIMIT_BYTES
import com.stickered.app.data.AppSettings
import com.stickered.app.data.InboxItem
import com.stickered.app.data.MAX_PACK
import com.stickered.app.data.MIN_PACK
import com.stickered.app.data.PACK_ACCENTS
import com.stickered.app.data.PackException
import com.stickered.app.data.PackStore
import com.stickered.app.data.PackType
import com.stickered.app.data.PackValidator
import com.stickered.app.data.StickerPack
import com.stickered.app.data.Sticker
import com.stickered.app.data.TRAY_FILE_NAME
import com.stickered.app.media.AnimatedEncoder
import com.stickered.app.media.FrameSourceFactory
import com.stickered.app.media.ImageOps
import com.stickered.app.media.StickerEncoder
import com.stickered.app.media.inspectWebp
import com.stickered.app.studio.CutoutEngine
import com.stickered.app.studio.StickerDraftFactory
import com.stickered.app.ui.animated.AnimatedSession
import com.stickered.app.ui.studio.StudioSession
import com.stickered.app.whatsapp.WhatsAppGateway
import com.stickered.app.whatsapp.WhatsAppTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface Route {
    data object Home : Route
    data class Pack(val packId: String) : Route
    data class Studio(val packId: String, val replaceStickerId: String? = null) : Route
    data class Animated(val packId: String) : Route
    data object Inbox : Route
}

data class UiMessage(val id: Long = System.nanoTime(), val text: String)

data class ImportProgress(
    val active: Boolean = false,
    val title: String = "",
    val detail: String = "",
    val fraction: Float = 0f,
)

data class WhatsAppLaunchRequest(
    val intent: Intent,
    val packId: String,
    val targetPackage: String,
    val targetLabel: String,
)

data class WhatsAppError(
    val message: String,
    val packId: String,
    val canAddCopies: Boolean,
)

data class StudioQueueState(
    val packId: String,
    val uris: List<Uri>,
    val index: Int = 0,
    val saved: Int = 0,
    val failed: Int = 0,
    val revision: Int = 0,
) {
    val total: Int get() = uris.size
    val hasNext: Boolean get() = index + 1 < total
    val remaining: Int get() = (total - index - 1).coerceAtLeast(0)
}

private const val WHATSAPP_LOG_TAG = "StickeredWhatsApp"

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as StickeredApp
    private val graph = app.graph
    @SuppressLint("StaticFieldLeak")
    private val context = application.applicationContext

    val repository = graph.repository
    val store: PackStore = graph.store
    val inboxStore = graph.inbox
    val settingsStore = graph.settings

    val packs: StateFlow<List<StickerPack>> = repository.packs
    val settings: StateFlow<AppSettings> = graph.settings.state
    val inbox: StateFlow<List<InboxItem>> = inboxStore.items

    private val _routes = MutableStateFlow<List<Route>>(listOf(Route.Home))
    val routes: StateFlow<List<Route>> = _routes.asStateFlow()

    val canGoBack: StateFlow<Boolean> = routes
        .map { it.size > 1 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _message = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = _message.asStateFlow()

    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _importProgress = MutableStateFlow(ImportProgress())
    val importProgress: StateFlow<ImportProgress> = _importProgress.asStateFlow()

    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes.asStateFlow()

    private val _whatsappTargets = MutableStateFlow(WhatsAppGateway.installedTargets(context))
    val whatsappTargets: StateFlow<List<WhatsAppTarget>> = _whatsappTargets.asStateFlow()

    private val _whatsappPrompt = MutableStateFlow<StickerPack?>(null)
    val whatsappPrompt: StateFlow<StickerPack?> = _whatsappPrompt.asStateFlow()

    private val _padPrompt = MutableStateFlow<StickerPack?>(null)
    val padPrompt: StateFlow<StickerPack?> = _padPrompt.asStateFlow()

    private val _whatsAppLaunches = Channel<WhatsAppLaunchRequest>(Channel.BUFFERED)
    val whatsAppLaunches = _whatsAppLaunches.receiveAsFlow()

    private val _whatsAppError = MutableStateFlow<WhatsAppError?>(null)
    val whatsAppError: StateFlow<WhatsAppError?> = _whatsAppError.asStateFlow()

    var studioSession: StudioSession? = null
        private set
    var animatedSession: AnimatedSession? = null
        private set

    private val _studioQueue = MutableStateFlow<StudioQueueState?>(null)
    val studioQueue: StateFlow<StudioQueueState?> = _studioQueue.asStateFlow()

    init {
        graph.appScope.launch { refreshStorage() }
    }

    fun navigate(route: Route) {
        _routes.value = _routes.value + route
    }

    fun back() {
        val current = _routes.value.lastOrNull() ?: return
        when (current) {
            is Route.Studio -> {
                studioSession?.close()
                studioSession = null
                _studioQueue.value = null
            }
            is Route.Animated -> {
                animatedSession?.close()
                animatedSession = null
            }
            else -> Unit
        }
        if (_routes.value.size > 1) {
            _routes.value = _routes.value.dropLast(1)
        }
    }

    fun goHome() {
        studioSession?.close()
        studioSession = null
        _studioQueue.value = null
        animatedSession?.close()
        animatedSession = null
        _routes.value = listOf(Route.Home)
    }

    fun notify(text: String) {
        _message.value = UiMessage(text = text)
    }

    fun clearMessage(id: Long) {
        if (_message.value?.id == id) _message.value = null
    }

    fun refreshTargets() {
        _whatsappTargets.value = WhatsAppGateway.installedTargets(context)
    }

    // ------------------------------------------------------------------ imports

    suspend fun intakeShared(uris: List<Uri>, fallbackMime: String?): Int {
        if (uris.isEmpty()) return 0
        _busy.value = "Receiving share"
        var added = 0
        try {
            for (uri in uris) {
                val mime = context.contentResolver.getType(uri) ?: fallbackMime
                if (inboxStore.intake(uri, mime) != null) added++
            }
        } finally {
            _busy.value = null
        }
        if (added > 0) notify("$added ${if (added == 1) "item" else "items"} added to your inbox")
        return added
    }

    fun openStudio(packId: String, uri: Uri, replaceStickerId: String? = null, sticker: Sticker? = null) {
        val pack = store.pack(packId) ?: return
        if (pack.isAnimated) {
            notify("Animated packs accept videos and GIFs, not still images")
            return
        }
        _studioQueue.value = null
        viewModelScope.launch {
            _busy.value = "Opening photo"
            try {
                val bitmap = withContext(Dispatchers.IO) { ImageOps.loadBitmap(context, uri, 1200) }
                studioSession?.close()
                studioSession = StudioSession(
                    scope = graph.appScope,
                    repository = repository,
                    packId = pack.identifier,
                    packType = pack.type,
                    seed = bitmap,
                    replaceStickerId = replaceStickerId,
                    preserveEmojis = sticker?.emojis ?: emptyList(),
                    preserveAccessibility = sticker?.accessibilityText.orEmpty(),
                    defaults = settings.value,
                    defaultEmoji = settings.value.defaultEmoji,
                )
                navigate(Route.Studio(packId, replaceStickerId))
            } catch (t: Throwable) {
                notify("Could not open that image: ${t.message ?: "unknown error"}")
            } finally {
                _busy.value = null
            }
        }
    }

    // ------------------------------------------------------------------ multi-photo edit queue

    fun startStudioQueue(packId: String, uris: List<Uri>) {
        val pack = store.pack(packId) ?: return
        if (pack.isAnimated) {
            notify("Animated packs accept videos and GIFs, not still images")
            return
        }
        if (uris.isEmpty()) return
        val room = (com.stickered.app.data.MAX_PACK - pack.stickers.size).coerceAtLeast(0)
        if (room == 0) {
            notify("This pack is full (30 stickers)")
            return
        }
        val limited = if (uris.size > room) uris.take(room) else uris
        if (limited.size < uris.size) {
            notify("Only $room more sticker(s) fit in this pack")
        }
        studioSession?.close()
        studioSession = null
        _studioQueue.value = StudioQueueState(packId = packId, uris = limited)
        loadQueueItem()
    }

    private fun loadQueueItem() {
        val queue = _studioQueue.value ?: return
        if (queue.index >= queue.total) {
            finishStudioQueue(queue)
            return
        }
        val uri = queue.uris[queue.index]
        viewModelScope.launch {
            _busy.value = "Opening photo ${queue.index + 1} of ${queue.total}"
            try {
                val pack = store.pack(queue.packId)
                if (pack == null) {
                    notify("Pack not found")
                    cancelStudioQueue()
                    return@launch
                }
                val bitmap = withContext(Dispatchers.IO) { ImageOps.loadBitmap(context, uri, 1200) }
                studioSession?.close()
                studioSession = StudioSession(
                    scope = graph.appScope,
                    repository = repository,
                    packId = pack.identifier,
                    packType = pack.type,
                    seed = bitmap,
                    replaceStickerId = null,
                    preserveEmojis = emptyList(),
                    preserveAccessibility = "",
                    defaults = settings.value,
                    defaultEmoji = settings.value.defaultEmoji,
                )
                // Create the session before bumping the revision so the screen never renders
                // the previous (closed) session.
                _studioQueue.value = queue.copy(revision = queue.revision + 1)
                if (_routes.value.lastOrNull() !is Route.Studio) {
                    navigate(Route.Studio(pack.identifier))
                }
            } catch (t: Throwable) {
                val next = queue.copy(
                    index = queue.index + 1,
                    failed = queue.failed + 1,
                    revision = queue.revision + 1,
                )
                _studioQueue.value = next
                loadQueueItem()
            } finally {
                _busy.value = null
            }
        }
    }

    fun advanceStudioQueue(saved: Boolean = true) {        val queue = _studioQueue.value ?: return
        studioSession?.close()
        studioSession = null
        val next = queue.copy(
            index = queue.index + 1,
            saved = queue.saved + if (saved) 1 else 0,
            failed = queue.failed + if (saved) 0 else 1,
            revision = queue.revision + 1,
        )
        _studioQueue.value = next
        if (next.index >= next.total) {
            finishStudioQueue(next)
        } else {
            loadQueueItem()
        }
    }

    private fun finishStudioQueue(queue: StudioQueueState) {
        studioSession?.close()
        studioSession = null
        _studioQueue.value = null
        val message = when {
            queue.saved > 0 && queue.failed > 0 -> "Added ${queue.saved}, skipped ${queue.failed}"
            queue.saved > 0 -> "Added ${queue.saved} ${if (queue.saved == 1) "sticker" else "stickers"}"
            queue.failed > 0 -> "No stickers added"
            else -> null
        }
        message?.let(::notify)
        if (_routes.value.lastOrNull() is Route.Studio) {
            _routes.value = _routes.value.dropLast(1)
        }
    }

    fun cancelStudioQueue() {
        studioSession?.close()
        studioSession = null
        _studioQueue.value = null
        if (_routes.value.lastOrNull() is Route.Studio) {
            _routes.value = _routes.value.dropLast(1)
        }
    }

    fun skipStudioQueue() {
        advanceStudioQueue(saved = false)
    }

    fun autoFinishStudioQueue() {
        val queue = _studioQueue.value ?: return
        val remaining = queue.uris.drop(queue.index)
        studioSession?.close()
        studioSession = null
        _studioQueue.value = null
        if (_routes.value.lastOrNull() is Route.Studio) {
            _routes.value = _routes.value.dropLast(1)
        }
        importImages(queue.packId, remaining)
    }

    fun openAnimated(packId: String, uri: Uri) {
        val pack = store.pack(packId) ?: return
        val mime = context.contentResolver.getType(uri) ?: "video/*"
        animatedSession?.close()
        animatedSession = AnimatedSession(
            scope = graph.appScope,
            context = context,
            uri = uri,
            mimeType = mime,
            packId = pack.identifier,
            packName = pack.name,
            repository = repository,
            defaultEmoji = settings.value.defaultEmoji,
        )
        navigate(Route.Animated(packId))
    }

    fun importImages(packId: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val pack = store.pack(packId) ?: return@launch
            if (pack.isAnimated) {
                notify("Animated packs only accept videos and GIFs")
                return@launch
            }
            val defaults = settings.value
            var added = 0
            var lastError: String? = null
            _importProgress.value = ImportProgress(true, "Turning photos into stickers", "Preparing", 0f)
            try {
                uris.forEachIndexed { index, uri ->
                    _importProgress.value = ImportProgress(
                        true,
                        "Turning photos into stickers",
                        "${index + 1} of ${uris.size}",
                        index.toFloat() / uris.size,
                    )
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val bitmap = ImageOps.loadBitmap(context, uri, 1500)
                            val bytes = StickerDraftFactory.composeBatch(bitmap, defaults)
                            bitmap.recycle()
                            repository.addSticker(packId, bytes, listOf(defaults.defaultEmoji), "")
                        }
                    }
                    result.onSuccess { added++ }.onFailure { lastError = it.message }
                }
            } finally {
                _importProgress.value = ImportProgress()
                refreshStorage()
            }
            if (added > 0) {
                if (added == uris.size) {
                    notify("$added ${if (added == 1) "sticker" else "stickers"} added")
                } else {
                    notify("$added added, ${uris.size - added} skipped${lastError?.let { ": $it" } ?: ""}")
                }
            } else {
                notify(lastError ?: "Nothing could be imported")
            }
        }
    }

    fun importInbox(items: List<InboxItem>, destinationPackId: String?) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val defaults = settings.value
            val images = items.filterNot { it.isVideo }
            val videos = items.filter { it.isVideo }
            var added = 0
            var failures = 0

            _importProgress.value = ImportProgress(true, "Importing shared media", "Working", 0f)
            try {
                if (images.isNotEmpty()) {
                    val pack = resolvePack(destinationPackId, PackType.STATIC, "Shared stickers")
                    images.forEachIndexed { index, item ->
                        _importProgress.value = ImportProgress(
                            true,
                            "Importing photos",
                            "${index + 1} of ${images.size}",
                            index.toFloat() / items.size,
                        )
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                val file = inboxStore.fileFor(item)
                                val bitmap = ImageOps.loadBitmap(context, Uri.fromFile(file), 1500)
                                val bytes = StickerDraftFactory.composeBatch(bitmap, defaults)
                                bitmap.recycle()
                                repository.addSticker(pack.identifier, bytes, listOf(defaults.defaultEmoji), "")
                            }.isSuccess
                        }
                        if (ok) {
                            added++
                            inboxStore.remove(item)
                        } else failures++
                    }
                }

                if (videos.isNotEmpty()) {
                    val pack = resolvePack(destinationPackId, PackType.ANIMATED, "Shared motion")
                    videos.forEachIndexed { index, item ->
                        _importProgress.value = ImportProgress(
                            true,
                            "Encoding animations",
                            "${index + 1} of ${videos.size}",
                            (images.size + index).toFloat() / items.size,
                        )
                        val ok = withContext(Dispatchers.IO) {
                            encodeInboxVideo(item, pack.identifier, defaults.defaultEmoji)
                        }
                        if (ok) {
                            added++
                            inboxStore.remove(item)
                        } else failures++
                    }
                }
            } finally {
                _importProgress.value = ImportProgress()
                refreshStorage()
            }

            if (added > 0) {
                if (failures == 0) {
                    notify("$added ${if (added == 1) "sticker" else "stickers"} imported")
                } else {
                    notify("$added imported, $failures failed")
                }
            } else if (failures > 0) {
                notify("That media could not be converted")
            }
        }
    }

    private suspend fun encodeInboxVideo(item: InboxItem, packId: String, emoji: String): Boolean =
        withContext(Dispatchers.IO) {
            var source: com.stickered.app.media.FrameSource? = null
            try {
                source = FrameSourceFactory.open(context, Uri.fromFile(inboxStore.fileFor(item)), item.mimeType)
                val duration = source.durationMs.coerceAtMost(10_000L).coerceAtLeast(400L)
                val encoder = AnimatedEncoder(source)
                val result = encoder.encode(
                    AnimatedEncoder.Options(
                        startMs = 0L,
                        endMs = duration,
                        fitMode = StickerEncoder.FitMode.FIT,
                        margin = 16,
                    ),
                )
                repository.addSticker(packId, result.bytes, listOf(emoji), "")
                true
            } catch (t: Throwable) {
                false
            } finally {
                runCatching { source?.close() }
            }
        }

    private suspend fun resolvePack(preferredId: String?, type: PackType, fallbackName: String): StickerPack {
        val preferred = preferredId?.let { store.pack(it) }
        if (preferred != null && preferred.type == type) return preferred
        return store.currentPacks().firstOrNull { it.type == type && it.name == fallbackName }
            ?: repository.createPack(fallbackName, type)
    }

    // ------------------------------------------------------------------ pack actions

    fun createPack(name: String, type: PackType, accentIndex: Int, onCreated: (StickerPack) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val pack = repository.createPack(name, type, accentIndex)
                onCreated(pack)
                navigate(Route.Pack(pack.identifier))
                refreshStorage()
            } catch (t: Throwable) {
                notify(t.message ?: "Could not create pack")
            }
        }
    }

    fun renamePack(pack: StickerPack, name: String) {
        viewModelScope.launch {
            runCatching { repository.renamePack(pack.identifier, name) }
                .onSuccess { notify("Renamed") }
                .onFailure { notify(it.message ?: "Rename failed") }
        }
    }

    fun deletePack(pack: StickerPack) {
        viewModelScope.launch {
            runCatching { repository.deletePack(pack.identifier) }
                .onSuccess {
                    if (_routes.value.lastOrNull() is Route.Pack) back()
                    notify("Pack deleted")
                    refreshStorage()
                }
                .onFailure { notify(it.message ?: "Delete failed") }
        }
    }

    fun duplicatePack(pack: StickerPack) {
        viewModelScope.launch {
            _busy.value = "Duplicating pack"
            try {
                val copy = repository.duplicatePack(pack.identifier)
                if (copy != null) {
                    notify("Created ${copy.name}")
                    refreshStorage()
                }
            } catch (t: Throwable) {
                notify(t.message ?: "Duplicate failed")
            } finally {
                _busy.value = null
            }
        }
    }

    fun deleteSticker(pack: StickerPack, sticker: Sticker) {
        viewModelScope.launch {
            runCatching { repository.deleteSticker(pack.identifier, sticker.id) }
                .onSuccess { notify("Sticker removed"); refreshStorage() }
                .onFailure { notify(it.message ?: "Could not remove sticker") }
        }
    }

    fun updateStickerMeta(pack: StickerPack, sticker: Sticker, emojis: List<String>, text: String) {
        viewModelScope.launch {
            runCatching { repository.updateStickerMeta(pack.identifier, sticker.id, emojis, text) }
                .onSuccess { notify("Sticker updated") }
                .onFailure { notify(it.message ?: "Could not update sticker") }
        }
    }

    fun setTrayFromSticker(pack: StickerPack, sticker: Sticker) {
        viewModelScope.launch {
            runCatching { repository.setTrayFromSticker(pack.identifier, sticker.id) }
                .onSuccess { notify("Tray icon updated") }
                .onFailure { notify(it.message ?: "Could not update tray") }
        }
    }

    fun swapStickers(pack: StickerPack, first: Sticker, second: Sticker) {
        viewModelScope.launch {
            runCatching { repository.swapStickers(pack.identifier, first.id, second.id) }
                .onFailure { notify(it.message ?: "Could not rearrange") }
        }
    }

    fun setAccent(pack: StickerPack, index: Int) {
        viewModelScope.launch { runCatching { repository.setAccent(pack.identifier, index) } }
    }

    fun requestWhatsApp(pack: StickerPack) {
        if (pack.stickers.isEmpty()) {
            notify("Add at least one sticker first")
            return
        }
        val targets = WhatsAppGateway.installedTargets(context).also { _whatsappTargets.value = it }
        if (targets.isEmpty()) {
            notify("Install WhatsApp to add this pack")
            return
        }
        when (targets.size) {
            1 -> addToWhatsApp(pack, targets.first().packageName)
            else -> _whatsappPrompt.value = pack
        }
    }

    fun requestCopies(pack: StickerPack) {
        if (pack.stickers.isEmpty()) {
            notify("Add at least one sticker first")
            return
        }
        if (pack.stickers.size >= MIN_PACK) {
            notify("This pack already has 3 or more stickers")
            return
        }
        _padPrompt.value = pack
    }

    fun dismissWhatsAppPrompt() {
        _whatsappPrompt.value = null
    }

    fun dismissPadPrompt() {
        _padPrompt.value = null
    }

    fun padAndSend() {
        val pack = _padPrompt.value ?: return
        _padPrompt.value = null
        viewModelScope.launch {
            _busy.value = "Adding copies"
            try {
                val padded = repository.padPackToMinimum(pack.identifier)
                val copies = padded.stickers.size - pack.stickers.size
                notify("$copies ${if (copies == 1) "copy" else "copies"} added")
                refreshStorage()
                requestWhatsApp(padded)
            } catch (t: Throwable) {
                notify(t.message ?: "Could not prepare this pack")
            } finally {
                _busy.value = null
            }
        }
    }

    fun addToWhatsApp(pack: StickerPack, targetPackage: String?) {
        _whatsappPrompt.value = null
        viewModelScope.launch {
            val fresh = store.pack(pack.identifier) ?: pack
            _busy.value = "Checking pack"
            val health = try {
                PackValidator.inspect(store, fresh)
            } finally {
                _busy.value = null
            }
            if (!health.ready) {
                notify(health.blockers.firstOrNull()?.message ?: "This pack is not ready yet")
                return@launch
            }
            val targets = WhatsAppGateway.installedTargets(context).also { _whatsappTargets.value = it }
            if (targets.isEmpty()) {
                notify("WhatsApp is not installed")
                return@launch
            }
            val target = targets.firstOrNull { it.packageName == targetPackage }
                ?: targets.firstOrNull { it.packageName == "com.whatsapp" }
                ?: targets.first()
            val intent = WhatsAppGateway.buildIntent(context, fresh).apply {
                setPackage(target.packageName)
            }
            Log.i(
                WHATSAPP_LOG_TAG,
                "Invite: pkg=${target.packageName} pack=${fresh.identifier} authority=${WhatsAppGateway.authority(context)}",
            )
            _whatsAppLaunches.trySend(
                WhatsAppLaunchRequest(intent, fresh.identifier, target.packageName, target.label),
            )
        }
    }

    /**
     * WhatsApp's importer returns add_successful / already_added / validation_error.
     * If it returns nothing, fall back to the whitelist provider to discover the truth.
     */
    fun onWhatsAppResult(resultCode: Int, data: Intent?, request: WhatsAppLaunchRequest?) {
        if (request == null) return
        viewModelScope.launch {
            val validationError = data?.getStringExtra(WhatsAppGateway.RESULT_VALIDATION_ERROR)
            val alreadyAdded = data?.getBooleanExtra(WhatsAppGateway.RESULT_ALREADY_ADDED, false) == true
            var success = alreadyAdded ||
                data?.getBooleanExtra(WhatsAppGateway.RESULT_ADD_SUCCESSFUL, false) == true ||
                resultCode == Activity.RESULT_OK

            Log.i(
                WHATSAPP_LOG_TAG,
                "Result: code=$resultCode success=$success error=$validationError extras=${data?.extras}",
            )

            if (!success) {
                val whitelisted = withContext(Dispatchers.IO) {
                    runCatching {
                        WhatsAppGateway.isWhitelisted(context, request.packId, request.targetPackage)
                    }.getOrNull()
                }
                if (whitelisted == true) success = true
            }

            if (success) {
                repository.markSynced(request.packId)
                notify(
                    if (alreadyAdded) "Already in ${request.targetLabel}"
                    else "Added to ${request.targetLabel}",
                )
            } else if (!validationError.isNullOrBlank()) {
                val pack = store.pack(request.packId)
                _whatsAppError.value = WhatsAppError(
                    message = validationError,
                    packId = request.packId,
                    canAddCopies = pack != null && pack.stickers.size in 1 until MIN_PACK,
                )
            } else {
                notify("WhatsApp did not add this pack. Try again and confirm the add dialog inside WhatsApp.")
            }
        }
    }

    fun dismissWhatsAppError() {
        _whatsAppError.value = null
    }

    fun addCopiesAndRetry() {
        val error = _whatsAppError.value ?: return
        _whatsAppError.value = null
        val pack = store.pack(error.packId) ?: return
        if (pack.stickers.size in 1 until MIN_PACK) {
            _padPrompt.value = pack
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsStore.update(transform)
    }

    suspend fun refreshStorage() {
        _storageBytes.value = repository.storageBytes()
    }

    fun clearInbox() {
        inboxStore.clear()
        notify("Inbox cleared")
    }

    fun removeInboxItem(item: InboxItem) {
        inboxStore.remove(item)
    }

    fun cleanupFiles() {
        viewModelScope.launch {
            repository.cleanup()
            refreshStorage()
            notify("Temporary files cleared")
        }
    }

    fun packFile(pack: StickerPack): File? {
        val first = pack.stickers.firstOrNull()
        return if (first != null) repository.stickerFile(pack, first)
        else repository.trayFile(pack).takeIf { it.exists() }
    }

    fun stickerFile(pack: StickerPack, sticker: Sticker): File = repository.stickerFile(pack, sticker)

    fun trayOrPreviewFile(pack: StickerPack): File? {
        val tray = repository.trayFile(pack)
        return if (tray.exists()) tray else packFile(pack)
    }
}
