package com.dualphone.app.core.callerid

import android.content.Context
import android.os.Build
import android.telecom.Connection
import com.dualphone.app.core.common.CallerBadge
import com.dualphone.app.core.common.CallerBadgeKind
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.companion.CompanionBridge
import com.dualphone.app.core.contacts.PhoneIndexSource
import com.dualphone.app.core.database.CallerDirectoryStore
import com.dualphone.app.core.prefs.PreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class PrefixClassification(
    val kind: CallerBadgeKind,
    val tag: String,
)

data class OpenDataHit(
    val name: String,
    val tag: String?,
    val source: String,
)

data class CallerResolution(
    val name: String?,
    val photoUri: String?,
    val badge: CallerBadge?,
    val fromContacts: Boolean,
    val source: String,
)

interface CallerIdResolver {
    suspend fun resolveFast(
        number: String,
        callerDisplayName: String?,
        contactDisplayName: String?,
        verificationStatus: Int,
    ): CallerResolution?

    suspend fun resolveOnlineIfUnknown(number: String, preferredSimSlot: Int? = null): CallerResolution?

    /**
     * Score spam/robocall du numéro (0–100) : préfixes démarchage, STIR failed,
     * flag spam de Sable, marquage manuel. Utilisé par les badges et, quand la
     * politique « Bloquer les appels suspects » est active, par le screening.
     */
    suspend fun spamScore(number: String, verificationStatus: Int = 0): Int
}

/** Seuil d'un score spam considéré comme « fort » (rejet au screening). */
const val STRONG_SPAM_SCORE = 70

// Pause external lookups while the verification flow is unavailable.
private const val ONLINE_CALLER_LOOKUPS_ENABLED = false

/**
 * Classifie sans réseau les tranches officielles de démarchage et numéros spéciaux.
 */
object PrefixClassifier {
    private val frenchTelemarketing = setOf(
        "0162", "0163", "0270", "0271", "0377", "0378",
        "0424", "0425", "0568", "0569", "0948", "0949",
    )
    private val usTollFree = setOf("800", "888", "877", "866", "855", "844", "833")

    fun classify(rawNumber: String): PrefixClassification? {
        val split = PhoneNumbers.splitInternational(rawNumber)
        val digits = PhoneNumbers.digits(rawNumber)
        if (digits.isEmpty()) return null

        val frDomestic = when {
            split?.callingCode == "33" && split.national.length == 9 -> "0${split.national}"
            split == null && digits.length == 10 && digits.startsWith("0") -> digits
            else -> null
        }
        if (frDomestic != null) {
            val p4 = frDomestic.take(4)
            if (p4 in frenchTelemarketing) return PrefixClassification(CallerBadgeKind.SPAM, "TELEMARKETING")
            if (p4 in "0800".."0805") return PrefixClassification(CallerBadgeKind.SPECIAL, "TOLL_FREE")
            if (frDomestic.startsWith("08")) return PrefixClassification(CallerBadgeKind.SPECIAL, "SPECIAL")
        }

        val maDomestic = when {
            split?.callingCode == "212" && split.national.length == 9 -> "0${split.national}"
            split == null && digits.length == 10 && digits.startsWith("08") -> digits
            else -> null
        }
        if (maDomestic != null) {
            if (maDomestic.startsWith("080")) return PrefixClassification(CallerBadgeKind.SPECIAL, "TOLL_FREE")
            if (maDomestic.startsWith("089")) return PrefixClassification(CallerBadgeKind.SPECIAL, "SPECIAL")
        }

        if (split?.callingCode == "1" && split.national.length == 10 && split.national.take(3) in usTollFree) {
            return PrefixClassification(CallerBadgeKind.SPECIAL, "TOLL_FREE")
        }

        if (digits.length in 4..6 && digits.startsWith("3") && split == null) {
            return PrefixClassification(CallerBadgeKind.SPECIAL, "SPECIAL")
        }
        return null
    }
}

/**
 * Requêtes et parseurs pure Kotlin pour annuaires ouverts sans clé API (OpenStreetMap / Wikidata).
 */
object OpenDataDirectory {
    private val jsonStringField = Regex("\"([^\"]+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")

    fun buildPhoneRegexPattern(rawNumber: String): String? {
        val split = PhoneNumbers.splitInternational(rawNumber)
        val rawDigits = PhoneNumbers.digits(rawNumber)
        if (rawDigits.length < 7) return null

        return if (split != null && split.national.length >= 6) {
            val natDigits = split.national.trimStart('0').ifEmpty { split.national }
            val bodyPattern = natDigits.toCharArray().joinToString("[ .-]*")
            "(\\+?${split.callingCode}|00${split.callingCode}|0)?[ .-]*$bodyPattern$"
        } else {
            val core = if (rawDigits.startsWith("0") && rawDigits.length >= 9) rawDigits.drop(1) else rawDigits
            val tail = core.takeLast(minOf(9, core.length))
            if (tail.length < 7) return null
            val bodyPattern = tail.toCharArray().joinToString("[ .-]*")
            "$bodyPattern$"
        }
    }

    fun parseOverpassResponse(json: String): OpenDataHit? {
        val tagsIdx = json.indexOf("\"tags\"")
        if (tagsIdx < 0) return null
        val braceStart = json.indexOf('{', tagsIdx)
        if (braceStart < 0) return null
        val braceEnd = findMatchingBrace(json, braceStart) ?: return null
        val block = json.substring(braceStart + 1, braceEnd)
        val fields = mutableMapOf<String, String>()
        for (match in jsonStringField.findAll(block)) {
            fields[match.groupValues[1]] = unescapeJson(match.groupValues[2])
        }
        val name = fields["name"]?.trim()?.takeIf { it.isNotBlank() }
            ?: fields["brand"]?.trim()?.takeIf { it.isNotBlank() }
            ?: fields["operator"]?.trim()?.takeIf { it.isNotBlank() }
            ?: return null
        val semanticTag = mapOsmCategory(fields)
        return OpenDataHit(name = name.take(48), tag = semanticTag, source = "OSM")
    }

    fun parseWikidataResponse(json: String): OpenDataHit? {
        val marker = "\"itemLabel\""
        val idx = json.indexOf(marker)
        if (idx < 0) return null
        val sub = json.substring(idx)
        val valMatch = Regex("\"value\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(sub) ?: return null
        val name = unescapeJson(valMatch.groupValues[1]).trim()
        if (name.isBlank() || (name.startsWith("Q") && name.drop(1).all(Char::isDigit))) return null
        return OpenDataHit(name = name.take(48), tag = "PUBLIC", source = "WIKIDATA")
    }

    private fun mapOsmCategory(tags: Map<String, String>): String {
        val kind = (tags["healthcare"] ?: tags["amenity"] ?: tags["shop"] ?: tags["office"]).orEmpty().lowercase()
        return when {
            tags.containsKey("healthcare") || kind in setOf("pharmacy", "hospital", "clinic", "doctors", "dentist", "veterinary") -> "HEALTH"
            kind in setOf("restaurant", "cafe", "bakery", "fast_food", "bar", "butcher", "pastry") -> "FOOD"
            kind in setOf("bank", "post_office", "police", "townhall", "courthouse", "embassy") -> "PUBLIC"
            tags.containsKey("shop") -> "SHOP"
            tags.containsKey("office") -> "OFFICE"
            else -> "BUSINESS"
        }
    }

    private fun findMatchingBrace(text: String, openIndex: Int): Int? {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in openIndex until text.length) {
            val ch = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return null
    }

    private fun unescapeJson(raw: String): String =
        raw.replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\/", "/")
            .replace("\\n", " ")
            .replace(Regex("""\\u([0-9a-fA-F]{4})""")) { match ->
                match.groupValues[1].toInt(16).toChar().toString()
            }

    internal suspend fun queryOverpass(number: String): OpenDataHit? = withContext(Dispatchers.IO) {
        val pattern = buildPhoneRegexPattern(number) ?: return@withContext null
        val ql = "[out:json][timeout:2];(nwr[\"name\"][\"phone\"~\"$pattern\"];nwr[\"name\"][\"contact:phone\"~\"$pattern\"];);out tags center 1;"
        val body = "data=" + URLEncoder.encode(ql, "UTF-8")
        val json = httpPost("https://overpass-api.de/api/interpreter", body, timeoutMs = 2_000) ?: return@withContext null
        parseOverpassResponse(json)
    }

    internal suspend fun queryWikidata(number: String): OpenDataHit? = withContext(Dispatchers.IO) {
        val split = PhoneNumbers.splitInternational(number) ?: return@withContext null
        val e164 = "+${split.callingCode}${split.national.trimStart('0')}"
        val sparql = "SELECT ?itemLabel WHERE { ?item wdt:P1329 \"$e164\" . SERVICE wikibase:label { bd:serviceParam wikibase:language \"fr,en,ar\". } } LIMIT 1"
        val url = "https://query.wikidata.org/sparql?format=json&query=" + URLEncoder.encode(sparql, "UTF-8")
        val json = httpGet(url, timeoutMs = 1_800) ?: return@withContext null
        parseWikidataResponse(json)
    }

    private fun httpPost(endpoint: String, formBody: String, timeoutMs: Int): String? = runCatching {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "DualPhone-Android/1.0")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        }
        try {
            conn.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun httpGet(endpoint: String, timeoutMs: Int): String? = runCatching {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "DualPhone-Android/1.0")
            setRequestProperty("Accept", "application/sparql-results+json")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

@Singleton
class AndroidCallerIdResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contacts: PhoneIndexSource,
    private val directory: CallerDirectoryStore,
    private val prefs: PreferencesRepository,
    private val onlineClient: OnlineCallerIdClient,
    private val sessions: CallerIdSessionStore,
) : CallerIdResolver {

    override suspend fun resolveFast(
        number: String,
        callerDisplayName: String?,
        contactDisplayName: String?,
        verificationStatus: Int,
    ): CallerResolution? {
        if (number.isBlank()) return null

        // 0. Répertoire contacts natif (priorité absolue)
        val (contactName, photo) = contacts.lookup(number)
        if (!contactName.isNullOrBlank()) {
            val verifBadge = verificationBadge(verificationStatus)
            return CallerResolution(
                name = contactName,
                photoUri = photo,
                badge = verifBadge,
                fromContacts = true,
                source = "CONTACTS",
            )
        }

        val settings = prefs.preferences.first()
        val carrierName = cleanDisplayName(callerDisplayName ?: contactDisplayName, number)
        if (!settings.callerIdEnabled) {
            return CallerResolution(
                name = carrierName,
                photoUri = null,
                badge = verificationBadge(verificationStatus),
                fromContacts = false,
                source = if (carrierName != null) "CARRIER" else "NONE",
            )
        }

        // 1. Annotation manuelle utilisateur dans le cache local
        val cached = directory.get(number)
        if (cached?.source == "USER") {
            val badge = if (cached.isSpam) {
                CallerBadge(CallerBadgeKind.SPAM, cached.name.takeIf { it.isNotBlank() })
            } else {
                CallerBadge(CallerBadgeKind.LABEL)
            }
            return CallerResolution(
                name = cached.name.takeIf { it.isNotBlank() },
                photoUri = null,
                badge = badge,
                fromContacts = false,
                source = "USER",
            )
        }

        // 2. Pont Sable SMS (expéditeur connu, signature SMS, ou spam Sable)
        val sable = CompanionBridge.lookupCaller(context, number)
        if (sable.found) {
            if (sable.isSpam) {
                return CallerResolution(
                    name = sable.name,
                    photoUri = null,
                    badge = CallerBadge(CallerBadgeKind.SPAM, "SABLE_SPAM"),
                    fromContacts = false,
                    source = "SABLE",
                )
            }
            if (sable.name != null || (sable.category != null && sable.category != "PERSONAL")) {
                return CallerResolution(
                    name = sable.name,
                    photoUri = null,
                    badge = CallerBadge(CallerBadgeKind.SABLE, sable.category),
                    fromContacts = false,
                    source = "SABLE",
                )
            }
        }

        // 3. CNAP opérateur + STIR/SHAKEN
        if (carrierName != null) {
            val verif = verificationBadge(verificationStatus)
            return CallerResolution(
                name = carrierName,
                photoUri = null,
                badge = verif ?: CallerBadge(CallerBadgeKind.SPECIAL, "CARRIER"),
                fromContacts = false,
                source = "CARRIER",
            )
        }

        val now = System.currentTimeMillis()
        val onlineCallerIdEnabled = settings.callerIdOnline && prefs.onlineCallerIdEnabled.first()
        if (onlineCallerIdEnabled && cached?.source == "ONLINE" && now - cached.updatedAt <= HIT_TTL_MS) {
            return CallerResolution(
                name = cached.name.takeIf { it.isNotBlank() },
                photoUri = null,
                badge = cached.name.takeIf { it.isNotBlank() }?.let {
                    CallerBadge(CallerBadgeKind.BUSINESS, "ONLINE")
                },
                fromContacts = false,
                source = cached.source,
            )
        }

        // 4. Cache annuaire pro (OpenStreetMap / Wikidata)
        if (cached != null && cached.source in setOf("OSM", "WIKIDATA") &&
            cached.name.isNotBlank() && now - cached.updatedAt <= HIT_TTL_MS
        ) {
            return CallerResolution(
                name = cached.name,
                photoUri = null,
                badge = CallerBadge(CallerBadgeKind.BUSINESS, cached.badge),
                fromContacts = false,
                source = cached.source,
            )
        }

        // 5. Tranches anti-démarchage & numéros spéciaux (hors ligne)
        PrefixClassifier.classify(number)?.let { prefix ->
            return CallerResolution(
                name = null,
                photoUri = null,
                badge = CallerBadge(prefix.kind, prefix.tag),
                fromContacts = false,
                source = "PREFIX",
            )
        }

        val verif = verificationBadge(verificationStatus)
        if (verif != null) {
            return CallerResolution(
                name = null,
                photoUri = null,
                badge = verif,
                fromContacts = false,
                source = "STIR",
            )
        }
        return null
    }

    override suspend fun resolveOnlineIfUnknown(number: String, preferredSimSlot: Int?): CallerResolution? {
        if (!ONLINE_CALLER_LOOKUPS_ENABLED) return null
        if (number.isBlank() || PhoneNumbers.isEmergency(number)) return null
        if (PhoneNumbers.digits(number).length < 8) return null
        val settings = prefs.preferences.first()
        if (!settings.callerIdEnabled || !settings.callerIdOnline) return null
        val callerIdOnlineEnabled = settings.callerIdOnline && prefs.onlineCallerIdEnabled.first()

        val cached = directory.get(number)
        val now = System.currentTimeMillis()
        if (cached != null) {
            if (cached.source == "USER") return null
            if (cached.source == "ONLINE" && callerIdOnlineEnabled && now - cached.updatedAt <= HIT_TTL_MS) {
                return cached.name.takeIf { it.isNotBlank() }?.let {
                    CallerResolution(
                        name = it,
                        photoUri = null,
                        badge = CallerBadge(CallerBadgeKind.BUSINESS, "ONLINE"),
                        fromContacts = false,
                        source = cached.source,
                    )
                }
            }
            if (cached.source in setOf("OSM", "WIKIDATA") && now - cached.updatedAt <= HIT_TTL_MS) {
                return if (cached.name.isNotBlank()) {
                    CallerResolution(
                        name = cached.name,
                        photoUri = null,
                        badge = CallerBadge(CallerBadgeKind.BUSINESS, cached.badge),
                        fromContacts = false,
                        source = cached.source,
                    )
                } else null
            }
            if (cached.source == "NONE" && now - cached.updatedAt <= MISS_TTL_MS) return null
        }

        if (callerIdOnlineEnabled) {
            val firstSlot = preferredSimSlot?.takeIf { it in 0..1 } ?: 0
            val region = simRegionCode()
            for (slot in listOf(firstSlot, 1 - firstSlot)) {
                val token = try {
                    sessions.readSession(slot)
                } catch (error: Exception) {
                    android.util.Log.w("CallerId", "Could not read session for SIM ${slot + 1}: ${error.javaClass.simpleName}")
                    null
                } ?: continue
                val name = try {
                    withTimeoutOrNull(2_400L) { onlineClient.lookup(number, region, token) }
                } catch (error: Exception) {
                    android.util.Log.w("CallerId", "Online lookup failed: ${error.javaClass.simpleName}")
                    null
                } ?: continue
                directory.cacheLookup(number, name, "ONLINE", "ONLINE")
                return CallerResolution(
                    name = name,
                    photoUri = null,
                    badge = CallerBadge(CallerBadgeKind.BUSINESS, "ONLINE"),
                    fromContacts = false,
                    source = "ONLINE",
                )
            }
        }

        val hit = withTimeoutOrNull(2_400L) {
            OpenDataDirectory.queryOverpass(number) ?: OpenDataDirectory.queryWikidata(number)
        }
        if (hit != null) {
            directory.cacheLookup(number, hit.name, hit.tag, hit.source)
            return CallerResolution(
                name = hit.name,
                photoUri = null,
                badge = CallerBadge(CallerBadgeKind.BUSINESS, hit.tag),
                fromContacts = false,
                source = hit.source,
            )
        }
        directory.cacheLookup(number, "", null, "NONE")
        return null
    }

    override suspend fun spamScore(number: String, verificationStatus: Int): Int {
        if (number.isBlank() || PhoneNumbers.isEmergency(number)) return 0

        // 1. Marquage manuel utilisateur (cache local d'identification).
        val cached = directory.get(number)
        if (cached?.source == "USER" && cached.isSpam) return SCORE_USER_SPAM

        // 2. Spam connu de Sable (base SMS partagée).
        val sable = CompanionBridge.lookupCaller(context, number)
        if (sable.found && sable.isSpam) return SCORE_SABLE_SPAM

        // 3. STIR/SHAKEN : vérification de l'opérateur échouée.
        if (Build.VERSION.SDK_INT >= 30 &&
            verificationStatus == Connection.VERIFICATION_STATUS_FAILED
        ) {
            return SCORE_STIR_FAILED
        }

        // 4. Tranches officielles de démarchage (hors ligne).
        val prefix = PrefixClassifier.classify(number)
        if (prefix?.kind == CallerBadgeKind.SPAM) return SCORE_TELEMARKETING

        return 0
    }

    private fun simRegionCode(): String {
        val simCountry = try {
            context.getSystemService(android.telephony.TelephonyManager::class.java)
                ?.simCountryIso
                .orEmpty()
        } catch (error: SecurityException) {
            android.util.Log.w("CallerId", "SIM region unavailable: ${error.javaClass.simpleName}")
            ""
        }
        return simCountry.takeIf { it.length == 2 }?.uppercase(Locale.ROOT)
            ?: Locale.getDefault().country.uppercase(Locale.ROOT)
    }

    private fun verificationBadge(status: Int): CallerBadge? {
        if (Build.VERSION.SDK_INT < 30) return null
        return when (status) {
            Connection.VERIFICATION_STATUS_PASSED -> CallerBadge(CallerBadgeKind.VERIFIED, "STIR_PASSED")
            Connection.VERIFICATION_STATUS_FAILED -> CallerBadge(CallerBadgeKind.SPAM, "STIR_FAILED")
            else -> null
        }
    }

    private fun cleanDisplayName(candidate: String?, rawNumber: String): String? {
        val text = candidate?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (PhoneNumbers.equivalent(text, rawNumber)) return null
        val nonFormatting = text.filterNot { it.isWhitespace() || it in setOf('+', '-', '(', ')', '.') }
        if (nonFormatting.isNotEmpty() && nonFormatting.all(Char::isDigit)) return null
        return text
    }

    companion object {
        private const val HIT_TTL_MS = 30L * 86_400_000L
        private const val MISS_TTL_MS = 7L * 86_400_000L

        // Pondération du score spam : signaux cumulables, le plus fort gagne.
        const val SCORE_USER_SPAM = 100
        const val SCORE_SABLE_SPAM = 100
        const val SCORE_TELEMARKETING = 90
        const val SCORE_STIR_FAILED = 80
    }
}
