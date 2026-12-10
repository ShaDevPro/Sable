package app.sable.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.sable.LocalGraph
import app.sable.R
import app.sable.data.callerIdRegionCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OnlineCallerIdSetupContent(
    modifier: Modifier = Modifier,
    showIntro: Boolean = true,
    scrollable: Boolean = true,
) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val enabled by graph.settings.onlineCallerIdEnabledFlow.collectAsState(initial = false)
    var connected by remember { mutableStateOf(listOf(false, false)) }
    var firstPhone by rememberSaveable { mutableStateOf("") }
    var secondPhone by rememberSaveable { mutableStateOf("") }
    var firstCode by rememberSaveable { mutableStateOf("") }
    var secondCode by rememberSaveable { mutableStateOf("") }
    var firstChallenge by rememberSaveable { mutableStateOf<String?>(null) }
    var secondChallenge by rememberSaveable { mutableStateOf<String?>(null) }
    var busySlot by remember { mutableStateOf<Int?>(null) }
    var messages by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var requestDiagnostics by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }

    LaunchedEffect(graph) {
        connected = (0..1).map { slot ->
            try {
                withContext(Dispatchers.IO) { graph.settings.onlineCallerIdSession(slot) != null }
            } catch (error: Exception) {
                android.util.Log.w("CallerIdSetup", "Could not read session: ${error.javaClass.simpleName}")
                false
            }
        }
        if (connected.none { it }) graph.settings.setOnlineCallerIdEnabled(false)
    }

    fun requestCode(slot: Int) {
        if (busySlot != null || !graph.onlineCallerId.isConfigured) {
            messages = messages + (slot to if (graph.onlineCallerId.isConfigured) R.string.caller_id_request_failed else R.string.caller_id_service_missing)
            return
        }
        val phone = if (slot == 0) firstPhone else secondPhone
        scope.launch {
            busySlot = slot
            messages = messages - slot
            requestDiagnostics = requestDiagnostics - slot
            try {
                val request = withContext(Dispatchers.IO) {
                    graph.onlineCallerId.requestCode(phone, callerIdRegionCode(graph.app))
                }
                if (slot == 0) firstChallenge = request.challenge else secondChallenge = request.challenge
                val message = when {
                    request.pending -> R.string.caller_id_code_pending
                    request.deliveryMethod == "sms" -> R.string.caller_id_code_sent
                    else -> R.string.caller_id_code_delivery_unconfirmed
                }
                messages = messages + (slot to message)
                requestDiagnostics = requestDiagnostics - slot
            } catch (error: Exception) {
                val diagnostic = error.message
                    ?.takeIf { it.matches(Regex("HTTP_\\d{3}(_[a-z0-9_]+)?")) }
                    ?: error.javaClass.simpleName
                android.util.Log.w("CallerIdSetup", "Code request failed: $diagnostic")
                requestDiagnostics = error.message
                    ?.takeIf { it.matches(Regex("HTTP_\\d{3}(_[a-z0-9_]+)?")) }
                    ?.let { requestDiagnostics + (slot to it) }
                    ?: (requestDiagnostics - slot)
                messages = messages + (
                    slot to if (error.message == "HTTP_429") R.string.caller_id_rate_limited
                    else R.string.caller_id_request_failed
                )
            } finally {
                busySlot = null
            }
        }
    }

    fun verifyCode(slot: Int) {
        if (busySlot != null) return
        val challenge = (if (slot == 0) firstChallenge else secondChallenge) ?: return
        val code = if (slot == 0) firstCode else secondCode
        scope.launch {
            busySlot = slot
            messages = messages - slot
            try {
                val installationId = withContext(Dispatchers.IO) {
                    graph.onlineCallerId.verifyCode(challenge, code)
                }
                withContext(Dispatchers.IO) {
                    graph.settings.saveOnlineCallerIdSession(slot, installationId)
                    graph.settings.setOnlineCallerIdEnabled(true)
                }
                connected = connected.mapIndexed { index, value -> if (index == slot) true else value }
                if (slot == 0) firstChallenge = null else secondChallenge = null
                messages = messages + (slot to R.string.caller_id_connected)
            } catch (error: Exception) {
                android.util.Log.w("CallerIdSetup", "Code verification failed: ${error.javaClass.simpleName}")
                messages = messages + (
                    slot to if (error.message == "HTTP_429") R.string.caller_id_rate_limited
                    else R.string.caller_id_verify_failed
                )
            } finally {
                busySlot = null
            }
        }
    }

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
        if (!graph.onlineCallerId.isConfigured) {
            Text(
                stringResource(R.string.caller_id_service_missing),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.caller_id_enable), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.caller_id_active_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                enabled = connected.any { it },
                onCheckedChange = { value -> scope.launch { graph.settings.setOnlineCallerIdEnabled(value) } },
            )
        }
        Text(
            stringResource(R.string.caller_id_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (connected.none { it }) {
            Text(
                stringResource(R.string.caller_id_requires_verification),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        (0..1).forEach { slot ->
            val isConnected = connected.getOrElse(slot) { false }
            val challenge = if (slot == 0) firstChallenge else secondChallenge
            val phone = if (slot == 0) firstPhone else secondPhone
            val code = if (slot == 0) firstCode else secondCode
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(
                            Icons.Filled.SimCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(if (slot == 0) R.string.caller_id_sim_one else R.string.caller_id_sim_two),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    if (isConnected) {
                        Text(stringResource(R.string.caller_id_connected), color = MaterialTheme.colorScheme.primary)
                        TextButton(
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    try {
                                        graph.settings.saveOnlineCallerIdSession(slot, null)
                                        val updated = (0..1).map { index ->
                                            if (index == slot) false
                                            else graph.settings.onlineCallerIdSession(index) != null
                                        }
                                        connected = updated
                                        if (updated.none { it }) graph.settings.setOnlineCallerIdEnabled(false)
                                    } catch (error: Exception) {
                                        android.util.Log.w("CallerIdSetup", "Could not remove session: ${error.javaClass.simpleName}")
                                        messages = messages + (slot to R.string.caller_id_request_failed)
                                    }
                                }
                            },
                            enabled = busySlot == null,
                        ) {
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
                                onClick = { requestCode(slot) },
                                enabled = busySlot == null && phone.isNotBlank() && graph.onlineCallerId.isConfigured,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (busySlot == slot) CircularProgressIndicator()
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
                                onClick = { verifyCode(slot) },
                                enabled = busySlot == null && code.length in 4..8,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (busySlot == slot) CircularProgressIndicator()
                                else Text(stringResource(R.string.caller_id_verify_code))
                            }
                        }
                    }
                    messages[slot]?.let { messageId ->
                        Text(
                            stringResource(messageId),
                            color = when (messageId) {
                                R.string.caller_id_connected, R.string.caller_id_code_sent ->
                                    MaterialTheme.colorScheme.primary
                                R.string.caller_id_code_pending, R.string.caller_id_code_delivery_unconfirmed ->
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.error
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    requestDiagnostics[slot]?.let { diagnostic ->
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
