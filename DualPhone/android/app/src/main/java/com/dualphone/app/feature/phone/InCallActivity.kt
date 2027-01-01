package com.dualphone.app.feature.phone

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SwapCalls
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dualphone.app.R
import com.dualphone.app.core.common.AudioRouteKind
import com.dualphone.app.core.common.LiveCall
import com.dualphone.app.core.common.LiveCallState
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.formatDurationParts
import com.dualphone.app.core.common.isProximityEligibleCall
import com.dualphone.app.core.common.ltrSafe
import com.dualphone.app.core.common.resolveDarkTheme
import com.dualphone.app.core.common.shouldUseLightPhotoOverlay
import com.dualphone.app.core.designsystem.Avatar
import com.dualphone.app.core.designsystem.DualButton
import com.dualphone.app.core.designsystem.DualPhoneTheme
import com.dualphone.app.core.designsystem.EmptyState
import com.dualphone.app.core.designsystem.SphereAvatar
import com.dualphone.app.core.designsystem.loadContactBitmap
import com.dualphone.app.core.permissions.AppPermissions
import com.dualphone.app.core.permissions.granted
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale

@AndroidEntryPoint
class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        enableEdgeToEdge()
        setContent {
            val shell: ShellViewModel = hiltViewModel()
            val prefs by shell.preferences.collectAsStateWithLifecycle()
            DualPhoneTheme(prefs.themeMode) { InCallScreen(onNoCall = { finishAndRemoveTask() }) }
        }
    }
}

@Composable
fun InCallScreen(
    vm: InCallViewModel = hiltViewModel(),
    shell: ShellViewModel = hiltViewModel(),
    onNoCall: () -> Unit = {},
) {
    val context = LocalContext.current
    // Android 12+ : BLUETOOTH_CONNECT doit être accordée au runtime pour router l'audio sur un casque BT.
    val bluetoothPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.route(AudioRouteKind.BLUETOOTH)
    }
    val prefs by shell.preferences.collectAsStateWithLifecycle()
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val now by vm.ticker.collectAsStateWithLifecycle()
    val call = snap.calls.firstOrNull { it.state == LiveCallState.RINGING }
        ?: snap.calls.firstOrNull { it.state == LiveCallState.ACTIVE }
        ?: snap.calls.firstOrNull { it.state != LiveCallState.DISCONNECTED }
    var hasShownCall by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(call?.id) {
        if (call != null) hasShownCall = true
        else if (hasShownCall) onNoCall()
    }
    LaunchedEffect(call?.id, call?.isWaiting) {
        if (call != null && call.isWaiting) {
            Toast.makeText(context, R.string.call_waiting, Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(call?.id, call?.isRemoteWaiting) {
        if (call != null && call.isRemoteWaiting) {
            Toast.makeText(context, R.string.call_remote_waiting, Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(call?.id, call?.isForwarded) {
        if (call != null && call.isForwarded) {
            Toast.makeText(context, R.string.call_forwarded, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(call?.id, call?.disconnectLabel) {
        if (call != null && call.disconnectLabel == "BUSY") {
            Toast.makeText(context, R.string.call_busy, Toast.LENGTH_SHORT).show()
        }
    }
    if (call == null) {
        if (!hasShownCall) EmptyState(stringResource(R.string.call_not_active), stringResource(R.string.incall_empty))
        return
    }
    // Empêche le bouton Retour ou le geste retour latéral de masquer l'écran d'appel par erreur ;
    // seul le bouton Récents (carré) ou le balayage depuis le tout bas reste actif.
    BackHandler(enabled = call.state != LiveCallState.DISCONNECTED) {}
    ProximityScreenBlanker(
        enabled = snap.calls.any { isProximityEligibleCall(it.state, it.video) } &&
            // Même politique que le wake lock du hub : extinction à l'oreille uniquement,
            // pas sur haut-parleur/Bluetooth où approcher la main éteindrait l'écran à tort.
            snap.route == AudioRouteKind.EARPIECE,
    )
    val others = snap.calls.filter { it.id != call.id && it.state != LiveCallState.DISCONNECTED }
    var keypadVisible by rememberSaveable { mutableStateOf(false) }
    var quickReplyDialog by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(call.state) {
        if (call.state != LiveCallState.RINGING) {
            quickReplyDialog = false
        }
    }
    var photoBitmap by remember(call.photoUri, call.restricted) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(call.photoUri, call.restricted) {
        photoBitmap = if (!call.restricted && !call.photoUri.isNullOrBlank()) {
            loadContactBitmap(context, call.photoUri, maxDimensionPx = 1440)
        } else {
            null
        }
    }
    val photo = photoBitmap
    val hasPhotoBackdrop = photo != null && !call.restricted
    val minPhotoSide = photo?.let { minOf(it.width, it.height) } ?: 0
    val isPortraitFull = photo != null && minPhotoSide >= 480 && photo.height >= photo.width * 1.2f
    val useLightPhotoOverlay = remember(photo, hasPhotoBackdrop, isPortraitFull) {
        if (!hasPhotoBackdrop || photo == null) false
        else if (!isPortraitFull && Build.VERSION.SDK_INT < 31) false
        else {
            val (topLum, overallLum) = analyzePhotoLuminance(photo)
            shouldUseLightPhotoOverlay(topLum, overallLum)
        }
    }
    val isDarkTheme = resolveDarkTheme(prefs.themeMode, isSystemInDarkTheme())
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = context.findActivity() ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(activity.window, view)
            val useLightStatusIcons = if (hasPhotoBackdrop) !useLightPhotoOverlay else isDarkTheme
            controller.isAppearanceLightStatusBars = !useLightStatusIcons
            controller.isAppearanceLightNavigationBars = !useLightStatusIcons
        }
    }
    val contentScheme = when {
        hasPhotoBackdrop && useLightPhotoOverlay -> CallPhotoLightOverlayScheme
        hasPhotoBackdrop -> CallPhotoDarkOverlayScheme
        else -> MaterialTheme.colorScheme
    }
    val backdropFallbackColor = when {
        hasPhotoBackdrop && useLightPhotoOverlay -> Color(0xFFF3F4F6)
        hasPhotoBackdrop -> Color(0xFF0A0B0E)
        else -> MaterialTheme.colorScheme.background
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(backdropFallbackColor),
    ) {
        if (photo != null && hasPhotoBackdrop) {
            if (isPortraitFull) {
                Image(
                    bitmap = photo,
                    contentDescription = call.displayName ?: call.number,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                )
                val scrimColor = if (useLightPhotoOverlay) Color.White else Color.Black
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to scrimColor.copy(alpha = if (useLightPhotoOverlay) 0.62f else 0.68f),
                                0.34f to scrimColor.copy(alpha = if (useLightPhotoOverlay) 0.28f else 0.30f),
                                0.55f to scrimColor.copy(alpha = 0.08f),
                                0.74f to scrimColor.copy(alpha = if (useLightPhotoOverlay) 0.48f else 0.58f),
                                1.0f to scrimColor.copy(alpha = if (useLightPhotoOverlay) 0.76f else 0.88f),
                            ),
                        ),
                )
            } else {
                if (Build.VERSION.SDK_INT >= 31) {
                    Image(
                        bitmap = photo,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(44.dp),
                        contentScale = ContentScale.Crop,
                    )
                    val scrimColor = if (useLightPhotoOverlay) Color.White else Color.Black
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(scrimColor.copy(alpha = if (useLightPhotoOverlay) 0.44f else 0.52f))
                            .background(
                                Brush.verticalGradient(
                                    0.0f to scrimColor.copy(alpha = 0.42f),
                                    0.5f to scrimColor.copy(alpha = 0.14f),
                                    1.0f to scrimColor.copy(alpha = if (useLightPhotoOverlay) 0.56f else 0.68f),
                                ),
                            ),
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color(0xFF1A1B22),
                                    0.5f to Color(0xFF121318),
                                    1.0f to Color(0xFF090A0D),
                                ),
                            ),
                    )
                }
            }
        }
        MaterialTheme(colorScheme = contentScheme) {
            CompositionLocalProvider(LocalContentColor provides contentScheme.onBackground) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
        val pillText = if (call.isWaiting) {
            stringResource(R.string.call_waiting)
        } else {
            stateLabel(call.state)
        }
        val pillBg = if (call.isWaiting) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        }
        val pillColor = if (call.isWaiting) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(pillBg)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (call.isWaiting) {
                Icon(
                    Icons.Filled.PhoneInTalk,
                    contentDescription = null,
                    tint = pillColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                pillText,
                style = MaterialTheme.typography.labelLarge,
                color = pillColor,
            )
        }
        if (!hasPhotoBackdrop) {
            Spacer(Modifier.height(20.dp))
            if (call.photoUri.isNullOrBlank()) {
                SphereAvatar(name = call.displayName ?: call.number, size = 132.dp)
            } else {
                Avatar(call.displayName ?: call.number, call.photoUri, 132.dp)
            }
            Spacer(Modifier.height(12.dp))
        } else {
            Spacer(Modifier.height(14.dp))
        }
        val hasName = !call.displayName.isNullOrBlank()
        val primaryTitle = when {
            call.restricted -> stringResource(R.string.call_private)
            hasName -> call.displayName!!
            call.number.isNotBlank() -> ltrSafe(call.number)
            else -> stringResource(R.string.call_unknown)
        }
        Text(
            primaryTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = if (!call.restricted && call.number.isNotBlank() && !hasName) {
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { context.copyPlain(call.number) }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            } else {
                Modifier
            },
        )
        if (!call.restricted && call.number.isNotBlank()) {
            if (hasName) {
                Text(
                    ltrSafe(call.number),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { context.copyPlain(call.number) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            PhoneNumbers.splitInternational(call.number)?.let { split ->
                val country = Locale("", split.regionIso).getDisplayCountry(Locale.getDefault())
                Text("+${split.callingCode}  $country", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!call.restricted && call.callerBadge != null) {
            Spacer(Modifier.height(6.dp))
            CallerBadgePill(call.callerBadge)
        }
        if (call.simLabel != null || call.simIndex != null || call.simNumber != null) {
            Spacer(Modifier.height(10.dp))
            SimBadgePill(index = call.simIndex, label = call.simLabel, number = call.simNumber)
        }
        val anchor = call.connectTimeMillis
        if (call.state == LiveCallState.ACTIVE && anchor != null) {
            val seconds = ((now - anchor) / 1000).coerceAtLeast(0)
            val (h, m, s) = formatDurationParts(seconds)
            Text(
                if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (call.video) {
            Text(stringResource(R.string.call_video_note), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        call.disconnectLabel?.let { label ->
            val localizedLabel = when (label) {
                "BUSY" -> stringResource(R.string.call_busy)
                else -> label
            }
            Text(localizedLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Chantier T7 : appel terminé → carte discrète « Ajouter une note » +
        // rappel. Masquée pour les numéros restreints (rien à rattacher).
        if (call.state == LiveCallState.DISCONNECTED && !call.restricted && call.number.isNotBlank()) {
            var showNoteDialog by rememberSaveable(call.id) { mutableStateOf(false) }
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Notes,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.call_note_card_prompt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showNoteDialog = true }) {
                        Text(stringResource(R.string.call_note_add))
                    }
                }
            }
            if (showNoteDialog) {
                CallNoteDialog(
                    number = call.number,
                    name = call.displayName,
                    onDismiss = { showNoteDialog = false },
                    onSave = { note, reminderDelay ->
                        showNoteDialog = false
                        vm.saveCallNote(call.number, note, reminderDelay)
                    },
                )
            }
        }
        if (call.isRemoteWaiting) {
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Icon(
                    Icons.Filled.PhoneInTalk,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    stringResource(R.string.call_remote_waiting),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
        if (call.isForwarded) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.call_forwarded),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (snap.selectAccount) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.call_select_sim), color = MaterialTheme.colorScheme.onBackground)
        }
        val activeOrHeld = others.firstOrNull { it.state == LiveCallState.ACTIVE || it.state == LiveCallState.HOLDING }
        if (call.isWaiting && activeOrHeld != null) {
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (activeOrHeld.photoUri.isNullOrBlank()) {
                        SphereAvatar(name = activeOrHeld.displayName ?: activeOrHeld.number, size = 42.dp)
                    } else {
                        Avatar(activeOrHeld.displayName ?: activeOrHeld.number, activeOrHeld.photoUri, 42.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(if (activeOrHeld.state == LiveCallState.HOLDING) R.string.call_holding else R.string.call_active),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            val currentAnchor = activeOrHeld.connectTimeMillis
                            if (activeOrHeld.state == LiveCallState.ACTIVE && currentAnchor != null) {
                                val seconds = ((now - currentAnchor) / 1000).coerceAtLeast(0)
                                val (ch, cm, cs) = formatDurationParts(seconds)
                                Text(
                                    if (ch > 0) "%d:%02d:%02d".format(ch, cm, cs) else "%d:%02d".format(cm, cs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            activeOrHeld.displayName ?: activeOrHeld.number,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (activeOrHeld.state == LiveCallState.ACTIVE) {
                            Text(
                                stringResource(R.string.call_will_hold),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // SIM sollicitée par l'appel en cours.
                    if (activeOrHeld.simIndex != null || activeOrHeld.simLabel != null || activeOrHeld.simNumber != null) {
                        Spacer(Modifier.width(8.dp))
                        SimBadgePill(
                            index = activeOrHeld.simIndex,
                            label = activeOrHeld.simLabel,
                            number = activeOrHeld.simNumber,
                        )
                    }
                }
            }
        }
        val heldOther = others.firstOrNull { it.state == LiveCallState.HOLDING }
        if (call.state == LiveCallState.ACTIVE && heldOther != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Filled.Pause,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.call_holding),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            heldOther.displayName ?: heldOther.number,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    TextButton(onClick = { vm.swap() }) {
                        Text(stringResource(R.string.action_swap))
                    }
                }
            }
        }
        if (photo != null && hasPhotoBackdrop && !isPortraitFull) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (maxHeight >= 112.dp) {
                    val density = LocalDensity.current.density
                    val nativeCap = if (minPhotoSide >= 450) {
                        maxWidth
                    } else {
                        ((minPhotoSide / density) * 2.1f).dp.coerceIn(118.dp, 200.dp)
                    }
                    val maxCardWidth = minOf(maxWidth, nativeCap)
                    val ratio = (photo.width.toFloat() / photo.height.coerceAtLeast(1).toFloat()).coerceIn(0.6f, 1.8f)
                    val cardWidth = minOf(maxCardWidth, maxHeight * ratio)
                    val cardHeight = cardWidth / ratio
                    val borderColor = if (useLightPhotoOverlay) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.22f)
                    Image(
                        bitmap = photo,
                        contentDescription = call.displayName ?: call.number,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(cardWidth, cardHeight)
                            .clip(RoundedCornerShape(28.dp))
                            .border(1.dp, borderColor, RoundedCornerShape(28.dp)),
                    )
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (call.state == LiveCallState.RINGING) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                CallAction(
                    Icons.Filled.CallEnd,
                    stringResource(R.string.action_decline),
                    filled = false,
                    modifier = Modifier.weight(1f),
                ) { vm.reject() }
                CallAction(
                    Icons.Filled.Call,
                    stringResource(R.string.action_answer),
                    filled = true,
                    modifier = Modifier.weight(1f),
                ) { vm.answer() }
            }
            if (activeOrHeld != null) {
                // Second appel : variante "je décroche et je termine l'appel en cours".
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .clickable { vm.answerEndingCurrent() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Filled.CallEnd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.call_answer_end_current),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val canQuickReply = !call.restricted && call.number.isNotBlank()
                if (canQuickReply) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .clickable { quickReplyDialog = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                Icons.Filled.Sms,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.action_quick_reply_sms),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .clickable { vm.silence() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.action_silence),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            val routes = listOf(
                Triple(AudioRouteKind.EARPIECE, R.string.action_earpiece, Icons.Filled.PhoneInTalk),
                Triple(AudioRouteKind.BLUETOOTH, R.string.action_bluetooth, Icons.Filled.Bluetooth),
                Triple(AudioRouteKind.WIRED_HEADSET, R.string.action_headset, Icons.Filled.Headset),
            )
            if (keypadVisible) {
                DtmfPad { digit, down -> vm.dtmf(digit, down) }
                Spacer(Modifier.height(12.dp))
                DualButton(stringResource(R.string.action_close), secondary = true) { keypadVisible = false }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CallControl(
                            if (snap.isMuted) stringResource(R.string.action_unmute) else stringResource(R.string.action_mute),
                            if (snap.isMuted) Icons.Filled.Mic else Icons.Filled.MicOff,
                            snap.isMuted,
                            onClick = { vm.mute(!snap.isMuted) },
                            modifier = Modifier.weight(1f),
                        )
                        CallControl(
                            stringResource(R.string.nav_keypad),
                            Icons.Filled.Dialpad,
                            false,
                            onClick = { keypadVisible = true },
                            modifier = Modifier.weight(1f),
                        )
                        CallControl(
                            stringResource(R.string.action_speaker),
                            Icons.AutoMirrored.Filled.VolumeUp,
                            snap.route == AudioRouteKind.SPEAKER,
                            enabled = AudioRouteKind.SPEAKER in snap.availableRoutes || snap.route == AudioRouteKind.SPEAKER,
                            onClick = { vm.toggleSpeaker() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val holding = call.state == LiveCallState.HOLDING
                        CallControl(
                            if (holding) stringResource(R.string.action_resume) else stringResource(R.string.action_hold),
                            if (holding) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            holding,
                            enabled = call.capabilities.hold || holding,
                            onClick = { vm.hold() },
                            modifier = Modifier.weight(1f),
                        )
                        CallControl(
                            stringResource(R.string.action_add_call),
                            Icons.Filled.Add,
                            false,
                            onClick = {
                                context.startActivity(
                                    Intent(context, PhoneActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                        CallControl(
                            stringResource(R.string.action_swap),
                            Icons.Filled.SwapCalls,
                            false,
                            enabled = others.isNotEmpty(),
                            onClick = { vm.swap() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (others.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CallControl(
                                stringResource(R.string.action_merge),
                                Icons.Filled.CallMerge,
                                false,
                                onClick = { vm.merge() },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                if (!call.capabilities.hold && call.state != LiveCallState.HOLDING) {
                    Text(
                        stringResource(R.string.call_hold_unavailable),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    routes.forEach { (kind, label, icon) ->
                        val enabled = kind in snap.availableRoutes
                        val selected = snap.route == kind
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val needed = if (kind == AudioRouteKind.BLUETOOTH) AppPermissions.BLUETOOTH_CONNECT else null
                                if (needed != null && !context.granted(needed)) bluetoothPerm.launch(needed) else vm.route(kind)
                            },
                            enabled = enabled,
                            label = {
                                Text(
                                    stringResource(label),
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            leadingIcon = { Icon(icon, null) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = enabled,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                selectedBorderColor = MaterialTheme.colorScheme.primary,
                                borderWidth = 0.8.dp,
                                selectedBorderWidth = 1.5.dp,
                            ),
                        )
                    }
                }
                if (AudioRouteKind.SPEAKER !in snap.availableRoutes) {
                    Text(
                        stringResource(R.string.call_route_unavailable),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            CallAction(
                Icons.Filled.CallEnd,
                stringResource(R.string.action_hangup),
                filled = true,
                onClick = { vm.disconnect() },
            )
        }
                }
            }
        }
    }

    if (quickReplyDialog) {
        val defaults = listOf(
            stringResource(R.string.quick_reply_1),
            stringResource(R.string.quick_reply_2),
            stringResource(R.string.quick_reply_3),
            stringResource(R.string.quick_reply_4),
        )
        val replies = prefs.quickReplies.ifEmpty { defaults }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { quickReplyDialog = false },
            title = { Text(stringResource(R.string.action_quick_reply_sms)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    replies.forEach { text ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    quickReplyDialog = false
                                    vm.quickReply(text)
                                },
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 14.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { quickReplyDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private val CallPhotoDarkOverlayScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0x66222228),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFDCDCE2),
    onSecondary = Color(0xFF111111),
    secondaryContainer = Color(0xAA2E2E38),
    onSecondaryContainer = Color.White,
    background = Color(0x990D0D12),
    onBackground = Color.White,
    surface = Color(0x99121216),
    onSurface = Color.White,
    surfaceVariant = Color(0x771E1E24),
    onSurfaceVariant = Color(0xFFDCDCE2),
    surfaceContainer = Color(0x7814141A),
    surfaceContainerHigh = Color(0x99202028),
    surfaceContainerHighest = Color(0xAA2A2A34),
    outline = Color(0x55FFFFFF),
    outlineVariant = Color(0x38FFFFFF),
    errorContainer = Color(0xCCB3261E),
    onErrorContainer = Color.White,
)

private val CallPhotoLightOverlayScheme = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color.White,
    primaryContainer = Color(0xAAEAECEF),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF3A3A44),
    onSecondary = Color.White,
    secondaryContainer = Color(0xCCDFE2E7),
    onSecondaryContainer = Color(0xFF111111),
    background = Color(0xCCF5F6F8),
    onBackground = Color(0xFF111111),
    surface = Color(0xCCF5F6F8),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xBBE8EAEF),
    onSurfaceVariant = Color(0xFF3A3A44),
    surfaceContainer = Color(0xB8FFFFFF),
    surfaceContainerHigh = Color(0xCCFFFFFF),
    surfaceContainerHighest = Color(0xDDFFFFFF),
    outline = Color(0x44000000),
    outlineVariant = Color(0x28000000),
    errorContainer = Color(0xFFD32F2F),
    onErrorContainer = Color.White,
)

/** Échantillonne la luminance perçue de la zone haute et globale d'une photo (0 = sombre, 1 = clair). */
private fun analyzePhotoLuminance(image: ImageBitmap): Pair<Float, Float> = runCatching {
    val bmp = image.asAndroidBitmap()
    if (bmp.width <= 0 || bmp.height <= 0) return@runCatching 0.2f to 0.2f
    var totalSum = 0f
    var totalCount = 0
    var topSum = 0f
    var topCount = 0
    val steps = 8
    for (iy in 0 until steps) {
        val y = ((iy + 0.5f) * bmp.height / steps).toInt().coerceIn(0, bmp.height - 1)
        val isTopZone = y <= (bmp.height * 0.36f)
        for (ix in 0 until steps) {
            val x = ((ix + 0.5f) * bmp.width / steps).toInt().coerceIn(0, bmp.width - 1)
            val pixel = bmp.getPixel(x, y)
            val lum = (0.2126f * AndroidColor.red(pixel) +
                0.7152f * AndroidColor.green(pixel) +
                0.0722f * AndroidColor.blue(pixel)) / 255f
            totalSum += lum
            totalCount++
            if (isTopZone) {
                topSum += lum
                topCount++
            }
        }
    }
    val overall = if (totalCount > 0) totalSum / totalCount else 0.2f
    val top = if (topCount > 0) topSum / topCount else overall
    top to overall
}.getOrDefault(0.2f to 0.2f)

@Composable
private fun ProximityScreenBlanker(enabled: Boolean) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() } ?: return
    val sensorManager = remember { context.getSystemService(SensorManager::class.java) }
    val sensor = remember(sensorManager) { sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var near by remember { mutableStateOf(false) }

    DisposableEffect(enabled, lifecycle, sensorManager, sensor) {
        var registered = false
        val listener = if (enabled && sensorManager != null && sensor != null) {
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val distance = event.values.firstOrNull() ?: return
                    near = distance < sensor.maximumRange
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
        } else {
            null
        }

        fun register() {
            if (!registered && listener != null && sensor != null) {
                registered = sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }

        fun unregister() {
            if (registered && listener != null) sensorManager?.unregisterListener(listener)
            registered = false
            near = false
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> register()
                Lifecycle.Event.ON_STOP -> unregister()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) register()

        onDispose {
            lifecycle.removeObserver(observer)
            unregister()
            setProximityWindowState(activity.window, false)
        }
    }

    var applied by remember { mutableStateOf<Boolean?>(null) }
    SideEffect {
        val target = enabled && near
        if (applied != target) {
            setProximityWindowState(activity.window, target)
            applied = target
        }
    }
}

private fun setProximityWindowState(window: Window, near: Boolean) {
    val attributes = window.attributes
    attributes.screenBrightness = if (near) 0f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    window.attributes = attributes
    if (near) window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
    updateProximityBlackout(window.decorView, near)
}

private const val PROXIMITY_BLACKOUT_TAG = "dualphone_proximity_blackout"

/** Voile noir plein écran posé sur le DecorView : rend l'extinction effective même quand
 *  l'OEM bride la luminosité minimale (AMOLED = pixels éteints, LCD = contenu entièrement noir).
 *  Vue Android indépendante de la recomposition, retirée dès le retour à l'état « loin ». */
private fun updateProximityBlackout(decor: View, near: Boolean) {
    val root = decor as? ViewGroup ?: return
    val existing = root.findViewWithTag<View>(PROXIMITY_BLACKOUT_TAG)
    if (near && existing == null) {
        val overlay = View(root.context)
        overlay.tag = PROXIMITY_BLACKOUT_TAG
        overlay.setBackgroundColor(android.graphics.Color.BLACK)
        overlay.isClickable = true
        root.addView(
            overlay,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    } else if (!near && existing != null) {
        root.removeView(existing)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun stateLabel(state: LiveCallState): String = when (state) {
    LiveCallState.RINGING -> stringResource(R.string.call_incoming)
    LiveCallState.DIALING -> stringResource(R.string.call_dialing)
    LiveCallState.CONNECTING -> stringResource(R.string.call_connecting)
    LiveCallState.ACTIVE -> stringResource(R.string.call_active)
    LiveCallState.HOLDING -> stringResource(R.string.call_holding)
    LiveCallState.DISCONNECTING -> stringResource(R.string.call_disconnecting)
    LiveCallState.DISCONNECTED -> stringResource(R.string.call_ended)
    LiveCallState.SELECT_ACCOUNT -> stringResource(R.string.call_select_sim)
    LiveCallState.OTHER -> stringResource(R.string.call_connecting)
}

@Composable
private fun CallAction(
    icon: ImageVector,
    label: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).clip(CircleShape)
                .background(if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(28.dp),
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun CallControl(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val cardColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f)
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val borderStroke = when {
        !enabled -> androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        selected -> androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        else -> androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }
    val circleColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.background
    }
    val iconTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val labelColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    androidx.compose.material3.Surface(
        modifier = modifier,
        shape = shape,
        color = cardColor,
        border = borderStroke,
        enabled = enabled,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(circleColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = iconTint,
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = labelColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun DtmfPad(onDigit: (Char, Boolean) -> Unit) {
    val keys = listOf("123", "456", "789", "*0#")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { onDigit(key, true); onDigit(key, false) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            key.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
