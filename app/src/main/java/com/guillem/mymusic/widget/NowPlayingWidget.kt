package com.guillem.mymusic.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import com.guillem.mymusic.App
import com.guillem.mymusic.MainActivity
import com.guillem.mymusic.R
import com.guillem.mymusic.data.ArtworkCache
import com.guillem.mymusic.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Widget de la pantalla de inicio: carátula, canción y botones (anterior, pausa, siguiente) */
class NowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        val player = App.player
        when (intent.action) {
            ACTION_PREV -> player.previous()
            ACTION_PLAY -> player.togglePlayPause()
            ACTION_NEXT -> player.next()
        }
        super.onReceive(context, intent)
    }

    companion object {
        private const val ACTION_PREV = "com.guillem.mymusic.widget.PREV"
        private const val ACTION_PLAY = "com.guillem.mymusic.widget.PLAY"
        private const val ACTION_NEXT = "com.guillem.mymusic.widget.NEXT"
        private var lastKey = ""

        private fun action(context: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context, code,
                Intent(context, NowPlayingWidget::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

        /** Actualiza todos los widgets con lo que suena ahora */
        fun refresh(context: Context = App.instance) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidget::class.java))
            if (ids.isEmpty()) return
            val player = App.player
            val song = player.current
            val key = "${song?.id}|${player.isPlaying}|${App.library.coversVersion}"
            if (key == lastKey) return
            lastKey = key
            App.scope.launch {
                val art: Bitmap? = withContext(Dispatchers.IO) { song?.let { ArtworkCache.bitmap(it) } }
                val tint = withContext(Dispatchers.IO) { ArtworkCache.color(song) } ?: androidx.compose.ui.graphics.Color(0xFF8E44AD)
                val views = RemoteViews(context.packageName, R.layout.widget_now_playing)
                views.setTextViewText(R.id.w_title, song?.title ?: "My Music")
                views.setTextViewText(R.id.w_artist, song?.artist ?: t("No suena nada"))
                if (art != null) views.setImageViewBitmap(R.id.w_art, Bitmap.createScaledBitmap(art, 240, 240, true))
                else views.setImageViewResource(R.id.w_art, R.mipmap.ic_launcher)
                views.setInt(R.id.w_bg, "setColorFilter", lerp(androidx.compose.ui.graphics.Color.Black, tint, 0.8f).let { c ->
                    var x = c; var i = 0
                    while (x.luminance() > 0.16f && i < 30) { x = lerp(x, androidx.compose.ui.graphics.Color.Black, 0.1f); i++ }
                    x
                }.toArgb())
                views.setImageViewResource(R.id.w_play, if (player.isPlaying) R.drawable.ic_w_pause else R.drawable.ic_w_play)
                views.setOnClickPendingIntent(R.id.w_prev, action(context, ACTION_PREV, 1))
                views.setOnClickPendingIntent(R.id.w_play, action(context, ACTION_PLAY, 2))
                views.setOnClickPendingIntent(R.id.w_next, action(context, ACTION_NEXT, 3))
                val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                views.setOnClickPendingIntent(R.id.w_art, open)
                views.setOnClickPendingIntent(R.id.w_title, open)
                manager.updateAppWidget(ids, views)
            }
        }
    }
}
