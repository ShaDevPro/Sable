package app.sable.telephony

import android.app.Service
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.RemoteInput
import app.sable.SableApp
import app.sable.data.Notifier
import kotlinx.coroutines.launch

class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as SableApp
        app.graph.scope.launch {
            try {
                app.graph.messaging.onSmsDeliver(intent)
            } finally {
                pending.finish()
            }
        }
    }
}

class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as SableApp
        app.graph.scope.launch {
            try {
                app.graph.messaging.onMmsPush(intent)
            } finally {
                pending.finish()
            }
        }
    }
}

class StatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as SableApp
        val code = resultCode
        app.graph.scope.launch {
            try {
                app.graph.messaging.onStatus(intent, code)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SENT = "app.sable.SENT"
        const val ACTION_DELIVERED = "app.sable.DELIVERED"
        const val ACTION_MMS = "app.sable.MMS_SENT"
        const val ACTION_MMS_DOWNLOADED = "app.sable.MMS_DOWNLOADED"
        const val EXTRA_ID = "id"
        const val EXTRA_PART = "part"
        const val EXTRA_TOTAL = "total"
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as SableApp
        val id = intent.getLongExtra(StatusReceiver.EXTRA_ID, -1)
        app.graph.scope.launch {
            try {
                when (intent.action) {
                    ACTION_FLUSH -> if (id >= 0) app.graph.messaging.onFlush(id)
                    else -> app.graph.messaging.reschedulePending()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FLUSH = "app.sable.FLUSH"
        const val ACTION_REMIND = "app.sable.REMIND"
        const val ACTION_SNOOZE = "app.sable.SNOOZE"
        const val ACTION_BOOT = "app.sable.BOOT"
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as SableApp
        app.graph.scope.launch {
            try {
                when (intent.action) {
                    ACTION_REPLY -> {
                        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString().orEmpty()
                        val id = intent.getLongExtra(EXTRA_CONVERSATION, -1)
                        val conversation = app.graph.db.conversations().get(id)
                        val address = conversation?.addressKey?.substringBefore("|").orEmpty()
                        if (text.isNotBlank() && address.isNotBlank() && conversation != null) {
                            app.graph.messaging.queueSms(
                                listOf(address),
                                text,
                                conversation.subscriptionId,
                                null,
                                immediate = true,
                                scheduledAt = null,
                            )
                            app.graph.messaging.markRead(id)
                        }
                    }
                    ACTION_READ -> {
                        val id = intent.getLongExtra(EXTRA_CONVERSATION, -1)
                        if (id >= 0) app.graph.messaging.markRead(id)
                    }
                    ACTION_COPY -> {
                        val code = intent.getStringExtra(EXTRA_CODE).orEmpty()
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard.setPrimaryClip(ClipData.newPlainText("otp", code))
                    }
                    ACTION_REFRESH_UNREAD_BADGE -> {
                        val unreadCount = app.graph.db.conversations().totalUnreadCount()
                        val singleConversationId = app.graph.db.conversations().unreadConversationIds().singleOrNull()
                        Notifier(context).updateUnreadBadge(unreadCount, singleConversationId)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "app.sable.REPLY"
        const val ACTION_READ = "app.sable.READ"
        const val ACTION_COPY = "app.sable.COPY"
        const val ACTION_REFRESH_UNREAD_BADGE = "app.sable.REFRESH_UNREAD_BADGE"
        const val KEY_REPLY = "reply_text"
        const val EXTRA_CONVERSATION = "conversation"
        const val EXTRA_CODE = "code"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val app = context.applicationContext as SableApp
        app.graph.scope.launch {
            try {
                app.graph.messaging.reschedulePending()
            } finally {
                pending.finish()
            }
        }
    }
}

class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as SableApp
        val address = intent?.data?.schemeSpecificPart?.substringBefore('?').orEmpty()
        val body = intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent?.getStringExtra(Intent.EXTRA_SUBJECT)
            ?: ""
        app.graph.scope.launch {
            try {
                if (address.isNotBlank() && body.isNotBlank()) {
                    app.graph.messaging.queueSms(listOf(Uri.decode(address)), body, -1, null, immediate = true, scheduledAt = null)
                }
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }
}
