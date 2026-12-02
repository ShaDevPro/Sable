package app.sable.domain

/**
 * Extracts lightweight caller identity clues from local SMS history without network access or
 * exposing private-locked or verification-code messages.
 */
object CallerContextExtractor {
    private val frenchCue = Regex(
        "(?i)(?:^|[.!?,\\n\\s])(?:c['’]est|ici|je suis|cordialement[,:]?|bien à vous[,:]?|de la part de|votre livreur|société|entreprise|cabinet|clinique|docteur|dr\\.?)\\s+([\\p{L}][\\p{L}'’.-]{1,24}(?:\\s+[\\p{L}][\\p{L}'’.-]{1,20}){0,2})",
    )
    private val englishCue = Regex(
        "(?i)(?:^|[.!?,\\n\\s])(?:this is|it['’]s|from|regards[,:]?|best[,:]?|sincerely[,:]?|your delivery driver|dr\\.?)\\s+([\\p{L}][\\p{L}'’.-]{1,24}(?:\\s+[\\p{L}][\\p{L}'’.-]{1,20}){0,2})",
    )
    private val arabicCue = Regex(
        "(?:معك|أنا|من طرف|شركة|عيادة|الدكتور)\\s+([\\p{L}][\\p{L}'’.-]{1,24}(?:\\s+[\\p{L}][\\p{L}'’.-]{1,20}){0,2})",
    )
    private val mentionBefore = Regex(
        "(?i)(?:numéro de|numero de|contact(?:ez)?|appelez|voir avec|demander|voici|c['’]est|number(?: for| of)?|call|ask for|رقم|تواصل مع)\\s+([\\p{L}][\\p{L}'’.-]{1,24}(?:\\s+[\\p{L}][\\p{L}'’.-]{1,20}){0,2})\\s*(?:au|sur|est|is|at|:|-|،)?\\s*$",
    )
    private val phoneLikeRegex = Regex("""(?:\+|00)?\d[\d\s.-]{5,}\d""")
    private val stopWords = setOf(
        "le", "la", "les", "un", "une", "des", "du", "de", "d", "au", "aux", "et", "ou", "en",
        "pour", "avec", "sans", "sur", "dans", "par", "votre", "vos", "mon", "ma", "mes", "notre",
        "merci", "bonjour", "bonsoir", "salut", "ok", "oui", "non", "message", "sms", "appel", "code",
        "otp", "bank", "banque", "colis", "livraison", "demain", "aujourd", "hui", "est", "sont",
        "the", "a", "an", "for", "with", "your", "our", "my", "you", "we", "this", "that", "here",
        "hello", "hi", "thanks", "please", "team", "service", "support",
        "في", "من", "على", "إلى", "عن", "مع", "هذا", "هذه", "لكم", "شكرا", "مرحبا", "الرمز",
    )

    fun digitsOnly(raw: String): String = raw.filter(Char::isDigit)

    fun phoneEquivalent(a: String, b: String): Boolean {
        val trimA = a.trim()
        val trimB = b.trim()
        if (trimA.isEmpty() || trimB.isEmpty()) return false
        if (trimA.any(Char::isLetter) || trimB.any(Char::isLetter)) {
            return trimA.equals(trimB, ignoreCase = true)
        }
        val da = digitsOnly(trimA)
        val db = digitsOnly(trimB)
        if (da.isEmpty() || db.isEmpty()) return false
        if (da == db) return true
        if (da.length >= 8 && db.length >= 8) {
            val tailLen = minOf(9, da.length, db.length)
            return da.takeLast(tailLen) == db.takeLast(tailLen)
        }
        return false
    }

    fun looksLikeRawAddress(title: String, addressKey: String): Boolean {
        val t = title.trim()
        if (t.isEmpty()) return true
        if (phoneEquivalent(t, addressKey)) return true
        val nonFormatting = t.filterNot { it.isWhitespace() || it in setOf('+', '-', '(', ')', '.') }
        return nonFormatting.isNotEmpty() && nonFormatting.all(Char::isDigit)
    }

    fun extractFromConversation(
        title: String,
        addressKey: String,
        incomingBodies: List<String>,
    ): String? {
        if (!looksLikeRawAddress(title, addressKey)) {
            return cleanCandidate(title)
        }
        for (body in incomingBodies) {
            if (body.isBlank()) continue
            if (OtpDetector.detect(addressKey, body) != null) continue
            for (regex in listOf(frenchCue, englishCue, arabicCue)) {
                val match = regex.find(body) ?: continue
                val candidate = cleanCandidate(match.groupValues[1])
                if (candidate != null) return candidate
            }
        }
        return null
    }

    fun extractFromMention(body: String, targetNumber: String): String? {
        if (body.isBlank()) return null
        val targetDigits = digitsOnly(targetNumber)
        if (targetDigits.length < 7) return null
        val tail = targetDigits.takeLast(minOf(9, targetDigits.length))
        val phoneHit = phoneLikeRegex.findAll(ArabicNormalizer.westernizeDigits(body))
            .firstOrNull { match ->
                val hitDigits = digitsOnly(match.value)
                hitDigits.length >= 7 && hitDigits.endsWith(tail)
            } ?: return null
        val prefix = body.substring(0, phoneHit.range.first)
        val match = mentionBefore.find(prefix) ?: return null
        return cleanCandidate(match.groupValues[1])
    }

    private fun cleanCandidate(raw: String): String? {
        val rawWords = raw.trim()
            .trimEnd('.', ',', ';', ':', '!', '?', ')')
            .replace(Regex("\\s+"), " ")
            .split(' ')
            .filter { it.isNotBlank() }
        val kept = mutableListOf<String>()
        for (word in rawWords) {
            val bare = word.lowercase().trim('\'', '’', '.', ',', ';', ':')
            val hasElidedPrefix = bare.startsWith("l'") || bare.startsWith("l’") ||
                bare.startsWith("d'") || bare.startsWith("d’")
            val isStop = bare in stopWords || bare in setOf("chez", "qui", "que", "is", "was", "calling", "at", "by", "to") || hasElidedPrefix
            if (isStop) {
                if (kept.isEmpty()) return null else break
            }
            kept += word.trimEnd('.', ',', ';', ':')
            if (kept.size == 3) break
        }
        val cleaned = kept.joinToString(" ").trim()
        if (cleaned.length !in 2..32) return null
        if (cleaned.any(Char::isDigit)) return null
        if (cleaned.contains("http", ignoreCase = true) || cleaned.contains('@')) return null
        return cleaned
    }
}
