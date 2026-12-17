package app.sable.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import app.sable.db.BlockedEntity
import app.sable.db.RuleEntity
import app.sable.db.SableDatabase
import app.sable.domain.OutboundMessage
import app.sable.telephony.Addresses
import app.sable.telephony.Sims
import kotlinx.coroutines.Dispatchers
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
 * Outils de l'assistant pour Sable : déclarés au cerveau (schémas JSON),
 * exécutés LOCALEMENT sur les données de l'app. Niveaux d'autonomie :
 * lecture/écritures réversibles = auto ; actions à effet externe
 * (envoi de SMS, blocage, consultation crédit payante) = confirmation
 * utilisateur obligatoire.
 */
class AgentTools(
    private val context: Context,
    private val db: SableDatabase,
    private val agentDb: AgentDatabase,
    private val prefs: AgentPrefsStore,
    private val send: suspend (OutboundMessage) -> Unit,
    private val block: suspend (String, Boolean) -> Unit,
) {

    data class Result(val json: String, val executed: Boolean)

    /** Un outil qui demande l'approbation de l'utilisateur avant exécution. */
    val confirmRequired = setOf(TOOL_SEND_SMS, TOOL_BLOCK_NUMBER, TOOL_CHECK_CREDIT, TOOL_CALL_NUMBER)

    fun schemas(): List<AgentTool> = listOf(
        AgentTool(
            TOOL_LIST_CONVERSATIONS,
            "Liste les conversations SMS récentes de l'utilisateur (expéditeur, extrait, date, non-lus).",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put(
                        "limit",
                        JSONObject().put("type", "integer").put("description", "Nombre max (défaut 10, max 25)"),
                    ),
                ),
        ),
        AgentTool(
            TOOL_READ_THREAD,
            "Lit les derniers messages d'une conversation SMS.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("address", JSONObject().put("type", "string").put("description", "Numéro ou clé d'adresse de la conversation"))
                        .put("count", JSONObject().put("type", "integer").put("description", "Nombre de messages (défaut 15, max 40)")),
                )
                .put("required", JSONArray().put("address")),
        ),
        AgentTool(
            TOOL_SEARCH_MESSAGES,
            "Recherche plein-texte dans tous les SMS reçus et envoyés.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("query", JSONObject().put("type", "string").put("description", "Mots-clés à chercher"))
                        .put("sender", JSONObject().put("type", "string").put("description", "Numéro d'expéditeur optionnel"))
                        .put("since_hours", JSONObject().put("type", "integer").put("description", "Fenêtre en heures (0 = tout)")),
                )
                .put("required", JSONArray().put("query")),
        ),
        AgentTool(
            TOOL_CONTACTS_LOOKUP,
            "Cherche un contact dans le répertoire et renvoie son numéro.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("name", JSONObject().put("type", "string").put("description", "Nom du contact")),
                )
                .put("required", JSONArray().put("name")),
        ),
        AgentTool(
            TOOL_GET_APP_STATE,
            "État de l'app : non-lus, blocages, règles de filtrage, brouillons.",
            JSONObject().put("type", "object").put("properties", JSONObject()),
        ),
        AgentTool(
            TOOL_SEND_SMS,
            "Envoie un SMS à un numéro. Demande la confirmation de l'utilisateur avant.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("address", JSONObject().put("type", "string").put("description", "Numéro du destinataire"))
                        .put("body", JSONObject().put("type", "string").put("description", "Texte du message"))
                        .put("sim", JSONObject().put("type", "integer").put("description", "SIM émettrice : 1 ou 2 (optionnel, SIM par défaut du fil sinon)")),
                )
                .put("required", JSONArray().put("address").put("body")),
        ),
        AgentTool(
            TOOL_FIND_NUMBER,
            "Recherche sur internet le numéro de téléphone (et l'adresse) d'un commerce, lieu, service ou personne. Renvoie des candidats : nom, adresse, téléphone. Les recherches fructueuses sont mémorisées.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("query", JSONObject().put("type", "string").put("description", "Ce qu'on cherche, ex : « pharmacie de garde Bab Ezzouar »")),
                )
                .put("required", JSONArray().put("query")),
        ),
        AgentTool(
            TOOL_CALL_NUMBER,
            "Appelle le numéro donné : l'appel est confié à DualPhone (app téléphone de l'appareil) qui affiche l'écran d'appel. Demande la confirmation avant.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("number", JSONObject().put("type", "string").put("description", "Numéro à appeler"))
                        .put("name", JSONObject().put("type", "string").put("description", "Nom du correspondant (optionnel, pour l'affichage)")),
                )
                .put("required", JSONArray().put("number")),
        ),
        AgentTool(
            TOOL_CHECK_CREDIT,
            "Consulte le crédit restant d'une SIM via le code USSD de l'opérateur. La première consultation demande l'accord (carte de consentement) ; ensuite elle est automatique — appelle-la directement, sans demander l'accord par la voix.",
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
            TOOL_BLOCK_NUMBER,
            "Bloque un numéro : plus aucun message ni appel n'aboutira. Demande la confirmation.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("address", JSONObject().put("type", "string").put("description", "Numéro à bloquer")),
                )
                .put("required", JSONArray().put("address")),
        ),
        AgentTool(
            TOOL_DRAFT_REPLY,
            "Prépare un brouillon de réponse dans une conversation (sans l'envoyer).",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("address", JSONObject().put("type", "string"))
                        .put("body", JSONObject().put("type", "string")),
                )
                .put("required", JSONArray().put("address").put("body")),
        ),
        AgentTool(
            TOOL_SET_FILTER_RULE,
            "Ajoute une règle de filtrage SMS (catégorise automatiquement les futurs messages).",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("field", JSONObject().put("type", "string").put("description", " Champ visé : body, sender ou subject"))
                        .put("contains", JSONObject().put("type", "string"))
                        .put("category", JSONObject().put("type", "string").put("description", "PERSONAL, OTP, FINANCE, SPAM...")),
                )
                .put("required", JSONArray().put("field").put("contains").put("category")),
        ),
        AgentTool(
            TOOL_REMEMBER_FACT,
            "Mémorise durablement une préférence ou un fait de l'utilisateur lié à l'app (ex : « SIM 1 = perso », « Bloquer les codes OTP après lecture »).",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject().put("content", JSONObject().put("type", "string")),
                )
                .put("required", JSONArray().put("content")),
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
            TOOL_LIST_CONVERSATIONS -> listConversations(args)
            TOOL_READ_THREAD -> readThread(args)
            TOOL_SEARCH_MESSAGES -> searchMessages(args)
            TOOL_CONTACTS_LOOKUP -> contactsLookup(args)
            TOOL_GET_APP_STATE -> appState()
            TOOL_SEND_SMS -> sendSms(args)
            TOOL_FIND_NUMBER -> findNumber(args)
            TOOL_CALL_NUMBER -> callNumber(args)
            TOOL_CHECK_CREDIT -> checkCredit(args)
            TOOL_BLOCK_NUMBER -> blockNumber(args)
            TOOL_DRAFT_REPLY -> draftReply(args)
            TOOL_SET_FILTER_RULE -> setFilterRule(args)
            TOOL_REMEMBER_FACT -> rememberFact(args)
            else -> Result(err("unknown_tool"), false)
        }
        return Result(result.json.take(MAX_RESULT_CHARS), result.executed)
    }

    private suspend fun listConversations(args: JSONObject): Result {
        val limit = (args.optInt("limit", 10)).coerceIn(1, 25)
        val list = db.conversations().recent(limit)
        val array = JSONArray()
        val format = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        for (conversation in list) {
            array.put(
                JSONObject()
                    .put("address", conversation.addressKey)
                    .put("title", conversation.title)
                    .put("snippet", conversation.snippet.take(120))
                    .put("time", format.format(Date(conversation.timestamp)))
                    .put("unread", conversation.unreadCount)
                    .put("category", conversation.categoryOverride ?: conversation.category)
                    .put("blocked", conversation.blocked),
            )
        }
        return Result(array.toString(), false)
    }

    private suspend fun readThread(args: JSONObject): Result {
        val address = args.optString("address").trim()
        if (address.isEmpty()) return Result(err("missing_address"), false)
        val count = args.optInt("count", 15).coerceIn(1, 40)
        val key = Addresses.key(listOf(address))
        val conversation = db.conversations().byKey(key) ?: db.conversations().byKey(Addresses.normalize(address))
            ?: return Result(err("conversation_not_found"), false)
        val messages = db.messages().recent(conversation.id).take(count)
        val array = JSONArray()
        val format = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        for (message in messages.asReversed()) {
            array.put(
                JSONObject()
                    .put("from", if (message.direction == "in") conversation.title else "moi")
                    .put("text", message.body.take(300))
                    .put("time", format.format(Date(message.timestamp))),
            )
        }
        return Result(
            JSONObject().put("title", conversation.title).put("messages", array).toString(),
            false,
        )
    }

    private suspend fun searchMessages(args: JSONObject): Result {
        val query = args.optString("query").trim()
        if (query.isEmpty()) return Result(err("missing_query"), false)
        val sender = args.optString("sender").trim().let { if (it.isEmpty()) "" else Addresses.normalize(it) }
        val sinceHours = args.optInt("since_hours", 0)
        val fromTs = if (sinceHours > 0) System.currentTimeMillis() - sinceHours * 3_600_000L else 0L
        val sanitized = query.split(Regex("\\s+")).joinToString(" ") { token ->
            // Terme FTS : guillemets pour neutraliser les caractères spéciaux.
            "\"${token.replace("\"", "")}\""
        }
        val found = try {
            db.messages().searchFts(sanitized, sender, fromTs, 0L, 0, 0, "", -999)
        } catch (error: Exception) {
            emptyList()
        }
        val array = JSONArray()
        val format = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        for (message in found.take(15)) {
            array.put(
                JSONObject()
                    .put("from", message.address)
                    .put("text", message.body.take(200))
                    .put("time", format.format(Date(message.timestamp))),
            )
        }
        return Result(
            JSONObject().put("count", found.size).put("results", array).toString(),
            false,
        )
    }

    private suspend fun contactsLookup(args: JSONObject): Result {
        val name = args.optString("name").trim()
        if (name.isEmpty()) return Result(err("missing_name"), false)
        if (context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return Result(err("contacts_permission_missing"), false)
        }
        val results = JSONArray()
        // Mémoire (RAG) : les noms enfin résolus retrouvent leur contact
        // sans nouvelle recherche, même mal prononcés.
        for ((rname, rnumber) in rememberedContacts(name)) {
            results.put(JSONObject().put("name", "$rname (mémorisé)").put("number", rnumber))
        }
        // Répertoire : LIKE par mot, puis appariement tolérant (accents,
        // noms arabes عمار prononcés en français « amar »).
        val tokens = name.split(Regex("\\s+")).filter { it.length >= 2 }.ifEmpty { listOf(name) }
        val where = tokens.joinToString(" OR ") {
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        }
        val matches = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            where,
            tokens.map { "%$it%" }.toTypedArray(),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )?.use { cursor ->
            while (cursor.moveToNext() && matches.size < 30) {
                val display = cursor.getString(0) ?: continue
                val number = cursor.getString(1) ?: continue
                if (NameMatcher.matches(name, display)) matches.add(display to number)
            }
        }
        for ((display, number) in matches.take(8)) {
            results.put(JSONObject().put("name", display).put("number", number))
        }
        // Un nom qui aboutit au répertoire est retenu en mémoire.
        matches.firstOrNull()?.let { (display, number) -> rememberContact(name, display, number) }
        return Result(
            JSONObject().put("count", results.length()).put("contacts", results).toString(),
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

    private suspend fun appState(): Result {
        val unread = db.conversations().totalUnreadCount()
        val blockedCount = db.blocked().all().size
        val rules = db.rules().all()
        val rulesArray = JSONArray()
        for (rule in rules.take(10)) {
            rulesArray.put(
                JSONObject()
                    .put("field", rule.field)
                    .put("contains", rule.contains)
                    .put("category", rule.category),
            )
        }
        return Result(
            JSONObject()
                .put("unread", unread)
                .put("blockedNumbers", blockedCount)
                .put("filterRules", rulesArray)
                .toString(),
            false,
        )
    }

    private suspend fun sendSms(args: JSONObject): Result {
        val address = args.optString("address").trim()
        val body = args.optString("body")
        if (address.isEmpty() || body.isBlank()) return Result(err("missing_address_or_body"), false)
        val key = Addresses.key(listOf(address))
        // SIM demandée (1/2) prioritaire, sinon la SIM habituelle du fil.
        val requested = args.optInt("sim", 0)
        val sims = activeSims()
        val subscriptionId = when {
            requested in 1..sims.size -> sims[requested - 1].subscriptionId
            else -> db.conversations().byKey(key)?.subscriptionId ?: -1
        }
        val simLabel = labelFor(subscriptionId)
        return try {
            send(OutboundMessage(addresses = listOf(address), body = body, subscriptionId = subscriptionId))
            Result(
                JSONObject()
                    .put("status", "sms_sent")
                    .put("address", address)
                    .put("sim", simLabel)
                    .toString(),
                true,
            )
        } catch (error: Exception) {
            Result(err("send_failed"), true)
        }
    }

    /** SIM actives, triées par emplacement physique (SIM 1 d'abord). */
    private fun activeSims() = Sims.active(context).sortedBy { it.slot }

    /** Label lisible d'une SIM pour le cerveau : « SIM 1 (Opérateur) ». */
    private fun labelFor(subscriptionId: Int): String {
        val sims = activeSims()
        val slot = sims.firstOrNull { it.subscriptionId == subscriptionId } ?: return "SIM par défaut"
        return "SIM ${slot.slot + 1} (${slot.label})"
    }

    /** Codes USSD de solde par défaut (MCC+MNC) ; le code mémorisé prime. */
    private val defaultCreditCodes = mapOf(
        "60401" to "#222#",   // Mobilis
        "60402" to "*100#",   // Ooredoo
        "60403" to "*710#",   // Djezzy
    )

    private fun defaultCreditCode(subscriptionId: Int): String? = try {
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return null
        val scoped = if (Build.VERSION.SDK_INT >= 24) tm.createForSubscriptionId(subscriptionId) else tm
        defaultCreditCodes[scoped.networkOperator]
    } catch (_: Exception) {
        null
    }

    /**
     * La consultation de crédit peut-elle partir sans accord ni manipulation ?
     * Oui dès que la permission téléphonie est acquise ET qu'un code est
     * connu (mémorisé ou déduit de l'opérateur) — comme le badge Crédit.
     */
    suspend fun autoExecutable(name: String, argsJson: String): Boolean {
        if (name != TOOL_CHECK_CREDIT) return false
        if (context.checkSelfPermission(android.Manifest.permission.CALL_PHONE)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return false
        val sims = activeSims()
        if (sims.isEmpty()) return false
        val requested = try { JSONObject(argsJson).optInt("sim", 0) } catch (_: Exception) { 0 }
        val chosen = if (requested in 1..sims.size) sims[requested - 1] else sims.first()
        return !prefs.creditCode(chosen.subscriptionId).isNullOrBlank()
            || !defaultCreditCode(chosen.subscriptionId).isNullOrBlank()
    }

    /**
     * Consultation du crédit d'une SIM : capture premium de la réponse USSD
     * (TelephonyManager, 8 s), repli appel du code (le dialogue natif affiche
     * la réponse). Action payante : toujours derrière la popup de consentement.
     */
    private suspend fun checkCredit(args: JSONObject): Result {
        val sims = activeSims()
        if (sims.isEmpty()) return Result(err("no_active_sim"), false)
        val requested = args.optInt("sim", 0)
        val chosen = if (requested in 1..sims.size) sims[requested - 1] else sims.first()
        val label = "SIM ${chosen.slot + 1} (${chosen.label})"
        val given = args.optString("code").trim()
        if (given.isNotBlank()) prefs.setCreditCode(chosen.subscriptionId, given)
        val memorized = prefs.creditCode(chosen.subscriptionId).orEmpty()
        val code = given.ifBlank { memorized.ifBlank { defaultCreditCode(chosen.subscriptionId).orEmpty() } }
        if (code.isNotBlank() && memorized.isBlank() && given.isBlank()) {
            // Code déduit de l'opérateur : mémorisé pour la prochaine fois.
            prefs.setCreditCode(chosen.subscriptionId, code)
        }
        if (code.isBlank()) {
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
        if (context.checkSelfPermission(android.Manifest.permission.CALL_PHONE)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return Result(err("call_permission_missing"), false)
        }
        val response = withTimeoutOrNull(8_000L) {
            withContext(Dispatchers.Main) { sendUssd(chosen.subscriptionId, code) }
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
        // Repli universel : composer le code, le système affiche la réponse.
        return try {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(code)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            Result(
                JSONObject()
                    .put("status", "sent_system")
                    .put("sim", label)
                    .put("message", "L'opérateur n'a pas renvoyé de réponse capturable : le code a été composé, la réponse s'affiche dans le dialogue système.")
                    .toString(),
                true,
            )
        } catch (error: Exception) {
            Result(
                JSONObject()
                    .put("status", "no_response")
                    .put("sim", label)
                    .put("message", "Aucune réponse de l'opérateur (certains répondent par SMS).")
                    .toString(),
                true,
            )
        }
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

    private suspend fun blockNumber(args: JSONObject): Result {
        val address = args.optString("address").trim()
        if (address.isEmpty()) return Result(err("missing_address"), false)
        return try {
            block(Addresses.normalize(address), false)
            Result(ok("number_blocked", "address", address), true)
        } catch (error: Exception) {
            Result(err("block_failed"), true)
        }
    }

    private suspend fun draftReply(args: JSONObject): Result {
        val address = args.optString("address").trim()
        val body = args.optString("body")
        if (address.isEmpty() || body.isBlank()) return Result(err("missing_address_or_body"), false)
        val key = Addresses.key(listOf(address))
        val conversation = db.conversations().byKey(key) ?: db.conversations().byKey(Addresses.normalize(address))
            ?: return Result(err("conversation_not_found"), false)
        db.conversations().setDraft(conversation.id, body)
        return Result(ok("draft_saved", "title", conversation.title), false)
    }

    private suspend fun setFilterRule(args: JSONObject): Result {
        val field = args.optString("field").trim().lowercase(Locale.getDefault())
        val contains = args.optString("contains").trim()
        val category = args.optString("category").trim().uppercase(Locale.getDefault())
        if (field !in setOf("body", "sender", "subject") || contains.isEmpty() || category.isEmpty()) {
            return Result(err("invalid_rule"), false)
        }
        db.rules().insert(RuleEntity(field = field, contains = contains, category = category))
        return Result(ok("rule_added", "category", category), false)
    }

    private suspend fun rememberFact(args: JSONObject): Result {
        val content = args.optString("content").trim().take(300)
        if (content.isEmpty()) return Result(err("missing_content"), false)
        agentDb.facts().insert(AiFactEntity(content = content, createdAt = System.currentTimeMillis()))
        return Result(ok("fact_saved", "content", content), false)
    }

    /**
     * Recherche internet d'un numéro/adresse. Les recherches abouties
     * (candidat avec téléphone) alimentent la mémoire longue (RAG) :
     * la prochaine demande « appelle X » retrouve le numéro sans nouvelle
     * recherche — dédoublonnage par les 9 derniers chiffres.
     */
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
                    "Présente le meilleur candidat ; pour appeler, utilise call_number avec le numéro trouvé (confirmation obligatoire).",
                )
                .toString(),
            false,
        )
    }

    /**
     * Appel délégué à DualPhone (compte Telecom + écran d'appel de l'app
     * téléphone) via broadcast protégé par la permission signature : jamais
     * de sélecteur système. Repli : ouverture du composeur.
     */
    private suspend fun callNumber(args: JSONObject): Result {
        val number = args.optString("number").trim()
        if (number.isEmpty()) return Result(err("missing_number"), false)
        val digits = number.filter(Char::isDigit)
        if (digits in setOf("112", "14", "17", "15") || digits.length < 3) {
            return Result(err("emergency_or_invalid_number"), false)
        }
        val installed = runCatching {
            context.packageManager.getPackageInfo(DIALER_PACKAGE, 0)
        }.isSuccess
        return if (installed) {
            context.sendBroadcast(
                Intent("$DIALER_PACKAGE.action.PLACE_CALL")
                    .setPackage(DIALER_PACKAGE)
                    .putExtra("number", number)
                    .putExtra("name", args.optString("name")),
            )
            Result(
                JSONObject()
                    .put("status", "call_delegated")
                    .put("number", number)
                    .put("message", "L'appel est confié à DualPhone : l'écran d'appel va apparaître.")
                    .toString(),
                true,
            )
        } else {
            context.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            Result(
                JSONObject()
                    .put("status", "call_dialer_opened")
                    .put("number", number)
                    .put("message", "DualPhone est absent : le composeur est ouvert, l'utilisateur termine l'appel.")
                    .toString(),
                true,
            )
        }
    }

    private fun ok(status: String, key: String, value: String): String =
        JSONObject().put("status", status).put(key, value).toString()

    private fun err(code: String): String = JSONObject().put("error", code).toString()

    private companion object {
        const val TOOL_LIST_CONVERSATIONS = "list_conversations"
        const val TOOL_READ_THREAD = "read_thread"
        const val TOOL_SEARCH_MESSAGES = "search_messages"
        const val TOOL_CONTACTS_LOOKUP = "contacts_lookup"
        const val TOOL_GET_APP_STATE = "get_app_state"
        const val TOOL_SEND_SMS = "send_sms"
        const val TOOL_FIND_NUMBER = "find_number"
        const val TOOL_CALL_NUMBER = "call_number"
        const val TOOL_CHECK_CREDIT = "check_credit"
        const val TOOL_BLOCK_NUMBER = "block_number"
        const val TOOL_DRAFT_REPLY = "draft_reply"
        const val TOOL_SET_FILTER_RULE = "set_filter_rule"
        const val TOOL_REMEMBER_FACT = "remember_fact"
        const val MAX_RESULT_CHARS = 4_000
        const val DIALER_PACKAGE = "com.dualphone.app"
    }
}
