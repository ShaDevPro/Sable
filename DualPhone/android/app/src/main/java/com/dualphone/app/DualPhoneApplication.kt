package com.dualphone.app

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import com.dualphone.app.core.companion.CompanionBridge
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.AppLanguage
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.database.BlockDirectory
import com.dualphone.app.core.database.ContactSimStore
import com.dualphone.app.core.prefs.AndroidAppearance
import com.dualphone.app.core.prefs.BlockPolicyCache
import com.dualphone.app.core.prefs.LocaleApplier
import com.dualphone.app.core.prefs.PreferencesRepository
import com.dualphone.app.core.telecom.TelecomGateway
import com.dualphone.app.notify.CallNotifier
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

@HiltAndroidApp
class DualPhoneApplication : Application() {
    @Inject lateinit var preferences: PreferencesRepository
    @Inject lateinit var appearance: AndroidAppearance
    @Inject lateinit var locales: LocaleApplier
    @Inject lateinit var telecom: TelecomGateway
    @Inject lateinit var blocks: BlockDirectory
    @Inject lateinit var contactSims: ContactSimStore
    @Inject lateinit var notifier: CallNotifier

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Lecture synchrone bornée : indispensable pour appliquer le thème/langue avant le 1er écran,
        // mais limitée dans le temps pour ne jamais bloquer le thread principal (ANR).
        val snapshot = runBlocking { withTimeoutOrNull(1_500) { preferences.preferences.first() } }
        if (snapshot != null) {
            appearance.apply(snapshot.themeMode)
            locales.apply(snapshot.language)
            BlockPolicyCache.blockUnknown = snapshot.blockUnknown
            BlockPolicyCache.blockSuspicious = snapshot.blockSuspicious
        }
        contentResolver.registerContentObserver(
            CompanionBridge.APPEARANCE_URI,
            false,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    scope.launch { syncSharedAppearance() }
                }
            },
        )
        scope.launch { syncSharedAppearance() }
        notifier.ensureChannels()
        notifier.startMissedBadgeSync()
        // Chargements lourds déportés hors du thread principal.
        scope.launch {
            contactSims.synchronizeWithCompanion()
            blocks.seedLegacyBlocks(telecom.systemBlockedNumbers())
            BlockPolicyCache.replace(blocks.current().map { PhoneNumbers.comparisonKey(it.display) }.toSet())
            BlockPolicyCache.screeningRoleHeld = telecom.isCallScreeningRoleHeld()
        }
        // Sur le thread principal : AppCompatDelegate.setDefaultNightMode() recrée les activités
        // (Activity.recreate() exige le main thread). Un collect sur Dispatchers.IO ferait planter
        // l'app dès le changement de thème (IllegalStateException: Must be called from main thread).
        scope.launch(Dispatchers.Main.immediate) {
            preferences.preferences.collect {
                BlockPolicyCache.blockUnknown = it.blockUnknown
                BlockPolicyCache.blockSuspicious = it.blockSuspicious
                appearance.apply(it.themeMode)
                locales.apply(it.language)
            }
        }
        scope.launch {
            blocks.observe().collect { rows ->
                BlockPolicyCache.replace(rows.map { PhoneNumbers.comparisonKey(it.display) }.toSet())
            }
        }
        scope.launch {
            blocks.observeAllowed().collect { rows ->
                BlockPolicyCache.allowedKeys = rows.map { PhoneNumbers.comparisonKey(it.display) }.toSet()
            }
        }
        // La politique (mode + plage horaire) vit côté Sable ; on la relit à chaque notification.
        contentResolver.registerContentObserver(
            CompanionBridge.POLICY_URI,
            false,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    scope.launch { syncSharedPolicy() }
                }
            },
        )
        scope.launch { syncSharedPolicy() }
    }

    private suspend fun syncSharedPolicy() {
        val shared = CompanionBridge.readBlockPolicy(this)
        if (shared.providerAvailable) {
            BlockPolicyCache.mode = shared.mode
            BlockPolicyCache.silentEnabled = shared.silentEnabled
            BlockPolicyCache.silentStartMin = shared.silentStartMin
            BlockPolicyCache.silentEndMin = shared.silentEndMin
        } else {
            val local = preferences.preferences.first()
            BlockPolicyCache.mode = local.blockMode
            BlockPolicyCache.silentEnabled = local.silentEnabled
            BlockPolicyCache.silentStartMin = local.silentStartMin
            BlockPolicyCache.silentEndMin = local.silentEndMin
        }
    }

    private suspend fun syncSharedAppearance() {
        val local = preferences.preferences.first()
        val shared = CompanionBridge.readAppearance(this, local.themeMode, local.language) ?: return
        val theme = when (shared.theme) {
            "light" -> ThemeMode.LIGHT
            "dark" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
        val language = when (shared.language) {
            "fr" -> AppLanguage.FR
            "en" -> AppLanguage.EN
            "ar" -> AppLanguage.AR
            else -> AppLanguage.SYSTEM
        }
        if (theme != local.themeMode) preferences.setTheme(theme)
        if (language != local.language) preferences.setLanguage(language)
    }

    fun telecomGateway(): TelecomGateway = telecom
}
