package com.guillem.mymusic.player

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.guillem.mymusic.App
import com.guillem.mymusic.data.Paths
import com.guillem.mymusic.data.Song
import com.guillem.mymusic.data.Store
import com.guillem.mymusic.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Ajustes del ecualizador */
@Serializable
data class EQSettings(
    val enabled: Boolean = false,
    val gains: List<Float> = List(10) { 0f },
    val preamp: Float = 0f,
    val preset: String = "Plano",
) {
    companion object {
        val frequencies = floatArrayOf(32f, 64f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
        val presets: List<Pair<String, List<Float>>> = listOf(
            "Plano" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Graves" to listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Agudos" to listOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f),
            "Pop" to listOf(-1f, 1f, 3f, 4f, 3f, 0f, -1f, -1f, 1f, 2f),
            "Rock" to listOf(5f, 4f, 2f, 0f, -1f, -1f, 1f, 3f, 4f, 5f),
            "Hip-Hop" to listOf(6f, 5f, 2f, 3f, -1f, -1f, 1f, 0f, 2f, 3f),
            "Electrónica" to listOf(5f, 4f, 1f, 0f, -2f, 2f, 1f, 2f, 4f, 5f),
            "Voces" to listOf(-2f, -2f, -1f, 1f, 3f, 4f, 3f, 1f, 0f, -1f),
            "Acústica" to listOf(4f, 3f, 2f, 1f, 2f, 2f, 3f, 3f, 2f, 1f),
            "Jazz" to listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f),
            "Clásica" to listOf(4f, 3f, 2f, 1f, 0f, 0f, 0f, 1f, 2f, 3f),
        )
    }
}

/** Ajustes de sonido que comparten los dos reproductores (el principal y el del fundido) */
object AudioFx {
    @Volatile var eq: EQSettings = EQSettings()
    @Volatile var eqVersion = 0
}

/**
 * Procesa el sonido antes de que salga: ecualizador de 10 bandas, preamplificador
 * y el volumen de cada canción (igualar volumen). Los cambios se aplican al momento.
 */
class EqProcessor : BaseAudioProcessor() {
    /** Ganancia de la canción que suena (dB) para igualar el volumen */
    @Volatile var trackGainDb = 0f

    private var channels = 0
    private var rate = 0
    private var version = -1
    private var active = BooleanArray(10)
    // Coeficientes [banda][b0,b1,b2,a1,a2] y estado [banda][canal][x1,x2,y1,y2]
    private var coef = Array(10) { DoubleArray(5) }
    private var state = Array(10) { Array(2) { DoubleArray(4) } }
    private var currentGain = 1.0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        channels = inputAudioFormat.channelCount
        rate = inputAudioFormat.sampleRate
        state = Array(10) { Array(maxOf(1, channels)) { DoubleArray(4) } }
        version = -1
    }

    override fun onReset() {
        version = -1
    }

    private fun update() {
        val eq = AudioFx.eq
        version = AudioFx.eqVersion
        for (i in 0 until 10) {
            val g = if (eq.enabled) eq.gains.getOrElse(i) { 0f }.toDouble() else 0.0
            val f = EQSettings.frequencies[i].toDouble()
            active[i] = g != 0.0 && f < rate * 0.45
            if (!active[i]) continue
            val a = 10.0.pow(g / 40)
            val w0 = 2 * PI * f / rate
            val cs = cos(w0)
            val sn = sin(w0)
            val b0: Double; val b1: Double; val b2: Double; val a0: Double; val a1: Double; val a2: Double
            when (i) {
                0 -> { // grave (estantería baja)
                    val alpha = sn / 2 * sqrt(2.0)
                    val sa = 2 * sqrt(a) * alpha
                    b0 = a * ((a + 1) - (a - 1) * cs + sa); b1 = 2 * a * ((a - 1) - (a + 1) * cs); b2 = a * ((a + 1) - (a - 1) * cs - sa)
                    a0 = (a + 1) + (a - 1) * cs + sa; a1 = -2 * ((a - 1) + (a + 1) * cs); a2 = (a + 1) + (a - 1) * cs - sa
                }
                9 -> { // agudo (estantería alta)
                    val alpha = sn / 2 * sqrt(2.0)
                    val sa = 2 * sqrt(a) * alpha
                    b0 = a * ((a + 1) + (a - 1) * cs + sa); b1 = -2 * a * ((a - 1) + (a + 1) * cs); b2 = a * ((a + 1) + (a - 1) * cs - sa)
                    a0 = (a + 1) - (a - 1) * cs + sa; a1 = 2 * ((a - 1) - (a + 1) * cs); a2 = (a + 1) - (a - 1) * cs - sa
                }
                else -> { // campana de una octava
                    val alpha = sn / (2 * 1.414)
                    b0 = 1 + alpha * a; b1 = -2 * cs; b2 = 1 - alpha * a
                    a0 = 1 + alpha / a; a1 = -2 * cs; a2 = 1 - alpha / a
                }
            }
            coef[i] = doubleArrayOf(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        if (channels != inputAudioFormat.channelCount || rate != inputAudioFormat.sampleRate) onFlush()
        if (version != AudioFx.eqVersion) update()
        val eq = AudioFx.eq
        val preamp = if (eq.enabled) eq.preamp else 0f
        val target = 10.0.pow((preamp + trackGainDb) / 20.0)
        val out = replaceOutputBuffer(size)
        val ch = maxOf(1, channels)
        val any = active.any { it }
        val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bytes = if (float) 4 else 2
        val frames = size / (bytes * ch)
        for (frame in 0 until frames) {
            // Cambios de volumen suaves (sin chasquidos)
            currentGain += (target - currentGain) * 0.002
            for (c in 0 until ch) {
                var x = if (float) inputBuffer.getFloat().toDouble() else inputBuffer.getShort() / 32768.0
                if (any) {
                    for (b in 0 until 10) {
                        if (!active[b]) continue
                        val k = coef[b]
                        val s = state[b][c]
                        val y = k[0] * x + k[1] * s[0] + k[2] * s[1] - k[3] * s[2] - k[4] * s[3]
                        s[1] = s[0]; s[0] = x; s[3] = s[2]; s[2] = y
                        x = y
                    }
                }
                x *= currentGain
                if (float) out.putFloat(x.toFloat())
                else out.putShort((x * 32767).coerceIn(-32768.0, 32767.0).toInt().toShort())
            }
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }
}

/**
 * Igualar volumen: cada canción se mide una vez (lo fuerte que suena de verdad)
 * y se sube o baja para que todas suenen parecido.
 */
object LoudnessStore {
    private const val TARGET = -14.0

    @Serializable
    private data class Entry(val gain: Float, val modified: Double)

    private val file get() = File(Paths.support, "volumen.json")
    private val gains: MutableMap<String, Entry> by lazy { (Store.load<Map<String, Entry>>(file) ?: emptyMap()).toMutableMap() }
    private val running = HashSet<String>()

    var measuring by mutableStateOf(false)
        private set
    var done by mutableIntStateOf(0)
        private set

    @Synchronized
    fun gain(song: Song): Float? = gains[song.id]?.takeIf { it.modified == song.modified }?.gain

    /** Mide una canción en segundo plano (si no estaba medida) */
    suspend fun analyze(song: Song): Float? {
        gain(song)?.let { return it }
        synchronized(this) { if (!running.add(song.id)) return null }
        val g = withContext(Dispatchers.Default) { measure(song.file) }
        synchronized(this) {
            running.remove(song.id)
            if (g != null) { gains[song.id] = Entry(g, song.modified); Store.save(file, gains.toMap()) }
        }
        return g
    }

    fun analyzeAll(songs: List<Song>) {
        if (measuring) return
        measuring = true
        done = 0
        App.scope.launch {
            for (s in songs) { analyze(s); done++ }
            measuring = false
        }
    }

    /** Lee el audio entero por bloques de 0,4 s y se queda con el nivel de las partes fuertes */
    private fun measure(f: File): Float? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(f.absolutePath)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floatOut = false
            val c = MediaCodec.createDecoderByType(mime)
            codec = c
            c.configure(format, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            val levels = ArrayList<Float>()
            var sum = 0.0
            var count = 0
            var blockSize = (rate * 0.4).toInt() * channels
            while (true) {
                if (!inputDone) {
                    val i = c.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = c.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else { c.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = c.outputFormat
                    rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floatOut = of.containsKey(MediaFormat.KEY_PCM_ENCODING) && of.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                    blockSize = (rate * 0.4).toInt() * channels
                } else if (o >= 0) {
                    val buf = c.getOutputBuffer(o)
                    if (buf != null && info.size > 0) {
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        buf.order(ByteOrder.nativeOrder())
                        while (buf.remaining() >= (if (floatOut) 4 else 2)) {
                            val v = if (floatOut) buf.getFloat().toDouble() else buf.getShort() / 32768.0
                            sum += v * v
                            count++
                            if (count >= blockSize) {
                                val ms = sum / count
                                if (ms > 1e-9) levels.add((10 * log10(ms)).toFloat())
                                sum = 0.0; count = 0
                            }
                        }
                    }
                    c.releaseOutputBuffer(o, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
            if (levels.size <= 20) return null
            levels.sort()
            val loud = levels[((levels.size - 1) * 0.95).toInt()].toDouble()
            return (TARGET - loud).coerceIn(-15.0, 6.0).toFloat()
        } catch (_: Throwable) {
            return null
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            ex.release()
        }
    }
}

/** Frecuencia de muestreo (44,1 kHz, 48 kHz…) de cada canción; se lee solo la cabecera */
object SampleRateStore {
    @Serializable
    private data class Entry(val rate: Int, val modified: Double)

    private val file get() = File(Paths.support, "frecuencias.json")
    private val cache: MutableMap<String, Entry> by lazy { (Store.load<Map<String, Entry>>(file) ?: emptyMap()).toMutableMap() }

    var isScanning by mutableStateOf(false)
        private set
    var done by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set
    var version by mutableIntStateOf(0)
        private set

    fun rate(song: Song): Int? = cache[song.id]?.takeIf { it.modified == song.modified }?.rate

    fun scan(songs: List<Song>) {
        if (isScanning) return
        val pending = songs.filter { rate(it) == null }
        if (pending.isEmpty()) return
        isScanning = true
        done = 0
        total = pending.size
        App.scope.launch {
            for (chunk in pending.chunked(50)) {
                val found = withContext(Dispatchers.IO) {
                    chunk.mapNotNull { s ->
                        val ex = MediaExtractor()
                        try {
                            ex.setDataSource(s.file.absolutePath)
                            (0 until ex.trackCount).map { ex.getTrackFormat(it) }
                                .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                                ?.getInteger(MediaFormat.KEY_SAMPLE_RATE)?.let { s.id to Entry(it, s.modified) }
                        } catch (_: Throwable) { null } finally { ex.release() }
                    }
                }
                for ((id, e) in found) cache[id] = e
                done += chunk.size
                version++
            }
            Store.save(file, cache.toMap())
            isScanning = false
        }
    }

    fun label(rate: Int): String {
        val khz = rate / 1000.0
        return (if (khz == Math.rint(khz)) "${khz.toInt()}" else String.format("%.1f", khz).replace('.', ',')) + " kHz"
    }

    val footer get() = t("La mayoría de la música está a 44,1 kHz. Las de otra frecuencia (sobre todo 48 kHz, típica de vídeos de YouTube) ahora deberían sonar bien, pero si alguna se salta, son las primeras que conviene volver a descargar.")
}
