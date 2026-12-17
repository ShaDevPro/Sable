package app.sable.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.sable.MainActivity
import app.sable.R
import app.sable.telephony.NotificationActionReceiver

class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun ensureBaseChannels() {
        create(CHANNEL_MESSAGES, context.getString(R.string.notif_channel_messages), NotificationManager.IMPORTANCE_HIGH, null, false)
        create(CHANNEL_OTP, context.getString(R.string.notif_channel_otp), NotificationManager.IMPORTANCE_HIGH, null, false)
        create(CHANNEL_REMINDERS, context.getString(R.string.notif_channel_reminders), NotificationManager.IMPORTANCE_HIGH, null, false)
        ensureUnreadBadgeChannel()
    }

    /** Rappel d'engagement extrait d'un SMS (rendez-vous, échéance…). */
    fun notifyEngagement(engagementId: Long, conversationId: Long, title: String, address: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureBaseChannels()
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.engagement_notification_title))
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingActivity(conversationId, 42_000))
            .build()
        manager.notify((1_000_000L + engagementId).toInt(), notification)
    }

    fun updateUnreadBadge(unreadCount: Int, singleConversationId: Long? = null) {
        if (unreadCount <= 0) {
            manager.cancel(UNREAD_BADGE_NOTIFICATION_ID)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureBaseChannels()
        val notification = NotificationCompat.Builder(context, CHANNEL_UNREAD_BADGE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_unread_title))
            .setContentText(context.resources.getQuantityString(R.plurals.notif_unread_count, unreadCount, unreadCount))
            .setNumber(unreadCount)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setGroup(GROUP_MESSAGES)
            .setGroupSummary(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setAutoCancel(false)
            .setContentIntent(
                if (singleConversationId != null && singleConversationId > 0L) {
                    pendingActivity(singleConversationId, 41_000)
                } else {
                    pendingInbox(41_000)
                },
            )
            .setDeleteIntent(
                PendingIntent.getBroadcast(
                    context,
                    41_001,
                    Intent(context, NotificationActionReceiver::class.java)
                        .setAction(NotificationActionReceiver.ACTION_REFRESH_UNREAD_BADGE),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        manager.notify(UNREAD_BADGE_NOTIFICATION_ID, notification)
    }

    fun publish(alert: Alert) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureBaseChannels()
        val channel = if (alert.otp != null) CHANNEL_OTP else channelFor(alert)
        val shortcutId = "conv_${alert.conversationId}"
        pushShortcut(alert, shortcutId)
        val open = pendingActivity(alert.conversationId, 40_000)
        val me = Person.Builder().setName(context.getString(R.string.you)).setKey("me").build()
        val sender = Person.Builder().setName(alert.title).setKey(alert.addressKey).build()
        val style = NotificationCompat.MessagingStyle(me)
            .addMessage(alert.preview, alert.timestamp, if (alert.incoming) sender else me)
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(alert.title)
            .setContentText(alert.preview)
            .setStyle(style)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setGroup(GROUP_MESSAGES)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setShortcutId(shortcutId)
            .setVisibility(if (alert.secret) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(markReadAction(alert.conversationId))
        if (!alert.secret) {
            builder.addAction(replyAction(alert.conversationId))
        }
        if (!alert.otp.isNullOrBlank() && !alert.secret) {
            builder.addAction(copyAction(alert.conversationId, alert.otp, revealCode = !alert.maskOtp))
        }
        if (alert.bubbles && Build.VERSION.SDK_INT >= 30 && !alert.secret) {
            runCatching {
                builder.setBubbleMetadata(
                    NotificationCompat.BubbleMetadata.Builder(shortcutId)
                        .setDesiredHeight(600)
                        .build(),
                )
            }
        }
        manager.notify(alert.conversationId.toInt(), builder.build())
    }

    fun cancel(conversationId: Long) {
        manager.cancel(conversationId.toInt())
    }

    private fun channelFor(alert: Alert): String {
        if (!alert.perContact) return CHANNEL_MESSAGES
        val id = "contact_${alert.conversationId}_${alert.sound?.hashCode() ?: 0}"
        create(id, alert.title, NotificationManager.IMPORTANCE_HIGH, alert.sound, alert.bypassDnd)
        return id
    }

    private fun ensureUnreadBadgeChannel() {
        if (manager.getNotificationChannel(CHANNEL_UNREAD_BADGE) != null) return
        val channel = NotificationChannel(
            CHANNEL_UNREAD_BADGE,
            context.getString(R.string.notif_channel_unread_badge),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            setShowBadge(true)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun create(id: String, name: String, importance: Int, sound: String?, bypassDnd: Boolean, showBadge: Boolean = true) {
        if (manager.getNotificationChannel(id) != null) return
        val channel = NotificationChannel(id, name, importance).apply { setShowBadge(showBadge) }
        if (!sound.isNullOrBlank()) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            channel.setSound(Uri.parse(sound), attrs)
        }
        if (bypassDnd) channel.setBypassDnd(true)
        manager.createNotificationChannel(channel)
    }

    private fun pushShortcut(alert: Alert, shortcutId: String) {
        val icon = IconCompat.createWithBitmap(monogram(alert.title))
        val person = Person.Builder().setName(alert.title).setKey(alert.addressKey).setIcon(icon).build()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("sable://conversation/${alert.conversationId}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val shortcut = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(alert.title.take(30).ifBlank { context.getString(R.string.app_name) })
            .setLongLived(true)
            .setIcon(icon)
            .setIntent(intent)
            .setPerson(person)
            .setCategories(setOf("android.shortcut.conversation"))
            .setRank(0)
            .build()
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut) }
    }

    private fun replyAction(conversationId: Long): NotificationCompat.Action {
        val remote = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY)
            .setLabel(context.getString(R.string.notif_reply))
            .build()
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_REPLY
            data = Uri.parse("sable://reply/$conversationId")
            putExtra(NotificationActionReceiver.EXTRA_CONVERSATION, conversationId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            code(11, conversationId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, context.getString(R.string.notif_reply), pi)
            .addRemoteInput(remote)
            .setAllowGeneratedReplies(true)
            .build()
    }

    private fun markReadAction(conversationId: Long): NotificationCompat.Action {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_READ
            data = Uri.parse("sable://read/$conversationId")
            putExtra(NotificationActionReceiver.EXTRA_CONVERSATION, conversationId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            code(12, conversationId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, context.getString(R.string.notif_mark_read), pi).build()
    }

    private fun copyAction(conversationId: Long, otp: String, revealCode: Boolean): NotificationCompat.Action {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_COPY
            data = Uri.parse("sable://copy/$conversationId")
            putExtra(NotificationActionReceiver.EXTRA_CODE, otp)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            code(13, conversationId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val label = if (revealCode) {
            context.getString(R.string.copy_code_value, otp)
        } else {
            context.getString(R.string.notif_copy_code)
        }
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, label, pi).build()
    }

    private fun pendingActivity(conversationId: Long, salt: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("sable://conversation/$conversationId")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            code(salt, conversationId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun pendingInbox(salt: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("sable://inbox")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            code(salt, 0L),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun monogram(title: String): Bitmap {
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 64f
            textAlign = android.graphics.Paint.Align.CENTER
        }
        val letter = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
        canvas.drawText(letter, 64f, 84f, paint)
        return bitmap
    }

    private fun code(salt: Int, id: Long): Int = (salt * 1_000_003) xor id.toInt() xor (id ushr 32).toInt()

    data class Alert(
        val conversationId: Long,
        val title: String,
        val preview: String,
        val timestamp: Long,
        val addressKey: String,
        val incoming: Boolean,
        val otp: String?,
        val maskOtp: Boolean = false,
        val secret: Boolean,
        val bubbles: Boolean,
        val perContact: Boolean,
        val sound: String?,
        val bypassDnd: Boolean,
    )

    companion object {
        const val CHANNEL_MESSAGES = "messages"
        const val CHANNEL_OTP = "otp"
        const val CHANNEL_REMINDERS = "reminders"
        private const val CHANNEL_UNREAD_BADGE = "unread_badge_v2"
        private const val GROUP_MESSAGES = "sable_messages"
        private const val UNREAD_BADGE_NOTIFICATION_ID = 0x5341424C
    }
}
