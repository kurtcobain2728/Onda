package com.onda.stickers

import android.app.Application
import android.content.Context
import com.onda.stickers.data.export.FfmpegStickerExporter
import com.onda.stickers.data.export.StickerExporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class OndaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val stickerExporter: StickerExporter = FfmpegStickerExporter(appContext)
}
