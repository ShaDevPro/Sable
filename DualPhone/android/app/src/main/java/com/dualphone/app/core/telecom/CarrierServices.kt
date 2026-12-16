package com.dualphone.app.core.telecom

/**
 * Codes de services opérateur (MMI/SS) : appel en attente, renvoi d'appel,
 * présentation du numéro. Les codes sont envoyés via TelecomManager.placeCall
 * : le système affiche son propre dialogue de résultat, aucun parsing fragile.
 */
enum class CallForwardRule(val code: String) {
    ALWAYS("cfu"),
    BUSY("cfb"),
    UNANSWERED("cfnry"),
    UNREACHABLE("cfnrc");

    /** Code d'activation : *21*numéro# (registration). */
    fun enableCode(number: String): String = "*${forwardCode()}*$number#"

    /** Code d'interrogation : *#21#. */
    fun queryCode(): String = "*#${forwardCode()}#"

    /** Code de désactivation : ##21#. */
    fun disableCode(): String = "##${forwardCode()}#"

    private fun forwardCode(): String = when (this) {
        ALWAYS -> "21"
        BUSY -> "67"
        UNANSWERED -> "61"
        UNREACHABLE -> "62"
    }

    companion object {
        fun fromCode(code: String): CallForwardRule? = entries.firstOrNull { it.code == code }

        /** Réinitialisation globale : ##002#. */
        const val RESET_ALL: String = "##002#"
    }
}

/** Codes MMI pour l'appel en attente. */
object CallWaitingCodes {
    const val ENABLE: String = "*43#"
    const val DISABLE: String = "#43#"
}

/** Codes MMI pour la présentation du numéro (CLIR). */
object CallerIdCodes {
    /** *31# : masquer mon numéro. */
    const val HIDE: String = "*31#"

    /** #31# : afficher mon numéro. */
    const val SHOW: String = "#31#"
}

/** Résultat d'un envoi de code de service. */
sealed interface ServiceCodeResult {
    /** Code envoyé au réseau : le dialogue natif Android affiche la réponse. */
    data object Placed : ServiceCodeResult

    /** Permission CALL_PHONE manquante. */
    data object PermissionRequired : ServiceCodeResult

    /** Échec (pas de SIM, exception). */
    data object Failed : ServiceCodeResult
}
