package com.dualphone.app.core.common

import android.telephony.PhoneNumberUtils
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

fun ThemeMode.toNightPolicy(): NightPolicy = when (this) {
    ThemeMode.LIGHT -> NightPolicy.LIGHT
    ThemeMode.DARK -> NightPolicy.DARK
    ThemeMode.SYSTEM -> NightPolicy.FOLLOW_SYSTEM
}

fun resolveDarkTheme(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> systemDark
}

fun AppLanguage.languageTag(): String? = when (this) {
    AppLanguage.SYSTEM -> null
    AppLanguage.FR -> "fr"
    AppLanguage.EN -> "en"
    AppLanguage.AR -> "ar"
}

fun isRtlLanguage(language: AppLanguage, systemRtl: Boolean): Boolean = when (language) {
    AppLanguage.AR -> true
    AppLanguage.FR, AppLanguage.EN -> false
    AppLanguage.SYSTEM -> systemRtl
}

fun decodeTheme(raw: String?): ThemeMode =
    ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM

fun decodeLanguage(raw: String?): AppLanguage =
    AppLanguage.entries.firstOrNull { it.name == raw } ?: AppLanguage.SYSTEM

fun decodeNameOrder(raw: String?): NameOrder =
    NameOrder.entries.firstOrNull { it.name == raw } ?: NameOrder.GIVEN_FIRST

object PhoneNumbers {
    fun digits(raw: String?): String = raw.orEmpty().filter { it.isDigit() }

    fun toE164(raw: String?, defaultCountryIso: String): String? {
        if (raw.isNullOrBlank()) return null
        val input = raw.trim()
        val region = defaultCountryIso.trim().uppercase(Locale.ROOT)
        val formatted = PhoneNumberUtils.formatNumberToE164(input, region)
        if (formatted != null && E164.matches(formatted)) return formatted

        val international = splitInternational(input)
        if (international != null) {
            return "+${international.callingCode}${international.national}"
                .takeIf(E164::matches)
        }
        if (input.startsWith("+") || digits(input).startsWith("00")) return null

        val callingCode = CALLING_CODES.firstOrNull { it.second == region }?.first ?: return null
        val national = digits(input).removePrefix("0")
        if (national.length !in 6..14) return null
        return "+$callingCode$national".takeIf(E164::matches)
    }

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        val plus = trimmed.startsWith("+")
        var d = digits(trimmed)
        if (d.startsWith("00")) d = d.drop(2)
        return if (plus || trimmed.startsWith("00")) "+$d" else d
    }

    fun key(raw: String?): String {
        return digits(normalize(raw))
    }

    fun comparisonKey(raw: String?): String {
        val international = splitInternational(raw)
        return if (international?.callingCode == "33") {
            if (international.national.startsWith("0") && international.national.length == 10) {
                international.national
            } else {
                "0${international.national}"
            }
        } else {
            key(raw)
        }
    }

    fun legacyKey(raw: String?): String {
        val d = key(raw)
        return if (d.length < 6) d else d.takeLast(10)
    }

    fun matches(queryDigits: String, number: String): Boolean {
        val q = digits(queryDigits)
        if (q.isEmpty()) return false
        val n = digits(number)
        return n.contains(q)
    }

    fun equivalent(a: String?, b: String?): Boolean {
        val ka = comparisonKey(a)
        val kb = comparisonKey(b)
        return ka.isNotEmpty() && ka == kb
    }

    /** National emergency numbers we must never block. Not a complete worldwide list. */
    fun isEmergency(raw: String?): Boolean {
        val d = digits(raw)
        if (d.isEmpty()) return false
        if (d in EMERGENCY) return true
        if (d.length <= 5 && (d.endsWith("112") || d.endsWith("911"))) return true
        return false
    }

    /**
     * MMI/USSD codes (*#06#, *123#, ##002#, *#*#4636#*#*) are interpreted by the
     * telephony framework itself: no voice call is placed, so they must run
     * directly and never go through the SIM picker.
     */
    fun isMmiCode(raw: String?): Boolean {
        val s = sanitizeDialInput(raw.orEmpty())
        return s.length >= 2 && (s.startsWith("*") || s.startsWith("#")) && s.contains("#")
    }

    /**
     * Codes appareil exécutés localement par le téléphone, sans réseau ni SIM :
     * *#06# affiche l'IMEI. À traiter directement dans l'app, jamais via le
     * sélecteur de compte d'appel.
     */
    fun isImeiCode(raw: String?): Boolean = sanitizeDialInput(raw.orEmpty()) == "*#06#"

    fun sanitizeDialInput(raw: String): String =
        raw.filter { it.isDigit() || it == '+' || it == '*' || it == '#' || it == ',' || it == ';' }
            .let { value ->
                val plus = value.trim().startsWith("+")
                val body = value.filter { it.isDigit() || it == '*' || it == '#' || it == ',' || it == ';' }
                if (plus) "+$body" else body
            }

    fun splitInternational(raw: String?): InternationalNumber? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val international = trimmed.startsWith("+") || digits(trimmed).startsWith("00")
        if (!international) return null
        var d = digits(trimmed)
        if (d.startsWith("00")) d = d.drop(2)
        if (d.length < 4) return null
        val match = CALLING_CODES.firstOrNull { d.startsWith(it.first) } ?: return null
        val national = d.drop(match.first.length)
        if (national.isEmpty()) return null
        return InternationalNumber(match.first, match.second, national)
    }

    private val EMERGENCY = setOf(
        "112", "911", "999", "000", "110", "15", "17", "18", "119", "190", "100", "101", "102", "108", "113",
    )
    private val E164 = Regex("^\\+[1-9]\\d{6,14}$")

    /** Longest-prefix matching is guaranteed by sorting. */
    private val CALLING_CODES: List<Pair<String, String>> = listOf(
        "212" to "MA", "213" to "DZ", "216" to "TN", "218" to "LY", "220" to "GM", "221" to "SN",
        "222" to "MR", "223" to "ML", "224" to "GN", "225" to "CI", "226" to "BF", "227" to "NE",
        "228" to "TG", "229" to "BJ", "230" to "MU", "231" to "LR", "232" to "SL", "233" to "GH",
        "234" to "NG", "235" to "TD", "236" to "CF", "237" to "CM", "238" to "CV", "239" to "ST",
        "240" to "GQ", "241" to "GA", "242" to "CG", "243" to "CD", "244" to "AO", "245" to "GW",
        "248" to "SC", "249" to "SD", "250" to "RW", "251" to "ET", "252" to "SO", "253" to "DJ",
        "254" to "KE", "255" to "TZ", "256" to "UG", "257" to "BI", "258" to "MZ", "260" to "ZM",
        "261" to "MG", "262" to "RE", "263" to "ZW", "264" to "NA", "265" to "MW", "266" to "LS",
        "267" to "BW", "268" to "SZ", "269" to "KM", "291" to "ER",
        "351" to "PT", "352" to "LU", "353" to "IE", "354" to "IS", "355" to "AL", "356" to "MT",
        "357" to "CY", "358" to "FI", "359" to "BG", "370" to "LT", "371" to "LV", "372" to "EE",
        "373" to "MD", "374" to "AM", "375" to "BY", "376" to "AD", "377" to "MC", "378" to "SM",
        "380" to "UA", "381" to "RS", "382" to "ME", "385" to "HR", "386" to "SI", "387" to "BA",
        "389" to "MK", "420" to "CZ", "421" to "SK", "423" to "LI",
        "501" to "BZ", "502" to "GT", "503" to "SV", "504" to "HN", "505" to "NI", "506" to "CR",
        "507" to "PA", "509" to "HT",
        "591" to "BO", "592" to "GY", "593" to "EC", "595" to "PY", "597" to "SR", "598" to "UY",
        "852" to "HK", "853" to "MO", "855" to "KH", "856" to "LA", "880" to "BD", "886" to "TW",
        "960" to "MV", "961" to "LB", "962" to "JO", "963" to "SY", "964" to "IQ", "965" to "KW",
        "966" to "SA", "967" to "YE", "968" to "OM", "970" to "PS", "971" to "AE", "972" to "IL",
        "973" to "BH", "974" to "QA", "975" to "BT", "976" to "MN", "977" to "NP", "992" to "TJ",
        "993" to "TM", "994" to "AZ", "995" to "GE", "996" to "KG", "998" to "UZ",
        "20" to "EG", "27" to "ZA", "30" to "GR", "31" to "NL", "32" to "BE", "33" to "FR",
        "34" to "ES", "36" to "HU", "39" to "IT", "40" to "RO", "41" to "CH", "43" to "AT",
        "44" to "GB", "45" to "DK", "46" to "SE", "47" to "NO", "48" to "PL", "49" to "DE",
        "51" to "PE", "52" to "MX", "53" to "CU", "54" to "AR", "55" to "BR", "56" to "CL",
        "57" to "CO", "58" to "VE", "60" to "MY", "61" to "AU", "62" to "ID", "63" to "PH",
        "64" to "NZ", "65" to "SG", "66" to "TH", "81" to "JP", "82" to "KR", "84" to "VN",
        "86" to "CN", "90" to "TR", "91" to "IN", "92" to "PK", "93" to "AF", "94" to "LK",
        "95" to "MM", "98" to "IR",
        "1" to "US", "7" to "RU",
    ).sortedByDescending { it.first.length }
}

object T9 {
    private val map = mapOf(
        '2' to "abc", '3' to "def", '4' to "ghi", '5' to "jkl",
        '6' to "mno", '7' to "pqrs", '8' to "tuv", '9' to "wxyz",
    )

    fun nameMatches(name: String, digits: String): Boolean {
        val q = digits.filter { it.isDigit() }
        if (q.isEmpty() || q.any { it !in map }) return false
        val folded = fold(name).filter { it.isLetter() }
        if (folded.length < q.length) return false
        for (start in 0..folded.length - q.length) {
            var ok = true
            for (i in q.indices) {
                val letters = map[q[i]] ?: return false
                if (folded[start + i] !in letters) {
                    ok = false
                    break
                }
            }
            if (ok) return true
        }
        return false
    }
}

fun fold(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
        .lowercase(Locale.ROOT)

fun formatDisplayName(
    given: String,
    middle: String,
    family: String,
    fallback: String,
    order: NameOrder,
): String {
    val g = given.trim()
    val m = middle.trim()
    val f = family.trim()
    val built = when (order) {
        NameOrder.GIVEN_FIRST -> listOf(g, m, f).filter { it.isNotEmpty() }.joinToString(" ")
        NameOrder.FAMILY_FIRST -> when {
            f.isEmpty() -> listOf(g, m).filter { it.isNotEmpty() }.joinToString(" ")
            g.isEmpty() && m.isEmpty() -> f
            else -> f + ", " + listOf(g, m).filter { it.isNotEmpty() }.joinToString(" ")
        }
    }
    return built.ifBlank { fallback.trim() }
}

fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() && it != "," }
    if (parts.isEmpty()) return "#"
    fun firstChar(part: String) = part.firstOrNull { it.isLetterOrDigit() }
    val a = firstChar(parts[0]) ?: return "#"
    val b = parts.getOrNull(1)?.let { firstChar(it) }
    return buildString {
        append(a.uppercaseChar())
        if (b != null) append(b.uppercaseChar())
    }
}

fun sortContacts(
    contacts: List<ContactSummary>,
    byFamily: Boolean,
    order: NameOrder,
    localeTag: String,
): List<ContactSummary> {
    val collator = Collator.getInstance(localeFor(localeTag)).apply { strength = Collator.PRIMARY }
    return contacts.sortedWith { a, b ->
        val aKey = sortKey(a, byFamily, order)
        val bKey = sortKey(b, byFamily, order)
        when {
            aKey == "#" && bKey != "#" -> 1
            aKey != "#" && bKey == "#" -> -1
            else -> collator.compare(aKey, bKey)
        }
    }
}

fun sortKey(contact: ContactSummary, byFamily: Boolean, order: NameOrder): String {
    val base = if (byFamily) {
        contact.familyName.ifBlank { contact.displayName }
    } else {
        formatDisplayName(contact.givenName, "", contact.familyName, contact.displayName, order)
            .ifBlank { contact.displayName }
    }
    return base.ifBlank { "#" }
}

fun letterOf(contact: ContactSummary, byFamily: Boolean, order: NameOrder): String {
    val key = sortKey(contact, byFamily, order).trim()
    val ch = key.firstOrNull { it.isLetterOrDigit() } ?: return "#"
    return ch.uppercaseChar().toString()
}

fun indexLetters(
    sorted: List<ContactSummary>,
    byFamily: Boolean,
    order: NameOrder,
): List<Pair<String, Int>> {
    val out = mutableListOf<Pair<String, Int>>()
    var last = ""
    sorted.forEachIndexed { index, contact ->
        val letter = letterOf(contact, byFamily, order)
        if (letter != last) {
            out += letter to index
            last = letter
        }
    }
    return out
}

fun applyContactView(
    contacts: List<ContactSummary>,
    query: String,
    filter: ContactFilter,
    byFamily: Boolean,
    order: NameOrder,
    localeTag: String,
    nowMillis: Long,
    phones: List<PhoneIndexEntry> = emptyList(),
): List<ContactSummary> {
    val recentCutoff = nowMillis - 7L * 24 * 60 * 60 * 1000
    val filtered = contacts.filter { contact ->
        val filterOk = when (filter) {
            ContactFilter.ALL -> true
            ContactFilter.FAVORITES -> contact.starred
            ContactFilter.NO_PHONE -> !contact.hasPhone
            ContactFilter.NO_NAME -> contact.displayName.isBlank() && contact.givenName.isBlank() && contact.familyName.isBlank()
            ContactFilter.RECENT -> contact.updatedAt >= recentCutoff
        }
        filterOk && contactMatchesQuery(contact, query, phones)
    }
    return sortContacts(filtered, byFamily, order, localeTag)
}

fun contactMatchesQuery(contact: ContactSummary, query: String, phones: List<PhoneIndexEntry>): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    val folded = fold(q)
    val digits = PhoneNumbers.digits(q)
    val hay = listOf(contact.displayName, contact.givenName, contact.familyName, contact.organization, contact.primaryPhone.orEmpty())
    if (hay.any { fold(it).contains(folded) }) return true
    if (digits.isNotEmpty()) {
        if (contact.primaryPhone?.let { PhoneNumbers.matches(digits, it) } == true) return true
        if (phones.any { it.contactId == contact.id && PhoneNumbers.matches(digits, it.number) }) return true
        if (T9.nameMatches(contact.displayName, digits)) return true
    }
    return false
}

fun suggestNumbers(digits: String, index: List<PhoneIndexEntry>, limit: Int = 8): List<PhoneIndexEntry> {
    val q = PhoneNumbers.digits(digits)
    if (q.isEmpty()) return emptyList()
    return index.asSequence()
        .filter { PhoneNumbers.matches(q, it.number) || T9.nameMatches(it.name, q) }
        .distinctBy { it.contactId to PhoneNumbers.comparisonKey(it.number) }
        .take(limit)
        .toList()
}

fun orderFavorites(contacts: List<ContactSummary>, order: Map<Long, Int>): List<ContactSummary> {
    return contacts.filter { it.starred }.sortedWith(
        compareBy<ContactSummary> { order[it.id] ?: Int.MAX_VALUE }
            .thenBy { fold(it.displayName) },
    )
}

fun moveFavorite(order: Map<Long, Int>, idsInVisualOrder: List<Long>, id: Long, up: Boolean): Map<Long, Int> {
    val list = idsInVisualOrder.toMutableList()
    val index = list.indexOf(id)
    if (index < 0) return order
    val target = if (up) index - 1 else index + 1
    if (target !in list.indices) return order
    val tmp = list[index]
    list[index] = list[target]
    list[target] = tmp
    return list.mapIndexed { i, contactId -> contactId to i }.toMap()
}

enum class TimeBucket { JUST_NOW, MINUTES, HOURS, DAYS, DATE }

data class RelativeTime(val bucket: TimeBucket, val amount: Long)

fun relativeTime(now: Long, then: Long): RelativeTime {
    val delta = (now - then).coerceAtLeast(0L)
    val minutes = delta / 60_000
    val hours = delta / 3_600_000
    val days = delta / 86_400_000
    return when {
        minutes < 1 -> RelativeTime(TimeBucket.JUST_NOW, 0)
        minutes < 60 -> RelativeTime(TimeBucket.MINUTES, minutes)
        hours < 24 -> RelativeTime(TimeBucket.HOURS, hours)
        days < 7 -> RelativeTime(TimeBucket.DAYS, days)
        else -> RelativeTime(TimeBucket.DATE, then)
    }
}

fun formatDurationParts(seconds: Long): Triple<Long, Long, Long> {
    val s = seconds.coerceAtLeast(0)
    return Triple(s / 3600, (s % 3600) / 60, s % 60)
}

fun isCallWaiting(incoming: LiveCallState, otherCalls: Iterable<LiveCallState>): Boolean =
    incoming == LiveCallState.RINGING &&
        otherCalls.any { it == LiveCallState.ACTIVE || it == LiveCallState.HOLDING }

fun groupCalls(entries: List<CallEntry>): List<CallGroup> {
    val groups = linkedMapOf<String, MutableList<CallEntry>>()
    entries.sortedWith(compareByDescending<CallEntry> { it.dateMillis }.thenByDescending { it.id }).forEach { entry ->
        val key = when {
            entry.presentationRestricted || entry.number.isBlank() || entry.normalized.isBlank() -> "private:${entry.id}"
            else -> "n:" + PhoneNumbers.comparisonKey(entry.number).ifBlank { entry.number }
        }
        groups.getOrPut(key) { mutableListOf() }.add(entry)
    }
    return groups.map { (key, list) ->
        val latest = list.maxWith(compareBy<CallEntry> { it.dateMillis }.thenBy { it.id })
        CallGroup(
            key = key,
            displayNumber = latest.number,
            name = list.firstNotNullOfOrNull { it.name?.takeIf(String::isNotBlank) },
            photoUri = list.firstNotNullOfOrNull { it.photoUri },
            restricted = latest.presentationRestricted || latest.number.isBlank(),
            entries = list.sortedWith(compareByDescending<CallEntry> { it.dateMillis }.thenByDescending { it.id }),
        )
    }.sortedWith(compareByDescending<CallGroup> { it.latest.dateMillis }.thenByDescending { it.latest.id })
}

fun toggleCallGroupSelection(selectedIds: Set<Long>, group: CallGroup): Set<Long> {
    val groupIds = group.entries.mapTo(linkedSetOf()) { it.id }
    if (groupIds.isEmpty()) return selectedIds
    return if (groupIds.all { it in selectedIds }) selectedIds - groupIds else selectedIds + groupIds
}

fun callIdsInGroups(groups: List<CallGroup>): Set<Long> =
    groups.flatMapTo(linkedSetOf()) { group -> group.entries.map { it.id } }

fun applyCallFilter(groups: List<CallGroup>, filter: CallFilter, query: String): List<CallGroup> {
    return groups.mapNotNull { group ->
        val kept = group.entries.filter { entry ->
            val kindOk = when (filter) {
                CallFilter.ALL -> true
                CallFilter.INCOMING -> entry.kind == CallKind.INCOMING
                CallFilter.OUTGOING -> entry.kind == CallKind.OUTGOING
                CallFilter.MISSED -> entry.kind == CallKind.MISSED
                CallFilter.REJECTED -> entry.kind == CallKind.REJECTED || entry.kind == CallKind.BLOCKED
            }
            kindOk && callMatches(entry, group, query)
        }
        if (kept.isEmpty()) null else group.copy(entries = kept)
    }.sortedWith(compareByDescending<CallGroup> { it.latest.dateMillis }.thenByDescending { it.latest.id })
}

private fun callMatches(entry: CallEntry, group: CallGroup, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    val folded = fold(q)
    if (group.name?.let { fold(it).contains(folded) } == true) return true
    if (entry.name?.let { fold(it).contains(folded) } == true) return true
    val digits = PhoneNumbers.digits(q)
    if (digits.isEmpty()) return false
    return PhoneNumbers.matches(digits, entry.number)
}

fun globalSearch(
    query: String,
    contacts: List<ContactSummary>,
    calls: List<CallEntry>,
    favorites: List<ContactSummary>,
    phones: List<PhoneIndexEntry>,
): Triple<List<ContactSummary>, List<CallEntry>, List<ContactSummary>> {
    val c = contacts.filter { contactMatchesQuery(it, query, phones) }
    val callsMatched = calls.filter { entry ->
        val fake = CallGroup(entry.id.toString(), entry.number, entry.name, entry.photoUri, entry.presentationRestricted, listOf(entry))
        callMatches(entry, fake, query)
    }
    val fav = favorites.filter { contactMatchesQuery(it, query, phones) }
    return Triple(c, callsMatched, fav)
}

data class DuplicateHit(val idA: Long, val idB: Long, val reason: String, val title: String)

fun findDuplicatePairs(
    contacts: List<ContactSummary>,
    phonesByContact: Map<Long, List<String>>,
    emailsByContact: Map<Long, List<String>> = emptyMap(),
): List<DuplicateHit> {
    val hits = mutableListOf<DuplicateHit>()
    val byPhone = mutableMapOf<String, Long>()
    contacts.forEach { contact ->
        phonesByContact[contact.id].orEmpty().forEach { number ->
            val key = PhoneNumbers.comparisonKey(number)
            if (key.length < 6) return@forEach
            val other = byPhone[key]
            if (other != null && other != contact.id) {
                hits += DuplicateHit(other, contact.id, "phone", contact.displayName.ifBlank { number })
            } else {
                byPhone[key] = contact.id
            }
        }
    }
    val byName = mutableMapOf<String, Long>()
    contacts.forEach { contact ->
        val name = fold(contact.displayName).trim()
        if (name.length < 3) return@forEach
        val other = byName[name]
        if (other != null && other != contact.id) {
            val emailsA = emailsByContact[other].orEmpty().map { it.lowercase() }.toSet()
            val emailsB = emailsByContact[contact.id].orEmpty().map { it.lowercase() }.toSet()
            val shareEmail = emailsA.intersect(emailsB).isNotEmpty()
            hits += DuplicateHit(other, contact.id, if (shareEmail) "email" else "name", contact.displayName)
        } else {
            byName[name] = contact.id
        }
    }
    return hits.distinctBy { setOf(it.idA, it.idB) to it.reason }
}

sealed interface SimChoicePlan {
    data class Use(val subscriptionId: Int) : SimChoicePlan
    data object Ask : SimChoicePlan
    data object DeviceDefault : SimChoicePlan
    data object PreferredUnavailable : SimChoicePlan
}

fun planSim(
    active: List<SimLine>,
    globalPreferred: Int?,
    contactPreferred: Int?,
): SimChoicePlan {
    val enabled = active.filter { it.active }
    val preferred = contactPreferred ?: globalPreferred
    if (enabled.isEmpty()) return SimChoicePlan.DeviceDefault
    if (preferred != null) {
        val match = enabled.firstOrNull { it.subscriptionId == preferred }
        return match?.let { SimChoicePlan.Use(it.subscriptionId) } ?: SimChoicePlan.PreferredUnavailable
    }
    return if (enabled.size == 1) SimChoicePlan.Use(enabled.first().subscriptionId) else SimChoicePlan.Ask
}

fun accountKindOf(type: String?): AccountKind {
    val t = type?.lowercase().orEmpty()
    return when {
        t.isEmpty() || t.contains("local") || t.contains("device") || t.contains("phone") && !t.contains("sim") ->
            AccountKind.PHONE
        t.contains("google") -> AccountKind.GOOGLE
        t.contains("sim") -> AccountKind.SIM
        else -> AccountKind.OTHER
    }
}

/** Ordre de préférence des comptes liés pour l'affichage et l'édition d'un contact agrégé. */
fun accountPriority(type: String?): Int = when (accountKindOf(type)) {
    AccountKind.GOOGLE -> 0
    AccountKind.PHONE -> 1
    AccountKind.SIM -> 2
    AccountKind.OTHER -> 3
}

/** Fusionne les numéros équivalents provenant de plusieurs comptes liés tout en gardant le statut principal. */
fun deduplicatePhones(phones: List<LabeledValue>): List<LabeledValue> =
    deduplicateLabeled(phones) { PhoneNumbers.comparisonKey(it.value).ifBlank { it.value.trim() } }

/** Déduplique les adresses e-mail à l'identique (insensible à la casse). */
fun deduplicateEmails(emails: List<LabeledValue>): List<LabeledValue> =
    deduplicateLabeled(emails) { it.value.trim().lowercase(Locale.ROOT) }

/** Déduplique les relations d'un contact agrégé sur (type, valeur). */
fun deduplicateRelations(relations: List<LabeledValue>): List<LabeledValue> =
    deduplicateLabeled(relations) { "${it.type}:${it.value.trim().lowercase(Locale.ROOT)}" }

/** Déduplique les URL de sites web d'un contact agrégé. */
fun deduplicateWebsites(websites: List<String>): List<String> =
    websites.map(String::trim).filter(String::isNotEmpty).distinctBy { it.lowercase(Locale.ROOT) }

/** Déduplique les adresses postales identiques entre comptes liés. */
fun deduplicateAddresses(addresses: List<PostalValue>): List<PostalValue> =
    addresses
        .filter { it.formatted.isNotBlank() || it.street.isNotBlank() || it.city.isNotBlank() }
        .distinctBy { addr ->
            listOf(addr.formatted, addr.street, addr.city, addr.postcode, addr.region, addr.country)
                .joinToString("|") { it.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ") }
        }

private val PREFERRED_PHONE_TYPES = setOf(2, 1, 3, 12)

private fun deduplicateLabeled(
    items: List<LabeledValue>,
    keyOf: (LabeledValue) -> String,
): List<LabeledValue> {
    val nonBlank = items.filter { it.value.isNotBlank() }
    if (nonBlank.isEmpty()) return emptyList()
    val grouped = linkedMapOf<String, MutableList<LabeledValue>>()
    for (item in nonBlank) {
        grouped.getOrPut(keyOf(item)) { mutableListOf() }.add(item)
    }
    return grouped.values.map { group ->
        val best = group.maxWith(
            compareBy<LabeledValue> { it.primary }
                .thenBy { it.type in PREFERRED_PHONE_TYPES }
                .thenBy { it.customLabel.isNotBlank() }
                .thenBy { it.value.trim().startsWith("+") || it.value.contains(' ') }
                .thenBy { it.value.trim().length },
        )
        val isPrimary = group.any { it.primary }
        if (best.primary == isPrimary) best else best.copy(primary = isPrimary)
    }
}

fun syncReason(hasGoogle: Boolean, master: Boolean, contactsSync: Boolean): SyncReason = when {
    !hasGoogle -> SyncReason.NO_ACCOUNT
    !master || !contactsSync -> SyncReason.SYNC_OFF
    else -> SyncReason.OK
}

fun capabilityForPermission(granted: Boolean): CapabilityStatus =
    if (granted) CapabilityStatus.AVAILABLE else CapabilityStatus.PERMISSION_MISSING

fun dialerCapability(isDefault: Boolean): CapabilityStatus =
    if (isDefault) CapabilityStatus.AVAILABLE else CapabilityStatus.SYSTEM_RESTRICTED

fun recordingCapability(): CapabilityStatus = CapabilityStatus.UNAVAILABLE

fun visualVoicemailCapability(): CapabilityStatus = CapabilityStatus.UNAVAILABLE

fun decodeBlockMode(raw: String?): BlockMode? =
    BlockMode.entries.firstOrNull { it.name == raw }

/**
 * Vrai si l'instant [nowMin] (minutes depuis minuit) tombe dans la plage [startMin, endMin).
 * Gère le passage de minuit (start > end). Une plage vide (start == end) ne couvre rien.
 */
fun withinSilentWindow(nowMin: Int, startMin: Int, endMin: Int): Boolean {
    if (startMin == endMin) return false
    return if (startMin < endMin) nowMin in startMin until endMin else nowMin >= startMin || nowMin < endMin
}

fun blockDecision(
    number: String?,
    inContacts: Boolean,
    blocked: Set<String>,
    screeningActive: Boolean,
    allowed: Set<String> = emptySet(),
    mode: BlockMode = BlockMode.BLACKLIST,
    silentStartMin: Int? = null,
    silentEndMin: Int? = null,
    nowMin: Int = 0,
    suspicious: Boolean = false,
): BlockAction {
    if (PhoneNumbers.isEmergency(number)) return BlockAction.SKIP_EMERGENCY
    if (!screeningActive) return BlockAction.NOT_ENFORCED
    if (silentStartMin != null && silentEndMin != null &&
        !withinSilentWindow(nowMin, silentStartMin, silentEndMin)
    ) {
        return BlockAction.ALLOW
    }
    val key = PhoneNumbers.comparisonKey(number)
    if (key.isNotEmpty() && blocked.any { PhoneNumbers.comparisonKey(it) == key || it == key }) return BlockAction.BLOCK
    if (key.isNotEmpty() && allowed.any { PhoneNumbers.comparisonKey(it) == key || it == key }) return BlockAction.ALLOW
    // Politique « appels suspects » : un score spam fort rejette l'appel,
    // après les exceptions d'urgence, de liste noire et de liste blanche.
    if (suspicious) return BlockAction.BLOCK
    return when (mode) {
        BlockMode.WHITELIST -> BlockAction.BLOCK
        BlockMode.CONTACTS_ONLY, BlockMode.BLOCK_UNKNOWN ->
            if (!number.isNullOrBlank() && !inContacts && key.isNotEmpty()) BlockAction.BLOCK else BlockAction.ALLOW
        BlockMode.BLACKLIST -> BlockAction.ALLOW
    }
}

fun draftIsSavable(draft: ContactDraft): Boolean =
    draft.givenName.isNotBlank() || draft.familyName.isNotBlank() || draft.nickname.isNotBlank() ||
        draft.company.isNotBlank() || draft.phones.any { it.number.isNotBlank() } ||
        draft.emails.any { it.value.isNotBlank() }

fun isBirthdayValid(value: String): Boolean {
    if (value.isBlank()) return true
    val m = Regex("""^(\d{4})-(\d{2})-(\d{2})$""").matchEntire(value.trim()) ?: return false
    val month = m.groupValues[2].toInt()
    val day = m.groupValues[3].toInt()
    return month in 1..12 && day in 1..31
}

sealed interface DialAction {
    data class Key(val value: String) : DialAction
    data object Backspace : DialAction
    data object Clear : DialAction
    data class Paste(val raw: String) : DialAction
    data class LongZero(val current: String) : DialAction
}

fun reduceDialpad(current: String, action: DialAction): String = when (action) {
    is DialAction.Key -> {
        val next = current + action.value
        if (next.count { it == '+' } > 1) current else next.take(40)
    }
    DialAction.Backspace -> current.dropLast(1)
    DialAction.Clear -> ""
    is DialAction.Paste -> PhoneNumbers.sanitizeDialInput(action.raw).take(40)
    is DialAction.LongZero -> when {
        current.isEmpty() -> "+"
        current == "+" -> "+"
        else -> (current + "0").take(40)
    }
}

fun localeFor(tag: String): Locale = when {
    tag.isBlank() || tag == "system" -> Locale.getDefault()
    else -> Locale.forLanguageTag(tag)
}

fun ltrSafe(number: String): String = if (number.isEmpty()) number else "\u200E$number"

/** Détermine si un fond photo est assez lumineux pour afficher les textes en encre foncée. */
fun shouldUseLightPhotoOverlay(topLuminance: Float, overallLuminance: Float): Boolean {
    val weighted = (topLuminance.coerceIn(0f, 1f) * 0.65f) + (overallLuminance.coerceIn(0f, 1f) * 0.35f)
    return weighted >= 0.58f
}

enum class CallVibrationEvent { NONE, ANSWERED, ENDED }

data class CallFeedbackState(
    val wasOutgoingSetup: Boolean = false,
    val hasBeenActive: Boolean = false,
    val hasTerminated: Boolean = false,
)

/** Calcule l'événement de vibration lors d'une transition d'état d'appel. */
fun evaluateCallFeedback(
    prev: CallFeedbackState,
    newState: LiveCallState,
): Pair<CallFeedbackState, CallVibrationEvent> = when (newState) {
    LiveCallState.DIALING,
    LiveCallState.CONNECTING,
    LiveCallState.SELECT_ACCOUNT -> {
        val next = if (prev.hasBeenActive || prev.wasOutgoingSetup) prev else prev.copy(wasOutgoingSetup = true)
        next to CallVibrationEvent.NONE
    }
    LiveCallState.ACTIVE -> {
        val event = if (prev.wasOutgoingSetup && !prev.hasBeenActive && !prev.hasTerminated) {
            CallVibrationEvent.ANSWERED
        } else {
            CallVibrationEvent.NONE
        }
        prev.copy(hasBeenActive = true) to event
    }
    LiveCallState.DISCONNECTED -> {
        val event = if (!prev.hasTerminated && (prev.hasBeenActive || prev.wasOutgoingSetup)) {
            CallVibrationEvent.ENDED
        } else {
            CallVibrationEvent.NONE
        }
        prev.copy(hasTerminated = true) to event
    }
    else -> prev to CallVibrationEvent.NONE
}

private val LINKED_MIME_MAP: Map<String, Pair<LinkedAppKind, LinkedActionKind>> = mapOf(
    "vnd.android.cursor.item/vnd.com.whatsapp.profile" to (LinkedAppKind.WHATSAPP to LinkedActionKind.MESSAGE),
    "vnd.android.cursor.item/vnd.com.whatsapp.voip.call" to (LinkedAppKind.WHATSAPP to LinkedActionKind.VOICE_CALL),
    "vnd.android.cursor.item/vnd.com.whatsapp.video.call" to (LinkedAppKind.WHATSAPP to LinkedActionKind.VIDEO_CALL),
    "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile" to (LinkedAppKind.WHATSAPP_BUSINESS to LinkedActionKind.MESSAGE),
    "vnd.android.cursor.item/vnd.com.whatsapp.w4b.voip.call" to (LinkedAppKind.WHATSAPP_BUSINESS to LinkedActionKind.VOICE_CALL),
    "vnd.android.cursor.item/vnd.com.whatsapp.w4b.video.call" to (LinkedAppKind.WHATSAPP_BUSINESS to LinkedActionKind.VIDEO_CALL),
    "vnd.android.cursor.item/vnd.com.viber.voip.viber_number_message" to (LinkedAppKind.VIBER to LinkedActionKind.MESSAGE),
    "vnd.android.cursor.item/vnd.com.viber.voip.viber_number_call" to (LinkedAppKind.VIBER to LinkedActionKind.VOICE_CALL),
    "vnd.android.cursor.item/vnd.com.viber.voip.viber_number_video_call" to (LinkedAppKind.VIBER to LinkedActionKind.VIDEO_CALL),
    "vnd.android.cursor.item/vnd.org.telegram.messenger.android.profile" to (LinkedAppKind.TELEGRAM to LinkedActionKind.MESSAGE),
    "vnd.android.cursor.item/vnd.org.telegram.messenger.android.call" to (LinkedAppKind.TELEGRAM to LinkedActionKind.VOICE_CALL),
    "vnd.android.cursor.item/vnd.org.telegram.messenger.android.call.video" to (LinkedAppKind.TELEGRAM to LinkedActionKind.VIDEO_CALL),
    "vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.contact" to (LinkedAppKind.SIGNAL to LinkedActionKind.MESSAGE),
    "vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.call" to (LinkedAppKind.SIGNAL to LinkedActionKind.VOICE_CALL),
)

/** Identifie le réseau tiers et l'action associés à un MIME type `ContactsContract.Data`. */
fun classifyLinkedMimeType(mimeType: String?): Pair<LinkedAppKind, LinkedActionKind>? =
    mimeType?.trim()?.lowercase(Locale.ROOT)?.let(LINKED_MIME_MAP::get)

/** Déduplique et ordonne les actions tierces liées d'un contact. */
fun deduplicateLinkedActions(actions: List<LinkedAppAction>): List<LinkedAppAction> =
    actions
        .filter { it.dataId > 0L }
        .distinctBy { it.app to it.action }
        .sortedWith(compareBy<LinkedAppAction> { it.app.ordinal }.thenBy { it.action.ordinal })

/** Retourne les chiffres E.164 (sans « + ») pour le repli `https://wa.me/<digits>`. */
fun whatsappDigitsForFallback(rawNumber: String, defaultCountryIso: String): String {
    val normalized = PhoneNumbers.toE164(rawNumber, defaultCountryIso) ?: rawNumber
    return PhoneNumbers.digits(normalized)
}

fun whatsappChatDigits(rawNumber: String?, defaultCountryIso: String): String? {
    if (rawNumber.isNullOrBlank()) return null
    val jidNumber = rawNumber.substringBefore('@').takeIf { '@' in rawNumber }
    val normalized = jidNumber ?: PhoneNumbers.toE164(rawNumber, defaultCountryIso) ?: return null
    return PhoneNumbers.digits(normalized).takeIf { it.length in 7..15 }
}

/** Retourne la clé normalisée du numéro le plus récemment appelé parmi [phones], ou `null` si aucun. */
fun findLastUsedPhoneKey(
    phones: List<LabeledValue>,
    calls: List<CallEntry>,
): String? {
    if (phones.isEmpty() || calls.isEmpty()) return null
    val contactKeys = phones
        .mapNotNull { PhoneNumbers.comparisonKey(it.value).takeIf(String::isNotEmpty) }
        .toSet()
    if (contactKeys.isEmpty()) return null
    return calls
        .asSequence()
        .sortedWith(compareByDescending<CallEntry> { it.dateMillis }.thenByDescending { it.id })
        .map { PhoneNumbers.comparisonKey(it.number) }
        .firstOrNull { it.isNotEmpty() && it in contactKeys }
}

/** Place le numéro correspondant à [lastUsedKey] en première position tout en préservant l'ordre des autres. */
fun orderPhonesWithLastUsed(
    phones: List<LabeledValue>,
    lastUsedKey: String?,
): List<LabeledValue> {
    if (lastUsedKey.isNullOrBlank() || phones.size <= 1) return phones
    val index = phones.indexOfFirst { PhoneNumbers.comparisonKey(it.value) == lastUsedKey }
    if (index <= 0) return phones
    return buildList(phones.size) {
        add(phones[index])
        phones.forEachIndexed { i, item -> if (i != index) add(item) }
    }
}

/** Sélectionne le dernier numéro appelé pour un contact dans la liste, ou garde [fallback] si aucun appel. */
fun selectLastUsedContactNumber(
    contactNumbers: List<String>,
    latestCallByKey: Map<String, Long>,
    fallback: String?,
): String? {
    if (contactNumbers.isEmpty() || latestCallByKey.isEmpty()) return fallback
    return contactNumbers
        .mapNotNull { number ->
            val key = PhoneNumbers.comparisonKey(number)
            val ts = if (key.isNotEmpty()) latestCallByKey[key] else null
            if (ts != null) number to ts else null
        }
        .maxByOrNull { it.second }
        ?.first
        ?: fallback
}

/** Ajoute [rawNumber] à [draft] s'il n'est pas déjà présent dans ses numéros. */
fun appendPhoneToDraft(draft: ContactDraft, rawNumber: String): ContactDraft {
    val trimmed = rawNumber.trim()
    if (trimmed.isEmpty()) return draft
    if (draft.phones.any { PhoneNumbers.equivalent(it.number, trimmed) }) return draft
    val existingNonBlank = draft.phones.filter { it.number.isNotBlank() }
    val updated = if (existingNonBlank.isEmpty()) {
        listOf(PhoneField(number = trimmed, primary = true))
    } else {
        existingNonBlank + PhoneField(number = trimmed, primary = false)
    }
    return draft.copy(phones = updated)
}
