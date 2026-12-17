package app.sable

import android.app.Application
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import app.sable.ai.AiAssistant
import app.sable.ai.AiPromptBuilder
import app.sable.data.AiSettingsStore
import app.sable.data.BackupManager
import app.sable.data.CompanionContract
import app.sable.data.SharedBlockCache
import app.sable.data.SettingsStore
import app.sable.data.Vault
import app.sable.data.OnlineCallerIdClient
import app.sable.db.SableDatabase
import app.sable.db.TemplateEntity
import app.sable.telephony.Messaging
import app.sable.worker.BackupWorker
import app.sable.worker.OtpCleanupWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import app.sable.agent.AgentClient
import app.sable.agent.AgentDatabase
import app.sable.agent.AgentPrefsStore
import app.sable.agent.AgentSession
import app.sable.agent.AgentTools

class SableApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        val stored = runBlocking { graph.settings.get() }
        applyAppearance(stored.theme, stored.language)
        graph.scope.launch {
            graph.settings.flow
                .map { it.theme to it.language }
                .distinctUntilChanged()
                .collect { (theme, language) ->
                    withContext(Dispatchers.Main.immediate) {
                        applyAppearance(theme, language)
                    }
                    contentResolver.notifyChange(CompanionContract.APPEARANCE_URI, null)
                }
        }
        graph.scope.launch {
            val legacy = graph.db.blocked().all().map { it.address } + graph.messaging.systemBlocked()
            graph.settings.seedSharedBlockedNumbers("app.sable", legacy)
            SharedBlockCache.replace(graph.settings.sharedBlockedNumbers())
            SharedBlockCache.replaceAllowed(graph.settings.sharedAllowedNumbers())
            SharedBlockCache.replacePolicy(graph.settings.blockPolicy())
            contentResolver.notifyChange(CompanionContract.BLOCKED_URI, null)
            contentResolver.notifyChange(CompanionContract.ALLOWED_URI, null)
            contentResolver.notifyChange(CompanionContract.POLICY_URI, null)
        }
        graph.scope.launch {
            graph.settings.sharedBlockedFlow.distinctUntilChanged().collect { numbers ->
                if (SharedBlockCache.snapshot.value.ready) {
                    SharedBlockCache.replace(numbers)
                    contentResolver.notifyChange(CompanionContract.BLOCKED_URI, null)
                }
            }
        }
        graph.scope.launch {
            graph.settings.sharedAllowedFlow.distinctUntilChanged().collect { numbers ->
                if (SharedBlockCache.snapshot.value.ready) {
                    SharedBlockCache.replaceAllowed(numbers)
                    contentResolver.notifyChange(CompanionContract.ALLOWED_URI, null)
                }
            }
        }
        graph.scope.launch {
            graph.settings.blockPolicyFlow.distinctUntilChanged().collect { policy ->
                if (SharedBlockCache.snapshot.value.ready) {
                    SharedBlockCache.replacePolicy(policy)
                    contentResolver.notifyChange(CompanionContract.POLICY_URI, null)
                }
            }
        }
        graph.messaging.start()
        graph.scope.launch {
            seedTemplates()
            app.sable.worker.EngagementWorker.rescheduleAll(this@SableApp)
        }
        val otp = PeriodicWorkRequestBuilder<OtpCleanupWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("otp-cleanup", ExistingPeriodicWorkPolicy.KEEP, otp)
    }

    private suspend fun seedTemplates() {
        if (graph.db.templates().observe().first().isNotEmpty()) return
        val items = listOf(
            getString(R.string.template_ok_title) to getString(R.string.template_ok_body),
            getString(R.string.template_later_title) to getString(R.string.template_later_body),
            getString(R.string.template_where_title) to getString(R.string.template_where_body),
        )
        items.forEach { (title, body) ->
            graph.db.templates().insert(TemplateEntity(title = title, body = body))
        }
    }

    private fun applyAppearance(theme: String, language: String) {
        AppCompatDelegate.setApplicationLocales(
            if (language.isBlank()) LocaleListCompat.getEmptyLocaleList()
            else LocaleListCompat.forLanguageTags(language),
        )
        AppCompatDelegate.setDefaultNightMode(
            when (theme) {
                "light" -> AppCompatDelegate.MODE_NIGHT_NO
                "dark" -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            },
        )
    }
}

class AppGraph(context: Context) {
    val app = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val db: SableDatabase = SableDatabase.create(app)
    val settings = SettingsStore(app)
    val vault = Vault(app)
    val onlineCallerId = OnlineCallerIdClient()
    val aiSettings = AiSettingsStore(app)
    val ai = AiAssistant()
    val backup = BackupManager(app, db)
    val messaging = Messaging(app, db, settings, vault, scope, aiSecurityCheck = { address, body ->
        // Vérification anti-spam asynchrone, uniquement quand le cloud IA est configuré.
        if (!aiSettings.flow.first().cloudEnabled) {
            null
        } else {
            val language = java.util.Locale.getDefault().displayLanguage
            ai.complete(AiPromptBuilder.buildSecurityCheck(body.take(4_000), address, language))
        }
    })
    val intents = MutableStateFlow(0)
    var pendingConversationId: Long? = null
    var pendingRecipientAddress: String? = null
    var composeNumbers: String = ""
    var composeBody: String = ""

    // Assistant IA : mémoire longue + préférences + cerveau distant.
    val agentDb: AgentDatabase = AgentDatabase.create(app)
    val agentPrefs: AgentPrefsStore = AgentPrefsStore(app)
    val agent: AgentSession = AgentSession(
        context = app,
        db = db,
        agentDb = agentDb,
        prefs = agentPrefs,
        tools = AgentTools(
            context = app,
            db = db,
            agentDb = agentDb,
            prefs = agentPrefs,
            send = { messaging.send(it) },
            block = { address, reportSpam -> messaging.block(address, reportSpam) },
        ),
        client = AgentClient(),
        scope = scope,
    )

    init {
        scope.launch { aiSettings.clearLegacySettings() }
    }

    fun scheduleBackup(days: Int) {
        val work = WorkManager.getInstance(app)
        if (days <= 0) {
            work.cancelUniqueWork("backup")
            return
        }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(days.toLong(), TimeUnit.DAYS).build()
        work.enqueueUniquePeriodicWork("backup", ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
