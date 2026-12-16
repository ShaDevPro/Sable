package com.dualphone.app.feature.phone

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualphone.app.R
import com.dualphone.app.core.common.SimLine
import com.dualphone.app.core.permissions.granted
import com.dualphone.app.core.prefs.CarrierServiceStore
import com.dualphone.app.core.telecom.ServiceCodeResult
import com.dualphone.app.core.telecom.TelecomGateway
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** SIM active + code de consultation du crédit qui lui est associé. */
data class CreditSim(
    val line: SimLine,
    val code: String?,
)

/** États du flux « badge Crédit » : réglage → choix de SIM → consultation. */
sealed interface CreditState {
    data object Idle : CreditState
    data class Setup(val sims: List<CreditSim>) : CreditState

    /** Réouverture du réglage pour modifier des codes déjà enregistrés. */
    data class Editing(val sims: List<CreditSim>) : CreditState
    data class Picking(val sims: List<CreditSim>) : CreditState
    data class Loading(val sim: CreditSim) : CreditState
    data class Response(val sim: CreditSim, val text: String) : CreditState

    /** Pas de réponse USSD : l'opérateur répond probablement par SMS (ex. Mobilis). */
    data class NoResponse(val sim: CreditSim) : CreditState
}

@HiltViewModel
class CreditViewModel @Inject constructor(
    private val gateway: TelecomGateway,
    private val store: CarrierServiceStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _state = MutableStateFlow<CreditState>(CreditState.Idle)
    val state: StateFlow<CreditState> = _state

    private var consultJob: Job? = null

    /** Appui sur le badge : réglage au premier usage, sinon choix de SIM. */
    fun onBadgeClick() {
        consultJob?.cancel()
        viewModelScope.launch {
            val prefs = store.prefs.first()
            val sims = gateway.simLines().filter { it.active }.map { line ->
                CreditSim(line, store.creditCode(prefs, line.subscriptionId))
            }
            if (sims.isEmpty()) {
                context.toast(context.getString(R.string.svc_none))
                return@launch
            }
            _state.value = if (sims.all { !it.code.isNullOrBlank() }) {
                CreditState.Picking(sims)
            } else {
                CreditState.Setup(sims)
            }
        }
    }

    /** Enregistre les codes saisis une fois pour toutes, puis referme. */
    fun save(codes: Map<Int, String>) {
        viewModelScope.launch {
            codes.forEach { (subId, code) -> store.setCreditCode(subId, code) }
            _state.value = CreditState.Idle
        }
    }

    /** Réouvre le réglage, champs pré-remplis, pour modifier les codes USSD. */
    fun editCodes() {
        consultJob?.cancel()
        viewModelScope.launch {
            val prefs = store.prefs.first()
            val sims = gateway.simLines().filter { it.active }.map { line ->
                CreditSim(line, store.creditCode(prefs, line.subscriptionId))
            }
            if (sims.isNotEmpty()) _state.value = CreditState.Editing(sims)
        }
    }

    /** Choix de la SIM à consulter : réponse USSD via TelephonyManager, popup premium. */
    fun pick(sim: CreditSim) {
        val code = sim.code ?: return
        if (!context.granted(Manifest.permission.CALL_PHONE)) {
            // Repli : envoi via Telecom, le système affichera son dialogue natif.
            gateway.sendServiceCode(code, sim.line.subscriptionId)
            context.toast(context.getString(R.string.credit_sent_system))
            _state.value = CreditState.Idle
            return
        }
        _state.value = CreditState.Loading(sim)
        consultJob = viewModelScope.launch {
            // 1) Tentative premium : capture de la réponse via TelephonyManager.
            // Délai court : sur certains ROM OEM (Oplus, Samsung…) sendUssdRequest
            // ne rappelle jamais ; inutile de faire patienter l'utilisateur 12 s.
            val response = withTimeoutOrNull(8_000L) { sendUssd(sim.line.subscriptionId, code) }
            if (!response.isNullOrBlank()) {
                _state.value = CreditState.Response(sim, response)
                return@launch
            }
            // 2) Repli universel : envoi via Telecom, le système traite le code
            // et affiche SON dialogue natif avec la réponse de l'opérateur.
            val outcome = gateway.sendServiceCode(code, sim.line.subscriptionId)
            if (outcome == ServiceCodeResult.Placed) {
                context.toast(context.getString(R.string.credit_sent_system))
                _state.value = CreditState.Idle
            } else {
                // Ni réponse USSD, ni envoi Telecom (permission/réseau) :
                // explication SMS (ex. Mobilis) + vérification du code.
                _state.value = CreditState.NoResponse(sim)
            }
        }
    }

    fun dismiss() {
        consultJob?.cancel()
        consultJob = null
        _state.value = CreditState.Idle
    }

    /**
     * Envoi USSD avec capture de la réponse (API 26+, permission CALL_PHONE).
     * Réinitialise proprement la continuation si la callback arrive deux fois.
     */
    private suspend fun sendUssd(subscriptionId: Int, code: String): String? =
        suspendCancellableCoroutine { cont ->
            fun resumeOnce(value: String?) {
                if (cont.isActive) cont.resume(value) {}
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
            } catch (e: SecurityException) {
                resumeOnce(null)
            } catch (e: Exception) {
                resumeOnce(null)
            }
        }
}

/**
 * Badge premium « Crédit » du header + les trois popups du flux :
 * réglage des codes (une fois), choix de SIM (universel), résultat opérateur.
 */
@Composable
fun CreditBadgeHost(vm: CreditViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .clickable { vm.onBadgeClick() }
            .background(
                Brush.horizontalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary,
                    ),
                ),
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // onPrimary suit le thème : blanc sur encre en clair, encre sur papier en sombre.
        val onBadge = MaterialTheme.colorScheme.onPrimary
        Icon(
            Icons.Filled.Paid,
            contentDescription = null,
            tint = onBadge,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.credit_badge),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = onBadge,
        )
    }

    when (val s = state) {
        is CreditState.Setup -> SetupDialog(
            sims = s.sims,
            title = stringResource(R.string.credit_setup_title),
            onSave = vm::save,
            onDismiss = vm::dismiss,
        )

        is CreditState.Editing -> SetupDialog(
            sims = s.sims,
            title = stringResource(R.string.credit_edit_title),
            onSave = vm::save,
            onDismiss = vm::dismiss,
        )

        is CreditState.Picking -> SimPickerDialog(
            number = "",
            lines = s.sims.map { it.line },
            onPick = { line ->
                vm.pick(s.sims.first { it.line.subscriptionId == line.subscriptionId })
            },
            onDismiss = vm::dismiss,
            titleRes = R.string.credit_pick_title,
            rowIcon = Icons.Filled.Paid,
            footer = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable { vm.editCodes() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        stringResource(R.string.credit_edit_codes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
        )

        is CreditState.Loading -> AlertDialog(
            onDismissRequest = vm::dismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
                    Text(
                        stringResource(R.string.svc_querying),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = vm::dismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )

        is CreditState.Response -> ResponseDialog(
            sim = s.sim,
            response = s.text,
            onDismiss = vm::dismiss,
        )

        is CreditState.NoResponse -> AlertDialog(
            onDismissRequest = vm::dismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        stringResource(R.string.credit_no_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        simLabel(s.sim.line),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.credit_sms_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = vm::dismiss) { Text(stringResource(R.string.action_cancel)) }
            },
            dismissButton = {
                TextButton(onClick = vm::editCodes) {
                    Text(stringResource(R.string.credit_edit_codes))
                }
            },
        )

        CreditState.Idle -> Unit
    }
}

/** Réglage unique : un champ code USSD par SIM, avec le nom de son opérateur. */
@Composable
private fun SetupDialog(
    sims: List<CreditSim>,
    title: String,
    onSave: (Map<Int, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    // Pré-rempli avec les codes existants : en édition, on ne retape que ce qui change.
    var codes by remember(sims) {
        mutableStateOf(
            sims.mapNotNull { sim -> sim.code?.let { code -> sim.line.subscriptionId to code } }.toMap(),
        )
    }
    val scheme = MaterialTheme.colorScheme
    val valid = sims.all { sim -> (codes[sim.line.subscriptionId] ?: "").trim().isNotBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = scheme.surfaceContainer,
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.credit_setup_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                sims.forEachIndexed { index, sim ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(scheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    (index + 1).toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                simLabel(sim.line),
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedTextField(
                            value = codes[sim.line.subscriptionId] ?: "",
                            onValueChange = { value ->
                                codes = codes + (sim.line.subscriptionId to value)
                            },
                            singleLine = true,
                            label = { Text(stringResource(R.string.credit_code_hint)) },
                            placeholder = { Text("*100#") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(codes) }) {
                Text(stringResource(R.string.credit_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** Réponse de l'opérateur : texte scrollable + copie en un appui. */
@Composable
private fun ResponseDialog(
    sim: CreditSim,
    response: String,
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = scheme.surfaceContainer,
        title = {
            Column {
                Text(
                    sim.line.carrier.ifBlank { "SIM ${(sim.line.slotIndex + 1)}" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    simLabel(sim.line),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.credit_response_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        response,
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurface,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        dismissButton = {
            TextButton(onClick = { context.copyPlain(response) }) {
                Text(stringResource(R.string.credit_copy))
            }
        },
    )
}
