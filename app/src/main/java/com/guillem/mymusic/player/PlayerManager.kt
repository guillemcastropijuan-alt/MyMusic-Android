package com.guillem.mymusic.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.common.audio.AudioProcessor
import com.guillem.mymusic.App
import com.guillem.mymusic.data.LibraryStore
import com.guillem.mymusic.data.Paths
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.StatsStore
import com.guillem.mymusic.data.Store
import com.guillem.mymusic.t
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.math.pow

/** Una cola guardada (como las colas de Musicolet) */
@Serializable
data class QueueRecord(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val songIDs: List<String> = emptyList(),
    val originalIDs: List<String> = emptyList(),
    val index: Int = 0,
    val position: Double = 0.0,
    val shuffled: Boolean = false,
)

@Serializable
enum class RepeatMode { off, all, one }

@Serializable
private data class SavedPlayerState(
    val queues: List<QueueRecord>,
    val activeQueueID: String? = null,
    val repeatMode: RepeatMode = RepeatMode.off,
)

/**
 * Reproductor: varias colas, aleatorio, repetir, sin cortes (ExoPlayer enlaza las canciones),
 * velocidad y tono, temporizador, registro de escuchas y controles en la notificación.
 */
class PlayerManager(context: Context, private val stats: StatsStore, private val library: LibraryStore) {
    companion object {
        const val MAX_QUEUES = 10
    }

    private val prefs = App.settings

    /** Procesadores de sonido (ecualizador e igualar volumen) del reproductor principal y del fundido */
    private val mainFx = EqProcessor()
    private val faderFx = EqProcessor()

    private fun renderers(context: Context, fx: EqProcessor) = RenderersFactory { handler, _, audioListener, _, _ ->
        val sink = DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf<AudioProcessor>(fx)).build()
        arrayOf<Renderer>(MediaCodecAudioRenderer(context, MediaCodecSelector.DEFAULT, handler, audioListener, sink))
    }

    val exo: ExoPlayer = ExoPlayer.Builder(context, renderers(context, mainFx))
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()

    /** Segundo reproductor: suena la siguiente canción mientras se funde con la que acaba */
    private val fader: ExoPlayer = ExoPlayer.Builder(context, renderers(context, faderFx))
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
        .build()

    // Sonido (Ajustes › Reproducción)
    var crossfadeSeconds by mutableFloatStateOf(prefs.getFloat("crossfadeSeconds", 0f))
        private set
    var gapless by mutableStateOf(prefs.getBool("gapless", true))
        private set
    var normalizeVolume by mutableStateOf(prefs.getBool("normalizeVolume", false))
        private set
    var eqSettings by mutableStateOf(
        prefs.getString("eqSettings", "").takeIf { it.isNotEmpty() }?.let { runCatching { Store.json.decodeFromString(EQSettings.serializer(), it) }.getOrNull() } ?: EQSettings()
    )
        private set

    private var sleepVolume = 1f
    private var fading = false
    private var fadeStart = 0L
    private var fadeLength = 1L
    private var handoffPending = false
    private var handoffTarget = 0L
    private var gapPausing = false

    // Cola que suena ahora
    var queue by mutableStateOf<List<Song>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var currentTime by mutableDoubleStateOf(0.0)
        private set
    var duration by mutableDoubleStateOf(0.0)
        private set
    var isShuffled by mutableStateOf(false)
        private set
    var repeatMode by mutableStateOf(RepeatMode.off)
        private set

    // Todas las colas
    var queues by mutableStateOf<List<QueueRecord>>(emptyList())
        private set
    var activeQueueID by mutableStateOf<String?>(null)
        private set

    // Temporizador para dormir (fin en milisegundos)
    var sleepEnd by mutableStateOf<Long?>(null)
        private set
    var sleepSongsLeft by mutableStateOf<Int?>(null)
        private set
    var sleepFadeOut by mutableStateOf(prefs.getBool("sleepFadeOut", true))
        private set

    // Velocidad y tono
    var playbackRate by mutableFloatStateOf(prefs.getFloat("playbackRate", 1f))
        private set
    var pitchSemitones by mutableFloatStateOf(prefs.getFloat("pitchSemitones", 0f))
        private set

    val current: Song? get() = queue.getOrNull(index)
    val sleepTimerActive: Boolean get() = sleepEnd != null || sleepSongsLeft != null
    val activeQueueNumber: Int? get() = queues.indexOfFirst { it.id == activeQueueID }.takeIf { it >= 0 }?.plus(1)
    val activeQueueName: String get() = queues.firstOrNull { it.id == activeQueueID }?.name ?: t("Cola")

    private var originalQueue: List<Song> = emptyList()
    private var songsByID: Map<String, Song> = emptyMap()
    private var lastSave = 0L
    private var listened = 0.0
    private var lastTick = 0.0
    private var countedCurrent = false

    init {
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) = refreshPlaying()
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = refreshPlaying()

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val i = exo.currentMediaItemIndex
                if (i in queue.indices) index = i
                val automatic = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                if (fading && automatic) {
                    // Fin del fundido: el reproductor principal sigue donde va el segundo
                    handoffTarget = fader.currentPosition + 60
                    exo.seekTo(exo.currentMediaItemIndex, handoffTarget)
                    handoffPending = true
                    applyVolumes()
                } else if (fading) cancelFade()
                else if (automatic && !gapless && crossfadeSeconds == 0f && exo.playWhenReady) {
                    // "Sin cortes" desactivado: un pequeño silencio entre canciones
                    gapPausing = true
                    exo.pause()
                    App.scope.launch {
                        delay(450)
                        if (gapPausing) { gapPausing = false; exo.play() }
                    }
                }
                updateTrackGain()
                resetListenCounter()
                com.guillem.mymusic.widget.NowPlayingWidget.refresh()
                currentTime = exo.currentPosition / 1000.0
                duration = current?.duration ?: 0.0
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                    if (sleepAfterSongFinished()) {
                        gapPausing = false
                        cancelFade()
                        exo.pause()
                        sleepVolume = 1f
                        applyVolumes()
                    }
                }
                saveState()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    val d = exo.duration
                    if (d != C.TIME_UNSET && d > 0) duration = d / 1000.0
                }
                if (state == Player.STATE_ENDED) {
                    // Fin de la cola: vuelve a la primera y se para
                    sleepAfterSongFinished()
                    if (queue.isNotEmpty()) {
                        exo.seekTo(0, 0)
                        exo.pause()
                        sleepVolume = 1f
                        cancelFade()
                    }
                }
                refreshPlaying()
            }

            override fun onPlayerError(error: PlaybackException) {
                // Archivo que ya no existe o no se puede leer: salta a la siguiente
                val i = exo.currentMediaItemIndex
                if (i + 1 < exo.mediaItemCount) {
                    exo.seekTo(i + 1, 0)
                    exo.prepare()
                    exo.play()
                } else {
                    exo.pause()
                    exo.prepare()
                }
            }
        })
        AudioFx.eq = eqSettings
        AudioFx.eqVersion++
        applySpeed()
        // Carátulas y colores de la actual y las de al lado listos antes de cambiar de canción,
        // para que título y carátula cambien a la vez (también en colas muy largas)
        App.scope.launch {
            androidx.compose.runtime.snapshotFlow { queue to index }.collectLatest { (q, i) ->
                val around = listOf(i, i + 1, i - 1, i + 2).mapNotNull { q.getOrNull(it) }
                withContext(Dispatchers.IO) { com.guillem.mymusic.data.ArtworkCache.prefetch(around) }
            }
        }
        App.scope.launch {
            while (true) {
                delay(250)
                tick()
            }
        }
    }

    private fun refreshPlaying() {
        isPlaying = (exo.playWhenReady || gapPausing) && exo.playbackState != Player.STATE_ENDED && exo.playbackState != Player.STATE_IDLE
        com.guillem.mymusic.widget.NowPlayingWidget.refresh()
    }

    // MARK: - Recordar dónde te quedaste

    /** Recupera las colas y la canción donde lo dejaste (sin empezar a sonar) */
    fun restore(songs: List<Song>) {
        songsByID = songs.associateBy { it.id }
        if (queue.isNotEmpty()) return
        val saved = Store.load<SavedPlayerState>(Paths.queuesFile) ?: return
        var list = saved.queues
        repeatMode = saved.repeatMode
        applyRepeat()
        val active = saved.activeQueueID ?: list.firstOrNull()?.id
        while (list.size > MAX_QUEUES) {
            val oldest = list.indexOfFirst { it.id != active }
            if (oldest < 0) break
            list = list.filterIndexed { i, _ -> i != oldest }
        }
        queues = list
        activeQueueID = active
        loadActiveRecord(autoplay = false)
    }

    /** Actualiza la lista de canciones conocidas (tras leer la biblioteca) */
    fun updateLibrary(songs: List<Song>) {
        songsByID = songs.associateBy { it.id }
        if (queue.isEmpty() && activeQueueID != null) loadActiveRecord(autoplay = false)
        else if (queue.isNotEmpty()) {
            // Datos nuevos (etiquetas corregidas, carátulas…) de las canciones de la cola
            queue = queue.map { songsByID[it.id] ?: it }
            originalQueue = originalQueue.map { songsByID[it.id] ?: it }
        }
    }

    fun saveState() {
        syncActiveRecord()
        Store.save(Paths.queuesFile, SavedPlayerState(queues, activeQueueID, repeatMode))
        lastSave = System.currentTimeMillis()
    }

    private fun syncActiveRecord() {
        val id = activeQueueID ?: return
        queues = queues.map {
            if (it.id != id) it else it.copy(
                songIDs = queue.map { s -> s.id },
                originalIDs = originalQueue.map { s -> s.id },
                index = index,
                position = currentTime,
                shuffled = isShuffled,
            )
        }
    }

    private fun loadActiveRecord(autoplay: Boolean) {
        val record = queues.firstOrNull { it.id == activeQueueID } ?: return
        val currentID = record.songIDs.getOrNull(record.index)
        queue = record.songIDs.mapNotNull { songsByID[it] }
        originalQueue = record.originalIDs.mapNotNull { songsByID[it] }.ifEmpty { queue }
        isShuffled = record.shuffled
        if (queue.isEmpty()) {
            index = 0
            exo.stop()
            exo.clearMediaItems()
            currentTime = 0.0
            duration = 0.0
            return
        }
        val i = queue.indexOfFirst { it.id == currentID }.takeIf { it >= 0 } ?: record.index.coerceIn(0, queue.size - 1)
        val position = if (queue[i].id == currentID) record.position else 0.0
        loadQueue(i, position, autoplay)
    }

    // MARK: - Puente con ExoPlayer

    private fun mediaItem(song: Song): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setAlbumArtist(song.albumArtist)
        if (song.hasArtwork) meta.setArtworkUri(Uri.fromFile(Paths.artworkFile(song.id)))
        return MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(Uri.fromFile(song.file))
            .setMediaMetadata(meta.build())
            .build()
    }

    /** Pone la cola entera en el reproductor y salta a esa canción */
    private fun loadQueue(start: Int, position: Double, autoplay: Boolean) {
        index = start
        currentTime = position
        lastTick = position
        duration = queue.getOrNull(start)?.duration ?: 0.0
        resetListenCounter()
        exo.setMediaItems(queue.map(::mediaItem), start, (position * 1000).toLong())
        exo.prepare()
        cancelFade()
        if (!sleepTimerActive) sleepVolume = 1f
        applyVolumes()
        updateTrackGain()
        exo.playWhenReady = autoplay
        refreshPlaying()
    }

    private fun syncIndex() {
        val i = exo.currentMediaItemIndex
        if (i in queue.indices) index = i
    }

    /** Las colas apuntan a la canción original en vez de a la copia borrada */
    fun renameIDs(map: Map<String, String>, songs: List<Song>) {
        syncActiveRecord()
        queues = queues.map { r -> r.copy(songIDs = r.songIDs.map { map[it] ?: it }, originalIDs = r.originalIDs.map { map[it] ?: it }) }
        val wasPlaying = isPlaying
        val position = currentTime
        songsByID = songs.associateBy { it.id }
        val id = current?.id?.let { map[it] ?: it }
        Store.save(Paths.queuesFile, SavedPlayerState(queues, activeQueueID, repeatMode))
        if (queue.any { it.id in map }) {
            val record = queues.firstOrNull { it.id == activeQueueID }
            if (record != null) {
                queue = record.songIDs.mapNotNull { songsByID[it] }
                originalQueue = record.originalIDs.mapNotNull { songsByID[it] }.ifEmpty { queue }
                val i = queue.indexOfFirst { it.id == id }.coerceAtLeast(0)
                if (queue.isNotEmpty()) loadQueue(i, position, wasPlaying)
            }
        }
    }

    // MARK: - Colas

    /** Crea una cola nueva (si ya hay 10, se borra la más antigua que no esté sonando) */
    private fun createQueue(name: String) {
        syncActiveRecord()
        var list = queues
        if (list.size >= MAX_QUEUES) {
            val oldest = list.indexOfFirst { it.id != activeQueueID }
            if (oldest >= 0) list = list.filterIndexed { i, _ -> i != oldest }
        }
        val record = QueueRecord(name = name)
        queues = list + record
        activeQueueID = record.id
    }

    private fun renameActiveQueue(name: String) {
        val id = activeQueueID ?: return
        queues = queues.map { if (it.id == id) it.copy(name = name) else it }
    }

    fun switchToQueue(id: String) {
        if (id == activeQueueID || queues.none { it.id == id }) return
        val wasPlaying = isPlaying
        syncActiveRecord()
        activeQueueID = id
        loadActiveRecord(autoplay = wasPlaying)
        saveState()
    }

    fun closeQueue(id: String) {
        val i = queues.indexOfFirst { it.id == id }
        if (i < 0) return
        val wasActive = id == activeQueueID
        queues = queues.filterIndexed { j, _ -> j != i }
        if (wasActive) {
            activeQueueID = if (queues.isEmpty()) null else queues[minOf(i, queues.size - 1)].id
            if (activeQueueID == null) clearPlayback() else loadActiveRecord(autoplay = false)
        }
        saveState()
    }

    fun renameQueue(id: String, name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        queues = queues.map { if (it.id == id) it.copy(name = n) else it }
        saveState()
    }

    // MARK: - Reproducir

    /** Reproduce una lista en la cola actual (que pasa a llamarse como la lista) */
    fun play(songs: List<Song>, start: Int, name: String = t("Cola")) {
        if (start !in songs.indices) return
        if (activeQueueID == null) createQueue(name) else renameActiveQueue(name)
        fill(songs, start)
    }

    /** Reproduce una lista en una cola nueva, sin tocar las demás */
    fun playInNewQueue(songs: List<Song>, name: String, start: Int = 0, shuffle: Boolean = false) {
        if (start !in songs.indices) return
        createQueue(name)
        if (shuffle) {
            originalQueue = songs
            isShuffled = true
            queue = songs.shuffled()
            loadQueue(0, 0.0, true)
            saveState()
        } else fill(songs, start)
    }

    private fun fill(songs: List<Song>, start: Int) {
        originalQueue = songs
        if (isShuffled) {
            val rest = songs.toMutableList()
            val first = rest.removeAt(start)
            queue = listOf(first) + rest.shuffled()
            loadQueue(0, 0.0, true)
        } else {
            queue = songs
            loadQueue(start, 0.0, true)
        }
        saveState()
    }

    /** Botón "Reproducir": en orden desde el principio */
    fun playInOrder(songs: List<Song>, name: String = t("Cola")) {
        if (songs.isEmpty()) return
        isShuffled = false
        play(songs, 0, name)
    }

    /** Botón "Aleatorio" */
    fun shufflePlay(songs: List<Song>, name: String = t("Cola")) {
        if (songs.isEmpty()) return
        if (activeQueueID == null) createQueue(name) else renameActiveQueue(name)
        originalQueue = songs
        isShuffled = true
        queue = songs.shuffled()
        loadQueue(0, 0.0, true)
        saveState()
    }

    fun playNext(song: Song) {
        if (current == null) { play(listOf(song), 0, song.title); return }
        val at = index + 1
        queue = queue.toMutableList().apply { add(at, song) }
        exo.addMediaItem(at, mediaItem(song))
        val pos = originalQueue.indexOfFirst { it.id == current?.id }
        originalQueue = originalQueue.toMutableList().apply { if (pos >= 0) add(pos + 1, song) else add(song) }
        syncIndex()
        saveState()
    }

    /** Añade al final de la cola */
    fun addToQueue(song: Song) {
        if (current == null) { play(listOf(song), 0, song.title); return }
        queue = queue + song
        originalQueue = originalQueue + song
        exo.addMediaItem(mediaItem(song))
        saveState()
    }

    // MARK: - Editar la cola

    val upcoming: List<Song> get() = if (index + 1 < queue.size) queue.subList(index + 1, queue.size) else emptyList()

    /** Tiempo que falta para acabar la cola */
    val remainingTime: Double
        get() {
            if (index >= queue.size) return 0.0
            val rest = queue.subList(index, queue.size).sumOf { it.duration }
            return maxOf(0.0, rest - currentTime)
        }

    /** Mueve una canción dentro de la cola (la que suena sigue sonando) */
    fun moveInQueue(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        queue = queue.toMutableList().apply { add(to, removeAt(from)) }
        exo.moveMediaItem(from, to)
        syncIndex()
        if (!isShuffled) originalQueue = queue
        saveState()
    }

    /** Quita canciones de la cola; si quitas la que suena, pasa a la siguiente */
    fun removeFromQueue(position: Int) {
        if (position !in queue.indices) return
        val removed = queue[position]
        val removingCurrent = position == index
        val wasLast = removingCurrent && position == queue.size - 1
        queue = queue.toMutableList().apply { removeAt(position) }
        val pos = originalQueue.indexOfFirst { it.id == removed.id }
        if (pos >= 0) originalQueue = originalQueue.toMutableList().apply { removeAt(pos) }
        if (queue.isEmpty()) { stop(); return }
        exo.removeMediaItem(position)
        syncIndex()
        // Si quitas la que suena y era la última, se queda en pausa
        if (wasLast) { exo.pause(); exo.seekTo(index, 0) }
        if (removingCurrent) { resetListenCounter(); duration = current?.duration ?: 0.0 }
        saveState()
    }

    /** Salta a una posición de la cola */
    fun jump(position: Int) {
        cancelFade()
        gapPausing = false
        if (position !in queue.indices) return
        index = position
        exo.seekTo(position, 0)
        if (exo.playbackState == Player.STATE_IDLE) exo.prepare()
        exo.play()
        saveState()
    }

    /** Cierra la cola que suena (pasa a otra si hay) */
    fun stop() {
        val id = activeQueueID
        if (id != null) closeQueue(id) else clearPlayback()
    }

    private fun clearPlayback() {
        exo.stop()
        exo.clearMediaItems()
        queue = emptyList()
        originalQueue = emptyList()
        index = 0
        currentTime = 0.0
        duration = 0.0
        refreshPlaying()
    }

    // MARK: - Controles

    fun togglePlayPause() = if (isPlaying) pause() else resume()

    fun resume() {
        if (current == null) return
        if (exo.playbackState == Player.STATE_IDLE) exo.prepare()
        if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(index, 0)
        exo.play()
    }

    fun pause() {
        cancelFade()
        gapPausing = false
        exo.pause()
        saveState()
    }

    fun next() {
        cancelFade()
        gapPausing = false
        if (queue.isEmpty()) return
        when {
            index + 1 < queue.size -> exo.seekTo(index + 1, 0)
            repeatMode == RepeatMode.all -> exo.seekTo(0, 0)
            else -> { exo.seekTo(0, 0); exo.pause() }
        }
        syncIndex()
        saveState()
    }

    fun previous() {
        cancelFade()
        gapPausing = false
        if (queue.isEmpty()) return
        when {
            currentTime > 3 -> seek(0.0)
            index > 0 -> exo.seekTo(index - 1, 0)
            repeatMode == RepeatMode.all -> exo.seekTo(queue.size - 1, 0)
            else -> seek(0.0)
        }
        syncIndex()
        saveState()
    }

    fun seek(seconds: Double) {
        cancelFade()
        gapPausing = false
        currentTime = seconds
        lastTick = seconds
        exo.seekTo((seconds * 1000).toLong())
    }

    fun toggleShuffle() {
        isShuffled = !isShuffled
        val song = current ?: return
        val newQueue: List<Song>
        val newIndex: Int
        if (isShuffled) {
            val rest = originalQueue.toMutableList()
            val pos = rest.indexOfFirst { it.id == song.id }
            if (pos >= 0) rest.removeAt(pos)
            newQueue = listOf(song) + rest.shuffled()
            newIndex = 0
        } else {
            newQueue = originalQueue.ifEmpty { queue }
            newIndex = newQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        }
        // Cambia lo que hay alrededor de la canción que suena, sin cortarla
        val i = index
        if (i + 1 < exo.mediaItemCount) exo.removeMediaItems(i + 1, exo.mediaItemCount)
        if (i > 0) exo.removeMediaItems(0, i)
        val before = newQueue.subList(0, newIndex)
        val after = newQueue.subList(minOf(newIndex + 1, newQueue.size), newQueue.size)
        if (before.isNotEmpty()) exo.addMediaItems(0, before.map(::mediaItem))
        if (after.isNotEmpty()) exo.addMediaItems(after.map(::mediaItem))
        queue = newQueue
        index = newIndex
        syncIndex()
        saveState()
    }

    fun cycleRepeat() {
        repeatMode = when (repeatMode) {
            RepeatMode.off -> RepeatMode.all
            RepeatMode.all -> RepeatMode.one
            RepeatMode.one -> RepeatMode.off
        }
        applyRepeat()
        saveState()
    }

    private fun applyRepeat() {
        exo.repeatMode = when (repeatMode) {
            RepeatMode.off -> Player.REPEAT_MODE_OFF
            RepeatMode.all -> Player.REPEAT_MODE_ALL
            RepeatMode.one -> Player.REPEAT_MODE_ONE
        }
    }

    // MARK: - Velocidad y tono

    fun setSpeed(rate: Float? = null, pitch: Float? = null) {
        rate?.let { playbackRate = it.coerceIn(0.5f, 2f) }
        pitch?.let { pitchSemitones = it.coerceIn(-12f, 12f) }
        prefs.putFloat("playbackRate", playbackRate)
        prefs.putFloat("pitchSemitones", pitchSemitones)
        applySpeed()
    }

    private fun applySpeed() {
        val p = PlaybackParameters(playbackRate, 2.0.pow(pitchSemitones / 12.0).toFloat())
        exo.playbackParameters = p
        fader.playbackParameters = p
    }

    // MARK: - Sonido: fundido, sin cortes, ecualizador e igualar volumen

    fun setCrossfade(seconds: Float) {
        crossfadeSeconds = seconds.coerceIn(0f, 12f)
        prefs.putFloat("crossfadeSeconds", crossfadeSeconds)
        if (crossfadeSeconds == 0f) cancelFade()
    }

    fun changeGapless(v: Boolean) {
        gapless = v
        prefs.putBool("gapless", v)
    }

    fun changeNormalizeVolume(v: Boolean) {
        normalizeVolume = v
        prefs.putBool("normalizeVolume", v)
        updateTrackGain()
    }

    fun changeEQ(s: EQSettings) {
        eqSettings = s
        AudioFx.eq = s
        AudioFx.eqVersion++
        prefs.putString("eqSettings", Store.json.encodeToString(EQSettings.serializer(), s))
    }

    private fun gainFor(song: Song?): Float = if (!normalizeVolume || song == null) 0f else LoudnessStore.gain(song) ?: 0f

    /** Pone el volumen de la canción que suena y mide en segundo plano esta y la siguiente */
    private fun updateTrackGain() {
        val song = current
        mainFx.trackGainDb = gainFor(song)
        if (!normalizeVolume) return
        val next = queue.getOrNull(index + 1)
        App.scope.launch {
            if (song != null && LoudnessStore.gain(song) == null) {
                LoudnessStore.analyze(song)
                if (current?.id == song.id) mainFx.trackGainDb = gainFor(song)
            }
            if (next != null) LoudnessStore.analyze(next)
        }
    }

    private fun applyVolumes() {
        if (fading && !handoffPending) {
            val f = ((System.currentTimeMillis() - fadeStart).toFloat() / fadeLength).coerceIn(0f, 1f)
            exo.volume = sleepVolume * (1f - f)
            fader.volume = sleepVolume * f
        } else if (handoffPending) {
            exo.volume = 0f
            fader.volume = sleepVolume
        } else {
            exo.volume = sleepVolume
        }
    }

    private fun checkCrossfade(seconds: Double) {
        if (handoffPending) {
            // El principal ya está en su sitio: se apaga el segundo
            if (exo.isPlaying && exo.currentPosition >= handoffTarget) {
                handoffPending = false
                fading = false
                fader.stop()
                fader.clearMediaItems()
                applyVolumes()
            }
            return
        }
        if (fading) { applyVolumes(); return }
        val cf = crossfadeSeconds
        if (cf <= 0f || repeatMode == RepeatMode.one || duration < cf * 2.5) return
        val next = when {
            index + 1 < queue.size -> index + 1
            repeatMode == RepeatMode.all && queue.size > 1 -> 0
            else -> return
        }
        // No fundir si va a pararse aquí por el temporizador
        if (sleepSongsLeft == 1) return
        val remaining = (duration - seconds) / playbackRate
        if (remaining > cf || remaining < 0.3) return
        fading = true
        fadeStart = System.currentTimeMillis()
        fadeLength = (remaining * 1000).toLong().coerceAtLeast(300)
        faderFx.trackGainDb = gainFor(queue[next])
        fader.setMediaItem(mediaItem(queue[next]))
        fader.volume = 0f
        fader.prepare()
        fader.play()
    }

    private fun cancelFade() {
        if (!fading && !handoffPending) return
        fading = false
        handoffPending = false
        fader.stop()
        fader.clearMediaItems()
        applyVolumes()
    }

    // MARK: - Temporizador para dormir

    fun setSleepTimer(minutes: Int) {
        sleepEnd = System.currentTimeMillis() + minutes * 60_000L
        sleepSongsLeft = null
    }

    /** 1 = al acabar la canción actual */
    fun setSleepAfterSongs(count: Int) {
        sleepSongsLeft = maxOf(1, count)
        sleepEnd = null
    }

    fun cancelSleepTimer() {
        sleepEnd = null
        sleepSongsLeft = null
        sleepVolume = 1f
        applyVolumes()
    }

    fun changeSleepFadeOut(v: Boolean) {
        sleepFadeOut = v
        prefs.putBool("sleepFadeOut", v)
    }

    private fun checkSleepTimer() {
        val fade = 15.0
        val end = sleepEnd
        if (end != null) {
            val remaining = (end - System.currentTimeMillis()) / 1000.0
            if (remaining <= 0) {
                sleepEnd = null
                pause()
                sleepVolume = 1f
                applyVolumes()
                return
            }
            if (sleepFadeOut && remaining < fade) { sleepVolume = maxOf(0.0, remaining / fade).toFloat(); applyVolumes() }
        } else if (sleepSongsLeft == 1 && sleepFadeOut && duration > fade * 2) {
            val remaining = duration - currentTime
            if (remaining < fade) { sleepVolume = maxOf(0.0, remaining / fade).toFloat(); applyVolumes() }
        }
    }

    /** Cuenta una canción terminada. Devuelve true si hay que pararse aquí. */
    private fun sleepAfterSongFinished(): Boolean {
        val left = sleepSongsLeft ?: return false
        if (left <= 1) { sleepSongsLeft = null; return true }
        sleepSongsLeft = left - 1
        return false
    }

    // MARK: - Registro de escuchas

    private fun resetListenCounter() {
        listened = 0.0
        lastTick = 0.0
        countedCurrent = false
    }

    /** Cuenta como escuchada al oír la mitad de la canción (máximo 4 minutos) */
    private fun checkListened() {
        if (countedCurrent) return
        val song = current ?: return
        val threshold = if (duration > 0) minOf(duration * 0.5, 240.0) else 30.0
        if (listened >= threshold) {
            countedCurrent = true
            stats.record(song, if (duration > 0) duration else listened)
        }
    }

    private fun tick() {
        if (!isPlaying) return
        var seconds = exo.currentPosition / 1000.0
        if (duration > 0) seconds = minOf(seconds, duration)
        val delta = seconds - lastTick
        if (delta > 0 && delta < 1.5 * playbackRate.coerceAtLeast(1f)) {
            listened += delta
            checkListened()
        }
        lastTick = seconds
        currentTime = seconds
        checkSleepTimer()
        checkCrossfade(seconds)
        if (System.currentTimeMillis() - lastSave > 15_000) saveState()
    }
}
