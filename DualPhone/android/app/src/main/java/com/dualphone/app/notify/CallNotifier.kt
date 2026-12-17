package com.dualphone.app.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.util.Log
import android.telecom.Call
import android.telecom.DisconnectCause
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dualphone.app.R
import com.dualphone.app.core.common.LiveCall
import com.dualphone.app.core.common.LiveCallState
import com.dualphone.app.core.permissions.granted
import com.dualphone.app.feature.phone.CallActionReceiver
import com.dualphone.app.feature.phone.InCallActivity
import com.dualphone.app.feature.phone.PhoneActivity
import com.dualphone.app.feature.phone.SABLE_PACKAGE
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Singleton
class CallNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val badgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var callLogObserver: ContentObserver? = null

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel("calls", context.getString(R.string.notif_channel_calls), NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel("ongoing", context.getString(R.string.notif_channel_ongoing), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel("missed", context.getString(R.string.notif_channel_missed), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { setShowBadge(true) },
        )
        nm.createNotificationChannel(
            NotificationChannel(
                "call_notes",
                context.getString(R.string.notif_channel_notes),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) },
        )
        nm.createNotificationChannel(
            NotificationChannel(
                "call_reminders",
                context.getString(R.string.notif_channel_reminders),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { setShowBadge(true) },
        )
    }

    @Synchronized
    fun startMissedBadgeSync() {
        if (!context.granted(Manifest.permission.READ_CALL_LOG)) return
        if (callLogObserver == null) {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    refreshMissedBadge()
                }
            }
            try {
                context.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
                callLogObserver = observer
            } catch (error: SecurityException) {
                Log.w(TAG, "Cannot observe the system call log for badge updates.", error)
                return
            }
        }
        refreshMissedBadge()
    }

    fun incoming(call: Call, isWaiting: Boolean = false, resolvedName: String? = null) {
        if (!canPost()) return
        val id = id(call)
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(context, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val answer = PendingIntent.getBroadcast(
            context, id + 1,
            Intent(context, CallActionReceiver::class.java).setAction(CallActionReceiver.ANSWER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val reject = PendingIntent.getBroadcast(
            context, id + 2,
            Intent(context, CallActionReceiver::class.java).setAction(CallActionReceiver.REJECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val number = call.details?.handle?.schemeSpecificPart
        val message = number?.takeIf { it.isNotBlank() }?.let {
            PendingIntent.getActivity(
                context, id + 3, smsIntent(it),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val name = resolvedName?.takeIf { it.isNotBlank() }
            ?: call.details?.callerDisplayName?.toString()
            ?: call.details?.handle?.schemeSpecificPart
            ?: context.getString(R.string.call_unknown)
        val statusText = if (isWaiting) {
            context.getString(R.string.call_waiting)
        } else {
            context.getString(R.string.notif_incoming)
        }
        val builder = NotificationCompat.Builder(context, "calls")
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(name)
            .setContentText(statusText)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.action_answer), answer)
            .addAction(0, context.getString(R.string.action_decline), reject)
        if (message != null) {
            builder.addAction(0, context.getString(R.string.action_message), message)
        }
        if (isWaiting) {
            builder.setSubText(context.getString(R.string.call_waiting))
            builder.setTicker(context.getString(R.string.call_waiting))
        }
        val notification = builder.build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun cancel(call: Call) {
        NotificationManagerCompat.from(context).cancel(id(call))
    }

    fun missed(call: Call, resolvedName: String? = null) {
        if (!canPost()) return
        val cause = call.details?.disconnectCause?.code
        if (cause != DisconnectCause.MISSED && cause != DisconnectCause.REJECTED) return
        startMissedBadgeSync()
        val name = resolvedName?.takeIf { it.isNotBlank() }
            ?: call.details?.callerDisplayName?.toString()
            ?: call.details?.handle?.schemeSpecificPart
            ?: context.getString(R.string.call_private)
        val open = PendingIntent.getActivity(
            context,
            42,
            Intent(context, PhoneActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val callNumber = call.details?.handle?.schemeSpecificPart
        val reply = callNumber?.takeIf { it.isNotBlank() }?.let {
            PendingIntent.getActivity(
                context, 43, smsIntent(it),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val missedBuilder = NotificationCompat.Builder(context, "missed")
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(context.getString(R.string.notif_missed_title))
            .setContentText(name)
            .setContentIntent(open)
            .setGroup(MISSED_GROUP)
            .setAutoCancel(true)
        if (reply != null) {
            missedBuilder.addAction(0, context.getString(R.string.action_message), reply)
        }
        val notification = missedBuilder.build()
        NotificationManagerCompat.from(context).notify(90_000 + id(call), notification)
        badgeScope.launch {
            delay(600)
            publishMissedBadge()
        }
    }

    private fun refreshMissedBadge() {
        badgeScope.launch { publishMissedBadge() }
    }

    private suspend fun publishMissedBadge() {
        if (!context.granted(Manifest.permission.READ_CALL_LOG)) {
            NotificationManagerCompat.from(context).cancel(MISSED_BADGE_ID)
            return
        }
        val cursor = try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls._ID),
                "${CallLog.Calls.TYPE}=? AND ${CallLog.Calls.NEW}=1",
                arrayOf(CallLog.Calls.MISSED_TYPE.toString()),
                null,
            )
        } catch (error: SecurityException) {
            Log.w(TAG, "Cannot read missed calls for the launcher badge.", error)
            return
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "The system call log rejected the badge query.", error)
            return
        }
        val count = cursor?.use { it.count } ?: run {
            Log.w(TAG, "The system call log returned no cursor for the badge query.")
            return
        }
        val notifications = NotificationManagerCompat.from(context)
        if (count == 0) {
            notifications.cancel(MISSED_BADGE_ID)
            return
        }
        if (!canPost()) return
        val open = PendingIntent.getActivity(
            context,
            MISSED_BADGE_ID,
            Intent(context, PhoneActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, "missed")
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(context.getString(R.string.notif_missed_badge_title))
            .setContentText(context.resources.getQuantityString(R.plurals.notif_missed_badge_count, count, count))
            .setNumber(count)
            .setCategory(Notification.CATEGORY_MISSED_CALL)
            .setGroup(MISSED_GROUP)
            .setGroupSummary(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setAutoCancel(false)
            .setContentIntent(open)
            .setDeleteIntent(
                PendingIntent.getBroadcast(
                    context,
                    MISSED_BADGE_ID + 1,
                    Intent(context, CallActionReceiver::class.java)
                        .setAction(CallActionReceiver.REFRESH_MISSED_BADGE),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        notifications.notify(MISSED_BADGE_ID, notification)
    }

    fun ongoing(call: LiveCall, isMuted: Boolean, isSpeaker: Boolean) {
        if (!canPost()) return
        val name = call.displayName
            ?: if (call.restricted) context.getString(R.string.call_private)
            else if (call.number.isNotBlank()) call.number
            else context.getString(R.string.call_unknown)

        val statusText = when (call.state) {
            LiveCallState.HOLDING -> context.getString(R.string.call_holding)
            LiveCallState.DIALING -> context.getString(R.string.call_dialing)
            LiveCallState.CONNECTING -> context.getString(R.string.call_connecting)
            else -> context.getString(R.string.call_active)
        }

        val open = PendingIntent.getActivity(
            context,
            ONGOING_CALL_ID,
            Intent(context, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val hangup = PendingIntent.getBroadcast(
            context,
            ONGOING_CALL_ID + 1,
            Intent(context, CallActionReceiver::class.java).setAction(CallActionReceiver.DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val mute = PendingIntent.getBroadcast(
            context,
            ONGOING_CALL_ID + 2,
            Intent(context, CallActionReceiver::class.java).setAction(CallActionReceiver.TOGGLE_MUTE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val speaker = PendingIntent.getBroadcast(
            context,
            ONGOING_CALL_ID + 3,
            Intent(context, CallActionReceiver::class.java).setAction(CallActionReceiver.TOGGLE_SPEAKER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val muteLabel = if (isMuted) context.getString(R.string.action_unmute) else context.getString(R.string.action_mute)
        val speakerLabel = if (isSpeaker) context.getString(R.string.action_earpiece) else context.getString(R.string.action_speaker)

        val builder = NotificationCompat.Builder(context, "ongoing")
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(name)
            .setContentText(statusText)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.action_hangup), hangup)
            .addAction(0, muteLabel, mute)
            .addAction(0, speakerLabel, speaker)

        if (call.state == LiveCallState.ACTIVE && call.connectTimeMillis != null && call.connectTimeMillis > 0) {
            builder.setUsesChronometer(true)
            builder.setWhen(call.connectTimeMillis)
        } else {
            builder.setUsesChronometer(false)
        }

        NotificationManagerCompat.from(context).notify(ONGOING_CALL_ID, builder.build())
    }

    fun cancelOngoing() {
        NotificationManagerCompat.from(context).cancel(ONGOING_CALL_ID)
    }

    /**
     * Proposition discrète « Ajouter une note » postée juste après un appel
     * sortant ou reçu terminé (chantier T7). Un seul id : un nouvel appel
     * remplace la notification précédente.
     */
    fun notePrompt(number: String, name: String?) {
        if (!canPost()) return
        if (number.isBlank()) return
        val open = PendingIntent.getActivity(
            context,
            NOTE_PROMPT_ID,
            Intent(context, PhoneActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val display = name?.takeIf { it.isNotBlank() } ?: number
        val notification = NotificationCompat.Builder(context, CHANNEL_NOTES)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(context.getString(R.string.notif_note_title))
            .setContentText(context.getString(R.string.notif_note_text, display))
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setAutoCancel(true)
            .setShowWhen(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTE_PROMPT_ID, notification)
    }

    /** Rappel planifié « Rappeler X » avec action d'appel direct (chantier T7). */
    fun reminder(name: String, number: String?) {
        if (!canPost()) return
        val display = name.takeIf { it.isNotBlank() } ?: number
            ?: context.getString(R.string.call_unknown)
        val callIntent = if (number.isNullOrBlank()) {
            Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val open = PendingIntent.getActivity(
            context,
            REMINDER_BASE_ID,
            callIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(context.getString(R.string.notif_reminder_title))
            .setContentText(context.getString(R.string.notif_reminder_text, display))
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(REMINDER_BASE_ID, notification)
    }

    private fun canPost(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && !context.granted(Manifest.permission.POST_NOTIFICATIONS)) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Intent « répondre par SMS » vers Sable si installé, sinon l'app SMS par défaut. */
    private fun smsIntent(number: String): Intent {
        val base = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val preferred = Intent(base).setPackage(SABLE_PACKAGE)
        return if (preferred.resolveActivity(context.packageManager) != null) preferred else base
    }

    private fun id(call: Call) = System.identityHashCode(call) and 0xffff

    companion object {
        const val TAG = "DualPhoneCallBadge"
        const val MISSED_GROUP = "dualphone_missed_calls"
        const val MISSED_BADGE_ID = 0x44504D43
        const val ONGOING_CALL_ID = 0x4450434C
        const val CHANNEL_NOTES = "call_notes"
        const val CHANNEL_REMINDERS = "call_reminders"
        const val NOTE_PROMPT_ID = 0x44504E31
        const val REMINDER_BASE_ID = 0x44504E32
    }
}
