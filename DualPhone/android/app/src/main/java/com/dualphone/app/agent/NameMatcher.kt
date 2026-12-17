package com.dualphone.app.agent

import java.text.Normalizer

/**
 * Appariement tolérant des noms pour l'assistant : l'utilisateur prononce
 * des noms arabes en français (« amar ghazal »), le répertoire peut les
 * écrire en arabe (عمار غزال) ou avec accents. Trois niveaux :
 * 1. normalisation (casse, accents, ponctuation) ;
 * 2. translittération arabe → latin (prononciation française) ;
 * 3. squelette consonantique (ou/u, y/i, doublons et voyelles retirés).
 * Les contacts enfin résolus sont retenus en mémoire (RAG) par les outils.
 */
object NameMatcher {

    /** Arabe → latin, prononciation française (ع→a, ش→ch, ق→k, و→ou…). */
    private val arabicToLatin = mapOf(
        'ا' to "a", 'أ' to "a", 'إ' to "i", 'آ' to "a", 'ٱ' to "a",
        'ب' to "b", 'ت' to "t", 'ث' to "th", 'ج' to "j", 'ح' to "h",
        'خ' to "kh", 'د' to "d", 'ذ' to "dh", 'ر' to "r", 'ز' to "z",
        'س' to "s", 'ش' to "ch", 'ص' to "s", 'ض' to "d", 'ط' to "t",
        'ظ' to "z", 'ع' to "a", 'غ' to "gh", 'ف' to "f", 'ق' to "k",
        'ك' to "k", 'ل' to "l", 'م' to "m", 'ن' to "n", 'ه' to "h",
        'ة' to "a", 'و' to "ou", 'ي' to "y", 'ى' to "a", 'ئ' to "y",
        'ؤ' to "ou", 'ء' to "", 'ـ' to "",
    )

    /** Variante de prononciation : و→u, ي→i (épels à la française). */
    private val arabicToLatinAlt = mapOf(
        'و' to "u", 'ي' to "i", 'ئ' to "i", 'ؤ' to "u",
    )

    fun normalize(raw: String): String {
        val lowered = raw.lowercase()
        val folded = Normalizer.normalize(lowered, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return folded.replace(Regex("[^\\p{L}\\p{Nd}]+"), " ").trim()
    }

    private fun transliterate(raw: String, alt: Boolean): String = buildString {
        for (ch in raw) {
            when {
                alt && arabicToLatinAlt.containsKey(ch) -> append(arabicToLatinAlt[ch])
                arabicToLatin.containsKey(ch) -> append(arabicToLatin[ch])
                else -> append(ch)
            }
        }
    }

    /** Squelette consonantique : « Aamar Ghazal », «amar ghazal», «عمار غزال» → mr/ghzl. */
    private fun skeleton(token: String): String {
        val base = transliterate(normalize(token), alt = false)
            .replace(Regex("[ou]+"), "u")
            .replace(Regex("[iy]+"), "i")
        return buildString {
            var previous = ' '
            for (ch in base) {
                if (ch in "aeiou") continue
                if (ch == previous) continue
                append(ch)
                previous = ch
            }
        }
    }

    private fun tokens(raw: String): Set<String> = buildSet {
        for (alt in listOf(false, true)) {
            for (token in transliterate(normalize(raw), alt).split(' ')) {
                val sk = skeleton(token)
                if (sk.length >= 2) add(sk)
            }
        }
    }

    /** Correspondance mot à mot (égal ou préfixe ≥3 lettres) sur les squelettes. */
    fun matches(query: String, name: String): Boolean {
        val qTokens = tokens(query)
        val nTokens = tokens(name)
        if (qTokens.isEmpty() || nTokens.isEmpty()) return false
        return qTokens.any { qt ->
            nTokens.any { nt ->
                nt == qt ||
                    (qt.length >= 3 && nt.startsWith(qt)) ||
                    (nt.length >= 3 && qt.startsWith(nt))
            }
        }
    }

    /** Clé de dédoublonnage mémoire : les 9 derniers chiffres d'un numéro. */
    fun numberKey(raw: String): String = raw.filter(Char::isDigit).takeLast(9)
}
