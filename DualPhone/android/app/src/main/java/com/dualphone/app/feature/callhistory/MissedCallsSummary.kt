package com.dualphone.app.feature.callhistory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualphone.app.R
import com.dualphone.app.agent.AgentClient
import com.dualphone.app.agent.AgentClientException
import com.dualphone.app.agent.AgentPrefsStore
import com.dualphone.app.core.common.CallKind
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.designsystem.DualButton
import com.dualphone.app.core.telecom.CallLogSource
import com.dualphone.app.core.contacts.PhoneIndexSource
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Fenêtre d'analyse du résumé : appels manqués des N derniers jours. */
private const val MISSED_DIGEST_WINDOW_DAYS = 14L
private const val DAY_MS = 24L * 60 * 60 * 1000
private const val MAX_DIGEST_LINES = 20

/** État du résumé IA des appels manqués. */
sealed interface MissedDigestState {
    data object Idle : MissedDigestState
    data object Loading : MissedDigestState
    data object Empty : MissedDigestState
    data class Ready(val text: String) : MissedDigestState
    data class Error(val code: String) : MissedDigestState
}

/** Entrée agrégée d'un appelant manqué, injectée dans le prompt structuré. */
internal data class MissedDigestItem(
    val name: String?,
    val number: String,
    val count: Int,
    val lastAt: Long,
)

/**
 * Chantier T4 : collecte les appels manqués récents (journal d'appels), construit
 * un prompt structuré (contact, nombre, périodes) et renvoie la réponse du
 * cerveau IA (/api/ai/agent) pour affichage dans une carte de l'historique.
 */
@HiltViewModel
class MissedCallsSummaryViewModel @Inject constructor(
    private val log: CallLogSource,
    private val index: PhoneIndexSource,
    private val agentPrefs: AgentPrefsStore,
    private val client: AgentClient,
) : ViewModel() {

    private val _state = MutableStateFlow<MissedDigestState>(MissedDigestState.Idle)
    val state: StateFlow<MissedDigestState> = _state.asStateFlow()

    fun summarize() {
        if (_state.value is MissedDigestState.Loading) return
        viewModelScope.launch {
            _state.value = MissedDigestState.Loading
            try {
                val items = collectMissed()
                if (items.isEmpty()) {
                    _state.value = MissedDigestState.Empty
                    return@launch
                }
                val reply = client.turn(
                    deviceId = agentPrefs.deviceId(),
                    system = buildSystemPrompt(),
                    messages = listOf("user" to buildUserPrompt(items)),
                    tools = emptyList(),
                ).reply.trim()
                _state.value = if (reply.isBlank()) {
                    MissedDigestState.Error("ai_empty")
                } else {
                    MissedDigestState.Ready(reply)
                }
            } catch (error: AgentClientException) {
                _state.value = MissedDigestState.Error(error.code)
            } catch (_: Exception) {
                _state.value = MissedDigestState.Error("ai_error")
            }
        }
    }

    private suspend fun collectMissed(): List<MissedDigestItem> {
        val now = System.currentTimeMillis()
        val cutoff = now - MISSED_DIGEST_WINDOW_DAYS * DAY_MS
        val entries = when (val resource = log.observe().first()) {
            is Resource.Ready -> resource.data
            else -> return emptyList()
        }
        val missed = entries
            .filter { it.kind == CallKind.MISSED && it.dateMillis >= cutoff }
            .sortedByDescending { it.dateMillis }
        if (missed.isEmpty()) return emptyList()

        val contactsByKey = index.observe().first().associateBy { entry ->
            PhoneNumbers.comparisonKey(entry.number).ifBlank { PhoneNumbers.digits(entry.number) }
        }
        return missed
            .groupBy { entry ->
                PhoneNumbers.comparisonKey(entry.number)
                    .ifBlank { PhoneNumbers.digits(entry.number) }
                    .ifBlank { "restricted:${entry.id}" }
            }
            .map { (key, group) ->
                val latest = group.first()
                val resolvedName = latest.name?.takeIf(String::isNotBlank)
                    ?: contactsByKey[key]?.name?.takeIf(String::isNotBlank)
                MissedDigestItem(
                    name = resolvedName,
                    number = latest.number,
                    count = group.size,
                    lastAt = latest.dateMillis,
                )
            }
            .sortedWith(compareByDescending<MissedDigestItem> { it.count }.thenByDescending { it.lastAt })
            .take(MAX_DIGEST_LINES)
    }

    private fun buildSystemPrompt(): String {
        val locale = Locale.getDefault().toLanguageTag().ifBlank { "fr" }
        return buildString {
            append("Tu es l'assistant intégré de DualPhone, l'application téléphone de cet appareil. ")
            append("L'utilisateur demande un résumé de ses appels manqués récents. ")
            append("Rédige un résumé court, clair et actionnable (3 à 6 phrases au maximum) : ")
            append("qui a appelé le plus souvent, à quels moments (période de la journée, jours) et une suggestion simple (par exemple rappeler en priorité la personne la plus insistante). ")
            append("N'invente aucune information : base-toi uniquement sur les données fournies. ")
            append("Réponds dans la langue de l'appareil (locale : $locale), sans listes à puces longues ni titres.")
        }
    }

    private fun buildUserPrompt(items: List<MissedDigestItem>): String = buildString {
        val dayFormat = SimpleDateFormat("EEEE d MMMM", Locale.getDefault())
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val total = items.sumOf { it.count }
        append("Appels manqués des $MISSED_DIGEST_WINDOW_DAYS derniers jours : $total au total, ${items.size} appelants différents.")
        append("\n\nDétail par appelant (nombre d'appels, dernier appel, périodes) :")
        items.forEach { item ->
            val who = item.name?.takeIf(String::isNotBlank)
                ?.let { "$it (${item.number})" }
                ?: item.number.ifBlank { "numéro masqué" }
            val hour = java.util.Calendar.getInstance().apply { timeInMillis = item.lastAt }
                .get(java.util.Calendar.HOUR_OF_DAY)
            val period = when (hour) {
                in 6..11 -> "matin"
                in 12..17 -> "après-midi"
                in 18..23 -> "soir"
                else -> "nuit"
            }
            append("\n- $who : ${item.count} appel(s), dernier le ${dayFormat.format(Date(item.lastAt))} à ${timeFormat.format(Date(item.lastAt))} ($period)")
        }
        append("\n\nRédige maintenant le résumé pour l'utilisateur.")
    }
}

/** Carte « Résumé des appels manqués » affichée au-dessus de l'historique filtré sur Manqués. */
@Composable
fun MissedSummaryCard(vm: MissedCallsSummaryViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Summarize,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.ai_summary_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            when (val value = state) {
                MissedDigestState.Idle -> {
                    Text(
                        stringResource(R.string.ai_summary_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    DualButton(stringResource(R.string.ai_summary_action)) { vm.summarize() }
                }
                MissedDigestState.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.ai_summary_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                MissedDigestState.Empty -> {
                    Text(
                        stringResource(R.string.ai_summary_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is MissedDigestState.Ready -> {
                    Text(
                        value.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { vm.summarize() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.ai_summary_regenerate))
                    }
                }
                is MissedDigestState.Error -> {
                    Text(
                        stringResource(
                            if (value.code == "ai_backend_not_configured") {
                                R.string.ai_summary_error_backend
                            } else {
                                R.string.ai_summary_error
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { vm.summarize() }) {
                        Icon(Icons.Filled.CallMissed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.ai_summary_retry))
                    }
                }
            }
        }
    }
}
