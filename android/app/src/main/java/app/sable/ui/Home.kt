package app.sable.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sable.LocalGraph
import app.sable.R
import app.sable.db.ConversationEntity
import app.sable.domain.MessageCategory
import app.sable.domain.OtpDetector
import app.sable.domain.formatDigits
import app.sable.telephony.Phonebook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun OnboardingScreen(onReady: () -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var count by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (graph.messaging.isDefaultSms()) {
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
        } else {
            denied = true
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(if (denied) R.string.onboarding_denied_title else R.string.onboarding_title), style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(if (denied) R.string.onboarding_denied_body else R.string.onboarding_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (importing) {
            Spacer(Modifier.height(24.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.onboarding_importing, formatDigits(count.toString(), false)), modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(28.dp))
        androidx.compose.material3.Button(
            onClick = {
                if (denied) {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    return@Button
                }
                val intent = if (Build.VERSION.SDK_INT >= 29) {
                    val roles = context.getSystemService(RoleManager::class.java)
                    roles.createRequestRoleIntent(RoleManager.ROLE_SMS)
                } else {
                    Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
                }
                roleLauncher.launch(intent)
                permissionLauncher.launch(
                    buildList {
                        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                        add(Manifest.permission.READ_CONTACTS)
                        add(Manifest.permission.READ_PHONE_STATE)
                    }.toTypedArray(),
                )
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(stringResource(if (denied) R.string.onboarding_open_settings else R.string.onboarding_grant)) }
            TextButton(onClick = onReady, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.onboarding_continue))
            }
            if (!denied) {
                TextButton(onClick = { denied = true }) {
                    Text(stringResource(R.string.onboarding_later))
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
    val inbox by vm.inbox.collectAsState()
    val archived by vm.archived.collectAsState()
    val spam by vm.spam.collectAsState()
    val blocked by vm.blocked.collectAsState()
    val privateBox by vm.privateBox.collectAsState()
    val labels by vm.labels.collectAsState()
    var filter by remember { mutableStateOf("all") }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }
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
    val generation by graph.intents.collectAsState()
    LaunchedEffect(graph) {
        graph.messaging.refreshContactNames()
    }
    LaunchedEffect(generation) {
        graph.pendingConversationId?.let { id ->
            graph.pendingConversationId = null
            onOpen(id)
            return@LaunchedEffect
        }
        graph.pendingRecipientAddress?.let { address ->
            graph.pendingRecipientAddress = null
            try {
                val conversationId = withContext(Dispatchers.IO) {
                    graph.messaging.openOrCreateConversation(address)
                }
                onOpen(conversationId)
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
                        IconButton(onClick = onSearch) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_title))
                        }
                        IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title)) }
                    } else {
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
        floatingActionButton = {
            if (selected.isEmpty()) {
                FloatingActionButton(
                    onClick = onCompose,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.new_message))
                }
            }
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!graph.messaging.isDefaultSms()) {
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
                            context.startActivity(intent)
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
                    items(source, key = { it.id }) { item ->
                        SwipeConversation(
                            item = item,
                            startAction = settings.swipeStart,
                            endAction = settings.swipeEnd,
                            enabled = selected.isEmpty(),
                            onSwipe = { vm.act(item.id, it) },
                        ) {
                            ConversationRow(
                                item = item,
                                eastern = settings.easternDigits,
                                locale = locale,
                                selected = item.id in selected,
                                maskOtp = settings.otpMask,
                                onClick = {
                                    if (selected.isEmpty()) onOpen(item.id) else {
                                        selected = if (item.id in selected) selected - item.id else selected + item.id
                                    }
                                },
                                onLong = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selected = if (item.id in selected) selected - item.id else selected + item.id
                                },
                                sim = simLabel(context, item.subscriptionId),
                            )
                        }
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
    selected: Boolean,
    maskOtp: Boolean,
    sim: String?,
    onClick: () -> Unit,
    onLong: () -> Unit,
) {
    val context = LocalContext.current
    var starred by remember(item.addressKey) { mutableStateOf(false) }
    LaunchedEffect(item.addressKey) {
        starred = if (item.isGroup) false
        else withContext(Dispatchers.IO) { Phonebook.isStarred(context, item.addressKey.substringBefore("|")) }
    }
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                    name = item.title,
                    number = if (item.isGroup) "" else item.addressKey,
                    size = 44.dp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.title,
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
                    Text(formatClock(item.timestamp, eastern, locale), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        }
    }
}

private fun simLabel(context: android.content.Context, subId: Int): String? {
    if (subId < 0) return null
    val slot = app.sable.telephony.Sims.active(context).firstOrNull { it.subscriptionId == subId } ?: return null
    return context.getString(R.string.sim_badge, slot.slot + 1)
}
