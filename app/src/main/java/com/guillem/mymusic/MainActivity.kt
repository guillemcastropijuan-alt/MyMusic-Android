package com.guillem.mymusic

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.guillem.mymusic.player.PlaybackService
import com.guillem.mymusic.ui.AppTheme
import com.guillem.mymusic.ui.Root
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var controller: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            AppTheme {
                Root()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Conecta con el servicio de reproducción (notificación y pantalla de bloqueo)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controller = MediaController.Builder(this, token).buildAsync()
        // Detecta canciones nuevas pasadas desde el ordenador
        lifecycleScope.launch {
            App.library.rescan()
            App.player.updateLibrary(App.library.songs)
        }
    }

    override fun onStop() {
        App.player.saveState()
        controller?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onStop()
    }
}
