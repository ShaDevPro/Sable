package com.dualphone.app.ui.assistant

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.dualphone.app.R
import com.dualphone.app.agent.AgentPrefs
import com.dualphone.app.agent.AgentSession
import com.dualphone.app.agent.AgentVoice
import com.dualphone.app.agent.AgentViewModel
import kotlinx.coroutines.launch
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Panneau assistant vocal de l'onglet dédié : même expérience que la popup
 * de Sable — sphère en fils réactive, conversation mains-libres enregistrée
 * en texte, cartes de confirmation (appel, blocage, crédit USSD payant),
 * réglages en bottom sheet. L'entrée est uniquement vocale. [onClose] est
 * appelé quand l'utilisateur quitte le chat (croix) — ferme la popup hôte.
 */
@Composable
fun AssistantPanel(viewModel: AgentViewModel = hiltViewModel(), onClose: (() -> Unit)? = null) {
    val context = LocalContext.current
    val session = viewModel.session
    val state by session.state.collectAsState()
    val transcript by session.transcript.collectAsState()
    val prefs by viewModel.prefs.flow.collectAsState(initial = AgentPrefs())
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var micGranted by remember {
        mutableStateOf(
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
        if (granted) session.startListening()
    }
    // La consultation de crédit passe par l'API téléphonie (CALL_PHONE) :
    // demandée au moment du consentement, jamais en amont.
    var callGranted by remember {
        mutableStateOf(
            context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var callLaunchPending by remember { mutableStateOf(false) }
    val callLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        callGranted = granted
        if (granted && callLaunchPending) session.approvePending()
        callLaunchPending = false
    }

    // Onglet : session ouverte à l'entrée, refermée à la sortie.
    LaunchedEffect(Unit) { session.startSession(withMic = micGranted) }
    DisposableEffect(Unit) {
        onDispose { session.endSession() }
    }
    // Appel lancé par l'assistant : le popup se referme tout seul.
    LaunchedEffect(session) {
        session.dismissRequests.collect {
            session.endSession()
            onClose?.invoke()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        // En-tête : titre + réglages.
        Row(verticalAlignment = Alignment.CenterVertically) {
            AiSparkIcon(size = 26.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.ai_popup_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            // Quitter le chat : stoppe la session (micro compris) et, dans la
            // popup hôte, referme la fenêtre — comme la croix de Sable.
            IconButton(onClick = {
                session.endSession()
                onClose?.invoke()
            }) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.ai_dismiss))
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.ai_settings_title))
            }
        }

        // Sphère vocale : héros du panneau ; se réduit pour que la carte de
        // consentement et l'en-tête (croix) restent toujours visibles.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            VoiceSphere(state = state)
        }

        // Derniers tours de parole, discrets.
        SessionTranscript(transcript)

        Spacer(Modifier.height(14.dp))

        // État courant, ou carte de confirmation en position décisionnelle.
        when (val current = state) {
            is AgentSession.State.Confirm -> ConfirmCard(
                tool = current.tool,
                summary = current.summary,
                onApprove = {
                    if (current.tool == "check_credit" && !callGranted) {
                        // Consentement donné : on demande la permission
                        // téléphonie puis on exécute si accordée.
                        callLaunchPending = true
                        callLauncher.launch(Manifest.permission.CALL_PHONE)
                    } else {
                        session.approvePending()
                    }
                },
                onDeny = { session.denyPending() },
            )
            else -> StatusLine(state)
        }

        Spacer(Modifier.height(14.dp))

        // Chat dynamique : l'écoute tourne en continu. Sans permission,
        // un seul bouton discret pour l'accorder.
        if (!micGranted) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Button(onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                    Text(stringResource(R.string.ai_mic_permission))
                }
            }
        }
    }

    // Popup i18n : la voix ne lit pas l'arabe (limitation Cartesia validée).
    if (state is AgentSession.State.ArabicVoice) {
        AlertDialog(
            onDismissRequest = { session.endSession(); session.startSession(withMic = micGranted) },
            title = { Text(stringResource(R.string.ai_arabic_voice_title)) },
            text = { Text(stringResource(R.string.ai_arabic_voice_message)) },
            confirmButton = {
                TextButton(onClick = { session.endSession(); session.startSession(withMic = micGranted) }) {
                    Text(stringResource(R.string.ai_arabic_voice_ok))
                }
            },
        )
    }

    // Kill switch : si l'assistant est désactivé depuis les réglages, on
    // ferme la session (l'onglet affiche son état vide).
    LaunchedEffect(prefs.agentEnabled) {
        if (!prefs.agentEnabled) session.endSession()
    }

    if (showSettings) {
        AssistantSettingsSheet(viewModel = viewModel, onDismiss = { showSettings = false })
    }
}

/**
 * Popup assistant plein écran pour les écrans sans onglet (page Contacts du
 * lanceur) : même panneau, présenté comme la popup de Sable (~90 % écran).
 */
@Composable
fun AssistantDialog(onDismiss: () -> Unit) {
    val viewModel: AgentViewModel = hiltViewModel()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp,
        ) {
            AssistantPanel(viewModel = viewModel, onClose = onDismiss)
        }
    }
}

@Composable
private fun StatusLine(state: AgentSession.State) {
    val text = when (state) {
        is AgentSession.State.Listening ->
            if (state.partial.isNotBlank()) "« ${state.partial}… »"
            else stringResource(R.string.ai_state_listening)
        is AgentSession.State.Thinking -> stringResource(R.string.ai_state_thinking)
        is AgentSession.State.Speaking -> stringResource(R.string.ai_state_speaking)
        is AgentSession.State.Failure ->
            if (state.code.startsWith("speech_error")) stringResource(R.string.ai_speech_failed)
            else stringResource(R.string.ai_error, state.code)
        else -> ""
    }
    if (text.isNotEmpty()) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (state is AgentSession.State.Failure) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Derniers tours de la conversation vocale, en texte. */
@Composable
private fun SessionTranscript(transcript: List<AgentSession.Line>) {
    if (transcript.isEmpty()) {
        Text(
            stringResource(R.string.ai_voice_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
        )
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 160.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            reverseLayout = true,
        ) {
            items(transcript.asReversed()) { line ->
                TranscriptBubble(line)
            }
        }
    }
}

/**
 * Sphère 3D Halio : treillis de Fibonacci à double coque (336 particules),
 * projection perspective, tri en profondeur, couronne d'égaliseur 48 barres.
 * View native encapsulée via AndroidView, pilotée par l'état de session et
 * le niveau micro RMS (AgentVoice.rmsLevel).
 */
@Composable
private fun VoiceSphere(state: AgentSession.State) {
    val voiceState = when (state) {
        is AgentSession.State.Listening -> VoiceState.Listening
        is AgentSession.State.ArabicVoice -> VoiceState.Listening
        is AgentSession.State.Thinking -> VoiceState.Searching
        is AgentSession.State.Speaking -> VoiceState.AiSpeaking
        is AgentSession.State.Failure -> VoiceState.Error
        else -> VoiceState.Idle
    }
    var sphere by remember { mutableStateOf<ParticleSphereView?>(null) }
    AndroidView(
        modifier = Modifier.size(240.dp),
        factory = { context ->
            ParticleSphereView(context).apply {
                setPalette(ParticleSphereView.PALETTE_SABLE)
                setState(voiceState)
            }.also { sphere = it }
        },
        update = { it.setState(voiceState) },
    )
    LaunchedEffect(sphere) {
        sphere?.let { view ->
            AgentVoice.rmsLevel.collect { level -> view.setAudioLevel(level) }
        }
    }
}

@Composable
private fun TranscriptBubble(line: AgentSession.Line) {
    val isUser = line.role == "user"
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Text(
                line.text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun ConfirmCard(tool: String, summary: String, onApprove: () -> Unit, onDeny: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                stringResource(
                    when (tool) {
                        "place_call" -> R.string.ai_confirm_call
                        "block_number" -> R.string.ai_confirm_block
                        "check_credit" -> R.string.ai_confirm_credit
                        else -> R.string.ai_confirm_other
                    },
                    summary,
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onApprove) { Text(stringResource(R.string.ai_confirm_approve)) }
                OutlinedButton(onClick = onDeny) { Text(stringResource(R.string.ai_confirm_deny)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssistantSettingsSheet(viewModel: AgentViewModel, onDismiss: () -> Unit) {
    val prefs by viewModel.prefs.flow.collectAsState(initial = AgentPrefs())
    val journal by viewModel.db.actions().observe(50).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var keyInput by remember(prefs.personalKey) { mutableStateOf(prefs.personalKey) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
        ) {
            Text(stringResource(R.string.ai_settings_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ai_settings_kill), modifier = Modifier.weight(1f))
                Switch(
                    checked = prefs.agentEnabled,
                    onCheckedChange = { enabled -> scope.launch { viewModel.prefs.setAgentEnabled(enabled) } },
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.ai_settings_key_label), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { scope.launch { viewModel.prefs.setPersonalKey(keyInput) } }) {
                    Text(stringResource(R.string.ai_settings_key_save))
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.ai_settings_journal), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.height(220.dp)) {
                if (journal.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.ai_journal_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(journal) { action ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(
                            action.tool,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            action.argsJson.take(80),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
