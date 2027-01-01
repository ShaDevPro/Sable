package app.sable.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteException
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.IndeterminateCheckBox
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sable.LocalGraph
import app.sable.R
import app.sable.data.callerIdRegionCode
import app.sable.db.ConversationEntity
import app.sable.domain.MessageCategory
import app.sable.domain.OtpDetector
import app.sable.domain.formatDigits
import app.sable.telephony.Addresses
import app.sable.telephony.Phonebook
import app.sable.telephony.Sims
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import app.sable.ui.assistant.AiSparkIcon
import java.security.GeneralSecurityException

// -----------------------------------------------------------------------------
// SPLASH — PREMIÈRE INSTALLATION UNIQUEMENT
// -----------------------------------------------------------------------------

/** Fond de marque neutre affiché pendant la lecture des préférences : suit le thème clair/sombre. */
@Composable
fun SplashBackdrop() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
}

/**
 * Splash premium monté uniquement à la toute première installation : l'appelant
 * l'affiche tant que [app.sable.data.Settings.splashSeen] est faux, puis l'écrit à
 * true une fois l'animation terminée — il ne rejoue donc jamais ensuite.
 */
@Composable
fun SplashScreen(onFinish: () -> Unit) {
    var play by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (play) 1f else 0f, animationSpec = tween(700, easing = FastOutSlowInEasing), label = "splashAlpha")
    val scale by animateFloatAsState(if (play) 1f else 0.82f, animationSpec = tween(800, easing = FastOutSlowInEasing), label = "splashScale")
    val rise by animateFloatAsState(if (play) 0f else 26f, animationSpec = tween(800, easing = FastOutSlowInEasing), label = "splashRise")
    LaunchedEffect(Unit) {
        play = true
        delay(1500)
        onFinish()
    }
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
                translationY = rise
            },
        ) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(30.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(50.dp))
            }
            Spacer(Modifier.height(26.dp))
            Text(
                "SABLE",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                letterSpacing = 8.sp,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.splash_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

// -----------------------------------------------------------------------------
// ONBOARDING — parcours premium (rôle SMS + autorisations)
// -----------------------------------------------------------------------------

private const val OnbSteps = 5
// Pause external lookups while the verification flow is unavailable.
private const val ONLINE_CALLER_LOOKUPS_ENABLED = false

@Composable
fun OnboardingScreen(onReady: () -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var step by remember { mutableIntStateOf(0) }
    var denied by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var count by remember { mutableIntStateOf(0) }
    var permTick by remember { mutableIntStateOf(0) }

    val notifPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
    val notifOk = remember(permTick) { notifPermission == null || ContextCompat.checkSelfPermission(context, notifPermission) == PackageManager.PERMISSION_GRANTED }
    val contactsOk = remember(permTick) { ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED }
    val phoneOk = remember(permTick) { ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED }
    val roleOk = remember(permTick) { graph.messaging.isDefaultSms() }

    fun completeOnboarding() {
        if (importing) return
        importing = true
        scope.launch {
            withContext(Dispatchers.IO) {
                graph.messaging.importAll { imported ->
                    scope.launch { count = imported }
                }
            }
            importing = false
            onReady()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            // Revérifie les autorisations/le rôle à chaque retour au premier plan.
            if (event == Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        permTick++
        if (graph.messaging.isDefaultSms()) {
            denied = false
            if (step <= 1) step = 2
        } else {
            denied = true
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }

    fun requestRole() {
        val intent = if (Build.VERSION.SDK_INT >= 29) {
            context.getSystemService(RoleManager::class.java)?.createRequestRoleIntent(RoleManager.ROLE_SMS)
        } else {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
        }
        intent?.let { roleLauncher.launch(it) }
    }

    fun requestPermissions() {
        permissionLauncher.launch(
            buildList {
                notifPermission?.let { add(it) }
                add(Manifest.permission.READ_CONTACTS)
                add(Manifest.permission.READ_PHONE_STATE)
            }.toTypedArray(),
        )
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
                androidx.compose.material3.Button(
                    onClick = {
                        when (step) {
                            0 -> step = 1
                            1 -> if (roleOk) step = 2 else requestRole()
                            2 -> step = 3
                            3 -> step = 4
                            else -> completeOnboarding()
                        }
                    },
                    enabled = !importing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(if (step == OnbSteps - 1) R.string.onb_start else R.string.onb_continue))
                }
                if (step == OnbSteps - 1) {
                    TextButton(onClick = onReady, enabled = !importing, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.onboarding_continue))
                    }
                } else {
                    TextButton(onClick = { step = OnbSteps - 1 }, enabled = !importing, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.onb_skip))
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            OnbHero()
            Spacer(Modifier.height(22.dp))
            OnbProgress(step)
            Spacer(Modifier.height(26.dp))
            when (step) {
                0 -> OnbHeading(stringResource(R.string.onboarding_title), stringResource(R.string.onboarding_body))
                1 -> {
                    OnbHeading(stringResource(R.string.onb_role_title), stringResource(R.string.onb_role_body))
                    Spacer(Modifier.height(16.dp))
                    OnbPermissionCard(
                        icon = Icons.Filled.Sms,
                        title = stringResource(R.string.onb_role_title),
                        body = stringResource(R.string.onb_role_body),
                        granted = roleOk,
                        grantedLabel = stringResource(R.string.onb_status_ok),
                        todoLabel = stringResource(R.string.onb_status_todo),
                        actionLabel = if (roleOk) null else stringResource(R.string.onb_allow),
                        onAction = { requestRole() },
                    )
                    if (denied && !roleOk) {
                        Spacer(Modifier.height(12.dp))
                        OnbNote(stringResource(R.string.onboarding_denied_body)) {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
                2 -> {
                    OnbHeading(stringResource(R.string.onb_perm_title), stringResource(R.string.onb_perm_body))
                    Spacer(Modifier.height(16.dp))
                    OnbPermissionCard(Icons.Filled.Notifications, stringResource(R.string.onb_notif_title), stringResource(R.string.onb_notif_body), notifOk,
                        stringResource(R.string.onb_status_ok), stringResource(R.string.onb_status_optional),
                        if (notifOk) null else stringResource(R.string.onb_allow), { requestPermissions() })
                    Spacer(Modifier.height(12.dp))
                    OnbPermissionCard(Icons.Filled.Person, stringResource(R.string.onb_contacts_title), stringResource(R.string.onb_contacts_body), contactsOk,
                        stringResource(R.string.onb_status_ok), stringResource(R.string.onb_status_optional),
                        if (contactsOk) null else stringResource(R.string.onb_allow), { requestPermissions() })
                    Spacer(Modifier.height(12.dp))
                    OnbPermissionCard(Icons.Filled.Phone, stringResource(R.string.onb_phone_title), stringResource(R.string.onb_phone_body), phoneOk,
                        stringResource(R.string.onb_status_ok), stringResource(R.string.onb_status_optional),
                        if (phoneOk) null else stringResource(R.string.onb_allow), { requestPermissions() })
                }
                3 -> OnbHeading(stringResource(R.string.onb_ai_title), stringResource(R.string.onb_ai_body))
                else -> {
                    OnbHeading(stringResource(R.string.onb_finish_title), stringResource(R.string.onb_finish_body))
                    if (importing) {
                        Spacer(Modifier.height(20.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            stringResource(R.string.onboarding_importing, formatDigits(count.toString(), false)),
                            modifier = Modifier.padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun OnbHero() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.app_name).uppercase(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.sp,
        )
    }
}

@Composable
private fun OnbProgress(step: Int) {
    Column {
        LinearProgressIndicator(
            progress = { (step + 1).toFloat() / OnbSteps },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.onb_step_of, step + 1, OnbSteps),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OnbHeading(title: String, body: String) {
    Column {
        Text(title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(12.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun OnbPermissionCard(
    icon: ImageVector,
    title: String,
    body: String,
    granted: Boolean,
    grantedLabel: String,
    todoLabel: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    OnbStatusChip(granted, if (granted) grantedLabel else todoLabel)
                }
                if (actionLabel != null) {
                    TextButton(onClick = onAction) { Text(actionLabel) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OnbStatusChip(granted: Boolean, label: String) {
    val tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (granted) Icons.Filled.Check else Icons.Filled.Warning,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun OnbNote(text: String, onOpenSettings: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onOpenSettings, contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(R.string.onboarding_open_settings))
            }
        }
    }
}

class InboxViewModel(private val graph: app.sable.AppGraph) : ViewModel() {
    private val tick = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000)
        }
    }
    val inbox = tick.flatMapLatest { graph.db.conversations().observeInbox(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val archived = graph.db.conversations().observeArchived().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val spam = graph.db.conversations().observeSpam().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val blocked = graph.db.conversations().observeBlocked().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val privateBox = graph.db.conversations().observePrivate().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val labels = graph.db.labels().observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Nombre total de messages par conversation, pour le compteur affiché dans la liste. */
    val messageCounts = graph.db.messages().observeCounts()
        .map { rows -> rows.associate { it.conversationId to it.count } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun byLabel(labelId: Long): Flow<List<ConversationEntity>> = graph.db.labels().conversations(labelId)

    fun act(id: Long, action: String) = viewModelScope.launch(Dispatchers.IO) {
        val item = graph.db.conversations().get(id) ?: return@launch
        when (action) {
            "archive" -> graph.db.conversations().update(item.copy(archived = !item.archived))
            "pin" -> graph.db.conversations().update(item.copy(pinned = !item.pinned))
            "mute" -> graph.db.conversations().update(item.copy(muted = !item.muted))
            "read" -> if (item.unreadCount > 0) graph.messaging.markRead(id) else graph.messaging.markUnread(id)
            "delete" -> graph.messaging.deleteConversation(id)
            "snooze" -> graph.messaging.snooze(id, System.currentTimeMillis() + 60 * 60 * 1000)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(onOpen: (Long) -> Unit, onCompose: () -> Unit, onSettings: () -> Unit, onSearch: () -> Unit) {
    val graph = LocalGraph.current
    val vm: InboxViewModel = viewModel(factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T = InboxViewModel(graph) as T
    })
    val settings by graph.settings.flow.collectAsState(initial = app.sable.data.Settings())
    val onlineCallerIdEnabled by graph.settings.onlineCallerIdEnabledFlow.collectAsState(initial = false)
    val inbox by vm.inbox.collectAsState()
    val archived by vm.archived.collectAsState()
    val spam by vm.spam.collectAsState()
    val blocked by vm.blocked.collectAsState()
    val privateBox by vm.privateBox.collectAsState()
    val labels by vm.labels.collectAsState()
    val messageCounts by vm.messageCounts.collectAsState()
    var filter by remember { mutableStateOf("all") }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmUnhideAll by remember { mutableStateOf(false) }
    var privateUnlocked by remember { mutableStateOf(false) }
    var hiddenPasswordDialog by remember { mutableStateOf<HiddenPasswordPurpose?>(null) }
    val hiddenPasswordSet by graph.settings.hiddenPasswordSetFlow.collectAsState(initial = false)
    val activeLabelId = filter.removePrefix("label:").toLongOrNull().takeIf { filter.startsWith("label:") }
    val labelFlow = remember(activeLabelId) {
        activeLabelId?.let { vm.byLabel(it) }
    }
    val labeledConversations by (labelFlow?.collectAsState(initial = emptyList()) ?: remember { mutableStateOf(emptyList()) })
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val locale = Locale.getDefault()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(filter) {
        selected = emptySet()
        if (filter != "private") privateUnlocked = false
    }
    val generation by graph.intents.collectAsState()
    LaunchedEffect(graph) {
        graph.messaging.refreshContactNames()
    }
    LaunchedEffect(generation) {
        graph.pendingConversationId?.let { id ->
            graph.pendingConversationId = null
            if (id > 0L) onOpen(id)
            return@LaunchedEffect
        }
        graph.pendingRecipientAddress?.let { address ->
            graph.pendingRecipientAddress = null
            try {
                val existingId = withContext(Dispatchers.IO) {
                    graph.messaging.findConversationId(address)
                }
                if (existingId != null) {
                    onOpen(existingId)
                } else {
                    graph.composeNumbers = address
                    onCompose()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.e("SableIntent", "Could not open SMS recipient conversation", error)
                snackbar.showSnackbar(context.getString(R.string.error_generic))
            }
            return@LaunchedEffect
        }
        if (graph.composeNumbers.isNotBlank() || graph.composeBody.isNotBlank()) onCompose()
    }
    val source = when {
        activeLabelId != null -> labeledConversations
        filter == "archived" -> archived
        filter == "spam" -> spam
        filter == "blocked" -> blocked
        filter == "private" -> privateBox
        else -> inbox?.filter { item ->
            val category = item.categoryOverride ?: item.category
            filter == "all" || category == filter
        }
    }
    val topPinned = source?.firstOrNull { it.pinned }
    val topUnpinned = source?.firstOrNull { !it.pinned }
    val hasItems = !source.isNullOrEmpty()
    val selectableIds = if (filter == "private") emptySet() else source.orEmpty().map { it.id }.toSet()
    val allSelected = selectableIds.isNotEmpty() && selected.containsAll(selectableIds)
    val topSignature = if (hasItems) {
        "${topPinned?.id ?: -1}:${topPinned?.timestamp ?: 0}:${topUnpinned?.id ?: -1}:${topUnpinned?.timestamp ?: 0}"
    } else {
        null
    }
    var previousTopSignature by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(topSignature, hasItems) {
        if (hasItems && topSignature != null && topSignature != previousTopSignature) {
            previousTopSignature = topSignature
            if (!listState.isScrollInProgress) {
                listState.scrollToItem(0)
            }
        }
    }
    LaunchedEffect(filter) {
        if (!listState.isScrollInProgress) {
            listState.scrollToItem(0)
        }
    }
    val selectedUnread = (inbox.orEmpty() + archived + spam + privateBox + labeledConversations)
        .filter { it.id in selected && it.unreadCount > 0 }
        .map { it.id }
        .toSet()
    BackHandler(enabled = selected.isNotEmpty()) {
        selected = emptySet()
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (selected.isNotEmpty()) {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close))
                        }
                    }
                },
                title = {
                    Text(
                        text = if (selected.isEmpty()) stringResource(R.string.inbox_title)
                        else pluralStringResource(R.plurals.selected, selected.size, selected.size),
                        style = if (selected.isEmpty()) MaterialTheme.typography.titleLarge
                        else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                colors = if (selected.isEmpty()) {
                    TopAppBarDefaults.topAppBarColors()
                } else {
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                    )
                },
                actions = {
                    if (selected.isEmpty()) {
                        if (filter == "private" && privateUnlocked && privateBox.isNotEmpty()) {
                            IconButton(onClick = { confirmUnhideAll = true }) {
                                Icon(Icons.Filled.Visibility, contentDescription = stringResource(R.string.hidden_unhide_all))
                            }
                        }
                        if (filter == "private" && privateUnlocked) {
                            IconButton(onClick = { hiddenPasswordDialog = HiddenPasswordPurpose.Manage }) {
                                Icon(Icons.Filled.Lock, contentDescription = stringResource(R.string.hidden_password_manage))
                            }
                        }
                        IconButton(onClick = onSearch) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_title))
                        }
                        IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title)) }
                    } else {
                        if (filter != "private") {
                            IconButton(onClick = { hiddenPasswordDialog = HiddenPasswordPurpose.Hide }) {
                                Icon(Icons.Filled.VisibilityOff, contentDescription = stringResource(R.string.hidden_hide))
                            }
                        }
                        IconButton(onClick = {
                            selected.forEach { vm.act(it, "archive") }
                            selected = emptySet()
                        }) {
                            Icon(
                                if (filter == "archived") Icons.Filled.Unarchive else Icons.Filled.Archive,
                                contentDescription = stringResource(if (filter == "archived") R.string.unarchive else R.string.archive),
                            )
                        }
                        if (selectedUnread.isNotEmpty()) {
                            IconButton(onClick = {
                                selectedUnread.forEach { vm.act(it, "read") }
                                selected = emptySet()
                            }) {
                                Icon(
                                    Icons.Filled.MarkEmailRead,
                                    contentDescription = stringResource(R.string.mark_read),
                                )
                            }
                        } else {
                            IconButton(onClick = {
                                selected.forEach { vm.act(it, "read") }
                                selected = emptySet()
                            }) {
                                Icon(
                                    Icons.Filled.MarkEmailUnread,
                                    contentDescription = stringResource(R.string.mark_unread),
                                )
                            }
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
            if (selected.isNotEmpty() && selectableIds.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = {
                            selected = if (allSelected) emptySet() else selectableIds
                        }) {
                            Icon(
                                imageVector = when {
                                    allSelected -> Icons.Filled.CheckBox
                                    else -> Icons.Filled.IndeterminateCheckBox
                                },
                                contentDescription = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(
                                    if (allSelected) R.string.clear_selection
                                    else R.string.select_all_button,
                                ),
                            )
                        }
                    }
                }
            }
            val lifecycleOwner = LocalLifecycleOwner.current
            var isDefaultSms by remember { mutableStateOf(graph.messaging.isDefaultSms()) }
            val defaultRoleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                isDefaultSms = graph.messaging.isDefaultSms()
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        isDefaultSms = graph.messaging.isDefaultSms()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            if (!isDefaultSms) {
                Text(
                    stringResource(R.string.not_default_banner),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val intent = if (Build.VERSION.SDK_INT >= 29) {
                                context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_SMS)
                            } else {
                                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                            }
                            defaultRoleLauncher.launch(intent)
                        }
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val isDark = isSystemInDarkTheme()
            val chipItems = buildList {
                add("all" to context.getString(R.string.cat_all))
                add(MessageCategory.PERSONAL.name to context.getString(R.string.cat_personal))
                add(MessageCategory.TRANSACTION.name to context.getString(R.string.cat_transaction))
                add(MessageCategory.OTP.name to context.getString(R.string.cat_otp))
                add(MessageCategory.PROMO.name to context.getString(R.string.cat_promo))
                add(MessageCategory.ALERT.name to context.getString(R.string.cat_alert))
                labels.forEach { add("label:${it.id}" to it.name) }
                add("private" to context.getString(R.string.cat_private))
                add("archived" to context.getString(R.string.archived))
                add("spam" to context.getString(R.string.spam))
                add("blocked" to context.getString(R.string.blocked_title))
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                chipItems.forEach { (key, label) ->
                    val on = filter == key
                    val bg = if (on) {
                        if (isDark) Color(0xFF4B5563) else Color(0xFF374151)
                    } else {
                        if (isDark) Color(0xFF27272A) else Color(0xFFE5E7EB)
                    }
                    val fg = if (on) Color.White else if (isDark) Color(0xFFE4E4E7) else Color(0xFF1F2937)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .clickable { filter = key }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = fg,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }
            when {
                filter == "private" && !privateUnlocked -> HiddenSpaceGate {
                    hiddenPasswordDialog = HiddenPasswordPurpose.Access
                }
                filter == "private" && source.isNullOrEmpty() -> Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.hidden_empty), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.hidden_encrypted),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
                source == null -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(6) {
                        Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
                    }
                }
                source.isEmpty() -> Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.inbox_empty_title), style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.inbox_empty_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Invitation widget (une seule fois, jamais si deja pose).
                    if (filter != "private") {
                        item { WidgetPromoCard() }
                    }
                    if (filter == "private") {
                        item {
                            Text(
                                stringResource(R.string.hidden_encrypted),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    items(source, key = { it.id }) { item ->
                        SwipeConversation(
                            item = item,
                            startAction = settings.swipeStart,
                            endAction = settings.swipeEnd,
                            enabled = selected.isEmpty() && filter != "private",
                            onSwipe = { vm.act(item.id, it) },
                        ) {
                            ConversationRow(
                                item = item,
                                eastern = settings.easternDigits,
                                locale = locale,
                                onlineCallerIdEnabled = onlineCallerIdEnabled,
                                selected = item.id in selected,
                                selectionMode = selected.isNotEmpty(),
                                maskOtp = settings.otpMask,
                                showUnhide = filter == "private",
                                onUnhide = {
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) { graph.messaging.setPrivate(item.id, false) }
                                            snackbar.showSnackbar(context.getString(R.string.hidden_unhide_done))
                                        } catch (error: GeneralSecurityException) {
                                            snackbar.showSnackbar(context.getString(R.string.hidden_action_failed))
                                        } catch (error: IllegalArgumentException) {
                                            snackbar.showSnackbar(context.getString(R.string.hidden_action_failed))
                                        } catch (error: SQLiteException) {
                                            snackbar.showSnackbar(context.getString(R.string.hidden_action_failed))
                                        }
                                    }
                                },
                                onClick = {
                                    if (filter == "private") onOpen(item.id)
                                    else if (selected.isEmpty()) onOpen(item.id) else {
                                        selected = if (item.id in selected) selected - item.id else selected + item.id
                                    }
                                },
                                onLong = {
                                    if (filter != "private") {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selected = if (item.id in selected) selected - item.id else selected + item.id
                                    }
                                },
                                sim = simLabel(context, item.subscriptionId),
                                msgCount = messageCounts[item.id] ?: 0,
                            )
                        }
                    }
                }
                }
            }
            // FAB : IA a gauche, nouveau message a droite (overlay deterministe,
            // le slot FAB du Scaffold decalait les contenus pleine largeur).
            if (selected.isEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    val agentPrefs by LocalGraph.current.agentPrefs.flow.collectAsState(
                        initial = app.sable.agent.AgentPrefs(),
                    )
                    if (agentPrefs.agentEnabled) {
                        var showAssistant by remember { mutableStateOf(false) }
                        FloatingActionButton(
                            onClick = { showAssistant = true },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) {
                            AiSparkIcon(size = 26.dp)
                        }
                        if (showAssistant) {
                            app.sable.ui.assistant.AssistantDialog(
                                graph = LocalGraph.current,
                                onDismiss = { showAssistant = false },
                            )
                        }
                    }
                    FloatingActionButton(
                        onClick = onCompose,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.new_message))
                    }
                }
            }
        }
    }
    if (confirmDelete && selected.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            shape = RoundedCornerShape(24.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
            title = { Text(stringResource(R.string.delete), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(R.string.delete_selected_body, selected.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        selected.forEach { vm.act(it, "delete") }
                        selected = emptySet()
                        confirmDelete = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    if (confirmUnhideAll) {
        AlertDialog(
            onDismissRequest = { confirmUnhideAll = false },
            shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Filled.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.hidden_unhide_all), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.hidden_unhide_all_body), color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = {
                        val ids = privateBox.map { it.id }
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    ids.forEach { graph.messaging.setPrivate(it, false) }
                                }
                                confirmUnhideAll = false
                                privateUnlocked = false
                                filter = "all"
                                snackbar.showSnackbar(context.getString(R.string.hidden_unhide_done))
                            } catch (error: GeneralSecurityException) {
                                snackbar.showSnackbar(context.getString(R.string.hidden_action_failed))
                            } catch (error: IllegalArgumentException) {
                                snackbar.showSnackbar(context.getString(R.string.hidden_action_failed))
                            } catch (error: SQLiteException) {
                                snackbar.showSnackbar(context.getString(R.string.hidden_action_failed))
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text(stringResource(R.string.hidden_unhide_all)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnhideAll = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    hiddenPasswordDialog?.let { purpose ->
        HiddenPasswordDialog(
            purpose = purpose,
            passwordSet = hiddenPasswordSet,
            onVerify = graph.settings::hiddenPasswordMatches,
            onSave = { password ->
                scope.launch(Dispatchers.IO) { graph.settings.setHiddenPassword(password) }
            },
            onAuthorized = {
                when (purpose) {
                    HiddenPasswordPurpose.Access -> privateUnlocked = true
                    HiddenPasswordPurpose.Hide -> {
                        val ids = selected.toList()
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    ids.forEach { graph.messaging.setPrivate(it, true) }
                                }
                                selected = emptySet()
                                snackbar.showSnackbar(context.getString(R.string.hidden_hide_done, ids.size))
                            } catch (error: GeneralSecurityException) {
                                snackbar.showSnackbar(context.getString(R.string.hidden_action_failed))
                            } catch (error: IllegalArgumentException) {
                                snackbar.showSnackbar(context.getString(R.string.hidden_action_failed))
                            } catch (error: SQLiteException) {
                                snackbar.showSnackbar(context.getString(R.string.hidden_action_failed))
                            }
                        }
                    }
                    HiddenPasswordPurpose.Manage -> Unit
                }
                hiddenPasswordDialog = null
            },
            onDismiss = { hiddenPasswordDialog = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeConversation(
    item: ConversationEntity,
    startAction: String,
    endAction: String,
    enabled: Boolean = true,
    onSwipe: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onSwipe(startAction)
                SwipeToDismissBoxValue.EndToStart -> onSwipe(endAction)
                else -> Unit
            }
            false
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled,
        backgroundContent = {
            val isEnd = state.dismissDirection == SwipeToDismissBoxValue.EndToStart ||
                state.targetValue == SwipeToDismissBoxValue.EndToStart
            val action = if (isEnd) endAction else startAction
            val isDelete = action == "delete"
            val bg = if (isDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            val fg = if (isDelete) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
            val icon = when (action) {
                "archive" -> Icons.Filled.Archive
                "read" -> Icons.Filled.MarkEmailRead
                "delete" -> Icons.Filled.Delete
                "mute" -> Icons.Filled.NotificationsOff
                "pin" -> Icons.Filled.PushPin
                "snooze" -> Icons.Filled.Schedule
                else -> Icons.Filled.Check
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bg)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isEnd) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                if (state.dismissDirection != SwipeToDismissBoxValue.Settled) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isEnd) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                        Text(swipeLabel(action), color = fg, style = MaterialTheme.typography.labelLarge)
                        if (isEnd) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        content = { content() },
    )
}

@Composable
private fun swipeLabel(action: String): String = when (action) {
    "archive" -> stringResource(R.string.archive)
    "read" -> stringResource(R.string.mark_read)
    "delete" -> stringResource(R.string.delete)
    "mute" -> stringResource(R.string.mute)
    "pin" -> stringResource(R.string.pin)
    "snooze" -> stringResource(R.string.snooze)
    else -> action
}

@Composable
private fun ConversationRow(
    item: ConversationEntity,
    eastern: Boolean,
    locale: Locale,
    onlineCallerIdEnabled: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    maskOtp: Boolean,
    showUnhide: Boolean = false,
    onUnhide: () -> Unit = {},
    sim: String?,
    msgCount: Int,
    onClick: () -> Unit,
    onLong: () -> Unit,
) {
    val context = LocalContext.current
    val graph = LocalGraph.current
    var starred by remember(item.addressKey) { mutableStateOf(false) }
    var onlineName by remember(item.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(item.addressKey) {
        starred = if (item.isGroup) false
        else withContext(Dispatchers.IO) { Phonebook.isStarred(context, item.addressKey.substringBefore("|")) }
    }
    LaunchedEffect(item.id, item.addressKey, item.title, item.subscriptionId, onlineCallerIdEnabled) {
        onlineName = null
        if (
            !ONLINE_CALLER_LOOKUPS_ENABLED ||
            !onlineCallerIdEnabled ||
            !graph.onlineCallerId.isConfigured ||
            item.isGroup ||
            item.privateLocked
        ) return@LaunchedEffect
        val address = item.addressKey.substringBefore("|")
        if (address.isBlank() || Addresses.isShortCode(address) ||
            Addresses.normalize(item.title) != Addresses.normalize(address)
        ) return@LaunchedEffect

        onlineName = withContext(Dispatchers.IO) {
            val preferredSlot = Sims.active(context)
                .firstOrNull { it.subscriptionId == item.subscriptionId }
                ?.slot
                ?.takeIf { it in 0..1 } ?: 0
            for (slot in listOf(preferredSlot, 1 - preferredSlot)) {
                val token = try {
                    graph.settings.onlineCallerIdSession(slot)
                } catch (error: Exception) {
                    android.util.Log.w("CallerId", "Could not read session: ${error.javaClass.simpleName}")
                    null
                } ?: continue
                val name = try {
                    graph.onlineCallerId.lookup(address, callerIdRegionCode(context), token)
                } catch (error: Exception) {
                    android.util.Log.w("CallerId", "Online lookup failed: ${error.javaClass.simpleName}")
                    null
                } ?: continue
                return@withContext name
            }
            null
        }
    }
    val displayTitle = onlineName ?: item.title
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 74.dp)
                .combinedClickable(onClick = onClick, onLongClick = onLong)
                .padding(start = 14.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                ContactAvatar(
                    name = displayTitle,
                    number = if (item.isGroup) "" else item.addressKey,
                    size = 44.dp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (item.unreadCount > 0) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (item.pinned) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = stringResource(R.string.pin),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    if (item.muted) {
                        Icon(
                            Icons.Filled.NotificationsOff,
                            contentDescription = stringResource(R.string.mute),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    if (starred) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(formatInboxTime(context, item.timestamp, eastern, locale), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val numberText = if (item.isGroup) null else item.addressKey
                    .substringBefore("|")
                    .takeIf { it.isNotBlank() && Addresses.normalize(displayTitle) != item.addressKey }
                if (numberText != null || msgCount > 0) {
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (numberText != null) {
                            Text(
                                numberText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        if (numberText != null && msgCount > 0) Spacer(Modifier.width(6.dp))
                        if (msgCount > 0) {
                            Text(
                                pluralStringResource(R.plurals.conversation_message_count, msgCount, msgCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val snippet = when {
                        item.privateLocked -> stringResource(R.string.notif_private)
                        item.draft.isNotBlank() -> stringResource(R.string.draft_prefix, item.draft)
                        maskOtp -> OtpDetector.detect(item.addressKey, item.snippet)
                            ?.let { OtpDetector.mask(item.snippet, it) }
                            ?: item.snippet
                        else -> item.snippet
                    }
                    Text(
                        snippet,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (item.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                        color = if (item.unreadCount > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (item.unreadCount > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            formatDigits(item.unreadCount.toString(), eastern),
                            color = MaterialTheme.colorScheme.onError,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.error)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (sim != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(sim, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
            if (!selectionMode && !item.isGroup) {
                val callNumber = item.addressKey.substringBefore("|")
                if (callNumber.isNotBlank() && callNumber.none { it.isLetter() }) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable {
                                context.getSystemService(ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("sable", callNumber))
                                Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.copy),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { context.openDialer(callNumber) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Call,
                            contentDescription = stringResource(R.string.call),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (showUnhide) {
                    IconButton(onClick = onUnhide) {
                        Icon(
                            Icons.Filled.Visibility,
                            contentDescription = stringResource(R.string.hidden_unhide),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

private fun simLabel(context: android.content.Context, subId: Int): String? {
    if (subId < 0) return null
    val slot = app.sable.telephony.Sims.active(context).firstOrNull { it.subscriptionId == subId } ?: return null
    return context.getString(R.string.sim_badge, slot.slot + 1)
}
