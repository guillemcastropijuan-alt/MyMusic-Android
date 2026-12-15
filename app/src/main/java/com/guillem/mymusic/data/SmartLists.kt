package com.guillem.mymusic.data

import com.guillem.mymusic.t
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class SmartField {
    title, artist, albumArtist, album, genre, year, plays, addedDays, playedDays, favorite, minutes;

    val label: String
        get() = when (this) {
            title -> t("Título"); artist -> t("Artista"); albumArtist -> t("Artista del álbum"); album -> t("Álbum")
            genre -> t("Género"); year -> t("Año"); plays -> t("Escuchas"); addedDays -> t("Añadida hace (días)")
            playedDays -> t("Escuchada hace (días)"); favorite -> t("Favorita"); minutes -> t("Duración (min)")
        }

    val isNumeric get() = this == year || this == plays || this == addedDays || this == playedDays || this == minutes
    val needsValue get() = this != favorite
    val operators: List<SmartOp>
        get() = when {
            this == favorite -> listOf(SmartOp.isOp, SmartOp.isNot)
            isNumeric -> listOf(SmartOp.less, SmartOp.greater, SmartOp.isOp, SmartOp.isNot)
            else -> listOf(SmartOp.contains, SmartOp.notContains, SmartOp.isOp, SmartOp.isNot)
        }
}

@Serializable
enum class SmartOp {
    contains, notContains, isOp, isNot, greater, less;

    val label: String
        get() = when (this) {
            contains -> t("contiene"); notContains -> t("no contiene"); isOp -> t("es"); isNot -> t("no es")
            greater -> t("más de"); less -> t("menos de")
        }
}

@Serializable
enum class SmartSort {
    plays, lastPlayed, added, title, artist, album, year, random;

    val label: String
        get() = when (this) {
            plays -> t("Más escuchadas"); lastPlayed -> t("Escuchadas recientemente"); added -> t("Añadidas recientemente")
            title -> t("Título"); artist -> t("Artista"); album -> t("Álbum"); year -> t("Año (más nuevas)"); random -> t("Al azar")
        }
}

@Serializable
data class SmartRule(
    val id: String = UUID.randomUUID().toString(),
    val field: SmartField = SmartField.artist,
    val op: SmartOp = SmartOp.contains,
    val value: String = "",
)

@Serializable
data class SmartList(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val matchAll: Boolean = true,
    val rules: List<SmartRule> = listOf(SmartRule()),
    val sort: SmartSort = SmartSort.plays,
    val limit: Int? = null,
)

/** Canciones que cumplen las reglas, ordenadas y limitadas */
fun LibraryStore.songsFor(list: SmartList, playCounts: Map<String, Int>, lastPlayed: Map<String, Long>): List<Song> {
    val now = System.currentTimeMillis()
    val active = list.rules.filter { !it.field.needsValue || it.value.isNotBlank() }

    fun number(f: SmartField, s: Song): Double? = when (f) {
        SmartField.year -> s.year?.toDouble()
        SmartField.plays -> (playCounts[s.id] ?: 0).toDouble()
        SmartField.addedDays -> (now / 1000.0 - s.added) / 86400
        SmartField.playedDays -> lastPlayed[s.id]?.let { (now - it) / 86_400_000.0 }
        SmartField.minutes -> s.duration / 60
        else -> null
    }

    fun text(f: SmartField, s: Song): List<String> = when (f) {
        SmartField.title -> listOf(s.title)
        SmartField.artist -> listOf(s.artist) + splitArtists(s.artist)
        SmartField.albumArtist -> (s.albumArtist ?: s.artist).let { listOf(it) + splitArtists(it) }
        SmartField.album -> listOf(s.album)
        SmartField.genre -> (s.genre ?: "").let { listOf(it) + ArtistSplitter.splitGenres(it) }
        else -> emptyList()
    }

    fun matches(r: SmartRule, s: Song): Boolean {
        val q = r.value.trim()
        if (r.field == SmartField.favorite) { val fav = s.id in favorites; return if (r.op == SmartOp.isNot) !fav else fav }
        if (r.field.isNumeric) {
            val target = q.replace(',', '.').toDoubleOrNull() ?: return true
            // Nunca escuchada: cuenta como "hace muchísimo"
            val n = number(r.field, s) ?: return r.field == SmartField.playedDays && (r.op == SmartOp.greater || r.op == SmartOp.isNot)
            return when (r.op) {
                SmartOp.greater -> n > target
                SmartOp.less -> n < target
                SmartOp.isOp -> n.toInt() == target.toInt()
                SmartOp.isNot -> n.toInt() != target.toInt()
                else -> true
            }
        }
        val values = text(r.field, s)
        val same = values.any { Text.same(it, q) }
        val contains = values.any { Text.contains(it, q) }
        return when (r.op) {
            SmartOp.contains -> contains
            SmartOp.notContains -> !contains
            SmartOp.isOp -> same
            SmartOp.isNot -> !same
            else -> true
        }
    }

    var result = songs.filter { s ->
        active.isEmpty() || if (list.matchAll) active.all { matches(it, s) } else active.any { matches(it, s) }
    }
    result = when (list.sort) {
        SmartSort.plays -> result.sortedByDescending { playCounts[it.id] ?: 0 }
        SmartSort.lastPlayed -> result.sortedByDescending { lastPlayed[it.id] ?: 0L }
        SmartSort.added -> result.sortedByDescending { it.added }
        SmartSort.title -> result
        SmartSort.artist -> result.sortedWith { a, b -> Text.compare(a.artist, b.artist) }
        SmartSort.album -> result.sortedForBrowsing()
        SmartSort.year -> result.sortedByDescending { it.year ?: 0 }
        SmartSort.random -> result.shuffled()
    }
    return list.limit?.let { result.take(it) } ?: result
}
