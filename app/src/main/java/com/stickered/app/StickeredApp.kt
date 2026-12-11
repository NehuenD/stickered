package com.stickered.app

import android.app.Application
import android.content.Context
import com.stickered.app.data.InboxStore
import com.stickered.app.data.PackRepository
import com.stickered.app.data.PackStore
import com.stickered.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class StickeredApp : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}

class AppGraph(context: Context) {
    val appContext: Context = context.applicationContext
    val store: PackStore = PackStore.get(appContext)
    val settings: SettingsStore = SettingsStore(appContext)
    val repository: PackRepository = PackRepository(appContext, store, settings)
    val inbox: InboxStore = InboxStore(appContext)
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        // Start each launch with an empty encode workspace.
        runCatching { store.cleanupStaging() }
    }
}
