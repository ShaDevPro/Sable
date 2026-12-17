package com.dualphone.app.agent

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import com.dualphone.app.core.common.CallKind
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.PlaceCallResult
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.common.SimLine
import com.dualphone.app.core.companion.CompanionBridge
import com.dualphone.app.core.contacts.ContactDirectory
import com.dualphone.app.core.database.BlockDirectory
import com.dualphone.app.core.prefs.CarrierServiceStore
import com.dualphone.app.core.telecom.CallLogSource
import com.dualphone.app.core.telecom.ServiceCodeResult
import com.dualphone.app.core.telecom.TelecomGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Outils de l'assistant pour DualPhone : déclarés au cerveau (schémas JSON),
 * exécutés LOCALEMENT sur les données de l'app. Niveaux d'autonomie :
 * lecture = auto ; actions à effet externe (appel, blocage) = confirmation
 * utilisateur obligatoire. Chaque résultat lié à une ligne porte le label SIM
 * (« SIM 1 — Opérateur ») pour que le cerveau le mentionne à l'utilisateur.
 */
class AgentTools(
    private val context: Context,
    private val gateway: TelecomGateway,
    private val callLog: CallLogSource,
    private val contacts: ContactDirectory,
    private val blocks: BlockDirectory,
    private val carriers: CarrierServiceStore,
    private val agentDb: AgentDatabase,
) {

    data class Result(val json: String, val executed: Boolean)

    /** Un outil qui demande l'approbation de l'utilisateur avant exécution. */
    val confirmRequired = setOf(TOOL_PLACE_CALL, TOOL_BLOCK_NUMBER, TOOL_CHECK_CREDIT, TOOL_SEND_SMS)

    fun schemas(): List<AgentTool> = listOf(
        AgentTool(
            TOOL_LIST_RECENT_CALLS,
            "Liste les derniers appels du journal (numéro, contact, type, date, durée, SIM).",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put(
                        "count",
                        JSONObject().put("type", "integer").put("description", "Nombre max (défaut 10, max 30)"),
                    ),
                ),
        ),
        AgentTool(
            TOOL_FIND_CONTACT,
            "Cherche un contact par nom dans le répertoire et renvoie son numéro.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("query", JSONObject().put("type", "string").put("description", "Nom du contact")),
                )
                .put("required", JSONArray().put("query")),
        ),
        AgentTool(
            TOOL_CONTACT_DETAILS,
            "Détails complets d'un contact (tous ses numéros, e-mails).",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("id", JSONObject().put("type", "integer").put("description", "Identifiant du contact (venant de find_contact)")),
                )
                .put("required", JSONArray().put("id")),
        ),
        AgentTool(
            TOOL_PLACE_CALL,
            "Lance un appel téléphonique. Demande la confirmation de l'utilisateur avant.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("number", JSONObject().put("type", "string").put("description", "Numéro à appeler"))
                        .put("sim", JSONObject().put("type", "integer").put("description", "SIM à utiliser : 1 ou 2 (optionnel, SIM par défaut sinon)")),
                )
                .put("required", JSONArray().put("number")),
        ),
        AgentTool(
            TOOL_BLOCK_NUMBER,
            "Bloque un numéro : plus aucun appel ni message n'aboutira. Demande la confirmation.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("number", JSONObject().put("type", "string").put("description", "Numéro à bloquer")),
                )
                .put("required", JSONArray().put("number")),
        ),
        AgentTool(
            TOOL_UNBLOCK_NUMBER,
            "Débloque un numéro précédemment bloqué.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("number", JSONObject().put("type", "string").put("description", "Numéro à débloquer")),
                )
                .put("required", JSONArray().put("number")),
        ),
        AgentTool(
            TOOL_CHECK_CREDIT,
            "Consulte le crédit restant d'une SIM via le code USSD de l'opérateur (action payante, demande la confirmation).",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("sim", JSONObject().put("type", "integer").put("description", "SIM à consulter : 1 ou 2 (optionnel, SIM 1 sinon)"))
                        .put("code", JSONObject().put("type", "string").put("description", "Code USSD crédit (ex : *123#) si l'utilisateur le donne ; il sera mémorisé pour cette SIM")),
                ),
        ),
        AgentTool(
            TOOL_LIST_SIMS,
            "Liste les lignes SIM actives du téléphone (opérateur, numéro).",
            JSONObject().put("type", "object").put("properties", JSONObject()),
        ),
        AgentTool(
            TOOL_GET_APP_STATE,
            "État de l'app : SIM actives, numéros bloqués, app dialer par défaut.",
            JSONObject().put("type", "object").put("properties", JSONObject()),
        ),
        AgentTool(
            TOOL_REMEMBER_FACT,
            "Mémorise durablement une préférence de l'utilisateur (ex : « SIM 1 = perso », « Appeler maman via SIM 2 »).",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("content", JSONObject().put("type", "string")),
                )
                .put("required", JSONArray().put("content")),
        ),
        AgentTool(
            TOOL_SEND_SMS,
            "Envoie un SMS via Sable (l'app SMS de l'appareil). Demande la confirmation avant exécution.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("address", JSONObject().put("type", "string").put("description", "Numéro du destinataire"))
                        .put("body", JSONObject().put("type", "string").put("description", "Texte du SMS"))
                        .put("sim", JSONObject().put("type", "integer").put("description", "SIM à utiliser : 1 ou 2 (optionnel, fil par défaut sinon)")),
                )
                .put("required", JSONArray().put("address").put("body")),
        ),
        AgentTool(
            TOOL_LIST_CONVERSATIONS,
            "Liste les conversations SMS récentes (expéditeur, extrait, date, non-lus) via Sable.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("limit", JSONObject().put("type", "integer").put("description", "Nombre max (défaut 10, max 25)")),
                ),
        ),
        AgentTool(
            TOOL_READ_THREAD,
            "Lit les derniers messages d'une conversation SMS via Sable.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("address", JSONObject().put("type", "string").put("description", "Numéro du fil (ou nom déjà résolu)"))
                        .put("count", JSONObject().put("type", "integer").put("description", "Nombre max de messages (défaut 15, max 40)")),
                )
                .put("required", JSONArray().put("address")),
        ),
        AgentTool(
            TOOL_SEARCH_MESSAGES,
            "Cherche dans tous les SMS de l'appareil via Sable (recherche plein texte).",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("query", JSONObject().put("type", "string").put("description", "Mots à chercher"))
                        .put("sender", JSONObject().put("type", "string").put("description", "Filtrer par expéditeur (optionnel)"))
                        .put("since_hours", JSONObject().put("type", "integer").put("description", "Fenêtre en heures (optionnel, ex : 24)")),
                )
                .put("required", JSONArray().put("query")),
        ),
        AgentTool(
            TOOL_FIND_NUMBER,
            "Recherche sur internet le numéro de téléphone (et l'adresse) d'un commerce, lieu, service ou personne. Renvoie des candidats : nom, adresse, téléphone.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("query", JSONObject().put("type", "string").put("description", "Ce qu'on cherche, ex : « pharmacie de garde Bab Ezzouar », « restaurant Le Corail Alger »")),
                )
                .put("required", JSONArray().put("query")),
        ),
    )

    /** Exécute un outil ; renvoie le résultat JSON pour le cerveau. */
    suspend fun execute(name: String, argsJson: String): Result {
        val args = try {
            JSONObject(argsJson)
        } catch (error: Exception) {
            JSONObject()
        }
        val result = when (name) {
            TOOL_LIST_RECENT_CALLS -> listRecentCalls(args)
            TOOL_FIND_CONTACT -> findContact(args)
            TOOL_CONTACT_DETAILS -> contactDetails(args)
            TOOL_PLACE_CALL -> placeCall(args)
            TOOL_BLOCK_NUMBER -> blockNumber(args)
            TOOL_UNBLOCK_NUMBER -> unblockNumber(args)
            TOOL_CHECK_CREDIT -> checkCredit(args)
            TOOL_SEND_SMS -> sendSmsViaSable(args)
            TOOL_LIST_CONVERSATIONS -> sableTool("list_conversations", args)
            TOOL_READ_THREAD -> sableTool("read_thread", args)
            TOOL_SEARCH_MESSAGES -> sableTool("search_messages", args)
            TOOL_FIND_NUMBER -> findNumber(args)
            TOOL_LIST_SIMS -> listSims()
            TOOL_GET_APP_STATE -> appState()
            TOOL_REMEMBER_FACT -> rememberFact(args)
            else -> Result(err("unknown_tool"), false)
        }
        return Result(result.json.take(MAX_RESULT_CHARS), result.executed)
    }

    /** Résumé des SIM actives, injecté dans le prompt système. */
    fun simsSummary(): String =
        activeSims().joinToString(", ") { simLabel(it) }

    /** Label SIM lisible pour une carte de confirmation, depuis les args. */
    fun describeSimLabel(args: JSONObject): String {
        val sims = activeSims()
        if (sims.isEmpty()) return "SIM par défaut"
        val requested = args.optInt("sim", 0)
        return if (requested in 1..sims.size) simLabel(sims[requested - 1]) else "${simLabel(sims.first())} (SIM par défaut)"
    }

    private fun activeSims(): List<SimLine> = gateway.simLines().filter { it.active }

    private fun simLabel(line: SimLine): String =
        "SIM ${line.slotIndex + 1} — ${line.carrier.ifBlank { line.displayName }}"

    /** SIM demandée par l'utilisateur (1/2) ou première ligne active par défaut. */
    private fun resolveSim(args: JSONObject): SimLine? {
        val sims = activeSims()
        if (sims.isEmpty()) return null
        val requested = args.optInt("sim", 0)
        return if (requested in 1..sims.size) sims[requested - 1] else sims.first()
    }

    private suspend fun listRecentCalls(args: JSONObject): Result {
        val count = args.optInt("count", 10).coerceIn(1, 30)
        val entries = when (val resource = callLog.observe().first()) {
            is Resource.Ready -> resource.data
            is Resource.PermissionRequired -> return Result(err("call_log_permission_missing"), false)
            is Resource.Error -> return Result(err(resource.code), false)
            else -> return Result(err("call_log_loading"), false)
        }
        val array = JSONArray()
        val format = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        for (entry in entries.take(count)) {
            array.put(
                JSONObject()
                    .put("number", entry.number)
                    .put("name", entry.name ?: JSONObject.NULL)
                    .put("kind", kindLabel(entry.kind))
                    .put("time", format.format(Date(entry.dateMillis)))
                    .put("duration_sec", entry.durationSec)
                    .put("sim", entry.simLabel ?: JSONObject.NULL),
            )
        }
        return Result(
            JSONObject().put("count", array.length()).put("calls", array).toString(),
            false,
        )
    }

    private fun kindLabel(kind: CallKind): String = when (kind) {
        CallKind.INCOMING -> "entrant"
        CallKind.OUTGOING -> "sortant"
        CallKind.MISSED -> "manqué"
        CallKind.REJECTED -> "rejeté"
        CallKind.BLOCKED -> "bloqué"
        CallKind.VOICEMAIL -> "messagerie"
        CallKind.ANSWERED_EXTERNALLY -> "répondu ailleurs"
        CallKind.UNKNOWN -> "autre"
    }

    private suspend fun findContact(args: JSONObject): Result {
        val query = args.optString("query").trim()
        if (query.isEmpty()) return Result(err("missing_query"), false)
        val array = JSONArray()
        // Mémoire (RAG) : les noms enfin résolus retrouvent leur contact
        // sans nouvelle recherche, même mal prononcés.
        for ((name, number) in rememberedContacts(query)) {
            array.put(
                JSONObject()
                    .put("name", "$name (mémorisé)")
                    .put("phone", number),
            )
        }
        val summaries = when (val resource = contacts.observeSummaries().first()) {
            is Resource.Ready -> resource.data
            is Resource.PermissionRequired -> return Result(err("contacts_permission_missing"), false)
            is Resource.Error -> return Result(err(resource.code), false)
            else -> return Result(err("contacts_loading"), false)
        }
        // Appariement tolérant : accents, noms arabes (عمار) prononcés en
        // français (« amar ») — squelette consonantique après translittération.
        val matches = summaries
            .filter { NameMatcher.matches(query, it.displayName) }
            .take(8)
        for (contact in matches) {
            array.put(
                JSONObject()
                    .put("id", contact.id)
                    .put("name", contact.displayName)
                    .put("phone", contact.primaryPhone ?: JSONObject.NULL),
            )
        }
        // Un nom qui aboutit au répertoire est retenu en mémoire.
        matches.firstOrNull()?.let { contact ->
            val number = contact.primaryPhone.orEmpty()
            if (number.isNotBlank()) rememberContact(query, contact.displayName, number)
        }
        return Result(
            JSONObject().put("count", array.length()).put("contacts", array).toString(),
            false,
        )
    }

    /** Mémoire : entrées « [contact] «requête» → Nom — numéro ». */
    private suspend fun rememberedContacts(query: String): List<Pair<String, String>> =
        agentDb.facts().recent(50)
            .map { it.content }
            .filter { it.startsWith("[contact]") && NameMatcher.matches(query, it) }
            .mapNotNull { content ->
                val body = content.substringAfter("→ ").trim()
                val number = body.substringAfterLast(" — ").trim()
                val name = body.substringBeforeLast(" — ").trim()
                if (number.isBlank() || name.isBlank()) null else name to number
            }

    private suspend fun rememberContact(query: String, name: String, number: String) {
        val key = NameMatcher.numberKey(number)
        if (key.isEmpty()) return
        val known = agentDb.facts().recent(50).map { it.content }
        if (known.any { it.contains(key) }) return
        agentDb.facts().insert(
            AiFactEntity(
                content = "[contact] « ${query.take(60)} » → $name — $number",
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun contactDetails(args: JSONObject): Result {
        val id = args.optLong("id", -1L)
        if (id <= 0) return Result(err("missing_id"), false)
        val details = contacts.details(id) ?: return Result(err("contact_not_found"), false)
        val phones = JSONArray()
        for (phone in details.phones) phones.put(phone.value)
        return Result(
            JSONObject()
                .put("name", details.summary.displayName)
                .put("phones", phones)
                .toString(),
            false,
        )
    }

    private suspend fun placeCall(args: JSONObject): Result {
        val number = args.optString("number").trim()
        if (number.isEmpty()) return Result(err("missing_number"), false)
        if (PhoneNumbers.isEmergency(number)) return Result(err("emergency_number_refused"), false)
        if (PhoneNumbers.isMmiCode(number)) return Result(err("mmi_code_refused"), false)
        val sims = activeSims()
        if (sims.isEmpty()) return Result(err("no_active_sim"), false)
        val requested = args.optInt("sim", 0)
        val chosen = if (requested in 1..sims.size) sims[requested - 1] else null
        val subId = chosen?.subscriptionId
        val label = chosen?.let { simLabel(it) } ?: "${simLabel(sims.first())} (SIM par défaut)"
        return try {
            when (val outcome = gateway.placeCall(number, subId)) {
                is PlaceCallResult.Placed -> Result(
                    JSONObject()
                        .put("status", "call_placed")
                        .put("number", number)
                        .put("sim", label)
                        .toString(),
                    true,
                )
                is PlaceCallResult.EmptyNumber -> Result(err("empty_number"), false)
                is PlaceCallResult.PermissionRequired -> Result(err("call_permission_missing"), false)
                is PlaceCallResult.NeedsRole -> Result(err("default_dialer_role_missing"), false)
                is PlaceCallResult.Failed -> Result(err("call_failed"), false)
            }
        } catch (error: Exception) {
            Result(err("call_failed"), true)
        }
    }

    private suspend fun blockNumber(args: JSONObject): Result {
        val number = args.optString("number").trim()
        if (number.isEmpty()) return Result(err("missing_number"), false)
        if (PhoneNumbers.isEmergency(number)) return Result(err("emergency_number_refused"), false)
        return try {
            val outcome = gateway.blockNumber(number, blocks)
            Result(
                JSONObject()
                    .put("status", "number_blocked")
                    .put("number", number)
                    .put("local", outcome.local)
                    .put("system", outcome.system)
                    .toString(),
                true,
            )
        } catch (error: Exception) {
            Result(err("block_failed"), true)
        }
    }

    private suspend fun unblockNumber(args: JSONObject): Result {
        val number = args.optString("number").trim()
        if (number.isEmpty()) return Result(err("missing_number"), false)
        return try {
            gateway.unblockNumber(number, blocks)
            Result(ok("number_unblocked", "number", number), true)
        } catch (error: Exception) {
            Result(err("unblock_failed"), true)
        }
    }

    /**
     * Consultation du crédit : même chaîne que le badge Crédit de l'app —
     * capture premium de la réponse USSD (TelephonyManager, 8 s), repli
     * Telecom (le dialogue natif affichera la réponse), sinon échec franc.
     */
    private suspend fun checkCredit(args: JSONObject): Result {
        val sims = activeSims()
        if (sims.isEmpty()) return Result(err("no_active_sim"), false)
        val line = resolveSim(args) ?: return Result(err("no_active_sim"), false)
        val label = simLabel(line)
        val given = args.optString("code").trim()
        if (given.isNotBlank()) carriers.setCreditCode(line.subscriptionId, given)
        val code = given.ifBlank { carriers.creditCode(carriers.prefs.first(), line.subscriptionId).orEmpty() }
        if (code.isNullOrBlank()) {
            return Result(
                JSONObject()
                    .put("status", "code_not_configured")
                    .put("sim", label)
                    .put(
                        "message",
                        "Aucun code USSD de crédit connu pour $label : demande le code à l'utilisateur (ex : *123#) puis relance avec ce code — il sera mémorisé.",
                    )
                    .toString(),
                false,
            )
        }
        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            // Repli : envoi via Telecom, le système affiche son dialogue natif.
            val outcome = gateway.sendServiceCode(code, line.subscriptionId)
            return Result(
                JSONObject()
                    .put("status", if (outcome == ServiceCodeResult.Placed) "sent_system" else "no_response")
                    .put("sim", label)
                    .put("message", if (outcome == ServiceCodeResult.Placed) "Code envoyé : la réponse de l'opérateur s'affiche dans le dialogue système." else "Envoi impossible.")
                    .toString(),
                true,
            )
        }
        val response = withTimeoutOrNull(8_000L) {
            withContext(Dispatchers.Main) { sendUssd(line.subscriptionId, code) }
        }
        if (!response.isNullOrBlank()) {
            return Result(
                JSONObject()
                    .put("status", "ok")
                    .put("sim", label)
                    .put("balance", response.take(300))
                    .toString(),
                true,
            )
        }
        val outcome = gateway.sendServiceCode(code, line.subscriptionId)
        return Result(
            JSONObject()
                .put("status", if (outcome == ServiceCodeResult.Placed) "sent_system" else "no_response")
                .put("sim", label)
                .put(
                    "message",
                    if (outcome == ServiceCodeResult.Placed) {
                        "L'opérateur n'a pas renvoyé de réponse capturable : le code a été envoyé, la réponse s'affiche dans le dialogue système."
                    } else {
                        "Aucune réponse de l'opérateur (certains répondent par SMS)."
                    },
                )
                .toString(),
            true,
        )
    }

    /** Envoi USSD avec capture de réponse (API 26+), sur le thread principal. */
    private suspend fun sendUssd(subscriptionId: Int, code: String): String? =
        suspendCancellableCoroutine { cont ->
            fun resumeOnce(value: String?) {
                if (cont.isActive) cont.resume(value)
            }
            try {
                val tm = context.getSystemService(TelephonyManager::class.java)
                if (tm == null) {
                    resumeOnce(null)
                    return@suspendCancellableCoroutine
                }
                val scoped = if (Build.VERSION.SDK_INT >= 24) tm.createForSubscriptionId(subscriptionId) else tm
                val callback = object : TelephonyManager.UssdResponseCallback() {
                    override fun onReceiveUssdResponse(tm: TelephonyManager, request: String?, response: CharSequence?) {
                        resumeOnce(response?.toString())
                    }

                    override fun onReceiveUssdResponseFailed(tm: TelephonyManager, request: String?, failureCode: Int) {
                        resumeOnce(null)
                    }
                }
                scoped.sendUssdRequest(code, callback, Handler(Looper.getMainLooper()))
            } catch (error: SecurityException) {
                resumeOnce(null)
            } catch (error: Exception) {
                resumeOnce(null)
            }
        }

    private suspend fun listSims(): Result {
        val array = JSONArray()
        for (line in activeSims()) {
            array.put(
                JSONObject()
                    .put("label", simLabel(line))
                    .put("number", line.number ?: JSONObject.NULL),
            )
        }
        return Result(JSONObject().put("count", array.length()).put("sims", array).toString(), false)
    }

    private suspend fun appState(): Result {
        val sims = JSONArray()
        for (line in activeSims()) sims.put(simLabel(line))
        val blocked = try {
            blocks.current().size
        } catch (error: Exception) {
            -1
        }
        return Result(
            JSONObject()
                .put("sims", sims)
                .put("blockedNumbers", blocked)
                .put("defaultDialer", gateway.isDefaultDialer())
                .toString(),
            false,
        )
    }

    private suspend fun rememberFact(args: JSONObject): Result {
        val content = args.optString("content").trim().take(300)
        if (content.isEmpty()) return Result(err("missing_content"), false)
        agentDb.facts().insert(AiFactEntity(content = content, createdAt = System.currentTimeMillis()))
        return Result(ok("fact_saved", "content", content), false)
    }

    /**
     * SMS : délégués à Sable via le provider signature (journal, choix de SIM,
     * transport — un seul endroit envoie). La confirmation est demandée ici,
     * côté utilisateur ; le résultat suit le chemin réel de Sable.
     */
    private suspend fun sendSmsViaSable(args: JSONObject): Result {
        val address = args.optString("address").trim()
        val body = args.optString("body")
        if (address.isEmpty() || body.isBlank()) return Result(err("missing_address_or_body"), false)
        val json = CompanionBridge.runSableTool(context, "send_sms", args.toString())
            ?: return Result(err("sable_unavailable"), true)
        return Result(json, true)
    }

    /** Outils de lecture SMS : pont pur vers Sable, sans effet externe. */
    private suspend fun sableTool(name: String, args: JSONObject): Result {
        val json = CompanionBridge.runSableTool(context, name, args.toString())
            ?: return Result(err("sable_unavailable"), false)
        return Result(json, false)
    }

    /** Recherche internet d'un numéro/adresse ; l'appel se fait ensuite via place_call.
     *  Les recherches abouties alimentent la mémoire longue (RAG), dédoublonnées. */
    private suspend fun findNumber(args: JSONObject): Result {
        val query = args.optString("query").trim()
        if (query.isEmpty()) return Result(err("missing_query"), false)
        val hits = NumberFinder.find(query)
        if (hits.isEmpty()) {
            return Result(
                JSONObject().put("status", "not_found").put("query", query).toString(),
                false,
            )
        }
        val fruitful = hits.filter { it.phone != null }.take(2)
        if (fruitful.isNotEmpty()) {
            val known = agentDb.facts().recent(50).map { it.content }
            for (hit in fruitful) {
                val digits = hit.phone?.filter(Char::isDigit).orEmpty().takeLast(9)
                if (digits.isEmpty() || known.any { it.contains(digits) }) continue
                val label = if (hit.address.isBlank()) hit.name else "${hit.name} — ${hit.address.take(80)}"
                agentDb.facts().insert(
                    AiFactEntity(
                        content = "[recherche « ${query.take(60)} »] $label : ${hit.phone}",
                        createdAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
        val array = JSONArray()
        for (hit in hits) {
            array.put(
                JSONObject()
                    .put("name", hit.name)
                    .put("address", hit.address)
                    .put("phone", hit.phone.orEmpty())
                    .put("source", hit.source),
            )
        }
        return Result(
            JSONObject()
                .put("status", "found")
                .put("candidates", array)
                .put(
                    "message",
                    "Présente le meilleur candidat ; pour appeler, utilise place_call avec le numéro trouvé (confirmation obligatoire si l'utilisateur n'a pas désigné lequel).",
                )
                .toString(),
            false,
        )
    }

    private fun ok(status: String, key: String, value: String): String =
        JSONObject().put("status", status).put(key, value).toString()

    private fun err(code: String): String = JSONObject().put("error", code).toString()

    private companion object {
        const val TOOL_LIST_RECENT_CALLS = "list_recent_calls"
        const val TOOL_FIND_CONTACT = "find_contact"
        const val TOOL_CONTACT_DETAILS = "get_contact_details"
        const val TOOL_PLACE_CALL = "place_call"
        const val TOOL_BLOCK_NUMBER = "block_number"
        const val TOOL_UNBLOCK_NUMBER = "unblock_number"
        const val TOOL_CHECK_CREDIT = "check_credit"
        const val TOOL_LIST_SIMS = "list_sims"
        const val TOOL_GET_APP_STATE = "get_app_state"
        const val TOOL_REMEMBER_FACT = "remember_fact"
        const val TOOL_SEND_SMS = "send_sms"
        const val TOOL_LIST_CONVERSATIONS = "list_conversations"
        const val TOOL_READ_THREAD = "read_thread"
        const val TOOL_SEARCH_MESSAGES = "search_messages"
        const val TOOL_FIND_NUMBER = "find_number"
        const val MAX_RESULT_CHARS = 4_000
    }
}
