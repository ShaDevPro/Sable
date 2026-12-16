package com.dualphone.app.feature.settings

import android.content.Intent
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneForwarded
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualphone.app.R
import com.dualphone.app.core.prefs.CallerIdMode
import com.dualphone.app.core.prefs.CarrierServiceStore
import com.dualphone.app.core.common.SimLine
import com.dualphone.app.core.telecom.CallForwardRule
import com.dualphone.app.core.telecom.CallerIdCodes
import com.dualphone.app.core.telecom.CallWaitingCodes
import com.dualphone.app.core.telecom.ServiceCodeResult
import com.dualphone.app.core.telecom.TelecomGateway
import com.dualphone.app.feature.phone.CopyrightFooter
import com.dualphone.app.feature.phone.simLabel
import com.dualphone.app.feature.phone.toast
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Services opérateur par SIM (parité Google Phone) : appel en attente,
 * renvoi d'appel (4 règles), présentation du numéro, messagerie vocale,
 * verrouillage SIM. Chaque envoi de code est explicite (action utilisateur) ;
 * l'état affiché est le dernier état commandé, persisté par SIM.
 */
@HiltViewModel
class CarrierServicesViewModel @Inject constructor(
    private val gateway: TelecomGateway,
) : ViewModel() {

    private val _sims = MutableStateFlow<List<SimLine>>(emptyList())
    val sims: StateFlow<List<SimLine>> = _sims

    init {
        viewModelScope.launch {
            _sims.value = gateway.simLines().filter { it.active }
        }
    }
}

/** État local de l'écran services d'une SIM. */
data class CarrierSimState(
    val line: SimLine? = null,
    val callWaiting: Boolean? = null,
    val callerId: CallerIdMode? = null,
    val forwards: Map<CallForwardRule, String?> = emptyMap(),
    val voicemail: String? = null,
    val busy: Boolean = false,
)

@HiltViewModel
class CarrierSimViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val gateway: TelecomGateway,
    private val store: CarrierServiceStore,
    @ApplicationContext private val context: android.content.Context,
) : ViewModel() {

    private val subId: Int = savedStateHandle.get<String>("subId")?.toIntOrNull() ?: -1

    private val _state = MutableStateFlow(CarrierSimState())
    val state: StateFlow<CarrierSimState> = _state

    init {
        viewModelScope.launch {
            val all = store.prefs.first()
            _state.value = CarrierSimState(
                line = gateway.simLines().firstOrNull { it.subscriptionId == subId },
                callWaiting = store.callWaiting(all, subId),
                callerId = store.callerId(all, subId),
                forwards = CallForwardRule.entries.associateWith { rule -> store.forward(all, subId, rule) },
                voicemail = gateway.voiceMailNumber(subId),
            )
        }
    }

    /** Envoi générique : toast d'attente, code MMI, puis commit si accepté. */
    private fun execute(code: String, successToast: Int? = null, commit: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            context.toast(context.getString(R.string.svc_updating))
            val outcome = gateway.sendServiceCode(code, subId)
            if (outcome == ServiceCodeResult.Placed) {
                commit()
                successToast?.let { context.toast(context.getString(it)) }
            } else {
                // PermissionRequired ou Failed : réseau injoignable / permission absente.
                context.toast(context.getString(R.string.svc_error))
            }
            _state.update { it.copy(busy = false) }
        }
    }

    fun setCallWaiting(enabled: Boolean) = execute(
        if (enabled) CallWaitingCodes.ENABLE else CallWaitingCodes.DISABLE,
    ) {
        store.setCallWaiting(subId, enabled)
        _state.update { it.copy(callWaiting = enabled) }
    }

    fun setCallerId(mode: CallerIdMode) = execute(
        if (mode == CallerIdMode.HIDE) CallerIdCodes.HIDE else CallerIdCodes.SHOW,
    ) {
        store.setCallerId(subId, mode)
        _state.update { it.copy(callerId = mode) }
    }

    fun setForward(rule: CallForwardRule, number: String?) = execute(
        if (number.isNullOrBlank()) rule.disableCode() else rule.enableCode(number),
    ) {
        store.setForward(subId, rule, number)
        _state.update { s -> s.copy(forwards = s.forwards + (rule to number?.trim()?.takeIf(String::isNotBlank))) }
    }

    fun resetForwards() = execute(
        CallForwardRule.RESET_ALL,
        successToast = R.string.svc_fwd_reset_done,
    ) {
        store.clearForwards(subId)
        _state.update { s -> s.copy(forwards = CallForwardRule.entries.associateWith { null }) }
    }

    fun openVoicemailSettings() {
        val intent = Intent(TelephonyManager.ACTION_CONFIGURE_VOICEMAIL)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    fun openSimLockSettings() {
        runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

// ---------------------------------------------------------------- Écran 1 : choix de SIM

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarrierServicesScreen(
    onBack: () -> Unit,
    onOpen: (Int) -> Unit,
    vm: CarrierServicesViewModel = hiltViewModel(),
) {
    val sims by vm.sims.collectAsStateWithLifecycle()

    // Une seule SIM active → accéder directement à ses services.
    LaunchedEffect(sims) {
        if (sims.size == 1) onOpen(sims.first().subscriptionId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.svc_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.svc_desc_pick),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                if (sims.isEmpty()) {
                    SvcCard {
                        SvcItem(
                            title = stringResource(R.string.svc_none),
                            icon = Icons.Filled.SimCard,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    SvcCard {
                        sims.forEachIndexed { index, line ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                )
                            }
                            SvcItem(
                                title = "SIM ${line.slotIndex + 1} · ${line.carrier}",
                                subtitle = line.number?.takeIf(String::isNotBlank) ?: line.displayName,
                                icon = Icons.Filled.SimCard,
                                iconTint = if (index == 0) Color(0xFFF57C00) else Color(0xFF1565C0),
                                onClick = { onOpen(line.subscriptionId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Écran 2 : services d'une SIM

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarrierSimScreen(
    onBack: () -> Unit,
    vm: CarrierSimViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    var forwardDialog by remember { mutableStateOf<CallForwardRule?>(null) }
    var callerIdDialog by remember { mutableStateOf(false) }

    val busy = state.busy

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.svc_title), fontWeight = FontWeight.Bold)
                        state.line?.let { line ->
                            Text(
                                simLabel(line),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // --- Appel en attente
            item {
                SvcCard {
                    SvcCardHeader(
                        title = stringResource(R.string.svc_wait_title),
                        icon = Icons.Filled.PhoneInTalk,
                        tint = Color(0xFF2E7D32),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                    SvcItem(
                        title = stringResource(R.string.svc_wait_title),
                        subtitle = when (state.callWaiting) {
                            true -> stringResource(R.string.svc_wait_enabled)
                            false -> stringResource(R.string.svc_wait_disabled)
                            null -> stringResource(R.string.svc_network_default)
                        },
                        icon = Icons.Filled.PhoneInTalk,
                        iconTint = Color(0xFF2E7D32),
                        trailing = {
                            Switch(
                                checked = state.callWaiting == true,
                                onCheckedChange = { vm.setCallWaiting(it) },
                                enabled = !busy,
                            )
                        },
                    )
                    Text(
                        stringResource(R.string.svc_wait_desc),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // --- Renvoi d'appel
            item {
                SvcCard {
                    SvcCardHeader(
                        title = stringResource(R.string.svc_fwd_title),
                        icon = Icons.Filled.PhoneForwarded,
                        tint = Color(0xFF1565C0),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                    val rules = listOf(
                        CallForwardRule.ALWAYS to R.string.svc_fwd_always,
                        CallForwardRule.BUSY to R.string.svc_fwd_busy,
                        CallForwardRule.UNANSWERED to R.string.svc_fwd_unanswered,
                        CallForwardRule.UNREACHABLE to R.string.svc_fwd_unreachable,
                    )
                    rules.forEachIndexed { index, (rule, labelRes) ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                            )
                        }
                        val number = state.forwards[rule]
                        SvcItem(
                            title = stringResource(labelRes),
                            subtitle = if (number != null) {
                                stringResource(R.string.svc_fwd_active_to, number)
                            } else {
                                stringResource(R.string.svc_fwd_off)
                            },
                            icon = Icons.Filled.PhoneForwarded,
                            iconTint = Color(0xFF1565C0),
                            subtitleColor = if (number != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            onClick = if (busy) null else {
                                { forwardDialog = rule }
                            },
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                    SvcItem(
                        title = stringResource(R.string.svc_fwd_reset),
                        icon = Icons.Filled.PhoneForwarded,
                        iconTint = Color(0xFFC62828),
                        onClick = if (busy) null else {
                            { vm.resetForwards() }
                        },
                    )
                }
            }

            // --- Présentation du numéro
            item {
                SvcCard {
                    SvcCardHeader(
                        title = stringResource(R.string.svc_cid_title),
                        icon = Icons.Filled.Visibility,
                        tint = Color(0xFF6A1B9A),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                    SvcItem(
                        title = stringResource(R.string.svc_cid_title),
                        subtitle = when (state.callerId) {
                            CallerIdMode.SHOW -> stringResource(R.string.svc_cid_show)
                            CallerIdMode.HIDE -> stringResource(R.string.svc_cid_hide)
                            null -> stringResource(R.string.svc_network_default)
                        },
                        icon = Icons.Filled.Visibility,
                        iconTint = Color(0xFF6A1B9A),
                        onClick = if (busy) null else {
                            { callerIdDialog = true }
                        },
                    )
                }
            }

            // --- Messagerie vocale
            item {
                SvcCard {
                    SvcCardHeader(
                        title = stringResource(R.string.svc_vm_title),
                        icon = Icons.Filled.Voicemail,
                        tint = Color(0xFF673AB7),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                    SvcItem(
                        title = stringResource(R.string.svc_vm_number),
                        subtitle = state.voicemail?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.svc_vm_missing),
                        icon = Icons.Filled.Voicemail,
                        iconTint = Color(0xFF673AB7),
                        onClick = { vm.openVoicemailSettings() },
                    )
                    SvcItem(
                        title = stringResource(R.string.svc_vm_edit),
                        subtitle = stringResource(R.string.svc_vm_number_desc),
                        icon = Icons.Filled.Edit,
                        iconTint = Color(0xFF8E24AA),
                        onClick = { vm.openVoicemailSettings() },
                    )
                }
            }

            // --- Verrouillage SIM
            item {
                SvcCard {
                    SvcCardHeader(
                        title = stringResource(R.string.svc_pin_title),
                        icon = Icons.Filled.Lock,
                        tint = Color(0xFF455A64),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                    SvcItem(
                        title = stringResource(R.string.svc_pin_manage),
                        subtitle = stringResource(R.string.svc_pin_hint),
                        icon = Icons.Filled.Lock,
                        iconTint = Color(0xFF455A64),
                        onClick = { vm.openSimLockSettings() },
                    )
                }
            }
        }
    }

    // Boîte de dialogue : activer / modifier / désactiver un renvoi.
    forwardDialog?.let { rule ->
        ForwardDialog(
            rule = rule,
            currentNumber = state.forwards[rule],
            busy = busy,
            onConfirm = { number ->
                vm.setForward(rule, number)
                forwardDialog = null
            },
            onDismiss = { forwardDialog = null },
        )
    }

    // Boîte de dialogue : présentation du numéro.
    if (callerIdDialog) {
        AlertDialog(
            onDismissRequest = { callerIdDialog = false },
            title = { Text(stringResource(R.string.svc_cid_title)) },
            text = { Text(stringResource(R.string.svc_cid_desc)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.setCallerId(CallerIdMode.SHOW)
                    callerIdDialog = false
                }) { Text(stringResource(R.string.svc_cid_show)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        vm.setCallerId(CallerIdMode.HIDE)
                        callerIdDialog = false
                    }) { Text(stringResource(R.string.svc_cid_hide)) }
                    TextButton(onClick = { callerIdDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            },
        )
    }
}

/** Saisie du numéro de renvoi : activer, modifier ou désactiver la règle. */
@Composable
private fun ForwardDialog(
    rule: CallForwardRule,
    currentNumber: String?,
    busy: Boolean,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var number by remember(rule) { mutableStateOf(currentNumber.orEmpty()) }
    val label = when (rule) {
        CallForwardRule.ALWAYS -> stringResource(R.string.svc_fwd_always)
        CallForwardRule.BUSY -> stringResource(R.string.svc_fwd_busy)
        CallForwardRule.UNANSWERED -> stringResource(R.string.svc_fwd_unanswered)
        CallForwardRule.UNREACHABLE -> stringResource(R.string.svc_fwd_unreachable)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Column {
                Text(stringResource(R.string.svc_fwd_desc), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.svc_fwd_number_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && number.isNotBlank(),
                onClick = { onConfirm(number.trim()) },
            ) { Text(stringResource(R.string.svc_fwd_enable)) }
        },
        dismissButton = {
            Row {
                if (currentNumber != null) {
                    TextButton(
                        enabled = !busy,
                        onClick = { onConfirm(null) },
                    ) { Text(stringResource(R.string.svc_fwd_disable), color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

// ---------------------------------------------------------------- Composants (style Settings)

@Composable
private fun SvcCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(Modifier.padding(vertical = 6.dp), content = content)
    }
}

@Composable
private fun SvcCardHeader(title: String, icon: ImageVector, tint: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, modifier = Modifier.size(17.dp), tint = tint)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = tint,
        )
    }
}

@Composable
private fun SvcItem(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = iconTint)
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        } else if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
