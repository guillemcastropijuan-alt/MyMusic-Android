package com.guillem.mymusic.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.guillem.mymusic.L
import com.guillem.mymusic.t
import com.guillem.mymusic.tf
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/** Historial de escuchas: cada vez que una canción cuenta como escuchada se guarda una línea */
class StatsStore {
    enum class Period {
        week, month, year, all;

        val label: String
            get() = when (this) {
                week -> t("Semana"); month -> t("Mes"); year -> t("Año"); all -> t("Siempre")
            }
    }

    data class RankedSong(val song: Song, val count: Int)
    data class RankedArtist(val name: String, val count: Int, val minutes: Int, val songs: Int)
    data class Summary(val plays: Int, val minutes: Int, val uniqueSongs: Int, val topSongs: List<RankedSong>, val topArtists: List<RankedArtist>)

    /** Un periodo concreto (start en milisegundos) */
    data class StatsRange(val kind: Period, val start: Long)
    data class PeriodCount(val range: StatsRange, val count: Int)

    var events by mutableStateOf<List<PlayEvent>>(emptyList())
        private set

    init {
        events = loadLog()
    }

    fun record(song: Song, seconds: Double) {
        val e = PlayEvent(System.currentTimeMillis(), song.id, seconds)
        events = events + e
        val line = "${e.date / 1000}\t${seconds.toInt()}\t${song.id}\n"
        Thread { try { Paths.playsLog.appendText(line) } catch (_: Exception) {} }.start()
    }

    /** Cambia el nombre de canciones en el historial (cuando una copia pasa a ser la original) */
    fun renameIDs(map: Map<String, String>) {
        events = events.map { e -> map[e.songID]?.let { e.copy(songID = it) } ?: e }
        try {
            Paths.playsLog.writeText(events.joinToString("") { "${it.date / 1000}\t${it.seconds.toInt()}\t${it.songID}\n" })
        } catch (_: Exception) {
        }
    }

    // MARK: - Periodos

    private fun cal(ms: Long = System.currentTimeMillis()): Calendar = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
        timeInMillis = ms
    }

    fun range(kind: Period, containing: Long = System.currentTimeMillis()): StatsRange {
        val c = cal(containing)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        when (kind) {
            Period.week -> {
                val dow = c.get(Calendar.DAY_OF_WEEK)
                val diff = (dow - Calendar.MONDAY + 7) % 7
                c.add(Calendar.DAY_OF_MONTH, -diff)
            }
            Period.month -> c.set(Calendar.DAY_OF_MONTH, 1)
            Period.year -> c.set(Calendar.DAY_OF_YEAR, 1)
            Period.all -> return StatsRange(Period.all, 0)
        }
        return StatsRange(kind, c.timeInMillis)
    }

    private fun end(r: StatsRange): Long {
        val c = cal(r.start)
        when (r.kind) {
            Period.week -> c.add(Calendar.DAY_OF_MONTH, 7)
            Period.month -> c.add(Calendar.MONTH, 1)
            Period.year -> c.add(Calendar.YEAR, 1)
            Period.all -> return Long.MAX_VALUE
        }
        return c.timeInMillis
    }

    fun shifted(r: StatsRange, n: Int): StatsRange {
        if (r.kind == Period.all) return r
        val c = cal(r.start)
        when (r.kind) {
            Period.week -> c.add(Calendar.DAY_OF_MONTH, 7 * n)
            Period.month -> c.add(Calendar.MONTH, n)
            Period.year -> c.add(Calendar.YEAR, n)
            Period.all -> {}
        }
        return range(r.kind, c.timeInMillis)
    }

    fun isCurrentOrFuture(r: StatsRange) = end(r) > System.currentTimeMillis()

    private fun fmt(pattern: String, ms: Long) = SimpleDateFormat(pattern, L.locale).format(Date(ms))

    fun title(r: StatsRange): String = when (r.kind) {
        Period.all -> t("Desde siempre")
        Period.week -> {
            val last = end(r) - 86_400_000L
            val sameYear = cal(r.start).get(Calendar.YEAR) == cal(last).get(Calendar.YEAR)
            val days = fmt(if (sameYear) "d MMM" else "d MMM yyyy", r.start) + " – " + fmt("d MMM yyyy", last)
            if (r == range(Period.week)) t("Esta semana") + " · " + days else tf("Semana del %@", days)
        }
        Period.month -> fmt("LLLL yyyy", r.start).replaceFirstChar { it.uppercase() }
        Period.year -> fmt("yyyy", r.start)
    }

    fun shortTitle(r: StatsRange): String = when (r.kind) {
        Period.month -> fmt("LLLL", r.start).replaceFirstChar { it.uppercase() }
        Period.week -> fmt("d MMM", r.start) + " – " + fmt("d MMM", end(r) - 86_400_000L)
        else -> title(r)
    }

    fun years(): List<PeriodCount> {
        val counts = HashMap<Int, Int>()
        for (e in events) { val y = cal(e.date).get(Calendar.YEAR); counts[y] = (counts[y] ?: 0) + 1 }
        val thisYear = cal().get(Calendar.YEAR)
        counts.putIfAbsent(thisYear, 0)
        return counts.keys.sortedDescending().map { y ->
            val c = cal(); c.set(y, 0, 1, 12, 0)
            PeriodCount(range(Period.year, c.timeInMillis), counts[y] ?: 0)
        }
    }

    fun months(year: StatsRange): List<PeriodCount> {
        val out = ArrayList<PeriodCount>()
        var r = range(Period.month, year.start)
        val yEnd = end(year)
        val now = System.currentTimeMillis()
        while (r.start < yEnd && r.start <= now) {
            out.add(PeriodCount(r, count(r)))
            r = shifted(r, 1)
        }
        return out.reversed()
    }

    fun weeks(month: StatsRange): List<PeriodCount> {
        val out = ArrayList<PeriodCount>()
        var r = range(Period.week, month.start)
        val mEnd = end(month)
        val now = System.currentTimeMillis()
        while (r.start < mEnd && r.start <= now) {
            out.add(PeriodCount(r, count(r)))
            r = shifted(r, 1)
        }
        return out.reversed()
    }

    fun count(r: StatsRange): Int {
        if (r.kind == Period.all) return events.size
        val e = end(r)
        return events.count { it.date >= r.start && it.date < e }
    }

    // MARK: - Resumen

    fun summary(r: StatsRange, songs: List<Song>, splitArtists: (String) -> List<String>): Summary {
        val e = end(r)
        val filtered = if (r.kind == Period.all) events else events.filter { it.date >= r.start && it.date < e }
        val byID = songs.associateBy { it.id }
        val songCounts = HashMap<String, Int>()
        val lastPlayed = HashMap<String, Long>()
        val artistCounts = HashMap<String, Int>()
        val artistSeconds = HashMap<String, Double>()
        val artistSongs = HashMap<String, MutableSet<String>>()
        var seconds = 0.0
        for (ev in filtered) {
            songCounts[ev.songID] = (songCounts[ev.songID] ?: 0) + 1
            lastPlayed[ev.songID] = maxOf(lastPlayed[ev.songID] ?: 0, ev.date)
            seconds += ev.seconds
            val raw = byID[ev.songID]?.artist ?: continue
            for (a in splitArtists(raw).toSet()) {
                artistCounts[a] = (artistCounts[a] ?: 0) + 1
                artistSeconds[a] = (artistSeconds[a] ?: 0.0) + ev.seconds
                artistSongs.getOrPut(a) { HashSet() }.add(ev.songID)
            }
        }
        val topSongs = songCounts.mapNotNull { (id, c) -> byID[id]?.let { RankedSong(it, c) } }
            .sortedWith(compareByDescending<RankedSong> { it.count }.thenByDescending { lastPlayed[it.song.id] ?: 0 })
        val topArtists = artistCounts.map { (n, c) ->
            RankedArtist(n, c, ((artistSeconds[n] ?: 0.0) / 60).toInt(), artistSongs[n]?.size ?: 0)
        }.sortedWith(compareByDescending<RankedArtist> { it.minutes }.thenByDescending { it.count })
        return Summary(filtered.size, (seconds / 60).toInt(), songCounts.size, topSongs.take(100), topArtists.take(10))
    }

    /** Últimas canciones escuchadas (sin repetir), la más reciente primero */
    fun recentlyPlayedIDs(limit: Int = 100): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        for (e in events.asReversed()) {
            if (seen.add(e.songID)) { out.add(e.songID); if (out.size >= limit) break }
        }
        return out
    }

    fun playCounts(): Map<String, Int> = events.groupingBy { it.songID }.eachCount()
    fun lastPlayedDates(): Map<String, Long> { val m = HashMap<String, Long>(); for (e in events) m[e.songID] = e.date; return m }
    fun playedIDs(): Set<String> = events.map { it.songID }.toSet()
    fun playCount(songID: String) = events.count { it.songID == songID }

    private fun loadLog(): List<PlayEvent> = try {
        if (!Paths.playsLog.exists()) emptyList() else Paths.playsLog.readLines().mapNotNull { line ->
            val parts = line.split('\t', limit = 3)
            if (parts.size != 3) null else {
                val ts = parts[0].toDoubleOrNull(); val secs = parts[1].toDoubleOrNull()
                if (ts == null || secs == null) null else PlayEvent((ts * 1000).toLong(), parts[2], secs)
            }
        }
    } catch (_: Exception) { emptyList() }
}
