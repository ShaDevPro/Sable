package com.dualphone.app.ui.assistant

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.dualphone.app.agent.AgentViewModel
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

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
 * Sphère en fils : méridiens et parallèles projetés en 3D, fils fins dont
 * l'éclat suit la profondeur (devant net, derrière évanescent). Elle
 * respire, ondule comme une voix qui parle et s'habille du dégradé de
 * l'étincelle. Canvas pur, aucune image, aucun remplissage opaque.
 */
@Composable
private fun VoiceSphere(state: AgentSession.State) {
    val phase = when (state) {
        is AgentSession.State.Listening -> "listen"
        is AgentSession.State.Thinking -> "think"
        is AgentSession.State.Speaking -> "speak"
        else -> "idle"
    }
    val transition = rememberInfiniteTransition(label = "sphere")
    val breath by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
        label = "breath",
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "spin",
    )
    val ripple by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
        label = "ripple",
    )

    val blue = androidx.compose.ui.graphics.Color(0xFF4285F4)
    val purple = androidx.compose.ui.graphics.Color(0xFF9B72CB)
    val coral = androidx.compose.ui.graphics.Color(0xFFD96570)

    val glow = when (phase) {
        "idle" -> 0.36f
        "listen" -> 0.62f
        "think" -> 0.74f
        else -> 0.95f
    }
    val waveDp = when (phase) {
        "idle" -> 0f
        "listen" -> 3f
        "think" -> 1.5f
        else -> 6.5f
    }
    val spinSpeedFactor = when (phase) {
        "listen" -> 1.4f
        "think" -> 1.8f
        "speak" -> 1.6f
        else -> 1f
    }

    androidx.compose.foundation.Canvas(modifier = Modifier.size(240.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val center = androidx.compose.ui.geometry.Offset(cx, cy)
        val radius = size.minDimension * 0.32f

        // Halo coloré derrière la cage de fils.
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(purple.copy(alpha = 0.14f + 0.22f * glow), androidx.compose.ui.graphics.Color.Transparent),
                center = center,
                radius = radius * 2f,
            ),
            radius = radius * 2f,
            center = center,
        )

        // Ondes d'écoute : anneaux qui s'élargissent vers l'extérieur.
        if (phase == "listen") {
            for (k in 0..1) {
                val p = (ripple + k * 0.5f) % 1f
                drawCircle(
                    color = blue.copy(alpha = (1f - p) * 0.30f),
                    radius = radius * (1f + 0.55f * p),
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        // Cœur lumineux discret au centre de la cage.
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f + 0.35f * glow),
                    androidx.compose.ui.graphics.Color.Transparent,
                ),
                center = center,
                radius = radius * 0.5f,
            ),
            radius = radius * 0.5f,
            center = center,
        )

        val rotation = Math.toRadians((spin * spinSpeedFactor).toDouble())
        val tilt = Math.toRadians(16.0 + 7.0 * breath)
        val wave = waveDp.dp.toPx()
        val segments = 64
        val cosRot = cos(rotation).toFloat()
        val sinRot = sin(rotation).toFloat()
        val cosTilt = cos(tilt).toFloat()
        val sinTilt = sin(tilt).toFloat()

        // Projette un point de la sphère unitaire (x, y, z) vers l'écran.
        // Retourne (sx, sy, profondeur -1..1) ; la voix fait vibrer le fil.
        fun project(x: Float, y: Float, z: Float, lonRadians: Float, latRadians: Float): Triple<Float, Float, Float> {
            val x1 = x * cosRot + z * sinRot
            val z1 = -x * sinRot + z * cosRot
            val y1 = y * cosTilt - z1 * sinTilt
            val z2 = y * sinTilt + z1 * cosTilt
            val perspective = 1f + 0.20f * z2
            var sx = cx + x1 * radius * perspective
            var sy = cy - y1 * radius * perspective
            if (wave > 0f) {
                val vibrate = wave * (0.5f + 0.5f * sin(3.2 * lonRadians + spin * 0.35 + latRadians * 1.2).toFloat())
                val dx = sx - cx
                val dy = sy - cy
                val dist = sqrt(dx * dx + dy * dy)
                if (dist > 1f) {
                    sx += dx / dist * vibrate
                    sy += dy / dist * vibrate
                }
            }
            return Triple(sx, sy, z2)
        }

        fun drawThread(points: List<Triple<Float, Float, Float>>, color: androidx.compose.ui.graphics.Color) {
            val path = androidx.compose.ui.graphics.Path()
            var depthSum = 0f
            points.forEachIndexed { index, (sx, sy, depth) ->
                depthSum += depth
                if (index == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            val front = (depthSum / points.size) * 0.5f + 0.5f
            val alpha = (0.16f + 0.58f * front) * (0.35f + 0.65f * glow)
            // Halo du fil, puis fil net : effet de luminosité.
            drawPath(path, color.copy(alpha = alpha * 0.45f), style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path, color.copy(alpha = alpha), style = Stroke(width = 1.1.dp.toPx() * (0.8f + 0.4f * front), cap = StrokeCap.Round))
        }

        // Parallèles : anneaux de latitude, du bleu au corail.
        for (lat in intArrayOf(-60, -30, 0, 30, 60)) {
            val t = (lat + 90) / 180f
            val threadColor = if (t < 0.5f) {
                androidx.compose.ui.graphics.lerp(blue, purple, t * 2f)
            } else {
                androidx.compose.ui.graphics.lerp(purple, coral, (t - 0.5f) * 2f)
            }
            val latRad = Math.toRadians(lat.toDouble())
            val ringRadius = cos(latRad).toFloat()
            val yUnit = sin(latRad).toFloat()
            val points = mutableListOf<Triple<Float, Float, Float>>()
            for (j in 0..segments) {
                val lon = j.toDouble() / segments * 2.0 * Math.PI
                val x = ringRadius * cos(lon).toFloat()
                val z = ringRadius * sin(lon).toFloat()
                points += project(x, yUnit, z, lon.toFloat(), latRad.toFloat())
            }
            drawThread(points, threadColor)
        }

        // Méridiens : arcs de pôle à pôle, teinte violette.
        for (m in 0 until 8) {
            val lonFixed = m.toDouble() / 8 * 2.0 * Math.PI
            val points = mutableListOf<Triple<Float, Float, Float>>()
            for (j in 0..segments) {
                val lat = -90.0 + 180.0 * j / segments
                val latRad = Math.toRadians(lat)
                val x = cos(latRad).toFloat() * cos(lonFixed).toFloat()
                val z = cos(latRad).toFloat() * sin(lonFixed).toFloat()
                val y = sin(latRad).toFloat()
                points += project(x, y, z, lonFixed.toFloat(), latRad.toFloat())
            }
            val threadColor = androidx.compose.ui.graphics.lerp(purple, coral, m / 7f)
            drawThread(points, threadColor)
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
