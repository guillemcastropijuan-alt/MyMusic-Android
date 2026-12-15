package com.guillem.mymusic.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.guillem.mymusic.App
import com.guillem.mymusic.MainActivity
import com.guillem.mymusic.R

/** Servicio que mantiene la música sonando con la pantalla apagada y pone los controles en la notificación y la pantalla de bloqueo */
@UnstableApi
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_note) }
        )
        session = MediaSession.Builder(this, App.player.exo)
            .setSessionActivity(open)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            App.player.saveState()
            stopSelf()
        }
    }

    override fun onDestroy() {
        // El reproductor es de la app: solo se suelta la sesión
        session?.release()
        session = null
        super.onDestroy()
    }
}
