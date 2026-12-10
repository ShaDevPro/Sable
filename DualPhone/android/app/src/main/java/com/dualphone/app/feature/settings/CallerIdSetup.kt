package com.dualphone.app.feature.settings

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dualphone.app.BuildConfig
import com.dualphone.app.R
import com.dualphone.app.core.callerid.CallerIdSessionStore
import com.dualphone.app.core.callerid.OnlineCallerIdClient
import com.dualphone.app.core.prefs.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CallerIdSetupMessage {
    CODE_SENT, CODE_PENDING, CODE_DELIVERY_UNCONFIRMED, CONNECTED, NOT_CONFIGURED, RATE_LIMITED, REQUEST_FAILED, VERIFY_FAILED,
}

data class CallerIdSetupState(
    val serviceConfigured: Boolean = false,
    val enabled: Boolean = false,
    val connected: List<Boolean> = listOf(false, false),
    val challenges: Map<Int, String> = emptyMap(),
    val messages: Map<Int, CallerIdSetupMessage> = emptyMap(),
    val requestDiagnostics: Map<Int, String> = emptyMap(),
    val busySlot: Int? = null,
)

@HiltViewModel
class CallerIdSetupViewModel @Inject constructor(
    private val preferences: PreferencesRepository,
    private val client: OnlineCallerIdClient,
    private val sessions: CallerIdSessionStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(CallerIdSetupState())
    val state: StateFlow<CallerIdSetupState> = _state.asStateFlow()

    init {
        _state.update { it.copy(serviceConfigured = client.isConfigured) }
        viewModelScope.launch {
            preferences.onlineCallerIdEnabled.collect { enabled ->
                _state.update { it.copy(enabled = enabled) }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val connected = (0..1).map(sessions::hasSession)
            _state.update { it.copy(connected = connected) }
            if (connected.none { it }) preferences.setOnlineCallerIdEnabled(false)
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setOnlineCallerIdEnabled(enabled && _state.value.connected.any { it })
        }
    }

    fun requestCode(slot: Int, phoneNumber: String) {
        if (slot !in 0..1 || phoneNumber.isBlank() || _state.value.busySlot != null) return
        if (!client.isConfigured) {
            setMessage(slot, CallerIdSetupMessage.NOT_CONFIGURED)
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    busySlot = slot,
                    messages = it.messages - slot,
                    requestDiagnostics = it.requestDiagnostics - slot,
                )
            }
            try {
                val request = withContext(Dispatchers.IO) {
                    client.requestCode(phoneNumber, regionCode())
                }
                _state.update {
                    it.copy(
                        busySlot = null,
                        challenges = it.challenges + (slot to request.challenge),
                        messages = it.messages + (
                            slot to when {
                                request.pending -> CallerIdSetupMessage.CODE_PENDING
                                request.deliveryMethod == "sms" -> CallerIdSetupMessage.CODE_SENT
                                else -> CallerIdSetupMessage.CODE_DELIVERY_UNCONFIRMED
                            }
                        ),
                        requestDiagnostics = it.requestDiagnostics - slot,
                    )
                }
            } catch (error: Exception) {
                val diagnostic = error.message
                    ?.takeIf { it.matches(Regex("HTTP_\\d{3}(_[a-z0-9_]+)?")) }
                    ?: error.javaClass.simpleName
                android.util.Log.w("CallerIdSetup", "Code request failed: $diagnostic")
                _state.update {
                    it.copy(
                        busySlot = null,
                        messages = it.messages + (slot to messageFor(error, CallerIdSetupMessage.REQUEST_FAILED)),
                        requestDiagnostics = error.message
                            ?.takeIf { it.matches(Regex("HTTP_\\d{3}(_[a-z0-9_]+)?")) }
                            ?.let { diagnosticCode -> it.requestDiagnostics + (slot to diagnosticCode) }
                            ?: (it.requestDiagnostics - slot),
                    )
                }
            }
        }
    }

    fun verifyCode(slot: Int, code: String) {
        val challenge = _state.value.challenges[slot] ?: return
        if (slot !in 0..1 || !code.matches(Regex("^\\d{4,8}$")) || _state.value.busySlot != null) return
        viewModelScope.launch {
            _state.update { it.copy(busySlot = slot, messages = it.messages - slot) }
            try {
                val installationId = withContext(Dispatchers.IO) {
                    client.verifyCode(challenge, code)
                }
                withContext(Dispatchers.IO) { sessions.saveSession(slot, installationId) }
                preferences.setOnlineCallerIdEnabled(true)
                _state.update { current ->
                    current.copy(
                        busySlot = null,
                        connected = current.connected.mapIndexed { index, connected -> if (index == slot) true else connected },
                        challenges = current.challenges - slot,
                        messages = current.messages + (slot to CallerIdSetupMessage.CONNECTED),
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        busySlot = null,
                        messages = it.messages + (slot to messageFor(error, CallerIdSetupMessage.VERIFY_FAILED)),
                    )
                }
            }
        }
    }

    fun disconnect(slot: Int) {
        if (slot !in 0..1 || _state.value.busySlot != null) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                sessions.saveSession(slot, null)
                val connected = (0..1).map(sessions::hasSession)
                _state.update { it.copy(connected = connected, messages = it.messages - slot) }
                if (connected.none { it }) preferences.setOnlineCallerIdEnabled(false)
            } catch (error: Exception) {
                android.util.Log.w("CallerIdSetup", "Could not remove session: ${error.javaClass.simpleName}")
                setMessage(slot, CallerIdSetupMessage.REQUEST_FAILED)
            }
        }
    }

    private fun regionCode(): String {
        val simCountry = try {
            context.getSystemService(TelephonyManager::class.java)?.simCountryIso.orEmpty()
        } catch (_: SecurityException) {
            ""
        }
        return simCountry.takeIf { it.length == 2 }?.uppercase(Locale.ROOT)
            ?: Locale.getDefault().country.uppercase(Locale.ROOT)
    }

    private fun messageFor(error: Exception, fallback: CallerIdSetupMessage): CallerIdSetupMessage =
        when {
            !client.isConfigured -> CallerIdSetupMessage.NOT_CONFIGURED
            error.message == "HTTP_429" -> CallerIdSetupMessage.RATE_LIMITED
            else -> fallback
        }

    private fun setMessage(slot: Int, message: CallerIdSetupMessage) {
        _state.update { it.copy(messages = it.messages + (slot to message)) }
    }
}

@Composable
fun OnlineCallerIdSetupContent(
    modifier: Modifier = Modifier,
    showIntro: Boolean = true,
    scrollable: Boolean = true,
    viewModel: CallerIdSetupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var firstPhone by rememberSaveable { mutableStateOf("") }
    var secondPhone by rememberSaveable { mutableStateOf("") }
    var firstCode by rememberSaveable { mutableStateOf("") }
    var secondCode by rememberSaveable { mutableStateOf("") }
    val contentModifier = if (scrollable) {
        modifier.verticalScroll(rememberScrollState())
    } else {
        modifier
    }
    Column(
        contentModifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showIntro) {
            Text(stringResource(R.string.caller_id_setup_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!state.serviceConfigured) {
            Text(
                stringResource(R.string.caller_id_service_missing),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.caller_id_enable), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.caller_id_active_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = state.enabled,
                enabled = state.connected.any { it },
                onCheckedChange = viewModel::setEnabled,
            )
        }
        Text(stringResource(R.string.caller_id_privacy_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (BuildConfig.TRUECALLER_CLIENT_ID.isNotBlank()) TruecallerSdkTestCard()
        if (state.connected.none { it }) {
            Text(
                stringResource(R.string.caller_id_requires_verification),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        (0..1).forEach { slot ->
            val connected = state.connected.getOrElse(slot) { false }
            val challenge = state.challenges[slot]
            val phone = if (slot == 0) firstPhone else secondPhone
            val code = if (slot == 0) firstCode else secondCode
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(
                            Icons.Filled.SimCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(if (slot == 0) R.string.caller_id_sim_one else R.string.caller_id_sim_two),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    if (connected) {
                        Text(stringResource(R.string.caller_id_connected), color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = { viewModel.disconnect(slot) }, enabled = state.busySlot == null) {
                            Text(stringResource(R.string.caller_id_disconnect))
                        }
                    } else {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { value ->
                                if (slot == 0) firstPhone = value else secondPhone = value
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.caller_id_number_label)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        )
                        if (challenge == null) {
                            Button(
                                onClick = { viewModel.requestCode(slot, phone) },
                                enabled = state.busySlot == null && phone.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (state.busySlot == slot) CircularProgressIndicator()
                                else Text(stringResource(R.string.caller_id_send_code))
                            }
                        } else {
                            OutlinedTextField(
                                value = code,
                                onValueChange = { value ->
                                    if (value.length <= 8 && value.all(Char::isDigit)) {
                                        if (slot == 0) firstCode = value else secondCode = value
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.caller_id_code_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            Button(
                                onClick = { viewModel.verifyCode(slot, code) },
                                enabled = state.busySlot == null && code.length in 4..8,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (state.busySlot == slot) CircularProgressIndicator()
                                else Text(stringResource(R.string.caller_id_verify_code))
                            }
                        }
                    }
                    state.messages[slot]?.let { message ->
                        Text(
                            stringResource(
                                when (message) {
                                    CallerIdSetupMessage.CODE_SENT -> R.string.caller_id_code_sent
                                    CallerIdSetupMessage.CODE_PENDING -> R.string.caller_id_code_pending
                                    CallerIdSetupMessage.CODE_DELIVERY_UNCONFIRMED -> R.string.caller_id_code_delivery_unconfirmed
                                    CallerIdSetupMessage.CONNECTED -> R.string.caller_id_connected
                                    CallerIdSetupMessage.NOT_CONFIGURED -> R.string.caller_id_service_missing
                                    CallerIdSetupMessage.RATE_LIMITED -> R.string.caller_id_rate_limited
                                    CallerIdSetupMessage.REQUEST_FAILED -> R.string.caller_id_request_failed
                                    CallerIdSetupMessage.VERIFY_FAILED -> R.string.caller_id_verify_failed
                                },
                            ),
                            color = when (message) {
                                CallerIdSetupMessage.CONNECTED, CallerIdSetupMessage.CODE_SENT ->
                                    MaterialTheme.colorScheme.primary
                                CallerIdSetupMessage.CODE_PENDING, CallerIdSetupMessage.CODE_DELIVERY_UNCONFIRMED ->
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.error
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    state.requestDiagnostics[slot]?.let { diagnostic ->
                        Text(
                            stringResource(R.string.caller_id_request_diagnostic, diagnostic),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
