package com.guillem.mymusic.data

import java.text.Collator
import java.text.Normalizer

/** Comparar y buscar texto sin fallar por tildes ni mayúsculas (como en iPhone) */
object Text {
    private val collator: Collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
    private val marks = Regex("\\p{Mn}+")

    private val folded = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Sin tildes y en minúsculas (se recuerda: buscar repite siempre los mismos textos) */
    fun fold(s: String): String = folded[s] ?: marks.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase().also {
        if (folded.size > 50_000) folded.clear()
        folded[s] = it
    }

    /** Contiene (sin tildes ni mayúsculas) */
    fun contains(haystack: String, needle: String): Boolean =
        needle.isEmpty() || fold(haystack).contains(fold(needle))

    fun same(a: String, b: String): Boolean = fold(a) == fold(b)

    /** Orden "natural": "Pista 2" antes que "Pista 10" */
    fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ei = i; while (ei < a.length && a[ei].isDigit()) ei++
                var ej = j; while (ej < b.length && b[ej].isDigit()) ej++
                val na = a.substring(i, ei).trimStart('0')
                val nb = b.substring(j, ej).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb)
                if (c != 0) return c
                i = ei; j = ej
            } else {
                var ei = i; while (ei < a.length && !a[ei].isDigit()) ei++
                var ej = j; while (ej < b.length && !b[ej].isDigit()) ej++
                val c = collator.compare(a.substring(i, ei), b.substring(j, ej))
                if (c != 0) return c
                i = ei; j = ej
            }
        }
        return (a.length - i) - (b.length - j)
    }

    val comparator: Comparator<String> = Comparator { a, b -> compare(a, b) }
}
