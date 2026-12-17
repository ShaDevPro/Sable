package com.dualphone.app.agent

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Recherche internet d'un numéro de téléphone (et d'une adresse) pour
 * l'assistant : OSM Nominatim d'abord (structuré : nom, adresse, téléphone
 * quand les contributeurs l'ont cartographié), puis extrait de recherche web
 * en repli. Sans clé d'API, requêtes limitées et polies (1 appel par source).
 */
object NumberFinder {

    data class Hit(val name: String, val address: String, val phone: String?, val source: String)

    private const val UA = "DualPhoneAssistant/1.0 (assistant personnel)"

    /** Numéros algériens (mobiles 5/6/7, fixes 2/3/4) et internationaux. */
    private val phoneRegex = Regex(
        "(?:\\+?213|0)\\s?[2-7](?:[\\s.\\-]?\\d{2}){4}|\\+\\d{1,3}[\\s.\\-]?(?:\\d[\\s.\\-]?){7,11}\\d",
    )

    suspend fun find(query: String): List<Hit> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val places = runCatching { nominatim(clean) }.getOrDefault(emptyList())
        if (places.any { it.phone != null }) return@withContext places.take(6)
        val web = runCatching { webSnippets(clean) }.getOrDefault(emptyList())
        // Fusion : lieux avec téléphone, pistes web, lieux sans téléphone.
        (places.filter { it.phone != null } + web + places)
            .distinctBy { it.name to it.phone }
            .take(6)
    }

    private fun nominatim(query: String): List<Hit> {
        val url = "https://nominatim.openstreetmap.org/search?q=${URLEncoder.encode(query, "UTF-8")}" +
            "&format=jsonv2&addressdetails=1&extratags=1&limit=5"
        val body = httpGet(url) ?: return emptyList()
        val array = JSONArray(body)
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val display = item.optString("display_name").trim()
                if (display.isEmpty()) continue
                val phone = item.optJSONObject("extratags")?.optString("phone")
                    ?.takeIf { it.isNotBlank() && phoneRegex.containsMatchIn(it) }
                add(Hit(display.substringBefore(",").trim(), display, phone, "osm"))
            }
        }
    }

    /** Les numéros repérés dans les titres/extraits web sont de bonnes pistes à confirmer. */
    private fun webSnippets(query: String): List<Hit> {
        val url = "https://html.duckduckgo.com/html/?q=${URLEncoder.encode("$query téléphone contact", "UTF-8")}"
        val html = httpGet(url) ?: return emptyList()
        val titleRe = Regex("result__a[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
        val snippetRe = Regex("result__snippet[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
        val titles = titleRe.findAll(html).map { stripTags(it.groupValues[1]) }.toList()
        val snippets = snippetRe.findAll(html).map { stripTags(it.groupValues[1]) }.toList()
        return buildList {
            for (i in snippets.indices) {
                val text = snippets[i]
                val phone = phoneRegex.find(text)?.value
                    ?: phoneRegex.find(titles.getOrNull(i).orEmpty())?.value
                    ?: continue
                add(Hit(titles.getOrNull(i).orEmpty().ifBlank { query }, text.take(160), phone, "web"))
            }
        }
    }

    private fun stripTags(raw: String): String = raw
        .replace(Regex("<[^>]*>"), "")
        .replace("&amp;", "&")
        .replace("&nbsp;", " ")
        .replace("&#x27;", "'")
        .trim()

    private fun httpGet(url: String): String? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept-Language", "fr,ar;q=0.8,en;q=0.6")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}
