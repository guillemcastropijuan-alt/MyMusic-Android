package com.guillem.mymusic.data

/**
 * Separa "Bruno Mars, Anderson .Paak" o "Ye feat. André" en artistas individuales,
 * sin romper nombres como "Tyler, The Creator" o "AC/DC".
 */
object ArtistSplitter {
    val defaultExceptions = listOf(
        "Tyler, The Creator", "Earth, Wind & Fire", "Crosby, Stills, Nash & Young", "Crosby, Stills & Nash",
        "Simon & Garfunkel", "Hall & Oates", "Daryl Hall & John Oates", "Mumford & Sons",
        "Florence + The Machine", "Belle & Sebastian", "Iron & Wine", "Chase & Status",
        "Black Country, New Road", "Sly & The Family Stone", "Tom Petty & The Heartbreakers",
        "Bob Marley & The Wailers", "Prince & The Revolution", "Kool & The Gang",
        "Marina & The Diamonds", "Ike & Tina Turner", "Peter, Paul & Mary", "Blood, Sweat & Tears",
    )

    /** Separadores: ; , & + " / " feat. ft. featuring x  (la barra sin espacios, AC/DC, no separa) */
    private val separator = Regex(
        "\\s*(?:;|,|\\s&\\s|\\s\\+\\s|\\s/\\s|\\s(?i:feat\\.?|ft\\.?|featuring)\\s|\\sx\\s)\\s*"
    )

    fun split(raw: String, exceptions: List<String>): List<String> {
        var text = raw.trim()
        if (text.isEmpty()) return emptyList()

        // 1) Protege las excepciones con marcadores
        val protected = ArrayList<String>()
        for (name in exceptions.sortedByDescending { it.length }) {
            if (name.isEmpty()) continue
            while (true) {
                val j = text.indexOf(name, ignoreCase = true)
                if (j < 0) break
                val token = "\uE000${protected.size}\uE001"
                protected.add(text.substring(j, j + name.length))
                text = text.substring(0, j) + token + text.substring(j + name.length)
            }
        }

        // 2) Separa
        val parts = separator.split(text)

        // 3) Restaura excepciones, limpia y quita repetidos
        val result = ArrayList<String>()
        val seen = HashSet<String>()
        for (p in parts) {
            var part = p
            protected.forEachIndexed { i, original -> part = part.replace("$i", original) }
            part = part.trim().trim('(', ')', '[', ']').trim()
            val key = part.lowercase()
            if (part.isNotEmpty() && seen.add(key)) result.add(part)
        }
        return if (result.isEmpty()) listOf(raw) else result
    }

    /** Géneros: "Pop; Rock" o "R&B/Soul" */
    fun splitGenres(raw: String): List<String> =
        raw.split(';', '/', ',').map { it.trim() }.filter { it.isNotEmpty() }
}
