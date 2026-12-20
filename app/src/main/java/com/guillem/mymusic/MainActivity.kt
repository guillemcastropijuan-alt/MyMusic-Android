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
        // Permisos: leer la música del móvil (sin copiarla) y mostrar los controles en la notificación
        val wanted = buildList {
            add(com.guillem.mymusic.data.Paths.audioPermission())
            if (Build.VERSION.SDK_INT <= 29) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) requestPermissions(wanted.toTypedArray(), 1)
        // Permiso del sistema para guardar la letra dentro de las canciones (se pide solo al usarlo)
        com.guillem.mymusic.data.EmbeddedLyricsWriter.Access.launcher =
            registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) { r ->
                com.guillem.mymusic.data.EmbeddedLyricsWriter.Access.done(r.resultCode == RESULT_OK)
            }
        setContent {
            AppTheme {
                Root()
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (com.guillem.mymusic.data.Paths.hasAudioPermission(this)) lifecycleScope.launch {
            App.library.rescan()
            App.player.updateLibrary(App.library.songs)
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
