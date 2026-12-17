package com.dualphone.app.feature.phone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallScreeningService
import android.telecom.InCallService
import android.widget.Toast
import com.dualphone.app.R
import com.dualphone.app.core.callerid.CallerIdResolver
import com.dualphone.app.core.callerid.STRONG_SPAM_SCORE
import com.dualphone.app.core.common.AudioRouteKind
import com.dualphone.app.core.common.BlockAction
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.contacts.PhoneIndexSource
import com.dualphone.app.core.database.BlockedCallStore
import com.dualphone.app.core.prefs.BlockPolicyCache
import com.dualphone.app.core.telecom.CallControls
import com.dualphone.app.core.telecom.CallLogSource
import com.dualphone.app.core.telecom.InCallHub
import com.dualphone.app.notify.CallNotifier
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

@AndroidEntryPoint
class DualPhoneInCallService : InCallService(), CallControls {
    @Inject lateinit var hub: InCallHub
    @Inject lateinit var notifier: CallNotifier
    @Inject lateinit var callLog: CallLogSource
    private val callLogRefreshHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        hub.onServiceCreated(this)
        notifier.ensureChannels()
    }

    override fun onBind(intent: Intent?) = super.onBind(intent)

    override fun onDestroy() {
        hub.onServiceDestroyed(this)
        super.onDestroy()
    }

    private fun launchInCallUi() {
        val ui = Intent(this, InCallActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
        )
        try {
            startActivity(ui)
        } catch (_: Exception) {
        }
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        super.onBringToForeground(showDialpad)
        launchInCallUi()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val waiting = hub.isWaitingCall(call)
        hub.onAdded(call)
        launchInCallUi()
        if (call.state == Call.STATE_RINGING) {
            if (waiting) {
                try {
                    Toast.makeText(this, R.string.call_waiting, Toast.LENGTH_LONG).show()
                } catch (_: Exception) {}
            }
            notifier.incoming(call, waiting)
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        notifier.cancel(call)
        notifier.missed(call, hub.resolvedNameFor(call))
        hub.onRemoved(call)
        callLog.refresh()
        callLogRefreshHandler.postDelayed({ callLog.refresh() }, 750L)
    }

    private var availableEndpointsRaw: List<Any> = emptyList()

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        hub.onAudio(audioState)
    }

    @androidx.annotation.RequiresApi(34)
    override fun onCallEndpointChanged(callEndpoint: android.telecom.CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        Api34Audio.toKind(callEndpoint.endpointType)?.let { kind ->
            hub.onEndpoints(activeKind = kind)
        }
    }

    @androidx.annotation.RequiresApi(34)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<android.telecom.CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        availableEndpointsRaw = availableEndpoints
        val kinds = availableEndpoints.mapNotNull { Api34Audio.toKind(it.endpointType) }.toSet()
        hub.onEndpoints(availableKinds = kinds)
    }

    @androidx.annotation.RequiresApi(34)
    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        hub.onMute(isMuted)
    }

    override fun applyMute(muted: Boolean) {
        setMuted(muted)
        hub.onMute(muted)
    }

    override fun setLegacyRoute(kind: AudioRouteKind) {
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            Api34Audio.switchEndpoint(this, availableEndpointsRaw, kind) {
                setAudioRouteLegacy(kind)
            }
        } else {
            setAudioRouteLegacy(kind)
        }
    }

    @Suppress("DEPRECATION")
    private fun setAudioRouteLegacy(kind: AudioRouteKind) {
        val route = when (kind) {
            AudioRouteKind.SPEAKER -> CallAudioState.ROUTE_SPEAKER
            AudioRouteKind.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
            AudioRouteKind.WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
            AudioRouteKind.EARPIECE -> CallAudioState.ROUTE_EARPIECE
        }
        setAudioRoute(route)
    }

    @androidx.annotation.RequiresApi(34)
    private object Api34Audio {
        fun toKind(endpointType: Int): AudioRouteKind? = when (endpointType) {
            android.telecom.CallEndpoint.TYPE_EARPIECE -> AudioRouteKind.EARPIECE
            android.telecom.CallEndpoint.TYPE_BLUETOOTH -> AudioRouteKind.BLUETOOTH
            android.telecom.CallEndpoint.TYPE_WIRED_HEADSET -> AudioRouteKind.WIRED_HEADSET
            android.telecom.CallEndpoint.TYPE_SPEAKER -> AudioRouteKind.SPEAKER
            else -> null
        }

        fun switchEndpoint(
            service: DualPhoneInCallService,
            endpointsRaw: List<Any>,
            kind: AudioRouteKind,
            fallback: () -> Unit,
        ) {
            val target = endpointsRaw
                .filterIsInstance<android.telecom.CallEndpoint>()
                .firstOrNull { toKind(it.endpointType) == kind }
            if (target == null) {
                fallback()
                return
            }
            service.requestCallEndpointChange(
                target,
                service.mainExecutor,
                object : android.os.OutcomeReceiver<Void, android.telecom.CallEndpointException> {
                    override fun onResult(result: Void?) {}
                    override fun onError(error: android.telecom.CallEndpointException) {
                        fallback()
                    }
                },
            )
        }
    }
}

@AndroidEntryPoint
class DualCallScreeningService : CallScreeningService() {
    @Inject lateinit var contacts: PhoneIndexSource
    @Inject lateinit var blockedCalls: BlockedCallStore
    @Inject lateinit var callerId: CallerIdResolver

    override fun onScreenCall(details: Call.Details) {
        val number = details.handle?.schemeSpecificPart
        val known = if (number.isNullOrBlank()) false else runBlocking { contacts.lookup(number).first != null }
        // Politique « Bloquer les appels suspects » : score spam fort du numéro
        // (préfixes démarchage, STIR failed, flag Sable, marquage manuel).
        val verifStatus = if (Build.VERSION.SDK_INT >= 30) details.callerNumberVerificationStatus else 0
        val suspicious = if (!BlockPolicyCache.blockSuspicious || number.isNullOrBlank()) {
            false
        } else {
            try {
                val score = runBlocking {
                    withTimeoutOrNull(SPAM_SCORE_TIMEOUT_MS) { callerId.spamScore(number, verifStatus) }
                }
                score != null && score >= STRONG_SPAM_SCORE
            } catch (_: Exception) {
                false
            }
        }
        val action = try {
            BlockPolicyCache.decide(number, known, suspicious)
        } catch (_: Exception) {
            BlockAction.NOT_ENFORCED
        }
        val blocked = action == BlockAction.BLOCK && !PhoneNumbers.isEmergency(number)
        if (blocked) {
            recordScope.launch {
                runCatching {
                    blockedCalls.record(
                        number = number.orEmpty(),
                        name = runCatching { contacts.lookup(number.orEmpty()).first }.getOrNull(),
                        reason = BlockPolicyCache.reasonFor(number, BlockPolicyCache.mode, suspicious),
                    )
                }
            }
        }
        val response = if (blocked) {
            CallResponse.Builder().setDisallowCall(true).setRejectCall(true).setSkipNotification(false).build()
        } else {
            CallResponse.Builder().build()
        }
        respondToCall(details, response)
    }

    companion object {
        /** Écriture du journal des appels bloqués hors du thread du screening. */
        private val recordScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Bornes du calcul de score spam : ne jamais retarder le screening. */
        private const val SPAM_SCORE_TIMEOUT_MS = 900L
    }
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val entry = dagger.hilt.android.EntryPointAccessors.fromApplication(context.applicationContext, HubEntry::class.java)
        when (intent.action) {
            ANSWER -> entry.hub().answer()
            REJECT -> entry.hub().reject()
            DISCONNECT -> entry.hub().disconnect()
            TOGGLE_MUTE -> entry.hub().toggleMute()
            TOGGLE_SPEAKER -> entry.hub().toggleSpeaker()
            MERGE -> entry.hub().merge()
            REFRESH_MISSED_BADGE -> entry.callNotifier().startMissedBadgeSync()
        }
    }

    companion object {
        const val ANSWER = "com.dualphone.app.action.ANSWER"
        const val REJECT = "com.dualphone.app.action.REJECT"
        const val DISCONNECT = "com.dualphone.app.action.DISCONNECT"
        const val TOGGLE_MUTE = "com.dualphone.app.action.TOGGLE_MUTE"
        const val TOGGLE_SPEAKER = "com.dualphone.app.action.TOGGLE_SPEAKER"
        const val MERGE = "com.dualphone.app.action.MERGE"
        const val REFRESH_MISSED_BADGE = "com.dualphone.app.action.REFRESH_MISSED_BADGE"
    }
}

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface HubEntry {
    fun hub(): InCallHub
    fun callNotifier(): com.dualphone.app.notify.CallNotifier
}
