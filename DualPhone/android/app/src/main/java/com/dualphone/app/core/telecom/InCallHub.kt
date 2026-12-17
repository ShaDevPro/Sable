package com.dualphone.app.core.telecom

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.VideoProfile
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.dualphone.app.core.callerid.CallerIdResolver
import com.dualphone.app.core.common.AudioRouteKind
import com.dualphone.app.core.common.CallCapabilities
import com.dualphone.app.core.common.CallFeedbackState
import com.dualphone.app.core.common.CallVibrationEvent
import com.dualphone.app.core.common.CallerBadge
import com.dualphone.app.core.common.InCallSnapshot
import com.dualphone.app.core.common.LiveCall
import com.dualphone.app.core.common.LiveCallState
import com.dualphone.app.core.common.SimLine
import com.dualphone.app.core.common.evaluateCallFeedback
import com.dualphone.app.core.common.isProximityEligibleCall
import com.dualphone.app.core.common.isCallWaiting
import com.dualphone.app.core.common.resolveNormalAudioRoute
import com.dualphone.app.core.common.shouldUseProximityScreenOff
import com.dualphone.app.core.prefs.PreferencesRepository
import com.dualphone.app.notify.CallNotifier
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface InCallSession {
    val snapshot: StateFlow<InCallSnapshot>
    fun answer()
    fun reject()
    fun answerEndingCurrent()
    fun quickReply(text: String)
    fun disconnect()
    fun toggleHold()
    fun setMuted(muted: Boolean)
    fun toggleMute()
    fun route(kind: AudioRouteKind)
    fun toggleSpeaker()
    fun dtmf(digit: Char, down: Boolean)
    fun swap()
    fun merge()
    fun selectSim(subscriptionId: Int)
    fun silence()
}

interface CallControls {
    fun applyMute(muted: Boolean)
    fun setLegacyRoute(kind: AudioRouteKind)
}

@Singleton
class InCallHub @Inject constructor(
    private val callerId: CallerIdResolver,
    private val telecom: TelecomGateway,
    private val notifier: CallNotifier,
    private val prefs: PreferencesRepository,
    @ApplicationContext context: Context,
) : InCallSession {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var vibrateOnAnswer = false
    @Volatile private var vibrateOnHangup = false

    init {
        scope.launch {
            prefs.preferences.collect { user ->
                vibrateOnAnswer = user.vibrateOnAnswer
                vibrateOnHangup = user.vibrateOnHangup
            }
        }
        scope.launch {
            // Cache des lignes SIM actives : alimente le badge SIM des écrans d'appel
            // sans interroger SubscriptionManager à chaque changement d'état d'appel.
            telecom.observeSims().collect { cachedSims = it }
        }
    }
    @Suppress("DEPRECATION")
    private val proximityWakeLock = context.getSystemService(PowerManager::class.java)
        ?.takeIf { it.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK) }
        ?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "DualPhone:InCall")
        ?.apply { setReferenceCounted(false) }
    private val calls = linkedMapOf<String, Tracked>()
    private val _snapshot = MutableStateFlow(InCallSnapshot())
    override val snapshot: StateFlow<InCallSnapshot> = _snapshot
    @Volatile private var cachedSims: List<SimLine> = emptyList()
    var service: CallControls? = null

    private var mutedState = false
    private var routeState = AudioRouteKind.EARPIECE
    private var lastNonSpeakerRoute = AudioRouteKind.EARPIECE
    private var available: Set<AudioRouteKind> = setOf(AudioRouteKind.EARPIECE, AudioRouteKind.SPEAKER)

    /** Anti-doublon de la notification « Ajouter une note » (plusieurs callbacks disconnect). */
    @Volatile private var lastNotePromptAt = 0L

    fun onServiceCreated(callControls: CallControls) {
        service = callControls
        updateProximityWakeLock()
    }

    fun onServiceDestroyed(callControls: CallControls) {
        if (service === callControls) {
            service = null
            releaseProximityWakeLock()
        }
    }

    fun onAdded(call: Call) {
        val id = idOf(call)
        if (calls.containsKey(id)) return
        val tracked = Tracked(id, call).apply {
            feedbackState = evaluateCallFeedback(CallFeedbackState(), mapState(call.state)).first
        }
        calls[id] = tracked
        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                val wasActive = tracked.feedbackState.hasBeenActive
                val (nextFeedback, event) = evaluateCallFeedback(tracked.feedbackState, mapState(state))
                tracked.feedbackState = nextFeedback
                when (event) {
                    CallVibrationEvent.ANSWERED -> if (vibrateOnAnswer) triggerCallVibration(event)
                    CallVibrationEvent.ENDED -> {
                        if (vibrateOnHangup) triggerCallVibration(event)
                        // Chantier T7 : appel sortant/reçu réellement connecté qui se
                        // termine → proposition discrète « Ajouter une note ».
                        if (wasActive) proposeCallNote(tracked)
                    }
                    CallVibrationEvent.NONE -> Unit
                }
                if (state != Call.STATE_RINGING) {
                    notifier.cancel(call)
                } else {
                    val waiting = isWaitingCall(call)
                    notifier.incoming(call, waiting, tracked.name)
                }
                publish()
            }
            override fun onDetailsChanged(call: Call, details: Call.Details) {
                inspectDetailsExtras(tracked, details)
                if (identitySignature(details) != tracked.lastIdentitySignature) {
                    resolveIdentity(tracked)
                }
                publish()
            }
            override fun onConnectionEvent(call: Call, event: String?, extras: Bundle?) {
                super.onConnectionEvent(call, event, extras)
                if (event != null) {
                    var changed = false
                    if (isRemoteWaitingEvent(event, extras)) {
                        tracked.remoteWaiting = true
                        changed = true
                    }
                    if (isForwardedEvent(event, extras)) {
                        tracked.forwarded = true
                        changed = true
                    }
                    if (changed) publish()
                }
            }
        })
        resolveIdentity(tracked)
        publish()
    }

    fun isWaitingCall(call: Call): Boolean {
        val targetId = idOf(call)
        val otherCalls = calls.values
            .filter { it.id != targetId }
            .map { mapState(it.call.state) }
        return isCallWaiting(
            mapState(call.state),
            otherCalls,
        )
    }

    fun onRemoved(call: Call) {
        calls.remove(idOf(call))?.resolveJob?.cancel()
        publish()
    }

    /** Notifie discrètement « Ajouter une note » après un appel terminé (T7). */
    private fun proposeCallNote(tracked: Tracked) {
        val details = tracked.call.details ?: return
        val number = details.handle?.schemeSpecificPart.orEmpty()
        if (number.isBlank()) return
        val now = System.currentTimeMillis()
        if (now - lastNotePromptAt < NOTE_PROMPT_DEBOUNCE_MS) return
        lastNotePromptAt = now
        val name = tracked.name ?: details.callerDisplayName?.toString()
        scope.launch {
            runCatching { notifier.notePrompt(number, name) }
        }
    }

    fun resolvedNameFor(call: Call): String? = calls[idOf(call)]?.name

    fun onMute(muted: Boolean) {
        mutedState = muted
        publish()
    }

    @Suppress("DEPRECATION")
    fun onAudio(state: CallAudioState) {
        val kind = audioKindFromRoute(state.route)
        routeState = kind
        if (kind != AudioRouteKind.SPEAKER) {
            lastNonSpeakerRoute = kind
        }
        val routes = mutableSetOf<AudioRouteKind>()
        if (state.supportedRouteMask and CallAudioState.ROUTE_EARPIECE != 0) routes += AudioRouteKind.EARPIECE
        if (state.supportedRouteMask and CallAudioState.ROUTE_SPEAKER != 0) routes += AudioRouteKind.SPEAKER
        if (state.supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH != 0) routes += AudioRouteKind.BLUETOOTH
        if (state.supportedRouteMask and CallAudioState.ROUTE_WIRED_HEADSET != 0) routes += AudioRouteKind.WIRED_HEADSET
        if (routes.isNotEmpty()) available = routes
        publish()
    }

    fun onEndpoints(activeKind: AudioRouteKind? = null, availableKinds: Set<AudioRouteKind>? = null) {
        if (activeKind != null) {
            routeState = activeKind
            if (activeKind != AudioRouteKind.SPEAKER) {
                lastNonSpeakerRoute = activeKind
            }
        }
        if (!availableKinds.isNullOrEmpty()) {
            available = availableKinds
        }
        publish()
    }

    override fun answer() {
        foreground()?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    /**
     * Second appel : répond à l'appel entrant en raccrochant l'appel en cours
     * (l'inverse du comportement par défaut qui le met en attente).
     */
    override fun answerEndingCurrent() {
        val ringing = calls.values.firstOrNull { it.call.state == Call.STATE_RINGING }?.call ?: return
        val current = calls.values.firstOrNull {
            it.call.state == Call.STATE_ACTIVE || it.call.state == Call.STATE_HOLDING
        }?.call
        current?.disconnect()
        ringing.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    override fun reject() {
        val call = calls.values.firstOrNull { it.call.state == Call.STATE_RINGING }?.call ?: foreground() ?: return
        if (android.os.Build.VERSION.SDK_INT >= 30 && call.state == Call.STATE_RINGING) call.reject(false, null)
        else call.disconnect()
    }

    override fun quickReply(text: String) {
        val call = calls.values.firstOrNull { it.call.state == Call.STATE_RINGING }?.call ?: foreground() ?: return
        try {
            call.reject(true, text)
        } catch (_: Exception) {
            call.disconnect()
        }
    }

    override fun disconnect() {
        foreground()?.disconnect()
    }

    override fun toggleHold() {
        val call = foreground() ?: return
        if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold()
    }

    override fun setMuted(muted: Boolean) {
        service?.applyMute(muted)
        mutedState = muted
        publish()
    }

    override fun toggleMute() {
        setMuted(!mutedState)
    }

    override fun route(kind: AudioRouteKind) {
        routeState = kind
        if (kind != AudioRouteKind.SPEAKER) {
            lastNonSpeakerRoute = kind
        }
        publish()
        service?.setLegacyRoute(kind)
    }

    override fun toggleSpeaker() {
        val target = if (routeState == AudioRouteKind.SPEAKER) {
            resolveNormalAudioRoute(lastNonSpeakerRoute, available)
        } else {
            AudioRouteKind.SPEAKER
        }
        route(target)
    }

    override fun dtmf(digit: Char, down: Boolean) {
        val call = foreground() ?: return
        if (down) call.playDtmfTone(digit) else call.stopDtmfTone()
    }

    override fun swap() {
        val held = calls.values.firstOrNull { it.call.state == Call.STATE_HOLDING }?.call
        val active = calls.values.firstOrNull { it.call.state == Call.STATE_ACTIVE }?.call
        active?.hold()
        held?.unhold()
    }

    override fun merge() {
        val active = calls.values.firstOrNull { it.call.state == Call.STATE_ACTIVE }?.call
        val held = calls.values.firstOrNull { it.call.state == Call.STATE_HOLDING }?.call
        if (active != null && held != null) {
            try {
                active.conference(held)
            } catch (_: Exception) {
                try {
                    held.conference(active)
                } catch (_: Exception) {}
            }
        }
    }

    override fun selectSim(subscriptionId: Int) {
        val call = calls.values.firstOrNull { it.call.state == Call.STATE_SELECT_PHONE_ACCOUNT }?.call ?: return
        val handle = (telecom as? AndroidTelecomGateway)?.handleFor(subscriptionId) ?: return
        call.phoneAccountSelected(handle, false)
    }

    override fun silence() = telecom.silenceRinger()

    private fun resolveIdentity(tracked: Tracked) {
        val details = tracked.call.details
        val number = details?.handle?.schemeSpecificPart.orEmpty()
        if (number.isBlank()) return
        val callerDisplay = details?.callerDisplayName?.toString()
        val contactDisplay = if (Build.VERSION.SDK_INT >= 30) details?.contactDisplayName?.toString() else null
        val verifStatus = if (Build.VERSION.SDK_INT >= 30) details?.callerNumberVerificationStatus ?: 0 else 0
        tracked.lastIdentitySignature = identitySignature(details)
        tracked.resolveJob?.cancel()
        tracked.resolveJob = scope.launch(Dispatchers.IO) {
            val fast = callerId.resolveFast(number, callerDisplay, contactDisplay, verifStatus)
            val prevName = tracked.name
            withContext(Dispatchers.Main.immediate) {
                if (fast != null) {
                    tracked.name = fast.name ?: tracked.name
                    tracked.photo = fast.photoUri ?: tracked.photo
                    tracked.badge = fast.badge ?: tracked.badge
                }
                publish()
                if (tracked.call.state == Call.STATE_RINGING && tracked.name != null && tracked.name != prevName) {
                    notifier.incoming(tracked.call, isWaitingCall(tracked.call), tracked.name)
                }
            }
            if (fast?.fromContacts != true && tracked.name.isNullOrBlank() && !tracked.onlineLookupAttempted) {
                tracked.onlineLookupAttempted = true
                val online = callerId.resolveOnlineIfUnknown(number, simSlot(details))
                if (online != null && online.name != null) {
                    withContext(Dispatchers.Main.immediate) {
                        tracked.name = online.name
                        tracked.badge = online.badge
                        publish()
                        if (tracked.call.state == Call.STATE_RINGING) {
                            notifier.incoming(tracked.call, isWaitingCall(tracked.call), tracked.name)
                        }
                    }
                }
            }
        }
    }

    private fun identitySignature(details: Call.Details?): String {
        val number = details?.handle?.schemeSpecificPart.orEmpty()
        val cnap = details?.callerDisplayName?.toString().orEmpty()
        val contact = if (Build.VERSION.SDK_INT >= 30) details?.contactDisplayName?.toString().orEmpty() else ""
        val verif = if (Build.VERSION.SDK_INT >= 30) details?.callerNumberVerificationStatus ?: 0 else 0
        return "$number|$cnap|$contact|$verif"
    }

    private fun simSlot(details: Call.Details?): Int? {
        val handle = details?.accountHandle ?: return null
        val subscriptionId = try {
            if (Build.VERSION.SDK_INT >= 30) {
                appContext.getSystemService(TelephonyManager::class.java)?.getSubscriptionId(handle)
            } else {
                handle.id.toIntOrNull() ?: handle.id.takeLastWhile(Char::isDigit).toIntOrNull()
            }
        } catch (error: SecurityException) {
            android.util.Log.w("CallerId", "SIM account unavailable: ${error.javaClass.simpleName}")
            null
        } ?: return null
        val activeSubscriptions = try {
            appContext.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
        } catch (error: SecurityException) {
            android.util.Log.w("CallerId", "SIM list unavailable: ${error.javaClass.simpleName}")
            emptyList()
        }
        return activeSubscriptions
            .firstOrNull { it.subscriptionId == subscriptionId }
            ?.simSlotIndex
            ?.takeIf { it in 0..1 }
    }

    private fun foreground(): Call? {
        listOf(
            Call.STATE_RINGING,
            Call.STATE_ACTIVE,
            Call.STATE_DIALING,
            Call.STATE_CONNECTING,
            Call.STATE_HOLDING,
            Call.STATE_SELECT_PHONE_ACCOUNT,
        ).forEach { state ->
            calls.values.firstOrNull { it.call.state == state }?.let { return it.call }
        }
        return calls.values.firstOrNull()?.call
    }

    private fun publish() {
        val snap = InCallSnapshot(
            calls = calls.values.map { tracked ->
                val otherCalls = calls.values.filter { it.id != tracked.id }.map { mapState(it.call.state) }
                val isWaiting = isCallWaiting(mapState(tracked.call.state), otherCalls)
                // Filet de sécurité : si le cache n'est pas encore rempli (tout premier appel),
                // on interroge directement le gateway.
                tracked.toLive(isWaiting, cachedSims.ifEmpty { telecom.simLines() })
            },
            isMuted = mutedState,
            route = routeState,
            availableRoutes = available,
            selectAccount = calls.values.any { it.call.state == Call.STATE_SELECT_PHONE_ACCOUNT },
        )
        _snapshot.value = snap
        updateProximityWakeLock()
        updateOngoingNotification(snap)
    }

    private fun updateOngoingNotification(snap: InCallSnapshot) {
        val ongoingCall = snap.calls.firstOrNull {
            it.state == LiveCallState.ACTIVE ||
                it.state == LiveCallState.HOLDING ||
                it.state == LiveCallState.DIALING ||
                it.state == LiveCallState.CONNECTING
        }
        if (ongoingCall != null) {
            notifier.ongoing(
                call = ongoingCall,
                isMuted = snap.isMuted,
                isSpeaker = snap.route == AudioRouteKind.SPEAKER,
            )
        } else {
            notifier.cancelOngoing()
        }
    }

    private fun updateProximityWakeLock() {
        val lock = proximityWakeLock ?: return
        val hasProximityEligibleCall = calls.values.any { tracked ->
            isProximityEligibleCall(mapState(tracked.call.state), tracked.toLive().video)
        }
        val shouldHold = service != null && shouldUseProximityScreenOff(hasProximityEligibleCall, routeState)
        if (shouldHold && !lock.isHeld) lock.acquire()
        else if (!shouldHold && lock.isHeld) lock.release()
    }

    private fun releaseProximityWakeLock() {
        proximityWakeLock?.takeIf { it.isHeld }?.release()
    }

    private fun triggerCallVibration(event: CallVibrationEvent) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Vibrator::class.java)
            } ?: return
            if (!vibrator.hasVibrator()) return
            // Effets prédéfinis (API 29+) : l'OEM fournit son haptique calibrée
            // bien plus nette qu'un buzz brut ; repli one-shot sinon.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = when (event) {
                    CallVibrationEvent.ANSWERED -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    CallVibrationEvent.ENDED -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    CallVibrationEvent.NONE -> return
                }
                vibrator.vibrate(effect)
            } else {
                val durationMs = when (event) {
                    CallVibrationEvent.ANSWERED -> 60L
                    CallVibrationEvent.ENDED -> 45L
                    CallVibrationEvent.NONE -> return
                }
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    private fun idOf(call: Call) = System.identityHashCode(call).toString()

    private class Tracked(val id: String, val call: Call) {
        var name: String? = null
        var photo: String? = null
        var badge: CallerBadge? = null
        var lastIdentitySignature: String? = null
        var onlineLookupAttempted: Boolean = false
        var resolveJob: Job? = null
        var remoteWaiting: Boolean = false
        var forwarded: Boolean = false
        var feedbackState: CallFeedbackState = CallFeedbackState()

        fun toLive(isWaiting: Boolean = false, sims: List<SimLine> = emptyList()): LiveCall {
            val details = call.details
            val number = details?.handle?.schemeSpecificPart.orEmpty()
            val caps = details?.callCapabilities ?: 0
            val cause = details?.disconnectCause
            // Ligne SIM sollicitée : l'id du PhoneAccountHandle est le subscriptionId.
            val line = details?.accountHandle?.id?.toIntOrNull()
                ?.let { id -> sims.firstOrNull { it.subscriptionId == id } }
            return LiveCall(
                id = id,
                number = number,
                restricted = number.isBlank(),
                displayName = name ?: details?.callerDisplayName?.toString(),
                photoUri = photo,
                state = mapState(call.state),
                connectTimeMillis = details?.connectTimeMillis?.takeIf { it > 0 },
                simLabel = line?.let { it.carrier.ifBlank { it.displayName }.ifBlank { "SIM ${it.slotIndex + 1}" } },
                simIndex = line?.slotIndex?.plus(1),
                simNumber = line?.number?.takeIf { it.isNotBlank() },
                capabilities = CallCapabilities(
                    hold = caps and Call.Details.CAPABILITY_HOLD != 0 || caps and Call.Details.CAPABILITY_SUPPORT_HOLD != 0,
                    mute = true,
                    swap = callsWouldSwap(caps),
                    merge = callsWouldMerge(caps) || call.conferenceableCalls.isNotEmpty(),
                ),
                disconnectLabel = cause?.label?.toString() ?: causeCode(cause?.code),
                video = (details?.videoState ?: 0) != 0 && (details?.videoState ?: 0) != VideoProfile.STATE_AUDIO_ONLY,
                isWaiting = isWaiting,
                isRemoteWaiting = remoteWaiting,
                isForwarded = forwarded,
                callerBadge = badge,
            )
        }
    }

    private fun inspectDetailsExtras(tracked: Tracked, details: Call.Details) {
        val extras = details.extras ?: return
        if (extras.getBoolean("call_waiting", false) ||
            extras.getBoolean("android.telephony.extra.CALL_WAITING", false) ||
            extras.getInt("android.telephony.extra.NOTIFICATION_CODE", -1) == 3
        ) {
            tracked.remoteWaiting = true
        }
        if (extras.getBoolean("call_forwarded", false) ||
            extras.getBoolean("android.telephony.extra.CALL_FORWARDED", false) ||
            extras.getInt("android.telephony.extra.NOTIFICATION_CODE", -1) in 1..2
        ) {
            tracked.forwarded = true
        }
    }
}

private fun isRemoteWaitingEvent(event: String, extras: Bundle?): Boolean {
    if (event.contains("WAITING", ignoreCase = true)) return true
    if (event == "android.telephony.event.EVENT_SUPPLEMENTARY_SERVICE_NOTIFICATION") {
        val code = extras?.getInt("android.telephony.extra.NOTIFICATION_CODE", -1) ?: -1
        if (code == 3) return true
    }
    return false
}

private fun isForwardedEvent(event: String, extras: Bundle?): Boolean {
    if (event.contains("FORWARDED", ignoreCase = true)) return true
    if (event == "android.telephony.event.EVENT_SUPPLEMENTARY_SERVICE_NOTIFICATION") {
        val code = extras?.getInt("android.telephony.extra.NOTIFICATION_CODE", -1) ?: -1
        if (code in 1..2) return true
    }
    return false
}

private fun callsWouldSwap(caps: Int) = caps and Call.Details.CAPABILITY_SWAP_CONFERENCE != 0
private fun callsWouldMerge(caps: Int) = caps and Call.Details.CAPABILITY_MERGE_CONFERENCE != 0

/** Fenêtre minimale entre deux propositions « Ajouter une note ». */
private const val NOTE_PROMPT_DEBOUNCE_MS = 3_000L

private fun mapState(state: Int): LiveCallState = when (state) {
    Call.STATE_RINGING -> LiveCallState.RINGING
    Call.STATE_DIALING -> LiveCallState.DIALING
    Call.STATE_CONNECTING -> LiveCallState.CONNECTING
    Call.STATE_ACTIVE -> LiveCallState.ACTIVE
    Call.STATE_HOLDING -> LiveCallState.HOLDING
    Call.STATE_DISCONNECTING -> LiveCallState.DISCONNECTING
    Call.STATE_DISCONNECTED -> LiveCallState.DISCONNECTED
    Call.STATE_SELECT_PHONE_ACCOUNT -> LiveCallState.SELECT_ACCOUNT
    else -> LiveCallState.OTHER
}

private fun causeCode(code: Int?): String? = when (code) {
    DisconnectCause.MISSED -> "MISSED"
    DisconnectCause.REJECTED -> "REJECTED"
    DisconnectCause.BUSY -> "BUSY"
    DisconnectCause.CANCELED -> "CANCELED"
    DisconnectCause.ERROR -> "ERROR"
    DisconnectCause.LOCAL -> "LOCAL"
    DisconnectCause.REMOTE -> "REMOTE"
    else -> null
}
