package com.onda.stickers

import android.app.Application
import android.content.Context
import com.onda.stickers.data.db.OndaDatabase
import com.onda.stickers.data.db.OndaRepository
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
    val database: OndaDatabase by lazy { OndaDatabase.create(appContext) }
    val repository: OndaRepository by lazy { OndaRepository(appContext, database) }
    val stickerExporter: StickerExporter = FfmpegStickerExporter(appContext)
}
