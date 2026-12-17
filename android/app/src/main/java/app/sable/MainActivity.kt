package app.sable

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.sable.ui.AiSettingsScreen
import app.sable.ui.BackupScreen
import app.sable.ui.BlockedScreen
import app.sable.ui.ChatScreen
import app.sable.ui.CleanerScreen
import app.sable.ui.ComposeScreen
import app.sable.ui.AboutScreen
import app.sable.ui.AppUpdatePromptHost
import app.sable.ui.HelpScreen
import app.sable.ui.InboxScreen
import app.sable.ui.LabelsScreen
import app.sable.ui.LockScreen
import app.sable.ui.OnboardingScreen
import app.sable.ui.PrivacyPolicyScreen
import app.sable.ui.RemindersScreen
import app.sable.ui.RulesScreen
import app.sable.ui.SableTheme
import app.sable.ui.ScheduledScreen
import app.sable.ui.ScreeningScreen
import app.sable.ui.SearchScreen
import app.sable.ui.ShareAppScreen
import app.sable.ui.SettingsScreen
import app.sable.ui.SplashBackdrop
import app.sable.ui.SplashScreen
import app.sable.ui.TermsScreen
import app.sable.ui.TemplatesScreen
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.launch

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("graph") }

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val graph = (application as SableApp).graph
        consumeIntent(graph, intent)
        setContent {
            val nav = rememberNavController()
            SableTheme {
                CompositionLocalProvider(LocalGraph provides graph) {
                    val settings by graph.settings.flow.collectAsState(initial = null)
                    var unlocked by remember { mutableStateOf(false) }
                    val scope = rememberCoroutineScope()
                    val lifecycleOwner = LocalLifecycleOwner.current
                    DisposableEffect(lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_STOP) unlocked = false
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }
                    val current = settings
                    when {
                        // Préférences pas encore lues : fond de marque neutre (aucun flash blanc).
                        current == null -> SplashBackdrop()
                        // Splash premium : uniquement à la toute première installation.
                        !current.splashSeen -> SplashScreen(onFinish = { scope.launch { graph.settings.setSplashSeen(true) } })
                        current.appLock && !unlocked -> LockScreen(onUnlocked = { unlocked = true })
                        // Onboarding tant qu'il n'a jamais été terminé — même si Sable est déjà l'app SMS
                        // par défaut (même logique que DualPhone) : rôle + autorisations + import.
                        !current.onboardingDone -> OnboardingScreen(onReady = { scope.launch { graph.settings.setOnboardingDone(true) } })
                        else -> {
                            val intentGeneration = graph.intents.collectAsState().value
                            Box(Modifier.fillMaxSize()) {
                                NavHost(navController = nav, startDestination = "inbox") {
                                composable("inbox") {
                                    InboxScreen(
                                        onOpen = { nav.navigate("chat/$it") },
                                        onCompose = { nav.navigate("compose") },
                                        onSettings = { nav.navigate("settings") },
                                        onSearch = { nav.navigate("search") },
                                    )
                                }
                                composable(
                                    "chat/{id}",
                                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                                ) { entry ->
                                    ChatScreen(
                                        entry.arguments?.getLong("id") ?: return@composable,
                                        onBack = { nav.popBackStack() },
                                        onOpenAiSettings = { nav.navigate("ai-settings") },
                                    )
                                }
                                composable("compose") { ComposeScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate("chat/$it") { popUpTo("inbox") } }) }
                                composable("settings") {
                                    SettingsScreen(
                                        onBack = { nav.popBackStack() },
                                        open = { nav.navigate(it) },
                                    )
                                }
                                composable("privacy-policy") { PrivacyPolicyScreen(onBack = { nav.popBackStack() }) }
                                composable("terms") { TermsScreen(onBack = { nav.popBackStack() }) }
                                composable("help") { HelpScreen(onBack = { nav.popBackStack() }) }
                                composable("about") { AboutScreen(onBack = { nav.popBackStack() }) }
                                composable("share-app") { ShareAppScreen(onBack = { nav.popBackStack() }) }
                                composable("ai-settings") { AiSettingsScreen(onBack = { nav.popBackStack() }) }
                                composable("backup") { BackupScreen(onBack = { nav.popBackStack() }) }
                                composable("cleaner") { CleanerScreen(onBack = { nav.popBackStack() }) }
                                composable("templates") { TemplatesScreen(onBack = { nav.popBackStack() }) }
                                composable("labels") { LabelsScreen(onBack = { nav.popBackStack() }) }
                                composable("rules") { RulesScreen(onBack = { nav.popBackStack() }) }
                                composable("screening") {
                                    ScreeningScreen(
                                        onBack = { nav.popBackStack() },
                                        onOpenRejected = { nav.navigate("blocked") },
                                    )
                                }
                                composable("blocked") {
                                    BlockedScreen(
                                        onBack = { nav.popBackStack() },
                                        onOpen = { nav.navigate("chat/$it") },
                                    )
                                }
                                composable("scheduled") { ScheduledScreen(onBack = { nav.popBackStack() }) }
                                composable("reminders") {
                                    RemindersScreen(
                                        onBack = { nav.popBackStack() },
                                        onOpen = { nav.navigate("chat/$it") },
                                    )
                                }
                                composable("search") { SearchScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate("chat/$it") }) }
                                }
                                LaunchedEffect(intentGeneration) {
                                    val hasPendingIntent =
                                        graph.pendingConversationId != null ||
                                            graph.pendingRecipientAddress != null ||
                                            graph.composeNumbers.isNotBlank() ||
                                            graph.composeBody.isNotBlank()
                                    if (hasPendingIntent && !nav.popBackStack("inbox", inclusive = false)) {
                                        nav.navigate("inbox") {
                                            popUpTo(nav.graph.startDestinationId) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                                AppUpdatePromptHost()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val graph = (application as SableApp).graph
        consumeIntent(graph, intent)
    }

    private fun consumeIntent(graph: AppGraph, intent: Intent?) {
        val data = intent?.data
        var openInboxRequested = false
        if (data?.scheme == "sable" && data.host == "conversation") {
            val targetId = data.pathSegments.firstOrNull()?.toLongOrNull()?.takeIf { it > 0L }
            graph.pendingConversationId = targetId
            if (targetId == null) openInboxRequested = true
        }
        if (data?.scheme == "sable" && data.host == "inbox") {
            graph.pendingConversationId = null
            graph.pendingRecipientAddress = null
            graph.composeNumbers = ""
            graph.composeBody = ""
            openInboxRequested = true
        }
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            graph.composeBody = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            graph.composeNumbers = ""
        }
        if (
            intent?.action in setOf(Intent.ACTION_SENDTO, Intent.ACTION_VIEW) &&
            data?.scheme in setOf("sms", "smsto", "mms", "mmsto")
        ) {
            val uriRecipient = Uri.decode(data?.encodedSchemeSpecificPart.orEmpty().substringBefore('?').removePrefix("//"))
            val recipient = resolveSmsRecipient(intent?.getStringExtra(Intent.EXTRA_PHONE_NUMBER), uriRecipient)
            val body = data?.let { uri ->
                if (uri.isHierarchical) {
                    uri.getQueryParameter("body")
                } else {
                    opaqueSmsBody(uri.encodedSchemeSpecificPart)
                }
            } ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
            graph.composeBody = body.orEmpty()
            if (shouldOpenConversationFromSmsIntent(recipient, graph.composeBody)) {
                graph.pendingRecipientAddress = recipient
                graph.composeNumbers = ""
                graph.composeBody = ""
            } else {
                graph.pendingRecipientAddress = null
                graph.composeNumbers = recipient
            }
        }
        if (
            openInboxRequested ||
            graph.pendingConversationId != null ||
            graph.pendingRecipientAddress != null ||
            graph.composeNumbers.isNotBlank() ||
            graph.composeBody.isNotBlank()
        ) {
            graph.intents.value = graph.intents.value + 1
        }
    }
}

internal fun resolveSmsRecipient(extra: String?, uriRecipient: String): String =
    extra?.takeIf(String::isNotBlank) ?: uriRecipient

internal fun shouldOpenConversationFromSmsIntent(recipient: String, body: String): Boolean =
    recipient.isNotBlank() && body.isBlank()

internal fun opaqueSmsBody(encodedSchemeSpecificPart: String): String? {
    val query = encodedSchemeSpecificPart.substringAfter('?', missingDelimiterValue = "")
    return query.split('&').firstNotNullOfOrNull { parameter ->
        val separator = parameter.indexOf('=')
        val encodedName = if (separator < 0) parameter else parameter.substring(0, separator)
        if (URLDecoder.decode(encodedName, StandardCharsets.UTF_8.name()) != "body") {
            null
        } else {
            val encodedValue = if (separator < 0) "" else parameter.substring(separator + 1)
            URLDecoder.decode(encodedValue, StandardCharsets.UTF_8.name())
        }
    }
}
