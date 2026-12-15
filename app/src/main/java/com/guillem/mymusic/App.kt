package com.guillem.mymusic

import android.app.Application
import com.guillem.mymusic.data.AppSettings
import com.guillem.mymusic.data.LibraryStore
import com.guillem.mymusic.data.Paths
import com.guillem.mymusic.data.StatsStore
import com.guillem.mymusic.player.PlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Arranque: biblioteca, estadísticas, ajustes y reproductor (uno para toda la app) */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        Paths.init(this)
        L.init(this)
        settings = AppSettings(this)
        stats = StatsStore()
        library = LibraryStore(this)
        player = PlayerManager(this, stats, library)
        player.restore(library.songs)
    }

    companion object {
        lateinit var instance: App
            private set
        lateinit var settings: AppSettings
            private set
        lateinit var stats: StatsStore
            private set
        lateinit var library: LibraryStore
            private set
        lateinit var player: PlayerManager
            private set

        /** Para trabajos de la app que no dependen de ninguna pantalla */
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}
