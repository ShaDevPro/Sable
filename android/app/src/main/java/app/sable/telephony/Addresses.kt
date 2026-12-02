package app.sable.telephony

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telephony.SmsManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

object Addresses {
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.any { it.isLetter() }) return trimmed.lowercase()
        val keep = trimmed.filter { it.isDigit() || it == '+' }
        return if (keep.startsWith("00")) "+${keep.drop(2)}" else keep
    }

    fun key(addresses: List<String>): String =
        addresses.map { normalize(it) }.filter { it.isNotEmpty() }.distinct().sorted().joinToString("|")

    fun isShortCode(address: String): Boolean {
        val digits = address.filter { it.isDigit() }
        return address.any { it.isLetter() } || (digits.isNotEmpty() && digits.length <= 6 && !address.contains('+'))
    }
}

data class SimSlot(val subscriptionId: Int, val slot: Int, val label: String)

object Sims {
    fun active(context: Context): List<SimSlot> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val manager = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        val list = runCatching { manager.activeSubscriptionInfoList }.getOrNull().orEmpty()
        return list.map { it.toSlot() }
    }

    private fun SubscriptionInfo.toSlot(): SimSlot {
        val label = displayName?.toString().orEmpty().ifBlank { "SIM ${simSlotIndex + 1}" }
        return SimSlot(subscriptionId, simSlotIndex, label)
    }
}

fun resolveSubscriptionId(context: Context, subscriptionId: Int): Int {
    if (subscriptionId >= 0) return subscriptionId
    if (Build.VERSION.SDK_INT >= 24) {
        val defaultSmsSub = SubscriptionManager.getDefaultSmsSubscriptionId()
        if (defaultSmsSub >= 0) return defaultSmsSub
    }
    val active = Sims.active(context)
    return active.firstOrNull()?.subscriptionId ?: -1
}

fun smsManager(context: Context, subscriptionId: Int): SmsManager {
    val sub = resolveSubscriptionId(context, subscriptionId)
    return if (Build.VERSION.SDK_INT >= 31) {
        val base = context.getSystemService(SmsManager::class.java)
            ?: throw IllegalStateException("SmsManager system service unavailable")
        if (sub >= 0) base.createForSubscriptionId(sub) else base
    } else {
        @Suppress("DEPRECATION")
        if (sub >= 0) SmsManager.getSmsManagerForSubscriptionId(sub) else SmsManager.getDefault()
    }
}

fun subscriptionIdFrom(intent: android.content.Intent): Int {
    val modern = if (Build.VERSION.SDK_INT >= 29) {
        intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1)
    } else {
        -1
    }
    if (modern >= 0) return modern
    return intent.getIntExtra("subscription", -1)
}

object Phonebook {
    fun contactId(context: Context, number: String): Long? {
        if (number.isBlank()) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.CONTACT_ID),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0).takeIf { it > 0L } else null
            }
        }.getOrNull()
    }

    fun lookup(context: Context, number: String): Pair<String?, String?> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null to null
        }
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_URI),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) null to null
                else cursor.getString(0) to cursor.getString(1)
            } ?: (null to null)
        }.getOrDefault(null to null)
    }

    /** True when the contact matching [number] is starred in the system address book — shared with DualPhone favourites. */
    fun isStarred(context: Context, number: String): Boolean {
        if (number.isBlank()) return false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.STARRED),
                null,
                null,
                null,
            )?.use { cursor -> cursor.moveToFirst() && cursor.getInt(0) == 1 } ?: false
        }.getOrDefault(false)
    }
}

data class CallEntry(val number: String, val type: Int, val date: Long, val durationSec: Long)

/** Reads the system call log so a conversation can show calls placed through the dialer (DualPhone). */
object CallHistory {
    fun recent(context: Context, number: String, limit: Int = 60): List<CallEntry> {
        if (number.isBlank()) return emptyList()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        return runCatching {
            val uri = Uri.withAppendedPath(android.provider.CallLog.Calls.CONTENT_FILTER_URI, Uri.encode(number))
            val out = mutableListOf<CallEntry>()
            context.contentResolver.query(
                uri,
                arrayOf(
                    android.provider.CallLog.Calls.NUMBER,
                    android.provider.CallLog.Calls.TYPE,
                    android.provider.CallLog.Calls.DATE,
                    android.provider.CallLog.Calls.DURATION,
                ),
                null,
                null,
                "${android.provider.CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                while (cursor.moveToNext() && out.size < limit) {
                    out += CallEntry(
                        number = cursor.getString(0).orEmpty(),
                        type = cursor.getInt(1),
                        date = cursor.getLong(2),
                        durationSec = cursor.getLong(3),
                    )
                }
            }
            out
        }.getOrDefault(emptyList())
    }
}
