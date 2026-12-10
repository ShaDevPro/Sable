package com.dualphone.app.feature.phone

import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.dualphone.app.core.common.ContactDraft
import com.dualphone.app.core.common.EmailField
import com.dualphone.app.core.common.PhoneField
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.designsystem.DualPhoneTheme
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.update.AppUpdatePromptHost
import com.dualphone.app.feature.settings.OnboardingScreen
import com.dualphone.app.feature.settings.SplashBackdrop
import com.dualphone.app.feature.settings.SplashScreen
import com.dualphone.app.notify.CallNotifier
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class PhoneActivity : AppCompatActivity() {
    @Inject lateinit var callNotifier: CallNotifier
    private var dialRequest by mutableStateOf(DialRequest())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val request = readDialRequest(intent, 1)
        dialRequest = if (savedInstanceState == null) request else request.copy(placeImmediately = false)
        setContent {
            val shell: ShellViewModel = hiltViewModel()
            val prefs by shell.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
            DualPhoneTheme(prefs?.themeMode ?: ThemeMode.SYSTEM) {
                val current = prefs
                when {
                    current == null -> SplashBackdrop()
                    !current.splashSeen -> SplashScreen { shell.finishSplash() }
                    !current.onboardingDone -> OnboardingScreen()
                    else -> {
                        val request = dialRequest
                        Box(Modifier.fillMaxSize()) {
                            PhoneNav(
                                request.number,
                                request.placeImmediately,
                                request.openKeypad,
                                request.sequence,
                            )
                            AppUpdatePromptHost()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dialRequest = readDialRequest(intent, dialRequest.sequence + 1)
    }

    override fun onResume() {
        super.onResume()
        callNotifier.startMissedBadgeSync()
    }

    private fun readDialRequest(intent: Intent?, sequence: Int): DialRequest {
        val raw = intent?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
        val number = raw?.let { PhoneNumbers.sanitizeDialInput(it) }
        val openKeypad = shouldOpenKeypad(intent?.action, number)
        return DialRequest(
            number = number,
            placeImmediately = intent?.action == Intent.ACTION_CALL,
            openKeypad = openKeypad,
            sequence = sequence,
        )
    }
}

internal fun shouldOpenKeypad(action: String?, number: String?): Boolean =
    number.isNullOrBlank() &&
        action in setOf(Intent.ACTION_DIAL, Intent.ACTION_CALL)

internal fun contactDraftFromInsert(
    name: String?,
    phone: String?,
    phoneType: Int,
    email: String?,
    emailType: Int,
    company: String?,
    jobTitle: String?,
) = ContactDraft(
    givenName = name.orEmpty(),
    company = company.orEmpty(),
    jobTitle = jobTitle.orEmpty(),
    phones = listOf(PhoneField(number = phone.orEmpty(), type = phoneType, primary = true)),
    emails = email?.takeIf(String::isNotBlank)?.let { listOf(EmailField(it, type = emailType)) }.orEmpty(),
)

@AndroidEntryPoint
class ContactsActivity : AppCompatActivity() {
    private var contactRequest by mutableStateOf(ContactRequest())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        contactRequest = readContactRequest(intent, 1)
        setContent {
            val shell: ShellViewModel = hiltViewModel()
            val prefs by shell.preferencesFlow.collectAsStateWithLifecycle(initialValue = null)
            DualPhoneTheme(prefs?.themeMode ?: ThemeMode.SYSTEM) {
                val current = prefs
                when {
                    current == null -> SplashBackdrop()
                    !current.splashSeen -> SplashScreen { shell.finishSplash() }
                    !current.onboardingDone -> OnboardingScreen()
                    else -> {
                        val request = contactRequest
                        Box(Modifier.fillMaxSize()) {
                            ContactsNav(
                                request.contactId,
                                request.pickMode,
                                request.sequence,
                                ::returnPickedContact,
                                insertRequested = request.insertRequested,
                                insertDraft = request.insertDraft,
                                onInsertCancelled = ::cancelInsert,
                                onInsertSaved = ::returnInsertedContact,
                            )
                            AppUpdatePromptHost()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        contactRequest = readContactRequest(intent, contactRequest.sequence + 1)
    }

    private fun readContactRequest(intent: Intent?, sequence: Int): ContactRequest {
        val pickMode = intent?.action == Intent.ACTION_PICK
        val insertRequested = intent?.action == ContactsContract.Intents.Insert.ACTION
        val data = intent?.data
        val contactId = if (intent?.action == Intent.ACTION_VIEW && data != null) runCatching {
            contentResolver.query(data, arrayOf(ContactsContract.Contacts._ID), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0).takeIf { it > 0 } else null
            }
        }.getOrNull()
        else null
        val insertDraft = if (insertRequested) {
            contactDraftFromInsert(
                name = intent?.getStringExtra(ContactsContract.Intents.Insert.NAME),
                phone = intent?.getStringExtra(ContactsContract.Intents.Insert.PHONE),
                phoneType = intent?.getIntExtra(
                    ContactsContract.Intents.Insert.PHONE_TYPE,
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
                ) ?: ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
                email = intent?.getStringExtra(ContactsContract.Intents.Insert.EMAIL),
                emailType = intent?.getIntExtra(
                    ContactsContract.Intents.Insert.EMAIL_TYPE,
                    ContactsContract.CommonDataKinds.Email.TYPE_HOME,
                ) ?: ContactsContract.CommonDataKinds.Email.TYPE_HOME,
                company = intent?.getStringExtra(ContactsContract.Intents.Insert.COMPANY),
                jobTitle = intent?.getStringExtra(ContactsContract.Intents.Insert.JOB_TITLE),
            )
        } else {
            null
        }
        return ContactRequest(contactId, pickMode, insertRequested, insertDraft, sequence)
    }

    private fun returnPickedContact(contactId: Long) {
        val contactUri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        val uri = ContactsContract.Contacts.getLookupUri(contentResolver, contactUri)
        if (uri == null) {
            setResult(RESULT_CANCELED)
        } else {
            setResult(
                RESULT_OK,
                Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        }
        finish()
    }

    private fun cancelInsert() {
        setResult(Activity.RESULT_CANCELED)
        finish()
    }

    private fun returnInsertedContact(rawContactId: Long?) {
        val contactId = rawContactId?.let { rawId ->
            try {
                contentResolver.query(
                    ContactsContract.RawContacts.CONTENT_URI,
                    arrayOf(ContactsContract.RawContacts.CONTACT_ID),
                    "${ContactsContract.RawContacts._ID}=?",
                    arrayOf(rawId.toString()),
                    null,
                )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
            } catch (error: SecurityException) {
                Log.e("DualPhoneContacts", "Saved contact but could not read its ID for the insert result", error)
                null
            }
        }
        val result = Intent().apply {
            contactId?.let { data = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, it) }
        }
        setResult(Activity.RESULT_OK, result)
        finish()
    }
}

private data class DialRequest(
    val number: String? = null,
    val placeImmediately: Boolean = false,
    val openKeypad: Boolean = false,
    val sequence: Int = 0,
)

private data class ContactRequest(
    val contactId: Long? = null,
    val pickMode: Boolean = false,
    val insertRequested: Boolean = false,
    val insertDraft: ContactDraft? = null,
    val sequence: Int = 0,
)
