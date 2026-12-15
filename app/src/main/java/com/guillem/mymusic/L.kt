package com.guillem.mymusic

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Textos de la app. Están escritos en español (la clave es el texto en español)
 * y se traducen con los mismos archivos .strings de la versión de iPhone.
 */
object L {
    /** Idiomas que se pueden elegir en Ajustes ("" = el del móvil) */
    val languages = listOf("", "es", "ca", "en", "pt", "de", "zh-Hans", "ko")

    fun languageName(code: String): String = when (code) {
        "" -> t("Automático (idioma del iPhone)").replace("iPhone", "Android")
        "es" -> "Español"
        "ca" -> "Català"
        "en" -> "English"
        "pt" -> "Português"
        "de" -> "Deutsch"
        "zh-Hans" -> "简体中文"
        "ko" -> "한국어"
        else -> code
    }

    private lateinit var appContext: Context
    private val tables = HashMap<String, Map<String, String>>()

    /** Idioma elegido ("" = automático) */
    var chosen by mutableStateOf("")
        private set

    /** Tabla de traducciones que se usa ahora (es un estado: al cambiar se redibuja todo) */
    private var table by mutableStateOf<Map<String, String>>(emptyMap())
    var current by mutableStateOf("es")
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        chosen = context.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("appLanguage", "") ?: ""
        apply()
    }

    fun choose(code: String) {
        appContext.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putString("appLanguage", code).apply()
        chosen = code
        apply()
    }

    private fun apply() {
        val lang = if (chosen.isNotEmpty()) chosen else systemLanguage()
        current = lang
        table = load(lang)
    }

    private fun systemLanguage(): String {
        val loc = Locale.getDefault()
        return when (loc.language) {
            "es", "gl", "eu" -> "es"
            "ca" -> "ca"
            "pt" -> "pt"
            "de" -> "de"
            "zh" -> "zh-Hans"
            "ko" -> "ko"
            else -> "en"
        }
    }

    val locale: Locale
        get() = when (current) {
            "zh-Hans" -> Locale.SIMPLIFIED_CHINESE
            else -> Locale.forLanguageTag(current)
        }

    private fun load(lang: String): Map<String, String> {
        tables[lang]?.let { return it }
        val map = HashMap<String, String>()
        try {
            val text = appContext.assets.open("strings/$lang.strings").bufferedReader().readText()
            parseStrings(text, map)
        } catch (_: Exception) {
        }
        tables[lang] = map
        return map
    }

    /** Lee líneas "clave" = "valor"; (formato .strings de Apple) */
    private fun parseStrings(text: String, out: MutableMap<String, String>) {
        var i = 0
        val n = text.length
        fun readQuoted(): String? {
            while (i < n && text[i] != '"') {
                // Comentarios /* */ y //
                if (text[i] == '/' && i + 1 < n && text[i + 1] == '*') {
                    val end = text.indexOf("*/", i + 2)
                    i = if (end < 0) n else end + 2
                    continue
                }
                if (text[i] == '/' && i + 1 < n && text[i + 1] == '/') {
                    val end = text.indexOf('\n', i)
                    i = if (end < 0) n else end + 1
                    continue
                }
                if (text[i] == ';' || text[i] == '=') return null
                i++
            }
            if (i >= n) return null
            i++ // comilla de apertura
            val sb = StringBuilder()
            while (i < n && text[i] != '"') {
                if (text[i] == '\\' && i + 1 < n) {
                    when (val c = text[i + 1]) {
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        else -> sb.append(c)
                    }
                    i += 2
                } else {
                    sb.append(text[i]); i++
                }
            }
            i++ // comilla de cierre
            return sb.toString()
        }
        while (i < n) {
            val key = readQuoted() ?: run { i++; null } ?: continue
            while (i < n && text[i] != '=' && text[i] != '"') i++
            if (i < n && text[i] == '=') i++
            val value = readQuoted() ?: continue
            out[key] = value
            while (i < n && text[i] != ';' && text[i] != '"') i++
            if (i < n && text[i] == ';') i++
        }
    }

    /** Texto traducido */
    fun t(key: String): String = table[key] ?: key

    /** Texto traducido con datos: L.f("%lld canciones", 3) */
    fun f(key: String, vararg args: Any?): String {
        val pattern = t(key).replace("%lld", "%d").replace("%@", "%s")
        return try {
            String.format(locale, pattern, *args)
        } catch (_: Exception) {
            pattern
        }
    }
}

/** Atajos */
fun t(key: String) = L.t(key)
fun tf(key: String, vararg args: Any?) = L.f(key, *args)
