package app.sable.telephony

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.provider.Settings as AndroidSettings
import android.provider.Telephony
import android.telephony.PhoneNumberUtils
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.FileProvider
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.room.withTransaction
import app.sable.data.Notifier
import app.sable.data.Settings
import app.sable.data.SettingsStore
import app.sable.data.SharedBlockCache
import app.sable.data.Vault
import app.sable.db.AttachmentEntity
import app.sable.db.BlockedEntity
import app.sable.db.ConversationEntity
import app.sable.db.EngagementEntity
import app.sable.db.MessageEntity
import app.sable.db.ParticipantEntity
import app.sable.db.SableDatabase
import app.sable.domain.ArabicNormalizer
import app.sable.domain.Categorizer
import app.sable.domain.CategoryRule
import app.sable.domain.EngagementDetector
import app.sable.domain.LinkSafety
import app.sable.domain.MessageCategory
import app.sable.domain.escapeLikeQuery
import app.sable.domain.messageFtsPrefixQuery
import app.sable.worker.EngagementWorker
import app.sable.domain.MessageTransport
import app.sable.domain.OtpDetector
import app.sable.domain.OutboundMessage
import app.sable.domain.ReactionDetector
import app.sable.domain.SmsDeliveryReceipt
import app.sable.domain.smsDeliveryReceipt
import app.sable.domain.smsDeliveryStatus
import com.example.android.mmslib.ContentType
import com.example.android.mmslib.pdu.CharacterSets
import com.example.android.mmslib.pdu.EncodedStringValue
import com.example.android.mmslib.pdu.NotificationInd
import com.example.android.mmslib.pdu.PduBody
import com.example.android.mmslib.pdu.PduComposer
import com.example.android.mmslib.pdu.PduHeaders
import com.example.android.mmslib.pdu.PduParser
import com.example.android.mmslib.pdu.PduPart
import com.example.android.mmslib.pdu.RetrieveConf
import com.example.android.mmslib.pdu.SendReq
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import java.util.Locale

class Messaging(
    private val context: Context,
    private val db: SableDatabase,
    private val settingsStore: SettingsStore,
    private val vault: Vault,
    private val scope: CoroutineScope,
    /** Vérification IA async d'un SMS suspect (branchée par AppGraph, null si non configurée). */
    private val aiSecurityCheck: (suspend (address: String, body: String) -> String?)? = null,
) : MessageTransport {
    private val notifier = Notifier(context)
    private val gate = Mutex()
    private val mmsPartContentUri = Uri.parse("content://mms/part")
    private var observing = false
    private val memoryFlushJobs = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.Job>()
    private val pendingFailureJobs = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.Job>()
    private val aiCheckTimestamps = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Une vérification IA anti-spam au maximum par conversation et par jour. */
    private val aiCheckCooldownMs = 24 * 60 * 60_000L

    fun start() {
        notifier.ensureBaseChannels()
        if (!observing) {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    scope.launch { syncRecent() }
                }
            }
            val contactsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    scope.launch { refreshContactNames() }
                }
            }
            runCatching { context.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer) }
            runCatching { context.contentResolver.registerContentObserver(Telephony.Mms.CONTENT_URI, true, observer) }
            runCatching { context.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, contactsObserver) }
            observing = true
        }
        scope.launch {
            repairInvalidTimestamps()
            reschedulePending()
            syncRecent()
            refreshContactNames()
            refreshChrome()
        }
    }

    suspend fun refreshContactNames() = withContext(Dispatchers.IO) {
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_CONTACTS,
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return@withContext

        db.conversations().all().forEach { conversation ->
            val addresses = db.participants().forConversation(conversation.id)
                .map { it.address }
                .ifEmpty { conversation.addressKey.split("|").filter(String::isNotBlank) }
            if (addresses.isEmpty()) return@forEach
            val names = addresses.map { address ->
                Phonebook.lookup(context, address).first?.takeIf(String::isNotBlank) ?: address
            }
            val title = if (names.size == 1) names.first() else names.joinToString(", ")
            if (title != conversation.title) {
                db.conversations().update(conversation.copy(title = title))
            }
        }
    }

    fun messages(conversationId: Long): Flow<PagingData<MessageEntity>> =
        Pager(PagingConfig(pageSize = 40, prefetchDistance = 20, enablePlaceholders = false)) {
            db.messages().paging(conversationId)
        }.flow

    override suspend fun send(message: OutboundMessage) {
        if (message.mediaPath != null) {
            val bytes = File(message.mediaPath).readBytes()
            sendMms(message.addresses, message.body, message.subscriptionId, bytes, message.mediaMime ?: "application/octet-stream", "media")
        } else {
            for (address in message.addresses) {
                queueSms(listOf(address), message.body, message.subscriptionId, null, immediate = false, scheduledAt = null)
            }
        }
    }

    suspend fun queueSms(
        addresses: List<String>,
        body: String,
        subscriptionId: Int,
        replyToId: Long?,
        immediate: Boolean,
        scheduledAt: Long?,
    ): Long {
        val settings = settingsStore.get()
        val preferredSub = if (subscriptionId >= 0) subscriptionId else settings.defaultSubId
        val sub = resolveSubscriptionId(context, preferredSub)
        val conversation = ensureConversation(addresses, sub, group = false)
        val now = System.currentTimeMillis()
        val sendAt = scheduledAt ?: if (immediate) now else now + settings.undoSeconds * 1000L
        val status = if (scheduledAt != null && scheduledAt > now + settings.undoSeconds * 1000L) "scheduled" else "queued"
        val storedBody = if (conversation.privateLocked) "" else body
        val cipher = if (conversation.privateLocked) vault.encrypt(body) else null
        val id = db.messages().insert(
            MessageEntity(
                conversationId = conversation.id,
                body = storedBody,
                bodyNorm = if (conversation.privateLocked) "" else ArabicNormalizer.normalize(body),
                bodyCipher = cipher,
                timestamp = now,
                direction = "out",
                status = status,
                address = addresses.firstOrNull().orEmpty(),
                subscriptionId = sub,
                read = true,
                replyToId = replyToId,
                sendAt = sendAt,
            ),
        )
        touchConversation(conversation.id, preview(conversation, body), now)
        arm(id, sendAt)
        scheduleMemoryFlush(id, sendAt)
        refreshChrome()
        return id
    }

    private fun scheduleMemoryFlush(messageId: Long, sendAt: Long) {
        memoryFlushJobs.remove(messageId)?.cancel()
        val delayMs = (sendAt - System.currentTimeMillis()).coerceAtLeast(0)
        val job = scope.launch {
            if (delayMs > 0) kotlinx.coroutines.delay(delayMs)
            onFlush(messageId)
        }
        memoryFlushJobs[messageId] = job
    }

    suspend fun sendMms(
        addresses: List<String>,
        body: String,
        subscriptionId: Int,
        media: ByteArray?,
        mime: String?,
        filename: String?,
    ): Long {
        val settings = settingsStore.get()
        val sub = if (subscriptionId >= 0) subscriptionId else settings.defaultSubId
        val limit = mmsLimit(sub)
        val packed = if (media != null && mime?.startsWith("image/") == true) compressImage(media, limit) else media
        if (packed != null && packed.size > limit) error("too_large")
        val conversation = ensureConversation(addresses, sub, group = addresses.size > 1)
        val now = System.currentTimeMillis()
        val id = db.messages().insert(
            MessageEntity(
                conversationId = conversation.id,
                body = if (conversation.privateLocked) "" else body,
                bodyNorm = if (conversation.privateLocked) "" else ArabicNormalizer.normalize(body),
                bodyCipher = if (conversation.privateLocked) vault.encrypt(body) else null,
                timestamp = now,
                direction = "out",
                status = "sending",
                address = addresses.joinToString(","),
                subscriptionId = sub,
                isMms = true,
                read = true,
                mimeSummary = mime,
            ),
        )
        if (packed != null && mime != null) {
            val file = File(attachmentDir(), "out-$id.bin")
            file.writeBytes(packed)
            db.attachments().insert(AttachmentEntity(messageId = id, mime = mime, path = file.absolutePath, size = packed.size.toLong(), name = filename))
        }
        val from = lineNumber(sub)
        val pdu = buildPdu(from, addresses, body, packed, mime, filename)
        if (pdu == null) {
            fail(id, "pdu")
            return id
        }
        val uri = writePdu(pdu, id)
        val sent = pending(StatusReceiver.ACTION_MMS, id, 0, 1)
        runCatching {
            smsManager(context, sub).sendMultimediaMessage(context, uri, null, null, sent)
        }.onFailure {
            fail(id, "permission")
        }
        touchConversation(conversation.id, preview(conversation, body.ifBlank { mime ?: "MMS" }), now)
        refreshChrome()
        return id
    }

    suspend fun broadcast(addresses: List<String>, body: String, subscriptionId: Int, scheduledAt: Long? = null) {
        for (address in addresses) {
            queueSms(listOf(address), body, subscriptionId, null, immediate = false, scheduledAt = scheduledAt)
        }
    }

    suspend fun cancelQueued(messageId: Long) {
        memoryFlushJobs.remove(messageId)?.cancel()
        pendingFailureJobs.remove(messageId)?.cancel()
        val message = db.messages().get(messageId) ?: return
        if (message.status != "queued" && message.status != "scheduled") return
        db.messages().update(message.copy(status = "failed", error = "cancelled"))
        cancelArm(messageId)
    }

    suspend fun resend(messageId: Long) {
        memoryFlushJobs.remove(messageId)?.cancel()
        pendingFailureJobs.remove(messageId)?.cancel()
        val message = db.messages().get(messageId) ?: return
        val body = reveal(message)
        val now = System.currentTimeMillis()
        val sub = resolveSubscriptionId(context, message.subscriptionId)
        db.messages().update(
            message.copy(
                status = "queued",
                error = null,
                sendAt = now,
                subscriptionId = sub,
                partsAck = 0,
                deliveryRequested = false,
                partsDelivered = 0,
                partsDeliveryReported = 0,
            ),
        )
        if (message.isMms) {
            val attachment = db.attachments().forMessage(messageId).firstOrNull()
            val bytes = attachment?.let { runCatching { File(it.path).readBytes() }.getOrNull() }
            val addresses = db.participants().forConversation(message.conversationId).map { it.address }.ifEmpty {
                message.address.split(",").filter { it.isNotBlank() }
            }
            sendMms(addresses, body, sub, bytes, attachment?.mime, attachment?.name)
            db.messages().delete(messageId)
        } else {
            arm(messageId, now)
            scheduleMemoryFlush(messageId, now)
        }
    }

    suspend fun onFlush(messageId: Long) {
        memoryFlushJobs.remove(messageId)
        gate.withLock {
            val message = db.messages().get(messageId) ?: return
            if (message.status != "queued" && message.status != "scheduled") return
            if (message.sendAt > System.currentTimeMillis() + 1500) return
            val body = reveal(message)
            val sub = resolveSubscriptionId(context, message.subscriptionId)
            val manager = try {
                smsManager(context, sub)
            } catch (error: Exception) {
                failSmsSubmission(messageId, error, "invalid_subscription")
                return@withLock
            }
            val parts = try {
                manager.divideMessage(body)
            } catch (error: Exception) {
                failSmsSubmission(messageId, error, "invalid_message")
                return@withLock
            }
            val destination = smsDestination(message.address, sub)
            val sendingMessage = message.copy(
                address = destination,
                subscriptionId = sub,
            )
            val settings = settingsStore.get()
            db.messages().update(
                sendingMessage.copy(
                    status = "sending",
                    partsTotal = parts.size,
                    partsAck = 0,
                    deliveryRequested = settings.deliveryReports,
                    partsDelivered = 0,
                    partsDeliveryReported = 0,
                ),
            )
            val sentIntents = ArrayList<PendingIntent>()
            val deliveryIntents = ArrayList<PendingIntent>()
            parts.forEachIndexed { index, _ ->
                sentIntents += pending(StatusReceiver.ACTION_SENT, messageId, index, parts.size)
                if (settings.deliveryReports) {
                    deliveryIntents += pending(StatusReceiver.ACTION_DELIVERED, messageId, index, parts.size)
                }
            }
            try {
                if (parts.size == 1) {
                    manager.sendTextMessage(destination, null, body, sentIntents[0], deliveryIntents.firstOrNull())
                } else {
                    manager.sendMultipartTextMessage(
                        destination,
                        null,
                        parts,
                        sentIntents,
                        if (deliveryIntents.isEmpty()) null else deliveryIntents,
                    )
                }
            } catch (error: Exception) {
                failSmsSubmission(messageId, error, "send_exception")
            }
        }
    }

    suspend fun onSmsDeliver(intent: Intent) {
        gate.withLock {
            val pdus = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            if (pdus.isEmpty()) return
            val body = pdus.joinToString(separator = "") { it.displayMessageBody.orEmpty() }
            val address = pdus.first().displayOriginatingAddress.orEmpty()
            val timestamp = System.currentTimeMillis()
            val sub = subscriptionIdFrom(intent)
            ingestSms(address, body, timestamp, sub, null, inbox = true, notify = true)
        }
    }

    suspend fun onMmsPush(intent: Intent) {
        val raw = intent.getByteArrayExtra("data") ?: return
        val parsed = runCatching { PduParser(raw, false).parse() }.getOrNull()
        val notification = parsed as? NotificationInd ?: return
        val location = notification.contentLocation?.toString(Charsets.US_ASCII) ?: return
        val from = notification.from?.string?.substringBefore("/") ?: ""
        val sub = subscriptionIdFrom(intent)
        val settings = settingsStore.get()
        val conversation = ensureConversation(listOf(from.ifBlank { "mms" }), sub, group = false)
        val now = System.currentTimeMillis()
        val id = db.messages().insert(
            MessageEntity(
                conversationId = conversation.id,
                body = "",
                bodyNorm = "",
                timestamp = now,
                direction = "in",
                status = "download",
                address = from,
                subscriptionId = sub,
                isMms = true,
                read = false,
                mimeSummary = location,
            ),
        )
        touchConversation(conversation.id, context.getString(app.sable.R.string.download), now, incoming = true)
        if (shouldAutoDownload(settings, sub)) {
            downloadMms(id)
        } else if (!conversation.muted && !conversation.blocked) {
            notifyIncoming(conversation, context.getString(app.sable.R.string.download), null)
        }
    }

    suspend fun downloadMms(messageId: Long) {
        val message = db.messages().get(messageId) ?: return
        val location = message.mimeSummary?.lineSequence()?.firstOrNull().orEmpty()
        if (!location.startsWith("http")) return
        val file = File(cacheMms(), "in-$messageId.dat")
        val uri = fileUri(file)
        db.messages().update(message.copy(status = "downloading", error = file.name))
        val done = pending(StatusReceiver.ACTION_MMS_DOWNLOADED, messageId, 0, 1)
        runCatching {
            smsManager(context, message.subscriptionId).downloadMultimediaMessage(context, location, uri, null, done)
        }.onFailure {
            db.messages().update(message.copy(status = "failed", error = "download"))
        }
    }

    suspend fun onStatus(intent: Intent, resultCode: Int) {
        val id = intent.getLongExtra(StatusReceiver.EXTRA_ID, -1)
        if (id < 0) return
        gate.withLock {
            val message = db.messages().get(id) ?: return@withLock
            when (intent.action) {
                StatusReceiver.ACTION_SENT -> {
                    val total = intent.getIntExtra(StatusReceiver.EXTRA_TOTAL, message.partsTotal).coerceAtLeast(1)
                    if (resultCode != Activity.RESULT_OK) {
                        if (message.status in setOf("failed", "delivered", "delivery_failed", "sent", "awaiting_delivery")) {
                            return@withLock
                        }
                        val modemError = intent.getIntExtra(SMS_ERROR_CODE_EXTRA, -1)
                        val errorCode = smsErrorCode(resultCode, modemError)
                        Log.e(TAG, "SMS send callback failed (result=$resultCode, modem=$modemError).")
                        if (isImmediateSmsFailure(resultCode)) {
                            pendingFailureJobs.remove(id)?.cancel()
                            commitSmsSendFailure(message, errorCode)
                        } else {
                            scheduleDeferredSmsFailure(id, errorCode)
                        }
                        return@withLock
                    }
                    pendingFailureJobs.remove(id)?.cancel()
                    if (message.status == "delivered") return@withLock
                    val ack = (message.partsAck + 1).coerceAtMost(total)
                    val deliveredParts = message.partsDelivered.coerceAtMost(total)
                    val status = smsDeliveryStatus(
                        ack,
                        deliveredParts,
                        message.partsDeliveryReported,
                        total,
                        message.deliveryRequested,
                    )
                    val updated = message.copy(
                        partsAck = ack,
                        partsTotal = total,
                        partsDelivered = deliveredParts,
                        partsDeliveryReported = message.partsDeliveryReported.coerceAtMost(total),
                        status = status,
                        error = null,
                    )
                    db.messages().update(updated)
                    if (ack >= total) {
                        val providerStatus = when (status) {
                            "delivered" -> Telephony.Sms.STATUS_COMPLETE
                            "awaiting_delivery" -> Telephony.Sms.STATUS_PENDING
                            "delivery_failed" -> Telephony.Sms.STATUS_FAILED
                            else -> Telephony.Sms.STATUS_NONE
                        }
                        writeSmsProvider(
                            updated,
                            reveal(updated),
                            Telephony.Sms.MESSAGE_TYPE_SENT,
                            providerStatus,
                        )
                    }
                }
                StatusReceiver.ACTION_DELIVERED -> {
                    if (!message.deliveryRequested) return@withLock
                    val receipt = deliveryReceipt(intent, resultCode) ?: return@withLock
                    if (receipt == SmsDeliveryReceipt.PENDING || receipt == SmsDeliveryReceipt.UNKNOWN) {
                        Log.i(TAG, "SMS delivery report is not final (receipt=$receipt).")
                        return@withLock
                    }
                    if (receipt == SmsDeliveryReceipt.DELIVERED || receipt == SmsDeliveryReceipt.FAILED) {
                        pendingFailureJobs.remove(id)?.cancel()
                    }
                    if (message.status == "failed" && receipt != SmsDeliveryReceipt.DELIVERED) return@withLock

                    val total = message.partsTotal.coerceAtLeast(1)
                    val reportedParts = (message.partsDeliveryReported + 1).coerceAtMost(total)
                    val deliveredParts = if (receipt == SmsDeliveryReceipt.DELIVERED) {
                        (message.partsDelivered + 1).coerceAtMost(total)
                    } else {
                        message.partsDelivered.coerceAtMost(total)
                    }
                    val sentParts = max(message.partsAck, deliveredParts)
                    val status = when {
                        receipt == SmsDeliveryReceipt.FAILED -> "delivery_failed"
                        message.status == "failed" && deliveredParts < total -> "failed"
                        else -> smsDeliveryStatus(sentParts, deliveredParts, reportedParts, total, true)
                    }
                    val updated = message.copy(
                        partsAck = sentParts,
                        partsDelivered = deliveredParts,
                        partsDeliveryReported = reportedParts,
                        status = status,
                        error = if (status == "delivered") null else message.error,
                    )
                    Log.i(TAG, "SMS delivery report received (receipt=$receipt, status=$status).")
                    db.messages().update(updated)
                    when (status) {
                        "delivered" -> writeSmsProvider(
                            updated,
                            reveal(updated),
                            Telephony.Sms.MESSAGE_TYPE_SENT,
                            Telephony.Sms.STATUS_COMPLETE,
                        )
                        "delivery_failed" -> writeSmsProvider(
                            updated,
                            reveal(updated),
                            Telephony.Sms.MESSAGE_TYPE_FAILED,
                            Telephony.Sms.STATUS_FAILED,
                        )
                    }
                }
                StatusReceiver.ACTION_MMS -> {
                    if (resultCode == Activity.RESULT_OK) {
                        db.messages().update(message.copy(status = "sent"))
                        writeMmsProvider(message, reveal(message))
                    } else {
                        fail(id, "mms_$resultCode")
                    }
                }
                StatusReceiver.ACTION_MMS_DOWNLOADED -> {
                    val file = File(cacheMms(), message.error ?: return@withLock)
                    val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@withLock
                    val parsed = runCatching { PduParser(bytes, false).parse() }.getOrNull()
                    val conf = parsed as? RetrieveConf
                    val text = conf?.let { textFrom(it) }.orEmpty()
                    val private = db.conversations().get(message.conversationId)?.privateLocked == true
                    db.messages().update(
                        message.copy(
                            body = if (private) "" else text,
                            bodyNorm = if (private) "" else ArabicNormalizer.normalize(text),
                            bodyCipher = if (private) vault.encrypt(text) else null,
                            status = "received",
                            error = null,
                        ),
                    )
                    conf?.let { saveParts(id, it) }
                    val conversation = db.conversations().get(message.conversationId) ?: return@withLock
                    touchConversation(conversation.id, preview(conversation, text.ifBlank { "MMS" }), System.currentTimeMillis(), incoming = true)
                    if (!conversation.muted && !conversation.blocked) notifyIncoming(conversation, text, OtpDetector.detect(message.address, text))
                }
            }
            refreshChrome()
        }
    }

    suspend fun importAll(onProgress: (Int) -> Unit) {
        if (!isDefaultSms()) return
        gate.withLock {
            var count = 0
            var offset = 0
            while (true) {
                val batch = querySms(offset, 300)
                if (batch.isEmpty()) break
                for (row in batch) {
                    ingestSms(row.address, row.body, row.date, row.subId, row.id, inbox = row.inbox, notify = false)
                    count++
                }
                offset += batch.size
                onProgress(count)
                if (batch.size < 300) break
            }
            // Les MMS ne vivent pas dans la table SMS : on les rapatrie séparément.
            count += importMms()
            onProgress(count)
            settingsStore.update { it.copy(imported = true) }
        }
    }

    suspend fun syncRecent() {
        if (!isDefaultSms()) return
        gate.withLock {
            val since = System.currentTimeMillis() - 3 * 24 * 60 * 60 * 1000L
            val rows = querySmsSince(since)
            for (row in rows) {
                if (db.messages().countTelephony(row.id, "sms") > 0) continue
                ingestSms(row.address, row.body, row.date, row.subId, row.id, inbox = row.inbox, notify = false)
            }
        }
    }

    suspend fun markRead(conversationId: Long) {
        db.messages().markRead(conversationId)
        val conversation = db.conversations().get(conversationId) ?: run {
            refreshChrome()
            return
        }
        db.conversations().update(conversation.copy(unreadCount = 0))
        notifier.cancel(conversationId)
        if (isDefaultSms()) {
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            db.messages().forConversation(conversationId).forEach { message ->
                val telephonyId = message.telephonyId ?: return@forEach
                if (message.telephonyKind == "sms") {
                    runCatching {
                        context.contentResolver.update(
                            ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, telephonyId),
                            values,
                            null,
                            null,
                        )
                    }
                }
            }
        }
        refreshChrome()
    }

    suspend fun markUnread(conversationId: Long) {
        val conversation = db.conversations().get(conversationId) ?: return
        val latestIncoming = db.messages().latestIncoming(conversationId)
        if (latestIncoming != null && latestIncoming.read) {
            db.messages().update(latestIncoming.copy(read = false))
            val telephonyId = latestIncoming.telephonyId
            if (telephonyId != null && latestIncoming.telephonyKind == "sms" && isDefaultSms()) {
                runCatching {
                    context.contentResolver.update(
                        ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, telephonyId),
                        ContentValues().apply {
                            put(Telephony.Sms.READ, 0)
                            put(Telephony.Sms.SEEN, 0)
                        },
                        null,
                        null,
                    )
                }.onFailure { error ->
                    Log.w(TAG, "Cannot mark the system SMS row unread.", error)
                }
            }
        }
        val unread = db.messages().unread(conversationId).coerceAtLeast(1)
        db.conversations().update(conversation.copy(unreadCount = unread))
        refreshChrome()
    }

    suspend fun deleteMessage(messageId: Long) {
        memoryFlushJobs.remove(messageId)?.cancel()
        pendingFailureJobs.remove(messageId)?.cancel()
        val message = db.messages().get(messageId) ?: return
        db.attachments().forMessage(messageId).forEach { file ->
            runCatching { File(file.path).delete() }
        }
        if (message.telephonyId != null && message.telephonyKind == "sms" && isDefaultSms()) {
            runCatching {
                context.contentResolver.delete(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, message.telephonyId), null, null)
            }
        }
        db.messages().delete(messageId)
        val latest = db.messages().latest(message.conversationId)
        val conversation = db.conversations().get(message.conversationId) ?: return
        db.conversations().update(
            conversation.copy(
                snippet = latest?.body.orEmpty(),
                timestamp = latest?.timestamp ?: conversation.timestamp,
                unreadCount = db.messages().unread(conversation.id),
            ),
        )
        refreshChrome()
    }

    suspend fun deleteConversation(id: Long) {
        db.messages().forConversation(id).forEach { deleteMessage(it.id) }
        db.conversations().delete(id)
        notifier.cancel(id)
        refreshChrome()
    }

    suspend fun block(address: String, reportSpam: Boolean) {
        val normalized = Addresses.normalize(address)
        if (db.blocked().isBlocked(normalized) == 0) {
            db.blocked().insert(BlockedEntity(normalized, System.currentTimeMillis()))
        }
        settingsStore.setSharedBlockedNumber(normalized, blocked = true)
        try {
            if (android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(context)) {
                val values = ContentValues().apply {
                    put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, address)
                }
                context.contentResolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
            }
        } catch (error: SecurityException) {
            Log.w(TAG, "Cannot add the number to the system block list.", error)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "The system block list rejected the number.", error)
        }
        findSingleConversation(address)?.let { conversation ->
            db.conversations().update(
                conversation.copy(
                    blocked = true,
                    spam = conversation.spam || reportSpam,
                    unreadCount = if (reportSpam) 0 else conversation.unreadCount,
                ),
            )
            if (reportSpam) {
                db.messages().markRead(conversation.id)
                notifier.cancel(conversation.id)
            }
        }
        refreshChrome()
    }

    suspend fun unblock(address: String) {
        val normalized = Addresses.normalize(address)
        db.blocked().delete(normalized)
        settingsStore.setSharedBlockedNumber(normalized, blocked = false)
        try {
            if (android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(context)) {
                val matchingNumbers = systemBlocked()
                    .filter { Addresses.normalize(it) == normalized }
                    .ifEmpty { listOf(address) }
                matchingNumbers.forEach { original ->
                    context.contentResolver.delete(
                        android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                        "${android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER}=?",
                        arrayOf(original),
                    )
                }
            }
        } catch (error: SecurityException) {
            Log.w(TAG, "Cannot remove the number from the system block list.", error)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "The system block list rejected the removal request.", error)
        }
        findSingleConversation(address)?.let {
            db.conversations().update(it.copy(blocked = false, spam = false))
        }
        refreshChrome()
    }

    suspend fun setPrivate(conversationId: Long, locked: Boolean) {
        val conversation = db.conversations().get(conversationId) ?: return
        if (locked) {
            val encrypted = db.messages().forConversation(conversationId).mapNotNull { message ->
                if (message.bodyCipher == null && message.body.isNotEmpty()) {
                    message.copy(bodyCipher = vault.encrypt(message.body), body = "", bodyNorm = "")
                } else null
            }
            db.withTransaction {
                encrypted.forEach { db.messages().update(it) }
                db.conversations().update(conversation.copy(privateLocked = true, snippet = ""))
            }
        } else {
            val restored = db.messages().forConversation(conversationId).map { message ->
                val cipher = message.bodyCipher
                if (cipher.isNullOrBlank()) message
                else {
                    val body = vault.decrypt(cipher)
                    message.copy(body = body, bodyNorm = ArabicNormalizer.normalize(body), bodyCipher = null)
                }
            }
            val latestBody = restored.maxByOrNull { it.timestamp }?.body.orEmpty().take(120)
            db.withTransaction {
                restored.forEach { db.messages().update(it) }
                db.conversations().update(conversation.copy(privateLocked = false, snippet = latestBody))
            }
        }
    }

    fun reveal(message: MessageEntity): String {
        val cipher = message.bodyCipher
        if (!cipher.isNullOrBlank()) {
            return runCatching { vault.decrypt(cipher) }.getOrDefault("")
        }
        return message.body
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun search(
        query: String,
        sender: String,
        fromTs: Long,
        toTs: Long,
        mediaOnly: Boolean,
        linkOnly: Boolean,
        category: String,
        sub: Int,
        includePrivate: Boolean,
    ): List<MessageEntity> {
        val norm = ArabicNormalizer.normalize(query).trim()
        val likeNorm = escapeLikeQuery(norm)
        val likeSender = escapeLikeQuery(sender)
        val match = messageFtsPrefixQuery(norm)
        if (match == null) {
            return db.messages().searchLike(likeNorm, likeSender, fromTs, toTs, if (mediaOnly) 1 else 0, if (linkOnly) 1 else 0, category, sub)
        }
        return try {
            db.messages().searchFts(match, likeSender, fromTs, toTs, if (mediaOnly) 1 else 0, if (linkOnly) 1 else 0, category, sub)
        } catch (error: SQLiteException) {
            Log.w(TAG, "Full-text search failed; falling back to a substring search.", error)
            db.messages().searchLike(likeNorm, likeSender, fromTs, toTs, if (mediaOnly) 1 else 0, if (linkOnly) 1 else 0, category, sub)
        }
    }

    suspend fun deleteExpiredOtps() {
        val days = settingsStore.get().otpDeleteDays
        if (days <= 0) return
        val before = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        db.messages().oldOtps(before).forEach { deleteMessage(it.id) }
    }

    suspend fun cleanup(deleteOtp: Boolean, deleteLarge: Boolean, deleteDupes: Boolean): Int {
        var removed = 0
        if (deleteOtp) {
            val before = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
            val old = db.messages().oldOtps(before)
            old.forEach { deleteMessage(it.id) }
            removed += old.size
        }
        if (deleteLarge) {
            val large = db.attachments().large(1_000_000)
            large.forEach {
                runCatching { File(it.path).delete() }
                db.attachments().delete(it.id)
                removed++
            }
        }
        if (deleteDupes) {
            val seen = HashSet<String>()
            for (message in db.messages().all()) {
                val key = "${message.address}|${message.bodyNorm}|${message.timestamp / 2000}"
                if (!seen.add(key)) {
                    deleteMessage(message.id)
                    removed++
                }
            }
        }
        return removed
    }

    suspend fun reschedulePending() {
        val now = System.currentTimeMillis()
        db.messages().pendingSends().forEach { message ->
            if (message.sendAt <= now) onFlush(message.id) else arm(message.id, message.sendAt)
        }
        db.messages().dueReminders(now).forEach { message ->
            val conversation = db.conversations().get(message.conversationId) ?: return@forEach
            notifier.publish(
                Notifier.Alert(
                    conversationId = conversation.id,
                    title = conversation.title,
                    preview = context.getString(app.sable.R.string.reminder_set),
                    timestamp = now,
                    addressKey = conversation.addressKey,
                    incoming = true,
                    otp = null,
                    secret = conversation.privateLocked,
                    bubbles = false,
                    perContact = false,
                    sound = conversation.customSound,
                    bypassDnd = conversation.bypassDnd,
                ),
            )
            db.messages().update(message.copy(reminderAt = 0))
        }
        db.conversations().dueSnoozes(now).forEach { conversation ->
            db.conversations().update(conversation.copy(snoozeUntil = 0))
        }
    }

    suspend fun snooze(conversationId: Long, until: Long) {
        val conversation = db.conversations().get(conversationId) ?: return
        db.conversations().update(conversation.copy(snoozeUntil = until))
        armAction(AlarmReceiver.ACTION_SNOOZE, conversationId, until)
    }

    suspend fun remind(messageId: Long, whenMs: Long) {
        val message = db.messages().get(messageId) ?: return
        db.messages().update(message.copy(reminderAt = whenMs))
        armAction(AlarmReceiver.ACTION_REMIND, messageId, whenMs)
    }

    fun isDefaultSms(): Boolean {
        val roleHeld = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val roles = context.getSystemService(RoleManager::class.java)
                roles != null && roles.isRoleAvailable(RoleManager.ROLE_SMS) && roles.isRoleHeld(RoleManager.ROLE_SMS)
            }.getOrDefault(false)
        } else {
            false
        }
        val defaultPackage = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
        val secureSettingPackage = runCatching {
            AndroidSettings.Secure.getString(context.contentResolver, "sms_default_application")
        }.getOrNull()
        return isDefaultSmsApp(
            roleHeld = roleHeld,
            defaultPackage = defaultPackage,
            secureSettingPackage = secureSettingPackage,
            packageName = context.packageName,
        )
    }

    /** Number blocked system-wide (e.g. by DualPhone) is honoured here too: unifies both apps' block lists. */
    private fun isSystemBlocked(address: String): Boolean = try {
        android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(context) &&
            context.contentResolver.query(
                android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                arrayOf(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
                "${android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER}=?",
                arrayOf(address),
                null,
            )?.use { it.moveToFirst() } == true
    } catch (error: SecurityException) {
        false
    } catch (error: IllegalArgumentException) {
        false
    }

    /** Numbers blocked system-wide (e.g. by DualPhone). Surfaced in the block list so both apps stay in sync. */
    suspend fun systemBlocked(): List<String> = withContext(Dispatchers.IO) {
        try {
            if (!android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(context)) return@withContext emptyList()
            val out = mutableListOf<String>()
            context.contentResolver.query(
                android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                arrayOf(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }?.let(out::add)
                }
            }
            out
        } catch (error: SecurityException) {
            emptyList()
        } catch (error: IllegalArgumentException) {
            emptyList()
        }
    }

    private suspend fun ingestSms(
        address: String,
        body: String,
        timestamp: Long,
        subId: Int,
        telephonyId: Long?,
        inbox: Boolean,
        notify: Boolean,
    ) {
        if (telephonyId != null && db.messages().countTelephony(telephonyId, "sms") > 0) return
        val safeTimestamp = resolveValidTimestamp(timestamp)
        val rules = db.rules().all().map {
            CategoryRule(it.field, it.contains, MessageCategory.fromStored(it.category))
        }
        val category = Categorizer.categorize(address, body, rules)
        val spam = Categorizer.looksLikeSpam(body)
        val inContacts = Phonebook.lookup(context, address).first?.isNotBlank() == true
        // Politique de blocage partagée (mode + listes + plage silencieuse), sinon repli sur la liste locale.
        val localBlocked = if (SharedBlockCache.snapshot.value.ready) {
            SharedBlockCache.blocks(address, inContacts, SharedBlockCache.nowMinuteOfDay())
        } else {
            db.blocked().isBlocked(Addresses.normalize(address)) > 0
        }
        val blocked = localBlocked || isSystemBlocked(address)
        var conversation = ensureConversation(
            listOf(address),
            subId,
            group = false,
            timestamp = safeTimestamp,
        )
        if (conversation.categoryOverride == null && conversation.category != category.name) {
            conversation = conversation.copy(category = category.name)
            db.conversations().update(conversation)
        }
        if (spam && !conversation.spam) {
            conversation = conversation.copy(spam = true)
            db.conversations().update(conversation)
        }
        val private = conversation.privateLocked
        val detectedReaction = ReactionDetector.detect(body)
        var targetReactionMessageId: Long? = null
        if (detectedReaction != null && detectedReaction.snippet.isNotBlank()) {
            val recentMessages = db.messages().recent(conversation.id)
            val target = recentMessages.firstOrNull { msg ->
                val msgBody = reveal(msg)
                msgBody.contains(detectedReaction.snippet, ignoreCase = true) ||
                    detectedReaction.snippet.contains(msgBody.take(20), ignoreCase = true)
            }
            if (target != null) {
                db.messages().setReaction(target.id, detectedReaction.emoji)
                targetReactionMessageId = target.id
            }
        }
        val isReaction = targetReactionMessageId != null
        val messageId = db.messages().insert(
            MessageEntity(
                conversationId = conversation.id,
                body = if (private) "" else body,
                bodyNorm = if (private) "" else ArabicNormalizer.normalize(body),
                bodyCipher = if (private) vault.encrypt(body) else null,
                timestamp = safeTimestamp,
                direction = if (inbox) "in" else "out",
                status = if (isReaction) "reaction" else if (inbox) "received" else "sent",
                address = address,
                subscriptionId = subId,
                read = !inbox,
                replyToId = targetReactionMessageId,
                reactionEmoji = detectedReaction?.emoji,
                telephonyId = telephonyId,
                telephonyKind = if (telephonyId != null) "sms" else null,
            ),
        )
        if (telephonyId == null && inbox && isDefaultSms()) {
            val uri = writeInbox(address, body, safeTimestamp, subId)
            val storedId = uri?.lastPathSegment?.toLongOrNull()
            if (storedId != null) {
                db.messages().get(messageId)?.let { db.messages().update(it.copy(telephonyId = storedId, telephonyKind = "sms")) }
            }
        }
        // Un SMS filtré par la politique est retiré de la boîte de réception et regroupé dans la vue dédiée.
        if (blocked && inbox && !conversation.blocked) {
            conversation = conversation.copy(blocked = true, unreadCount = 0)
            db.conversations().update(conversation)
        } else if (notify && inbox && !blocked && !spam && conversation.archived) {
            conversation = conversation.copy(archived = false)
            db.conversations().update(conversation)
        }
        touchConversation(conversation.id, preview(conversation, body), safeTimestamp, incoming = inbox)
        val otp = OtpDetector.detect(address, body)
        if (notify && inbox && !conversation.muted && !blocked && !conversation.spam && !isReaction && conversation.snoozeUntil < System.currentTimeMillis()) {
            notifyIncoming(conversation, body, otp)
        }
        if (inbox && !blocked && !conversation.spam && !private) {
            scanEngagements(conversation.id, address, body)
            requestAiSecurityCheck(conversation, address, body)
        }
        refreshChrome()
    }

    /**
     * Vérification IA asynchrone d'un SMS suspect (lien risqué ou schéma
     * d'arnaque) que les règles seules n'ont pas flaggé : un verdict
     * « HIGH RISK » bascule la conversation en spam et retire la notification.
     */
    private fun requestAiSecurityCheck(conversation: ConversationEntity, address: String, body: String) {
        val check = aiSecurityCheck ?: return
        val suspicious = LinkSafety.urls(body).any { LinkSafety.inspect(it).risky } ||
            Categorizer.looksLikeSpam(body)
        if (!suspicious) return
        val now = System.currentTimeMillis()
        val last = aiCheckTimestamps[conversation.addressKey]
        if (last != null && now - last < aiCheckCooldownMs) return
        aiCheckTimestamps[conversation.addressKey] = now
        scope.launch {
            runCatching { check(address, body) }.getOrNull()
                ?.takeIf { verdict -> verdict.contains("HIGH RISK", ignoreCase = true) }
                ?.let {
                    val fresh = db.conversations().get(conversation.id) ?: return@let
                    if (!fresh.spam) {
                        db.conversations().update(fresh.copy(spam = true))
                        notifier.cancel(fresh.id)
                        refreshChrome()
                    }
                }
        }
    }

    /** Enregistre les engagements détectés dans un SMS entrant (RDV, échéances…). */
    private suspend fun scanEngagements(conversationId: Long, address: String, body: String) {
        for (engagement in EngagementDetector.detect(address, body)) {
            if (db.engagements().countDuplicate(conversationId, engagement.title, engagement.dueAt) > 0) continue
            val id = db.engagements().insert(
                EngagementEntity(
                    conversationId = conversationId,
                    address = address,
                    title = engagement.title,
                    dueAt = engagement.dueAt,
                    createdAt = System.currentTimeMillis(),
                ),
            )
            if (engagement.dueAt > 0L) {
                EngagementWorker.schedule(context, id, engagement.dueAt)
            }
        }
    }

    suspend fun reactToMessage(messageId: Long, emoji: String) {
        val message = db.messages().get(messageId) ?: return
        val newEmoji = if (message.reactionEmoji == emoji) null else emoji
        db.messages().setReaction(messageId, newEmoji)
        val conversation = db.conversations().get(message.conversationId) ?: return
        val recipient = conversation.addressKey.substringBefore("|")
        if (newEmoji != null && recipient.isNotBlank()) {
            val revealed = reveal(message)
            val outgoingText = ReactionDetector.formatOutgoing(newEmoji, revealed.ifBlank { "message" })
            val sub = if (message.subscriptionId >= 0) message.subscriptionId else settingsStore.get().defaultSubId
            queueSms(listOf(recipient), outgoingText, sub, null, immediate = true, scheduledAt = null)
        }
        refreshChrome()
    }

    suspend fun findConversationId(address: String): Long? {
        if (Addresses.normalize(address).isBlank()) return null
        val subscriptionId = settingsStore.get().defaultSubId
        val existing = findConversationForAddresses(listOf(address), subscriptionId, group = false) ?: return null
        if (db.messages().latest(existing.id) == null) return null
        val contactName = Phonebook.lookup(context, address).first?.takeIf(String::isNotBlank)
        if (contactName != null && contactName != existing.title) {
            db.conversations().update(existing.copy(title = contactName))
        }
        return existing.id
    }

    suspend fun openOrCreateConversation(address: String): Long {
        require(Addresses.normalize(address).isNotBlank()) { "empty_address" }
        val subscriptionId = settingsStore.get().defaultSubId
        val existing = findConversationForAddresses(listOf(address), subscriptionId, group = false)
        if (existing != null) {
            val contactName = Phonebook.lookup(context, address).first?.takeIf(String::isNotBlank)
            if (contactName != null && contactName != existing.title) {
                db.conversations().update(existing.copy(title = contactName))
            }
            return existing.id
        }
        return ensureConversation(listOf(address), subscriptionId, group = false).id
    }

    private suspend fun findSingleConversation(address: String, subId: Int = -1): ConversationEntity? =
        findConversationForAddresses(listOf(address), subId, group = false)

    private suspend fun findConversationForAddresses(
        addresses: List<String>,
        subId: Int,
        group: Boolean,
    ): ConversationEntity? {
        val key = Addresses.key(addresses)
        db.conversations().byKey(key)?.let { return it }
        if (group || addresses.size != 1) return null
        val target = addresses.first()
        val primaryIso = countryIsoForSubscription(subId)
        val fallbackIso = Locale.getDefault().country.orEmpty()
        return db.conversations().all().firstOrNull { conv ->
            if (conv.isGroup) return@firstOrNull false
            val iso = primaryIso
                .ifBlank { countryIsoForSubscription(conv.subscriptionId) }
                .ifBlank { fallbackIso }
            Addresses.areSameAddress(conv.addressKey, target) { addr ->
                normalizeSmsAddress(addr, iso)
            }
        }
    }

    private suspend fun ensureConversation(
        addresses: List<String>,
        subId: Int,
        group: Boolean,
        timestamp: Long = System.currentTimeMillis(),
    ): ConversationEntity {
        val existing = findConversationForAddresses(addresses, subId, group)
        if (existing != null) return existing
        val key = Addresses.key(addresses)
        val names = addresses.map { address -> Phonebook.lookup(context, address).first ?: address }
        val title = if (names.size == 1) names.first() else names.joinToString(", ")
        val id = db.conversations().insert(
            ConversationEntity(
                addressKey = key,
                title = title,
                snippet = "",
                timestamp = timestamp,
                subscriptionId = subId,
                isGroup = group || addresses.size > 1,
            ),
        )
        addresses.forEachIndexed { index, address ->
            db.participants().insert(ParticipantEntity(id, Addresses.normalize(address), names.getOrNull(index)))
        }
        return db.conversations().get(id)!!
    }

    private suspend fun touchConversation(id: Long, snippet: String, timestamp: Long, incoming: Boolean = false) {
        val conversation = db.conversations().get(id) ?: return
        val unread = if (incoming) db.messages().unread(id) else conversation.unreadCount
        db.conversations().update(
            conversation.copy(
                snippet = if (conversation.privateLocked) "" else snippet.take(160),
                timestamp = max(conversation.timestamp, timestamp),
                unreadCount = unread,
                draft = "",
            ),
        )
    }

    private suspend fun notifyIncoming(conversation: ConversationEntity, body: String, otp: String?) {
        val settings = settingsStore.get()
        val secret = conversation.privateLocked
        val preview = when {
            secret -> context.getString(app.sable.R.string.notif_private)
            otp != null && settings.otpMask -> OtpDetector.mask(body, otp)
            else -> body
        }
        notifier.publish(
            Notifier.Alert(
                conversationId = conversation.id,
                title = conversation.title,
                preview = preview.ifBlank { context.getString(app.sable.R.string.notif_new_message) },
                timestamp = System.currentTimeMillis(),
                addressKey = conversation.addressKey,
                incoming = true,
                otp = otp,
                maskOtp = settings.otpMask,
                secret = secret,
                bubbles = settings.bubbles,
                perContact = settings.perContactChannel,
                sound = conversation.customSound,
                bypassDnd = conversation.bypassDnd,
            ),
        )
    }

    private fun preview(conversation: ConversationEntity, body: String): String =
        if (conversation.privateLocked) "" else body

    private suspend fun fail(id: Long, code: String) {
        val message = db.messages().get(id) ?: return
        db.messages().update(message.copy(status = "failed", error = code))
    }

    private suspend fun commitSmsSendFailure(message: MessageEntity, errorCode: String) {
        fail(message.id, errorCode)
        writeSmsProvider(
            message,
            reveal(message),
            Telephony.Sms.MESSAGE_TYPE_FAILED,
            Telephony.Sms.STATUS_FAILED,
        )
    }

    private fun scheduleDeferredSmsFailure(id: Long, errorCode: String) {
        pendingFailureJobs.remove(id)?.cancel()
        val job = scope.launch {
            kotlinx.coroutines.delay(PENDING_FAILURE_GRACE_MS)
            gate.withLock {
                pendingFailureJobs.remove(id)
                val current = db.messages().get(id) ?: return@withLock
                if (current.status == "sending") {
                    commitSmsSendFailure(current, errorCode)
                    refreshChrome()
                }
            }
        }
        pendingFailureJobs[id] = job
    }

    private suspend fun failSmsSubmission(id: Long, error: Exception, fallback: String) {
        val code = smsSubmissionErrorCode(error, fallback)
        Log.e(TAG, "SMS submission failed (${error.javaClass.simpleName}).")
        fail(id, code)
    }

    private fun deliveryReceipt(intent: Intent, resultCode: Int): SmsDeliveryReceipt? {
        val pdu = intent.getByteArrayExtra(SMS_DELIVERY_PDU_EXTRA)
        val formatExtra = intent.getStringExtra(SMS_DELIVERY_FORMAT_EXTRA)
        if (pdu == null) {
            return if (resultCode == Activity.RESULT_OK) SmsDeliveryReceipt.DELIVERED else null
        }
        val tm = context.getSystemService(TelephonyManager::class.java)
        val defaultFormat = if (tm?.phoneType == TelephonyManager.PHONE_TYPE_CDMA) "3gpp2" else "3gpp"
        val format = formatExtra?.takeIf { it.isNotBlank() } ?: defaultFormat
        val report = try {
            SmsMessage.createFromPdu(pdu, format)
        } catch (error: RuntimeException) {
            try {
                val alternate = if (format == "3gpp") "3gpp2" else "3gpp"
                SmsMessage.createFromPdu(pdu, alternate)
            } catch (ignored: Exception) {
                null
            }
        }
        if (report == null) {
            return if (resultCode == Activity.RESULT_OK) SmsDeliveryReceipt.DELIVERED else null
        }
        val parsed = smsDeliveryReceipt(report.status, format)
        if (parsed != SmsDeliveryReceipt.UNKNOWN) {
            return parsed
        }
        return if (resultCode == Activity.RESULT_OK) SmsDeliveryReceipt.DELIVERED else null
    }

    private fun arm(messageId: Long, whenMs: Long) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(AlarmReceiver.ACTION_FLUSH, messageId)
        if (canExact()) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi)
        else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi)
    }

    private fun armAction(action: String, id: Long, whenMs: Long) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(action, id)
        if (canExact()) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi)
        else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi)
    }

    private fun cancelArm(messageId: Long) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(AlarmReceiver.ACTION_FLUSH, messageId)
        alarm.cancel(pi)
        pi.cancel()
    }

    private fun alarmIntent(action: String, id: Long): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("sable://alarm/$action/$id")
            putExtra(StatusReceiver.EXTRA_ID, id)
            setPackage(context.packageName)
        }
        return PendingIntent.getBroadcast(
            context,
            (action.hashCode() xor id.toInt()),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun pending(action: String, messageId: Long, part: Int, total: Int): PendingIntent {
        val intent = Intent(context, StatusReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("sable://status/$action/$messageId/$part")
            putExtra(StatusReceiver.EXTRA_ID, messageId)
            putExtra(StatusReceiver.EXTRA_PART, part)
            putExtra(StatusReceiver.EXTRA_TOTAL, total)
            setPackage(context.packageName)
        }
        return PendingIntent.getBroadcast(
            context,
            (action.hashCode() xor messageId.toInt() xor part),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }

    private fun canExact(): Boolean {
        val alarm = context.getSystemService(AlarmManager::class.java)
        return if (android.os.Build.VERSION.SDK_INT >= 31) alarm.canScheduleExactAlarms() else true
    }

    private fun writeInbox(address: String, body: String, timestamp: Long, subId: Int): Uri? {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, timestamp)
            put(Telephony.Sms.DATE_SENT, timestamp)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            if (subId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, subId)
        }
        return runCatching { context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values) }.getOrNull()
    }

    private suspend fun writeSmsProvider(message: MessageEntity, body: String, type: Int, providerStatus: Int) {
        if (!isDefaultSms()) return
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, message.address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, message.timestamp)
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, type)
            if (message.subscriptionId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, message.subscriptionId)
            put(Telephony.Sms.STATUS, providerStatus)
        }
        if (message.telephonyId != null && message.telephonyKind == "sms") {
            updateSmsProviderStatus(message, providerStatus, type)
            return
        }
        val uri = try {
            context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
        } catch (error: SecurityException) {
            Log.w(TAG, "Cannot write sent SMS to the system provider.", error)
            null
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "The system SMS provider rejected a sent message.", error)
            null
        } ?: return
        val telephonyId = uri.lastPathSegment?.toLongOrNull() ?: return
        db.messages().get(message.id)?.let { current ->
            db.messages().update(current.copy(telephonyId = telephonyId, telephonyKind = "sms"))
        }
    }

    private fun updateSmsProviderStatus(message: MessageEntity, providerStatus: Int, type: Int? = null) {
        val telephonyId = message.telephonyId ?: return
        if (!isDefaultSms() || message.telephonyKind != "sms") return
        try {
            val updated = context.contentResolver.update(
                ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, telephonyId),
                ContentValues().apply {
                    put(Telephony.Sms.STATUS, providerStatus)
                    type?.let { put(Telephony.Sms.TYPE, it) }
                },
                null,
                null,
            )
            if (updated == 0) Log.w(TAG, "No SMS provider row matched telephony ID $telephonyId.")
        } catch (error: SecurityException) {
            Log.w(TAG, "Cannot update the SMS delivery status in the system provider.", error)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "The system SMS provider rejected a delivery status update.", error)
        }
    }

    private fun writeMmsProvider(message: MessageEntity, body: String) {
        if (!isDefaultSms()) return
        val values = ContentValues().apply {
            put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_SENT)
            put(Telephony.Mms.DATE, message.timestamp / 1000)
            put(Telephony.Mms.READ, 1)
            put(Telephony.Mms.SEEN, 1)
            put(Telephony.Mms.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_SEND_REQ)
            put(Telephony.Mms.TEXT_ONLY, if (message.mimeSummary == null) 1 else 0)
            if (message.subscriptionId >= 0) put(Telephony.Mms.SUBSCRIPTION_ID, message.subscriptionId)
        }
        val uri = runCatching { context.contentResolver.insert(Telephony.Mms.Sent.CONTENT_URI, values) }.getOrNull() ?: return
        val id = uri.lastPathSegment?.toLongOrNull() ?: return
        val part = ContentValues().apply {
            put("mid", id)
            put("ct", "text/plain")
            put("text", body)
        }
        runCatching { context.contentResolver.insert(mmsPartContentUri, part) }
        scope.launch {
            db.messages().get(message.id)?.let { db.messages().update(it.copy(telephonyId = id, telephonyKind = "mms")) }
        }
    }

    private suspend fun repairInvalidTimestamps() = withContext(Dispatchers.IO) {
        gate.withLock {
            val now = System.currentTimeMillis()
            val defaultSms = isDefaultSms()
            val systemTimeline = queryAllSmsIdAndDates()
            val trustedBounds = trustedMonotonicSmsTimeline(systemTimeline)
            val trustedById = trustedBounds.toMap()
            val touchedConversations = HashSet<Long>()

            fun resolveForSms(telephonyId: Long?): Long {
                if (telephonyId == null) return now
                trustedById[telephonyId]?.let { return it }
                val prev = trustedBounds.lastOrNull { it.first < telephonyId }
                val next = trustedBounds.firstOrNull { it.first > telephonyId }
                return interpolateSmsTimestamp(
                    targetId = telephonyId,
                    prevId = prev?.first,
                    prevDate = prev?.second,
                    nextId = next?.first,
                    nextDate = next?.second,
                    now = now,
                )
            }

            fun updateProviderDate(telephonyId: Long, repairedTs: Long) {
                if (!defaultSms) return
                runCatching {
                    val values = ContentValues().apply {
                        put(Telephony.Sms.DATE, repairedTs)
                        put(Telephony.Sms.DATE_SENT, repairedTs)
                    }
                    context.contentResolver.update(
                        android.content.ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, telephonyId),
                        values,
                        null,
                        null,
                    )
                }
            }

            val broken = db.messages().invalidTimestamps()
            if (broken.isNotEmpty()) {
                broken.groupBy { it.conversationId }.forEach { (convId, msgs) ->
                    msgs.forEachIndexed { index, msg ->
                        val repairedTs = if (msg.telephonyId != null && msg.telephonyKind == "sms") {
                            resolveForSms(msg.telephonyId)
                        } else {
                            now + index
                        }
                        db.messages().update(msg.copy(timestamp = repairedTs))
                        msg.telephonyId?.takeIf { msg.telephonyKind == "sms" }?.let { tid ->
                            updateProviderDate(tid, repairedTs)
                        }
                        touchedConversations += convId
                    }
                }
            }

            val smsBacked = db.messages().allWithSmsTelephonyId()
            var maxSeenTs = 0L
            for (msg in smsBacked) {
                val tid = msg.telephonyId ?: continue
                if (msg.timestamp <= 0L) continue
                val prevTrusted = trustedBounds.lastOrNull { it.first < tid }
                val baseline = maxOf(maxSeenTs, prevTrusted?.second ?: 0L)
                if (baseline > 0L && msg.timestamp + CHRONOLOGY_ANOMALY_TOLERANCE_MS < baseline) {
                    val repairedTs = resolveForSms(tid)
                    if (repairedTs > msg.timestamp) {
                        db.messages().update(msg.copy(timestamp = repairedTs))
                        updateProviderDate(tid, repairedTs)
                        touchedConversations += msg.conversationId
                        maxSeenTs = maxOf(maxSeenTs, repairedTs)
                        continue
                    }
                }
                maxSeenTs = maxOf(maxSeenTs, msg.timestamp)
            }

            db.conversations().all().forEach { conv ->
                val latest = db.messages().latest(conv.id)
                val latestTs = latest?.timestamp ?: 0L
                val repairedConvTs = when {
                    conv.timestamp <= 0L && latestTs > 0L -> latestTs
                    conv.timestamp <= 0L -> now
                    conv.id in touchedConversations && latestTs > 0L -> maxOf(conv.timestamp, latestTs)
                    latestTs > conv.timestamp -> latestTs
                    else -> conv.timestamp
                }
                if (repairedConvTs != conv.timestamp) {
                    db.conversations().update(conv.copy(timestamp = repairedConvTs))
                }
            }
        }
    }

    private fun queryAllSmsIdAndDates(): List<Pair<Long, Long>> {
        val out = ArrayList<Pair<Long, Long>>()
        val cursor = runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT),
                null,
                null,
                null,
            )
        }.getOrNull() ?: return out
        return cursor.use {
            while (it.moveToNext()) {
                val id = it.getLong(0)
                val date = it.getLong(1)
                val sent = it.getLong(2)
                out += id to (date.takeIf { ts -> ts > 0L } ?: sent)
            }
            out
        }
    }

    private data class SmsRow(val id: Long, val address: String, val body: String, val date: Long, val inbox: Boolean, val subId: Int)

    private fun querySms(offset: Int, limit: Int): List<SmsRow> = query(null, null, offset, limit)

    private fun querySmsSince(since: Long): List<SmsRow> = query("${Telephony.Sms.DATE}>=?", arrayOf(since.toString()), 0, 500)

    private fun query(selection: String?, args: Array<String>?, offset: Int, limit: Int): List<SmsRow> {
        val bundle = Bundle().apply {
            putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, limit)
            putInt(android.content.ContentResolver.QUERY_ARG_OFFSET, offset)
            putStringArray(android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(Telephony.Sms._ID))
            putInt(android.content.ContentResolver.QUERY_ARG_SORT_DIRECTION, android.content.ContentResolver.QUERY_SORT_DIRECTION_ASCENDING)
            if (selection != null) {
                putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            }
        }
        val cursor = runCatching {
            context.contentResolver.query(Telephony.Sms.CONTENT_URI, SMS_PROJECTION, bundle, null)
        }.getOrNull() ?: return emptyList()
        return cursor.use { it.readRows() }
    }

    private fun Cursor.readRows(): List<SmsRow> {
        val out = ArrayList<SmsRow>()
        val idI = getColumnIndexOrThrow(Telephony.Sms._ID)
        val addrI = getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
        val bodyI = getColumnIndexOrThrow(Telephony.Sms.BODY)
        val dateI = getColumnIndexOrThrow(Telephony.Sms.DATE)
        val dateSentI = getColumnIndex(Telephony.Sms.DATE_SENT)
        val typeI = getColumnIndexOrThrow(Telephony.Sms.TYPE)
        val subI = getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)
        val fallbackNow = System.currentTimeMillis()
        while (moveToNext()) {
            val type = getInt(typeI)
            val rawDate = getLong(dateI)
            val rawDateSent = if (dateSentI >= 0) getLong(dateSentI) else 0L
            out += SmsRow(
                id = getLong(idI),
                address = getString(addrI).orEmpty(),
                body = getString(bodyI).orEmpty(),
                date = resolveValidTimestamp(rawDate, rawDateSent, fallbackNow),
                inbox = type == Telephony.Sms.MESSAGE_TYPE_INBOX,
                subId = if (subI >= 0) getInt(subI) else -1,
            )
        }
        return out
    }

    /**
     * Rapatrie les MMS encore présents dans la base téléphonie du système (`pdu`),
     * texte et pièces jointes compris, sans dupliquer ceux déjà connus.
     * Retourne le nombre de MMS importés.
     */
    private suspend fun importMms(): Int {
        val cursor = runCatching {
            context.contentResolver.query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.READ),
                null,
                null,
                null,
            )
        }.getOrNull() ?: return 0
        var imported = 0
        cursor.use { rows ->
            val idI = rows.getColumnIndexOrThrow(Telephony.Mms._ID)
            val dateI = rows.getColumnIndexOrThrow(Telephony.Mms.DATE)
            val boxI = rows.getColumnIndexOrThrow(Telephony.Mms.MESSAGE_BOX)
            val readI = rows.getColumnIndexOrThrow(Telephony.Mms.READ)
            while (rows.moveToNext()) {
                val mmsId = rows.getLong(idI)
                if (db.messages().countTelephony(mmsId, "mms") > 0) continue
                val box = rows.getInt(boxI)
                // On ignore les brouillons : seuls les messages réellement envoyés/reçus sont rapatriés.
                if (box == Telephony.Mms.MESSAGE_BOX_DRAFTS) continue
                val raw = rows.getLong(dateI)
                // Le provider MMS stocke la date en secondes ; on tolère une valeur déjà en millisecondes.
                val timestamp = when {
                    raw <= 0L -> System.currentTimeMillis()
                    raw < 100_000_000_000L -> raw * 1000L
                    else -> raw
                }
                val inbox = box == Telephony.Mms.MESSAGE_BOX_INBOX
                val read = if (inbox) rows.getInt(readI) == 1 else true
                val address = mmsAddress(mmsId).ifBlank { "mms" }
                val text = mmsText(mmsId)
                val conversation = ensureConversation(
                    listOf(address),
                    -1,
                    group = false,
                    timestamp = timestamp,
                )
                val messageId = db.messages().insert(
                    MessageEntity(
                        conversationId = conversation.id,
                        body = text,
                        bodyNorm = ArabicNormalizer.normalize(text),
                        timestamp = timestamp,
                        direction = if (inbox) "in" else "out",
                        status = if (inbox) "received" else "sent",
                        address = address,
                        isMms = true,
                        read = read,
                        telephonyId = mmsId,
                        telephonyKind = "mms",
                    ),
                )
                importMmsParts(messageId, mmsId)
                touchConversation(
                    conversation.id,
                    preview(conversation, text.ifBlank { context.getString(app.sable.R.string.notif_new_message) }),
                    timestamp,
                    incoming = inbox,
                )
                imported++
            }
        }
        return imported
    }

    /** Adresse du MMS dans la base système : l'expéditeur s'il existe, sinon le premier destinataire. */
    private fun mmsAddress(mmsId: Long): String {
        val cursor = runCatching {
            context.contentResolver.query(
                Uri.withAppendedPath(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, mmsId), "addr"),
                arrayOf(Telephony.Mms.Addr.ADDRESS, Telephony.Mms.Addr.TYPE),
                "${Telephony.Mms.Addr.MSG_ID}=?",
                arrayOf(mmsId.toString()),
                null,
            )
        }.getOrNull() ?: return ""
        return cursor.use { rows ->
            val addrI = rows.getColumnIndexOrThrow(Telephony.Mms.Addr.ADDRESS)
            val typeI = rows.getColumnIndexOrThrow(Telephony.Mms.Addr.TYPE)
            var from = ""
            var fallback = ""
            while (rows.moveToNext()) {
                val value = rows.getString(addrI).orEmpty()
                if (value.isBlank()) continue
                if (rows.getInt(typeI) == PduHeaders.FROM) { from = value; break }
                if (fallback.isBlank()) fallback = value
            }
            from.ifBlank { fallback }
        }
    }

    /** Texte agrégé des parties MIME textuelles d'un MMS de la base système. */
    private fun mmsText(mmsId: Long): String {
        val cursor = runCatching {
            context.contentResolver.query(
                mmsPartContentUri,
                arrayOf(Telephony.Mms.Part.CONTENT_TYPE, Telephony.Mms.Part.TEXT),
                "${Telephony.Mms.Part.MSG_ID}=?",
                arrayOf(mmsId.toString()),
                null,
            )
        }.getOrNull() ?: return ""
        return cursor.use { rows ->
            val ctI = rows.getColumnIndexOrThrow(Telephony.Mms.Part.CONTENT_TYPE)
            val textI = rows.getColumnIndexOrThrow(Telephony.Mms.Part.TEXT)
            val texts = ArrayList<String>()
            while (rows.moveToNext()) {
                val ct = rows.getString(ctI).orEmpty()
                if (!ct.startsWith("text/")) continue
                rows.getString(textI)?.takeIf(String::isNotBlank)?.let(texts::add)
            }
            texts.joinToString("\n")
        }
    }

    /** Copie les médias (image/vidéo/audio) d'un MMS de la base système dans le stockage de l'app. */
    private suspend fun importMmsParts(messageId: Long, mmsId: Long) {
        val cursor = runCatching {
            context.contentResolver.query(
                mmsPartContentUri,
                arrayOf(Telephony.Mms.Part._ID, Telephony.Mms.Part.CONTENT_TYPE, Telephony.Mms.Part.NAME),
                "${Telephony.Mms.Part.MSG_ID}=?",
                arrayOf(mmsId.toString()),
                null,
            )
        }.getOrNull() ?: return
        cursor.use { rows ->
            val idI = rows.getColumnIndexOrThrow(Telephony.Mms.Part._ID)
            val ctI = rows.getColumnIndexOrThrow(Telephony.Mms.Part.CONTENT_TYPE)
            val nameI = rows.getColumnIndexOrThrow(Telephony.Mms.Part.NAME)
            while (rows.moveToNext()) {
                val ct = rows.getString(ctI).orEmpty()
                if (!ct.startsWith("image/") && !ct.startsWith("video/") && !ct.startsWith("audio/")) continue
                val partId = rows.getLong(idI)
                val data = runCatching {
                    context.contentResolver
                        .openInputStream(ContentUris.withAppendedId(mmsPartContentUri, partId))
                        ?.use { it.readBytes() }
                }.getOrNull() ?: continue
                if (data.isEmpty()) continue
                val file = File(attachmentDir(), "in-$messageId-$partId.bin")
                if (runCatching { file.writeBytes(data) }.isFailure) continue
                db.attachments().insert(
                    AttachmentEntity(
                        messageId = messageId,
                        mime = ct,
                        path = file.absolutePath,
                        size = data.size.toLong(),
                        name = rows.getString(nameI)?.takeIf(String::isNotBlank),
                    ),
                )
            }
        }
    }

    private fun buildPdu(from: String?, to: List<String>, text: String, media: ByteArray?, mime: String?, filename: String?): ByteArray? {
        val req = SendReq()
        if (!from.isNullOrBlank()) req.from = EncodedStringValue(from)
        req.to = to.map { EncodedStringValue(it) }.toTypedArray()
        req.date = System.currentTimeMillis() / 1000
        val body = PduBody()
        val smil = "<smil><head><layout><root-layout/></layout></head><body><par><text src=\"text.txt\"/>" +
            (if (media != null) "<img src=\"${filename ?: "media"}\"/>" else "") +
            "</par></body></smil>"
        val smilPart = PduPart()
        smilPart.contentId = "smil".toByteArray()
        smilPart.contentLocation = "smil.xml".toByteArray()
        smilPart.contentType = ContentType.APP_SMIL.toByteArray()
        smilPart.data = smil.toByteArray()
        body.addPart(0, smilPart)
        if (text.isNotEmpty()) {
            val part = PduPart()
            part.charset = CharacterSets.UTF_8
            part.contentType = ContentType.TEXT_PLAIN.toByteArray()
            part.contentLocation = "text.txt".toByteArray()
            part.contentId = "<text>".toByteArray()
            part.data = text.toByteArray(Charsets.UTF_8)
            body.addPart(part)
        }
        if (media != null && mime != null) {
            val part = PduPart()
            part.contentType = mime.toByteArray()
            part.contentLocation = (filename ?: "media").toByteArray()
            part.contentId = "<media>".toByteArray()
            part.data = media
            body.addPart(part)
        }
        req.body = body
        req.messageSize = (text.toByteArray().size + (media?.size ?: 0)).toLong()
        req.messageClass = PduHeaders.MESSAGE_CLASS_PERSONAL_STR.toByteArray()
        req.expiry = 7L * 24 * 60 * 60
        runCatching {
            req.priority = PduHeaders.PRIORITY_NORMAL
            req.setDeliveryReport(PduHeaders.VALUE_NO)
            req.setReadReport(PduHeaders.VALUE_NO)
        }
        return runCatching { PduComposer(context, req).make() }.getOrNull()
    }

    private fun textFrom(conf: RetrieveConf): String {
        val body = conf.body ?: return ""
        val texts = ArrayList<String>()
        for (i in 0 until body.partsNum) {
            val part = body.getPart(i)
            val type = part.contentType?.toString(Charsets.UTF_8).orEmpty()
            if (type.startsWith("text/") && part.data != null) {
                texts += part.data.toString(Charsets.UTF_8)
            }
        }
        return texts.joinToString("\n")
    }

    private suspend fun saveParts(messageId: Long, conf: RetrieveConf) {
        val body = conf.body ?: return
        for (i in 0 until body.partsNum) {
            val part = body.getPart(i)
            val type = part.contentType?.toString(Charsets.UTF_8).orEmpty()
            if (!type.startsWith("image/") && !type.startsWith("video/") && !type.startsWith("audio/")) continue
            val data = part.data ?: continue
            val file = File(attachmentDir(), "in-$messageId-$i.bin")
            file.writeBytes(data)
            db.attachments().insert(
                AttachmentEntity(
                    messageId = messageId,
                    mime = type,
                    path = file.absolutePath,
                    size = data.size.toLong(),
                    name = part.name?.toString(Charsets.UTF_8),
                ),
            )
        }
    }

    private fun writePdu(pdu: ByteArray, id: Long): Uri {
        val file = File(cacheMms(), "out-$id.dat")
        file.writeBytes(pdu)
        return fileUri(file)
    }

    private fun fileUri(file: File): Uri {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        mmsConsumerPackages().forEach { pkg ->
            runCatching { context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        return uri
    }

    /**
     * Paquets susceptibles de lire notre fichier PDU pendant un envoi/téléchargement MMS.
     * Découverte dynamique (notre app, app SMS par défaut, apps capables d'un `smsto:`) pour ne pas
     * casser sur les ROM OEM (Samsung, Xiaomi…), avec la pile MMS AOSP en secours.
     */
    private fun mmsConsumerPackages(): Set<String> {
        val packages = linkedSetOf(context.packageName)
        runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
            ?.takeIf { it.isNotBlank() }?.let { packages += it }
        runCatching {
            val probe = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:0"))
            context.packageManager.queryIntentActivities(probe, 0).forEach { packages += it.activityInfo.packageName }
        }
        packages += listOf(
            "com.android.phone",
            "com.android.mms",
            "com.android.mms.service",
            "com.android.providers.telephony",
        )
        return packages
    }

    private fun cacheMms(): File = File(context.cacheDir, "mms").apply { mkdirs() }

    private fun attachmentDir(): File = File(context.filesDir, "attachments").apply { mkdirs() }

    private fun lineNumber(subId: Int): String? {
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return null
        val scoped = if (subId >= 0 && android.os.Build.VERSION.SDK_INT >= 24) tm.createForSubscriptionId(subId) else tm
        return runCatching { scoped.line1Number }.getOrNull()
    }

    private fun countryIsoForSubscription(subId: Int): String {
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return ""
        val scoped = if (subId >= 0 && android.os.Build.VERSION.SDK_INT >= 24) tm.createForSubscriptionId(subId) else tm
        return runCatching { scoped.simCountryIso }
            .getOrNull()
            ?.takeIf(String::isNotBlank)
            ?: runCatching { scoped.networkCountryIso }.getOrNull().orEmpty()
    }

    private fun smsDestination(address: String, subId: Int): String {
        if (Addresses.isShortCode(address)) return address
        return normalizeSmsAddress(address, countryIsoForSubscription(subId))
    }

    private fun mmsLimit(subId: Int): Int {
        val manager = context.getSystemService(android.telephony.CarrierConfigManager::class.java)
        val config = runCatching { manager?.getConfigForSubId(subId) }.getOrNull()
        val value = config?.getInt(android.telephony.CarrierConfigManager.KEY_MMS_MAX_MESSAGE_SIZE_INT, 300_000) ?: 300_000
        return if (value <= 0) 300_000 else value
    }

    private fun shouldAutoDownload(settings: Settings, subId: Int): Boolean {
        if (settings.mmsDownload == "never") return false
        val tm = context.getSystemService(TelephonyManager::class.java)
        val scoped = if (subId >= 0 && android.os.Build.VERSION.SDK_INT >= 24) tm.createForSubscriptionId(subId) else tm
        val roaming = runCatching { scoped.isNetworkRoaming }.getOrDefault(false)
        if (roaming && !settings.mmsRoaming) return false
        if (settings.mmsDownload == "wifi") {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            return caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        return true
    }

    private fun compressImage(bytes: ByteArray, limit: Int): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return bytes
        var quality = 82
        var out = bytes
        while (quality >= 40) {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            out = stream.toByteArray()
            if (out.size <= limit) break
            quality -= 12
        }
        bitmap.recycle()
        return out
    }

    private fun refreshChrome() {
        scope.launch {
            val unreadCount = db.conversations().totalUnreadCount()
            val singleConversationId = db.conversations().unreadConversationIds().singleOrNull()
            notifier.updateUnreadBadge(unreadCount, singleConversationId)
        }
    }

    companion object {
        private const val TAG = "SableMessaging"
        private const val PENDING_FAILURE_GRACE_MS = 8_000L
        private const val CHRONOLOGY_ANOMALY_TOLERANCE_MS = 12L * 60 * 60 * 1000
        private const val SMS_ERROR_CODE_EXTRA = "errorCode"
        private const val SMS_DELIVERY_PDU_EXTRA = "pdu"
        private const val SMS_DELIVERY_FORMAT_EXTRA = "format"
        private val SMS_PROJECTION = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.DATE_SENT,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID,
        )
    }
}

internal fun resolveValidTimestamp(
    primary: Long,
    fallback: Long = 0L,
    now: Long = System.currentTimeMillis(),
): Long = when {
    primary > 0L -> primary
    fallback > 0L -> fallback
    else -> now
}

private const val TIMELINE_BACKWARD_TOLERANCE_MS = 12L * 60 * 60 * 1000

/**
 * Filtre une chronologie `(telephonyId, timestamp)` triée par ID croissant en écartant les entrées
 * sans date ou manifestement antidatées (> 12h avant un message déjà reçu précédemment).
 */
internal fun trustedMonotonicSmsTimeline(rows: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
    val trusted = ArrayList<Pair<Long, Long>>(rows.size)
    var maxSeen = 0L
    for ((id, ts) in rows.sortedBy { it.first }) {
        if (ts <= 0L) continue
        if (maxSeen > 0L && ts + TIMELINE_BACKWARD_TOLERANCE_MS < maxSeen) continue
        trusted += id to ts
        if (ts > maxSeen) maxSeen = ts
    }
    return trusted
}

/**
 * Estime l'horodatage réel d'un SMS en interpolant entre ses voisins fiables dans `content://sms`
 * afin de ne jamais rattacher un message récent à un ancien fil semaines plus tôt.
 */
internal fun interpolateSmsTimestamp(
    targetId: Long,
    prevId: Long?,
    prevDate: Long?,
    nextId: Long?,
    nextDate: Long?,
    now: Long = System.currentTimeMillis(),
): Long {
    val hasPrev = prevId != null && prevDate != null && prevDate > 0L
    val hasNext = nextId != null && nextDate != null && nextDate > 0L
    if (hasPrev && hasNext && nextId!! > prevId!! && nextDate!! >= prevDate!! && targetId in (prevId + 1) until nextId) {
        val ratio = (targetId - prevId).toDouble() / (nextId - prevId).toDouble()
        return prevDate + ((nextDate - prevDate) * ratio).toLong()
    }
    if (hasPrev && (!hasNext || targetId > prevId!!)) {
        return maxOf(prevDate!! + (targetId - prevId).coerceAtLeast(1L), now)
    }
    if (hasNext) {
        return (nextDate!! - (nextId!! - targetId).coerceAtLeast(1L) * 1_000L).coerceAtLeast(1L)
    }
    return now
}

internal fun normalizeSmsAddress(
    address: String,
    countryIso: String,
    formatE164: (String, String) -> String? = PhoneNumberUtils::formatNumberToE164,
): String {
    if (Addresses.isShortCode(address) || countryIso.isBlank()) return address
    return runCatching { formatE164(address, countryIso.uppercase(Locale.ROOT)) }
        .getOrNull()
        ?.takeIf(String::isNotBlank)
        ?: address
}

internal fun smsErrorCode(resultCode: Int, modemError: Int = -1): String {
    val error = when (resultCode) {
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "generic"
        SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "limit_exceeded"
        SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE -> "fdn_check_failure"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "no_service"
        SmsManager.RESULT_ERROR_RADIO_OFF -> "radio_off"
        SmsManager.RESULT_ERROR_NULL_PDU -> "null_pdu"
        else -> "generic"
    }
    return if (error == "generic" && modemError >= 0) "generic_$modemError" else error
}

internal fun isImmediateSmsFailure(resultCode: Int): Boolean = when (resultCode) {
    SmsManager.RESULT_ERROR_RADIO_OFF,
    SmsManager.RESULT_ERROR_NULL_PDU,
    SmsManager.RESULT_ERROR_NO_SERVICE,
    SmsManager.RESULT_ERROR_LIMIT_EXCEEDED,
    SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE,
    SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
    SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED,
    SmsManager.RESULT_RADIO_NOT_AVAILABLE,
    SmsManager.RESULT_SMS_BLOCKED_DURING_EMERGENCY,
    SmsManager.RESULT_NO_DEFAULT_SMS_APP,
    SmsManager.RESULT_USER_NOT_ALLOWED,
    SmsManager.RESULT_RIL_RADIO_NOT_AVAILABLE -> true
    else -> false
}

internal fun smsSubmissionErrorCode(error: Exception, fallback: String): String = when (error) {
    is SecurityException -> "security_exception"
    is UnsupportedOperationException -> "unsupported"
    else -> fallback
}

/**
 * Détermine si l'application détient le rôle SMS par défaut en croisant `RoleManager`,
 * `Telephony.Sms.getDefaultSmsPackage` et `Settings.Secure` (utile sur MIUI/HyperOS où
 * `getDefaultSmsPackage` reste parfois figé sur l'appli constructeur).
 */
internal fun isDefaultSmsApp(
    roleHeld: Boolean,
    defaultPackage: String?,
    secureSettingPackage: String?,
    packageName: String,
): Boolean = roleHeld || defaultPackage == packageName || secureSettingPackage == packageName
