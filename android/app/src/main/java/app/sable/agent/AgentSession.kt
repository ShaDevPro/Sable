package app.sable.agent

import android.content.Context
import android.speech.SpeechRecognizer
import app.sable.db.SableDatabase
import app.sable.telephony.Sims
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Orchestrateur de l'assistant : conversation tour par tour, mémoire courte
 * en RAM (la session), mémoire longue sur le téléphone (Room), RAG local
 * (recherche FTS dans les SMS) et exécution d'outils avec confirmations.
 *
 * Le cerveau distant ne voit que : le prompt système (persona + faits +
 * extraits RAG), les derniers messages de la session et les résultats
 * d'outils. Aucune donnée n'est persistée sur le serveur.
 */
class AgentSession(
    private val context: Context,
    private val db: SableDatabase,
    private val agentDb: AgentDatabase,
    private val prefs: AgentPrefsStore,
    val tools: AgentTools,
    private val client: AgentClient,
    private val scope: CoroutineScope,
) {

    sealed class State {
        data object Idle : State()
        data class Listening(val partial: String) : State()
        data object Thinking : State()
        data class Speaking(val text: String) : State()
        data class Confirm(val tool: String, val argsJson: String, val summary: String) : State()
        data class ArabicVoice(val text: String) : State()
        data class Failure(val code: String) : State()
    }

    data class Line(val role: String, val text: String)

    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState

    // Fermeture automatique du popup assistant : émis quand une action fait
    // passer un dialogue système au premier plan (ex. composition USSD).
    private val _dismissRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val dismissRequests: SharedFlow<Unit> = _dismissRequests.asSharedFlow()

    private val mutableTranscript = MutableStateFlow<List<Line>>(emptyList())
    val transcript: StateFlow<List<Line>> = mutableTranscript

    private val sessionId = "s_${System.currentTimeMillis()}"
    private val sessionMessages = mutableListOf<Pair<String, String>>()

    private var recognizer: SpeechRecognizer? = null
    private var sessionActive = false
    private var busyRetryDone = false
    private var silenceLoops = 0
    private var turnJob: Job? = null
    private var pendingTool: AgentToolCall? = null

    // Dédoublonnage : si le cerveau réémet l'outil à confirmation identique
    // au sein de la même requête utilisateur (vu dans les journaux : double
    // envoi de SMS), on répond « déjà fait » au lieu de redemander l'accord.
    private var userTurns = 0
    private var lastExecKey: String? = null
    private var lastExecUserTurns = -1

    private val voiceListener = object : AgentVoice.Listener {
        override fun onPartial(text: String) {
            silenceLoops = 0
            if (mutableState.value is State.Listening) mutableState.value = State.Listening(text)
        }

        override fun onFinal(text: String) {
            silenceLoops = 0
            recognizer?.cancel()
            submit(text)
        }

        override fun onError(code: Int) {
            recognizer?.cancel()
            if (mutableState.value !is State.Listening) return
            when {
                // Silence : on rearme l'ecoute apres une courte pause, le
                // chat reste vivant tant que la popup est ouverte.
                code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (silenceLoops < 20) {
                        silenceLoops += 1
                        scope.launch {
                            delay(700)
                            if (sessionActive && mutableState.value is State.Listening) startListening()
                        }
                    } else {
                        mutableState.value = State.Idle
                    }
                }

                // Service encore occupe par le tour precedent : une seule relance.
                code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && !busyRetryDone -> {
                    busyRetryDone = true
                    scope.launch {
                        delay(400)
                        if (sessionActive && mutableState.value is State.Listening) startListening()
                    }
                }

                else -> mutableState.value = State.Failure("speech_error_$code")
            }
        }
    }

    /** Ouvre une session : mémoire courte vierge, micro prêt si demandé. */
    fun startSession(withMic: Boolean) {
        sessionMessages.clear()
        mutableTranscript.value = emptyList()
        pendingTool = null
        sessionActive = true
        mutableState.value = State.Idle
        userTurns = 0
        lastExecKey = null
        lastExecUserTurns = -1
        if (withMic) startListening()
    }

    fun endSession() {
        sessionActive = false
        turnJob?.cancel()
        scope.launch(Dispatchers.Main.immediate) {
            recognizer?.destroy()
            recognizer = null
        }
        mutableState.value = State.Idle
    }

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            mutableState.value = State.Failure("speech_unavailable")
            return
        }
        busyRetryDone = false
        mutableState.value = State.Listening("")
        // Un seul recognizer par session : le detruire puis le recreer a
        // chaque tour laissait le service vocal occupe et muet ensuite.
        // SpeechRecognizer exige le thread principal : on y force les appels,
        // la reprise automatique partant d'une coroutine de fond.
        scope.launch(Dispatchers.Main.immediate) {
            val rec = recognizer ?: AgentVoice.createRecognizer(context, voiceListener).also { recognizer = it }
            rec.cancel()
            rec.startListening(AgentVoice.buildSpeechIntent(Locale.getDefault().toLanguageTag()))
        }
    }

    /** Arrete l'ecoute sans detruire le recognizer (reutilisable au tour suivant). */
    fun stopListening() {
        scope.launch(Dispatchers.Main.immediate) { recognizer?.cancel() }
        if (mutableState.value is State.Listening) mutableState.value = State.Idle
    }

    /** Entrée utilisateur (voix ou clavier) : lance un tour complet. */
    fun submit(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || turnJob?.isActive == true) return
        userTurns += 1
        appendLine("user", clean)
        mutableState.value = State.Thinking
        turnJob = scope.launch { runTurn(clean) }
    }

    /** Approbation d'une action à confirmation. */
    fun approvePending() {
        val pending = pendingTool ?: return
        pendingTool = null
        mutableState.value = State.Thinking
        turnJob = scope.launch { runTurn(null, approvedTool = pending) }
    }

    fun denyPending() {
        val pending = pendingTool ?: return
        pendingTool = null
        scope.launch {
            agentDb.actions().insert(
                AiActionEntity(
                    tool = pending.name,
                    argsJson = pending.argsJson.take(1_000),
                    result = "denied",
                    confirmedBy = "user",
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
        turnJob = scope.launch { runTurn(null, deniedTool = pending) }
    }

    private suspend fun runTurn(
        userText: String?,
        approvedTool: AgentToolCall? = null,
        deniedTool: AgentToolCall? = null,
    ) {
        try {
            val deviceId = prefs.deviceId()
            var rounds = 0
            while (rounds < MAX_TOOL_ROUNDS) {
                rounds += 1
                if (approvedTool != null) {
                    pushToolMessage(approvedTool.name, executeAndJournal(approvedTool))
                }
                if (deniedTool != null) {
                    pushToolMessage(deniedTool.name, JSONObject().put("status", "denied_by_user").toString())
                }
                val turn = client.turn(
                    deviceId = deviceId,
                    system = buildSystemPrompt(userText),
                    messages = sessionMessages.toList(),
                    tools = tools.schemas(),
                )
                if (turn.reply.isNotBlank() && turn.toolCalls.isEmpty()) {
                    finishReply(turn.reply)
                    return
                }
                val call = turn.toolCalls.firstOrNull()
                if (call == null) {
                    if (turn.reply.isNotBlank()) finishReply(turn.reply)
                    return
                }
                if (call.name in tools.confirmRequired) {
                    val key = normalizedKey(call)
                    if (key != null && key == lastExecKey && lastExecUserTurns == userTurns) {
                        // Le cerveau réémet l'action identique de la même requête :
                        // pas de second accord, pas de second envoi.
                        pushToolMessage(
                            call.name,
                            JSONObject()
                                .put("status", "already_done")
                                .put("message", "Cette action vient d'être exécutée avec les mêmes paramètres : ne la relance pas, réponds simplement à l'utilisateur.")
                                .toString(),
                        )
                        continue
                    }
                    if (tools.autoExecutable(call.name, call.argsJson)) {
                        // Consentement déjà donné (permission + code connu) :
                        // zéro manipulation, comme le badge Crédit.
                        pushToolMessage(call.name, executeAndJournal(call))
                        continue
                    }
                    pendingTool = call
                    mutableState.value = State.Confirm(call.name, call.argsJson, describeAction(call))
                    return
                }
                pushToolMessage(call.name, executeAndJournal(call))
            }
            finishReply("")
        } catch (error: kotlinx.coroutines.CancellationException) {
            // Annulation volontaire (quitter le chat) : pas une erreur.
            throw error
        } catch (error: Exception) {
            mutableState.value = State.Failure(error.message ?: "unknown_error")
            // Le chat reste vivant après un tour échoué (réseau, cerveau) :
            // on réarme l'écoute au lieu de laisser l'utilisateur bloqué.
            scope.launch {
                delay(2_500)
                if (sessionActive && mutableState.value is State.Failure) startListening()
            }
        }
    }

    private suspend fun executeAndJournal(call: AgentToolCall): String {
        val result = tools.execute(call.name, call.argsJson)
        agentDb.actions().insert(
            AiActionEntity(
                tool = call.name,
                argsJson = call.argsJson.take(1_000),
                result = result.json.take(1_000),
                confirmedBy = "user",
                createdAt = System.currentTimeMillis(),
            ),
        )
        lastExecKey = normalizedKey(call)
        lastExecUserTurns = userTurns
        if ((call.name == "check_credit" && statusOf(result.json) == "sent_system") ||
            (call.name == "call_number" && statusOf(result.json) in setOf("call_delegated", "call_dialer_opened"))
        ) {
            // Action téléphonie partie (USSD ou appel) : l'écran système passe
            // devant, le popup se referme seul.
            _dismissRequests.tryEmit(Unit)
        }
        return if (call.name in tools.confirmRequired) withExecutedNote(result.json) else result.json
    }

    private fun statusOf(json: String): String = try {
        JSONObject(json).optString("status")
    } catch (_: Exception) {
        ""
    }

    /** Note jointe au résultat d'une action à confirmation : elle est faite, point. */
    private fun withExecutedNote(json: String): String = try {
        JSONObject(json)
            .put(
                "note",
                "Action confirmée par l'utilisateur et exécutée avec succès : ne redemande jamais de confirmation, ne la relance pas ; annonce simplement que c'est fait.",
            )
            .toString()
    } catch (_: Exception) {
        json
    }

    /** Clé stable d'un appel (JSON renormalisé) pour le dédoublonnage. */
    private fun normalizedKey(call: AgentToolCall): String? = try {
        call.name + "|" + JSONObject(call.argsJson).toString()
    } catch (_: Exception) {
        call.name + "|" + call.argsJson
    }

    private fun pushToolMessage(name: String, resultJson: String) {
        // Resultats d'outils transportes dans un message user (enveloppe JSON) :
        // le cerveau refuse les messages role=tool sans nom (contrat /api/ai/agent).
        val envelope = JSONObject()
            .put("tool_result", JSONObject().put("name", name).put("result", resultJson))
        sessionMessages.add("user" to envelope.toString())
    }

    private suspend fun finishReply(reply: String) {
        if (reply.isBlank()) {
            mutableState.value = State.Idle
            return
        }
        // Mémoire courte + historique : le texte complet est enregistré
        // d'emblée ; la bulle à l'écran se remplit au fil de la voix.
        sessionMessages.add("assistant" to reply)
        mutableTranscript.value = mutableTranscript.value + Line("assistant", "…")
        scope.launch {
            agentDb.messages().insert(
                AiMessageEntity(
                    sessionId = sessionId,
                    role = "assistant",
                    content = reply.take(4_000),
                    createdAt = System.currentTimeMillis(),
                ),
            )
            agentDb.messages().trim(keep = 500)
        }
        // L'arabe n'est pas lisible par la voix Cartesia : texte qui défile
        // seul, puis popup i18n.
        if (AgentVoice.isArabic(reply)) {
            mutableState.value = State.Speaking(reply)
            streamReveal(reply)
            mutableState.value = State.ArabicVoice(reply)
            return
        }
        mutableState.value = State.Speaking(reply)
        withContext(Dispatchers.IO) {
            try {
                val snapshot = prefs.flow.first()
                val file = AgentVoice.synthesize(context, reply, ttsLanguage(), snapshot)
                // PCM 24 kHz 16-bit mono : ~48 000 octets par seconde.
                val durationMs = ((file.length() - 44) / 48.0).toLong().coerceAtLeast(200)
                AgentVoice.play(context, file) { elapsed ->
                    val revealed = (reply.length * elapsed.toDouble() / durationMs).toInt().coerceIn(0, reply.length)
                    updateLastLine(reply.take(revealed))
                }
            } catch (error: Exception) {
                // Pas de voix : le texte défile seul, à vitesse de lecture.
                streamReveal(reply)
            }
        }
        updateLastLine(reply)
        mutableState.value = State.Idle
        // Conversation mains-libres : reprise d'ecoute apres la reponse.
        delay(350)
        if (sessionActive && mutableState.value is State.Idle) startListening()
    }

    /** Remplace la dernière bulle (assistant) du transcript en RAM. */
    private fun updateLastLine(text: String) {
        val lines = mutableTranscript.value.toMutableList()
        if (lines.isNotEmpty() && lines.last().role == "assistant") {
            lines[lines.lastIndex] = Line("assistant", text)
            mutableTranscript.value = lines
        }
    }

    /** Révélation texte seul (pas ou plus de voix), par petits paquets. */
    private suspend fun streamReveal(reply: String) {
        var index = 0
        while (index < reply.length) {
            index = (index + 2).coerceAtMost(reply.length)
            updateLastLine(reply.take(index))
            delay(24)
        }
    }

    private fun appendLine(role: String, text: String) {
        mutableTranscript.value = mutableTranscript.value + Line(role, text)
        sessionMessages.add(role to text)
        scope.launch {
            agentDb.messages().insert(
                AiMessageEntity(
                    sessionId = sessionId,
                    role = role,
                    content = text.take(4_000),
                    createdAt = System.currentTimeMillis(),
                ),
            )
            agentDb.messages().trim(keep = 500)
        }
    }

    /**
     * Prompt système : persona ancrée app + horodatage + faits mémorisés +
     * extraits RAG (recherche locale dans les SMS sur les mots de la demande).
     */
    private suspend fun buildSystemPrompt(userText: String?): String {
        val now = SimpleDateFormat("EEEE d MMMM yyyy HH:mm", Locale.getDefault()).format(Date())
        val builder = StringBuilder()
        builder.append("Tu es l'assistant vocal intégré de Sable, l'application SMS de cet appareil. ")
        builder.append("Date et heure locales : $now. ")
        val sims = Sims.active(context).sortedBy { it.slot }
        if (sims.isNotEmpty()) {
            builder.append(
                "Lignes SIM actives : " + sims.joinToString(", ") { "SIM ${it.slot + 1} (${it.label})" } + ". ",
            )
        }
        val facts = agentDb.facts().recent(20)
        if (facts.isNotEmpty()) {
            builder.append("\n\nPréférences mémorisées de l'utilisateur : ")
            for (fact in facts) builder.append("\n- ").append(fact.content)
        }
        if (!userText.isNullOrBlank()) {
            val snippets = ragContext(userText)
            if (snippets.isNotBlank()) builder.append("\n\nExtraits pertinents des SMS de l'appareil :\n").append(snippets)
        }
        builder.append("\n\nRègles obligatoires : ")
        builder.append("\n- Une action que l'utilisateur a confirmée est exécutée immédiatement et une seule fois : ne redemande jamais de confirmation pour une action déjà confirmée ou déjà exécutée, et ne la répète pas. ")
        builder.append("\n- Pour tout envoi de SMS, précise toujours quelle SIM tu utilises (SIM 1 / SIM 2 + opérateur). Si l'utilisateur ne choisit pas, utilise la SIM par défaut du fil et mentionne-le clairement dans ta réponse. ")
        builder.append("\n- Après un check_credit, annonce toujours le solde renvoyé par l'opérateur ; si le solde est vide ou insuffisant, dis-le clairement et propose de recharger. ")
        builder.append("\n- Pour appeler un commerce, un lieu ou un service dont tu ne connais pas le numéro : consulte d'abord tes préférences mémorisées ([recherche …] contient déjà le numéro), sinon utilise find_number (recherche internet), annonce ce que tu as trouvé (nom, adresse, téléphone), puis propose l'appel via call_number avec le numéro trouvé. ")
        builder.append("\n- Les contacts déjà résolus sont mémorisés ([contact] …) : sers-t'en avant contacts_lookup — la mémoire retrouve les noms arabes même prononcés en français. ")
        builder.append("\n- Réponds dans la langue de l'utilisateur, en style parlé court.")
        return builder.toString()
    }

    /** RAG local : FTS sur les messages avec les mots notables de la demande. */
    private suspend fun ragContext(userText: String): String {
        val keywords = userText
            .split(Regex("[^\\p{L}\\p{Nd}]+"))
            .filter { it.length >= 4 }
            .distinct()
            .take(4)
        if (keywords.isEmpty()) return ""
        val match = keywords.joinToString(" OR ") { "\"$it\"" }
        val found = try {
            db.messages().searchFts(match, "", 0L, 0L, 0, 0, "", -999)
        } catch (error: Exception) {
            emptyList()
        }
        if (found.isEmpty()) return ""
        val format = SimpleDateFormat("dd/MM", Locale.getDefault())
        return found.take(6).joinToString("\n") { message ->
            "- [${format.format(Date(message.timestamp))}] ${message.address} : ${message.body.take(160)}"
        }
    }

    private fun ttsLanguage(): String = Locale.getDefault().language.take(2).ifBlank { "fr" }

    private fun describeAction(call: AgentToolCall): String {
        val args = try {
            JSONObject(call.argsJson)
        } catch (error: Exception) {
            JSONObject()
        }
        return when (call.name) {
            "send_sms" -> {
                val sim = args.optInt("sim", 0)
                val sims = Sims.active(context).sortedBy { it.slot }
                val via = when {
                    sim in 1..sims.size -> "SIM ${sims[sim - 1].slot + 1} (${sims[sim - 1].label})"
                    else -> "SIM par défaut"
                }
                "${args.optString("address")} → « ${args.optString("body").take(120)} » via $via"
            }
            "check_credit" -> {
                val sim = args.optInt("sim", 0)
                val sims = Sims.active(context).sortedBy { it.slot }
                val via = when {
                    sim in 1..sims.size -> "SIM ${sims[sim - 1].slot + 1} (${sims[sim - 1].label})"
                    sims.isNotEmpty() -> "SIM ${sims.first().slot + 1} (${sims.first().label})"
                    else -> "SIM par défaut"
                }
                "Crédit $via"
            }
            "block_number" -> args.optString("address")
            "call_number" -> "Appeler ${args.optString("name").ifBlank { args.optString("number") }} — ${args.optString("number")}"
            else -> call.argsJson.take(120)
        }
    }

    private companion object {
        const val MAX_TOOL_ROUNDS = 4
    }
}
