package com.dualphone.app.core.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

fun Context.granted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

object AppPermissions {
    const val READ_CONTACTS = Manifest.permission.READ_CONTACTS
    const val WRITE_CONTACTS = Manifest.permission.WRITE_CONTACTS
    const val READ_CALL_LOG = Manifest.permission.READ_CALL_LOG
    const val WRITE_CALL_LOG = Manifest.permission.WRITE_CALL_LOG
    const val CALL_PHONE = Manifest.permission.CALL_PHONE
    const val READ_PHONE_STATE = Manifest.permission.READ_PHONE_STATE
    const val READ_PHONE_NUMBERS = Manifest.permission.READ_PHONE_NUMBERS
    const val ANSWER_PHONE_CALLS = Manifest.permission.ANSWER_PHONE_CALLS
    const val GET_ACCOUNTS = Manifest.permission.GET_ACCOUNTS
    val POST_NOTIFICATIONS: String? = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
    val BLUETOOTH_CONNECT: String? = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else null

    val contacts = arrayOf(READ_CONTACTS, WRITE_CONTACTS)
    val callLog = arrayOf(READ_CALL_LOG, WRITE_CALL_LOG)

    /** Permissions téléphonie ; BLUETOOTH_CONNECT n'existe qu'à partir d'Android 12 (API 31). */
    val phone: Array<String> = buildList {
        addAll(listOf(CALL_PHONE, READ_PHONE_STATE, READ_PHONE_NUMBERS, ANSWER_PHONE_CALLS))
        BLUETOOTH_CONNECT?.let { add(it) }
    }.toTypedArray()
}
