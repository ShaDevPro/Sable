package app.sable.domain

import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object ArabicNormalizer {
    private val diacritics = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val arabicIndic = "٠١٢٣٤٥٦٧٨٩"
    private val easternIndic = "۰۱۲۳۴۵۶۷۸۹"

    fun westernizeDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            val a = arabicIndic.indexOf(ch)
            val e = easternIndic.indexOf(ch)
            append(
                when {
                    a >= 0 -> '0' + a
                    e >= 0 -> '0' + e
                    else -> ch
                },
            )
        }
    }

    fun normalize(input: String): String {
        val western = westernizeDigits(input)
        val stripped = diacritics.replace(western, "")
        return buildString(stripped.length) {
            for (ch in stripped) {
                append(
                    when (ch) {
                        'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                        'ى' -> 'ي'
                        'ة' -> 'ه'
                        'ؤ' -> 'و'
                        'ئ' -> 'ي'
                        else -> ch.lowercaseChar()
                    },
                )
            }
        }
    }
}

data class SegmentInfo(
    val encoding: String,
    val segments: Int,
    val units: Int,
    val remainingInSegment: Int,
    val perSegment: Int,
    val switchedBecause: String?,
)

object SmsSegmenter {
    const val GSM7 = "GSM-7"
    const val UCS2 = "UCS-2"

    private val basic: Set<Char> = buildSet {
        addAll("@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\u001bÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡".toList())
        addAll('A'..'Z')
        addAll("ÄÖÑÜ§¿".toList())
        addAll('a'..'z')
        addAll("äöñüà".toList())
    }

    private val extension: Set<Char> = setOf('\u000c', '^', '{', '}', '\\', '[', '~', ']', '|', '€')

    fun analyze(text: String): SegmentInfo {
        if (text.isEmpty()) {
            return SegmentInfo(GSM7, 1, 0, 160, 160, null)
        }
        val septets = gsmSeptets(text)
        if (septets != null) {
            return pack(GSM7, septets, single = 160, concat = 153, switchedBecause = null)
        }
        val reason = when {
            hasArabic(text) -> "arabic"
            hasEmoji(text) -> "emoji"
            else -> "symbol"
        }
        return pack(UCS2, text.length, single = 70, concat = 67, switchedBecause = reason)
    }

    private fun pack(encoding: String, units: Int, single: Int, concat: Int, switchedBecause: String?): SegmentInfo {
        val segments = if (units <= single) 1 else ((units + concat - 1) / concat)
        val per = if (segments == 1) single else concat
        val used = if (segments == 1) units else {
            val mod = units % concat
            if (mod == 0) concat else mod
        }
        return SegmentInfo(encoding, segments, units, per - used, per, switchedBecause)
    }

    private fun gsmSeptets(text: String): Int? {
        var count = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp > 0xFFFF) return null
            val ch = cp.toChar()
            count += when (ch) {
                in basic -> 1
                in extension -> 2
                else -> return null
            }
            i += Character.charCount(cp)
        }
        return count
    }

    private fun hasArabic(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' }

    private fun hasEmoji(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp in 0x2600..0x27BF || cp >= 0x1F000) return true
            i += Character.charCount(cp)
        }
        return false
    }
}

object OtpDetector {
    private val keyword = Regex(
        "(?i)(otp|one[- ]?time|passcode|password|passwd|pin code|\\bpin\\b|verification|verify|auth code|security code|confirmation code|login code|access code|secret code|2fa|two[- ]?factor|" +
            "\\bG-\\d{4,8}\\b|\\bcode\\s*(?:is|est|:)|" +
            "\\b(?:use|enter|your|votre|ton|whatsapp|google|apple|microsoft|facebook|instagram|tiktok|amazon|paypal|telegram|signal|uber|binance|auth|login|access|security|confirmation|verification|validation|secret|temporary|temporaire|confidentiel)\\s+code\\b|" +
            "code de vérification|code de validation|code de confirmation|code de sécurité|code d['’]accès|code à usage unique|code temporaire|code confidentiel|votre code|mot de passe|identifiant|" +
            "رمز التحقق|رمز التفعيل|رمز التأكيد|رمز الأمان|رمز الدخول|كلمة المرور|كلمة السر|كود|الرمز)",
    )
    private val code = Regex("(?<!\\d)(\\d{4,8})(?!\\d)")
    private val groupedCode = Regex("(?<![+\\d-])(?:(\\d{3})[-\\s](\\d{3})|(\\d{4})[-\\s](\\d{4}))(?![\\d-])")

    fun detect(address: String, body: String): String? {
        val western = ArabicNormalizer.westernizeDigits(body)
        val matches = code.findAll(western).toList()
        val keyed = keyword.containsMatchIn(western) || keyword.containsMatchIn(body)
        val digits = address.filter { it.isDigit() }
        val shortOrAlpha = (digits.length in 3..6 && address.none { it == '+' }) ||
            (address.any { it.isLetter() } && digits.length < 8)
        if (!keyed && !shortOrAlpha) return null
        if (matches.isEmpty()) {
            if (!keyed) return null
            val groupedMatches = groupedCode.findAll(western).toList()
            if (groupedMatches.isEmpty()) return null
            val keywordMatch = keyword.find(western) ?: keyword.find(body)
            val chosen = if (keywordMatch == null) {
                groupedMatches.last()
            } else {
                val anchor = keywordMatch.range.last
                groupedMatches.minByOrNull { kotlin.math.abs(it.range.first - anchor) } ?: groupedMatches.last()
            }
            return chosen.value.filter(Char::isDigit)
        }
        if (!keyed) return matches.last().groupValues[1]
        val keywordMatch = keyword.find(western) ?: keyword.find(body)
        if (keywordMatch == null) return matches.last().groupValues[1]
        val anchor = keywordMatch.range.last
        return matches.minByOrNull { kotlin.math.abs(it.range.first - anchor) }?.groupValues?.get(1)
    }

    fun findCodeRange(body: String, code: String): IntRange? {
        if (code.isEmpty()) return null
        val westernBody = ArabicNormalizer.westernizeDigits(body)
        val exactIdx = westernBody.indexOf(code)
        if (exactIdx >= 0) {
            val end = (exactIdx + code.length).coerceAtMost(body.length)
            return if (exactIdx < end) exactIdx until end else null
        }
        if (code.all(Char::isDigit) && code.length in 6..8) {
            val grouped = Regex(code.map { Regex.escape(it.toString()) }.joinToString("[\\s-]?"))
            val match = grouped.find(westernBody)
            if (match != null) {
                val end = (match.range.last + 1).coerceAtMost(body.length)
                return if (match.range.first < end) match.range.first until end else null
            }
        }
        return null
    }

    fun mask(body: String, code: String): String {
        val range = findCodeRange(body, code) ?: return body
        return body.replaceRange(range.first, range.last + 1, "•".repeat(range.last - range.first + 1))
    }
}

enum class MessageCategory {
    PERSONAL, TRANSACTION, OTP, PROMO, ALERT;

    companion object {
        fun fromStored(value: String?): MessageCategory =
            entries.firstOrNull { it.name == value } ?: PERSONAL
    }
}

data class CategoryRule(val field: String, val contains: String, val category: MessageCategory)

fun messageFtsPrefixQuery(normalizedQuery: String): String? {
    val tokens = normalizedQuery
        .split(Regex("\\s+"))
        .map { token -> token.filter(Char::isLetterOrDigit) }
        .filter { it.length >= 2 }
    return tokens.takeIf { it.isNotEmpty() }?.joinToString(" ") { "bodyNorm:$it*" }
}

fun escapeLikeQuery(query: String): String = buildString(query.length) {
    query.forEach { character ->
        if (character == '\\' || character == '%' || character == '_') append('\\')
        append(character)
    }
}

object Categorizer {
    private val otpWords = Regex(
        "(?i)(\\botp\\b|one[- ]?time|verification code|code de vérification|رمز التحقق|رمز التفعيل)",
    )
    private val transactionWords = Regex(
        "(?i)(virement|paiement|payment|debited|débité|débit|crédit|credit|facture|invoice|solde|compte|carte|" +
            "\\bmad\\b|\\bdh\\b|transaction|transfer|حوالة|تحويل|رصيد|بطاقة|تم خصم|تم إيداع|عملية)",
    )
    private val promoWords = Regex(
        "(?i)(promo|offre|soldes|discount|%|خصم|عرض|promotion|unsubscribe|stop au|اشتر|مجانا|مجاناً|عرض خاص)",
    )
    private val alertWords = Regex(
        "(?i)(alert|alerte|urgent|rappel|rendez-vous|appointment|warning|تنبيه|عاجل|تحذير|موعد)",
    )
    private val scam = Regex(
        "(?i)(you.?ve won|lottery|crypto wallet|seed phrase|لقد ربحت|اضغط على الرابط|مبروك لقد)",
    )

    fun categorize(address: String, body: String, rules: List<CategoryRule> = emptyList()): MessageCategory {
        val normBody = ArabicNormalizer.normalize(body)
        val normAddr = ArabicNormalizer.normalize(address)
        for (rule in rules) {
            val hay = if (rule.field == "sender") normAddr else normBody
            if (rule.contains.isNotBlank() && hay.contains(ArabicNormalizer.normalize(rule.contains))) {
                return rule.category
            }
        }
        if (OtpDetector.detect(address, body) != null || otpWords.containsMatchIn(body)) return MessageCategory.OTP
        if (transactionWords.containsMatchIn(body) || transactionWords.containsMatchIn(normBody)) return MessageCategory.TRANSACTION
        if (promoWords.containsMatchIn(body) || promoWords.containsMatchIn(normBody)) return MessageCategory.PROMO
        if (alertWords.containsMatchIn(body) || alertWords.containsMatchIn(normBody)) return MessageCategory.ALERT
        return MessageCategory.PERSONAL
    }

    fun looksLikeSpam(body: String): Boolean {
        val link = LinkSafety.containsLink(body)
        return link && scam.containsMatchIn(body)
    }
}

data class LinkVerdict(
    val url: String,
    val risky: Boolean,
    val reasons: List<String>,
    val shortener: Boolean,
)

object LinkSafety {
    private val urlRegex = Regex("""(?i)\b((?:https?://|www\.)[^\s<>"']+)""")
    private val shorteners = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "buff.ly",
        "cutt.ly", "rebrand.ly", "tiny.cc", "rb.gy", "s.id",
    )
    private val bait = Regex("(?i)(login|verify|account|update|secure|wallet|password|بنك|تحقق|حساب)")

    fun urls(text: String): List<String> = urlRegex.findAll(text).map { it.groupValues[1].trimEnd('.', ',', ';', ')') }.toList()

    fun containsLink(text: String): Boolean = urls(text).isNotEmpty()

    fun inspect(url: String): LinkVerdict {
        val normalized = if (url.startsWith("www.", ignoreCase = true)) "http://$url" else url
        val reasons = mutableListOf<String>()
        val host = runCatching {
            java.net.URI(normalized).host?.lowercase(Locale.ROOT)
        }.getOrNull().orEmpty()
        if (host.isBlank()) reasons += "unparsed"
        if (Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(host)) reasons += "ip"
        if (host.startsWith("xn--") || host.contains(".xn--")) reasons += "punycode"
        if (host.count { it == '.' } >= 4) reasons += "subdomains"
        if (normalized.substringBefore('?').contains('@')) reasons += "at-sign"
        val short = host in shorteners || host.removePrefix("www.") in shorteners
        if (short) reasons += "shortener"
        if (bait.containsMatchIn(normalized) && (short || reasons.isNotEmpty())) reasons += "bait"
        val risky = reasons.any { it != "shortener" } || (short && bait.containsMatchIn(normalized))
        return LinkVerdict(normalized, risky || short, reasons.distinct(), short)
    }
}

/** Détecte les liens de localisation (Google Maps, geo:…) et en extrait les coordonnées. */
object LocationLinks {
    private val coordinatePatterns = listOf(
        Regex("""[?&](?:q|d|query|ll)=(-?\d{1,3}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)""", RegexOption.IGNORE_CASE),
        Regex("""geo:(-?\d{1,3}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)""", RegexOption.IGNORE_CASE),
        Regex("""/maps/(?:place|search)/[^/]*?/(-?\d{1,3}(?:\.\d+)?),\s*(-?\d{1,3}(?:\.\d+)?)""", RegexOption.IGNORE_CASE),
        Regex("""/@(-?\d{1,3}(?:\.\d+)?),\s*(-?\d{1,3}(?:\.\d+)?)""", RegexOption.IGNORE_CASE),
    )

    fun looksLikeLocation(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return lower.startsWith("geo:") ||
            lower.contains("google.com/maps") ||
            lower.contains("maps.google.") ||
            lower.contains("goo.gl/maps") ||
            lower.contains("maps.app.goo.gl") ||
            lower.contains("openstreetmap.org")
    }

    fun coordinates(url: String): Pair<Double, Double>? {
        for (pattern in coordinatePatterns) {
            val match = pattern.find(url) ?: continue
            val lat = match.groupValues[1].toDoubleOrNull() ?: continue
            val lng = match.groupValues[2].toDoubleOrNull() ?: continue
            if (lat in -90.0..90.0 && lng in -180.0..180.0) return lat to lng
        }
        return null
    }

    /** Première position trouvée dans un texte libre (bulle de message). */
    fun inText(text: String): Pair<Double, Double>? {
        for (url in LinkSafety.urls(text)) {
            if (looksLikeLocation(url)) coordinates(url)?.let { return it }
        }
        return coordinates(text)
    }

    fun mapsUri(latitude: Double, longitude: Double): String = "geo:$latitude,$longitude?q=$latitude,$longitude"

    fun webUri(latitude: Double, longitude: Double): String = "https://maps.google.com/?q=$latitude,$longitude"
}

object TemplateRenderer {
    fun render(template: String, name: String, now: ZonedDateTime = ZonedDateTime.now(), locale: Locale = Locale.getDefault()): String {
        val zone = now.withZoneSameInstant(ZoneId.systemDefault())
        val time = DateTimeFormatter.ofPattern("HH:mm", locale).format(zone)
        val date = DateTimeFormatter.ofPattern("y-MM-dd", locale).format(zone)
        val first = name.trim().substringBefore(' ').ifBlank { name }
        return template
            .replace("{name}", name)
            .replace("{first}", first)
            .replace("{time}", time)
            .replace("{date}", date)
    }
}

fun formatDigits(value: String, eastern: Boolean): String {
    if (!eastern) return value
    val map = "٠١٢٣٤٥٦٧٨٩"
    return buildString(value.length) {
        for (ch in value) {
            append(if (ch in '0'..'9') map[ch - '0'] else ch)
        }
    }
}

data class DetectedReaction(
    val emoji: String,
    val snippet: String,
)

object ReactionDetector {
    private val patternEmojiFr = Regex("""(?i)^A réagi\s+(\S+)\s+à\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL)
    private val patternEmojiEn = Regex("""(?i)^Reacted\s+(\S+)\s+to\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL)

    private val iosPatterns = listOf(
        Regex("""(?i)^A adoré\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "❤️",
        Regex("""(?i)^Loved\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "❤️",
        Regex("""(?i)^Aimé\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "👍",
        Regex("""(?i)^Liked\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "👍",
        Regex("""(?i)^N'a pas aimé\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "👎",
        Regex("""(?i)^Disliked\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "👎",
        Regex("""(?i)^A ri de\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "😂",
        Regex("""(?i)^Laughed at\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "😂",
        Regex("""(?i)^A souligné\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "‼️",
        Regex("""(?i)^Emphasized\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "‼️",
        Regex("""(?i)^A interrogé\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "❓",
        Regex("""(?i)^Questioned\s+[«"“](.*?)[»"”]""", RegexOption.DOT_MATCHES_ALL) to "❓",
    )

    fun detect(text: String): DetectedReaction? {
        val trimmed = text.trim()
        patternEmojiFr.find(trimmed)?.let {
            return DetectedReaction(it.groupValues[1], it.groupValues[2].trim())
        }
        patternEmojiEn.find(trimmed)?.let {
            return DetectedReaction(it.groupValues[1], it.groupValues[2].trim())
        }
        for ((regex, emoji) in iosPatterns) {
            regex.find(trimmed)?.let {
                return DetectedReaction(emoji, it.groupValues[1].trim())
            }
        }
        return null
    }

    fun formatOutgoing(emoji: String, targetText: String): String {
        val clean = targetText.trim().replace("\n", " ")
        val snippet = if (clean.length > 30) clean.take(27) + "..." else clean
        return "A réagi $emoji à « $snippet »"
    }
}

data class OpenGraphMetadata(
    val url: String,
    val title: String?,
    val description: String?,
    val imageUrl: String?,
    val domain: String,
)

object OpenGraphExtractor {
    private val memoryCache = java.util.concurrent.ConcurrentHashMap<String, OpenGraphMetadata>()

    fun cached(url: String?): OpenGraphMetadata? = if (url != null) memoryCache[url] else null

    /**
     * Aperçu minimal (sans réseau) : garantit qu'un lien affiche toujours une carte,
     * même quand l'extraction Open Graph échoue ou que la page n'expose aucune balise.
     */
    fun fallback(rawUrl: String): OpenGraphMetadata {
        val cleanUrl = if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) "https://$rawUrl" else rawUrl
        val host = runCatching {
            java.net.URI(cleanUrl).host?.removePrefix("www.")
        }.getOrNull().orEmpty()
        return OpenGraphMetadata(
            url = cleanUrl,
            title = null,
            description = null,
            imageUrl = null,
            domain = host.ifBlank { cleanUrl },
        )
    }

    fun parseHtml(cleanUrl: String, html: String): OpenGraphMetadata? {
        val host = try {
            java.net.URI(cleanUrl).host?.removePrefix("www.").orEmpty()
        } catch (_: Exception) { "" }

        val title = extractMeta(html, "og:title")
            ?: extractMeta(html, "twitter:title")
            ?: extractTag(html, "title")
        val description = extractMeta(html, "og:description")
            ?: extractMeta(html, "twitter:description")
            ?: extractMeta(html, "description")
        val image = extractMeta(html, "og:image")
            ?: extractMeta(html, "twitter:image")

        if (title.isNullOrBlank() && description.isNullOrBlank() && image.isNullOrBlank()) {
            return null
        }
        return OpenGraphMetadata(
            url = cleanUrl,
            title = title?.decodeHtmlEntities()?.trim(),
            description = description?.decodeHtmlEntities()?.trim(),
            imageUrl = image?.trim()?.let { resolveUrl(cleanUrl, it) },
            domain = host.ifBlank { cleanUrl },
        )
    }

    fun fetch(rawUrl: String): OpenGraphMetadata? {
        if (rawUrl.isBlank()) return null
        val cached = memoryCache[rawUrl]
        if (cached != null) return cached

        val cleanUrl = if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {
            "https://$rawUrl"
        } else rawUrl

        return try {
            val connection = (java.net.URL(cleanUrl).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36")
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            }

            val contentType = connection.contentType?.lowercase().orEmpty()
            if (contentType.isNotBlank() && !contentType.contains("text/html") && !contentType.contains("application/xhtml")) {
                connection.disconnect()
                return null
            }

            val reader = connection.inputStream.bufferedReader()
            val htmlBuilder = StringBuilder()
            val buffer = CharArray(2048)
            var totalRead = 0
            val maxChars = 65536

            while (totalRead < maxChars) {
                val read = reader.read(buffer, 0, (maxChars - totalRead).coerceAtMost(buffer.size))
                if (read <= 0) break
                htmlBuilder.append(buffer, 0, read)
                totalRead += read
                if (htmlBuilder.contains("</head>", ignoreCase = true)) break
            }
            connection.disconnect()

            val metadata = parseHtml(cleanUrl, htmlBuilder.toString())
            if (metadata != null) {
                memoryCache[rawUrl] = metadata
            }
            metadata
        } catch (_: Exception) {
            null
        }
    }

    private fun extractMeta(html: String, propertyOrName: String): String? {
        val pattern = Regex("""<meta\s+[^>]*?(?:property|name)=["']$propertyOrName["'][^>]*?content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        pattern.find(html)?.groupValues?.get(1)?.let { return it }
        val patternReverse = Regex("""<meta\s+[^>]*?content=["']([^"']+)["'][^>]*?(?:property|name)=["']$propertyOrName["']""", RegexOption.IGNORE_CASE)
        return patternReverse.find(html)?.groupValues?.get(1)
    }

    private fun extractTag(html: String, tag: String): String? {
        val pattern = Regex("""<$tag[^>]*>(.*?)</$tag>""", RegexOption.IGNORE_CASE)
        return pattern.find(html)?.groupValues?.get(1)
    }

    private fun resolveUrl(base: String, relative: String): String {
        return try {
            java.net.URI(base).resolve(relative).toString()
        } catch (_: Exception) {
            relative
        }
    }

    private fun String.decodeHtmlEntities(): String {
        return this.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }
}
