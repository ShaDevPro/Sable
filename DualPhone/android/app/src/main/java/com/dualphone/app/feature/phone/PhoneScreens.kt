package com.dualphone.app.feature.phone

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dualphone.app.R
import com.dualphone.app.core.callerid.CallerResolution
import com.dualphone.app.ui.assistant.AiSparkIcon
import com.dualphone.app.ui.assistant.AssistantDialog
import com.dualphone.app.ui.assistant.AssistantPanel
import com.dualphone.app.core.common.CallGroup
import com.dualphone.app.core.common.CallKind
import com.dualphone.app.core.common.CallerBadge
import com.dualphone.app.core.common.CallerBadgeKind
import com.dualphone.app.core.common.ContactDraft
import com.dualphone.app.core.database.CallNoteEntity
import com.dualphone.app.core.database.CallNoteStore
import com.dualphone.app.core.database.CallerDirectoryStore
import com.dualphone.app.core.common.ContactSummary
import com.dualphone.app.core.common.PhoneField
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.PhoneIndexEntry
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.common.SimLine
import com.dualphone.app.core.common.ltrSafe
import com.dualphone.app.core.designsystem.AttentionRed
import com.dualphone.app.core.designsystem.Avatar
import com.dualphone.app.core.designsystem.ChipRow
import com.dualphone.app.core.designsystem.ConfirmDialog
import com.dualphone.app.core.designsystem.DualButton
import com.dualphone.app.core.designsystem.EmptyState
import com.dualphone.app.core.permissions.AppPermissions
import com.dualphone.app.core.permissions.granted
import com.dualphone.app.feature.callhistory.RecentsBody
import com.dualphone.app.feature.contacts.ContactDetailScreen
import com.dualphone.app.feature.contacts.ContactEditScreen
import com.dualphone.app.feature.contacts.ContactListBody
import com.dualphone.app.feature.contacts.GroupMembersScreen
import com.dualphone.app.feature.contacts.GroupsScreen
import com.dualphone.app.feature.favorites.FavoritesBody
import com.dualphone.app.feature.settings.AccountsScreen
import com.dualphone.app.feature.settings.BackupScreen
import com.dualphone.app.feature.settings.BlockScreen
import com.dualphone.app.feature.settings.BlockedCallsScreen
import com.dualphone.app.feature.settings.CarrierServicesScreen
import com.dualphone.app.feature.settings.CarrierSimScreen
import com.dualphone.app.feature.settings.DiagnosticsScreen
import com.dualphone.app.feature.settings.DuplicatesScreen
import com.dualphone.app.feature.settings.AboutScreen
import com.dualphone.app.feature.settings.HelpScreen
import com.dualphone.app.feature.settings.OnboardingScreen
import com.dualphone.app.feature.settings.PrivacyScreen
import com.dualphone.app.feature.settings.ShareAppScreen
import com.dualphone.app.feature.settings.SettingsScreen
import com.dualphone.app.feature.settings.TermsScreen
import com.dualphone.app.feature.settings.TrashScreen
import com.dualphone.app.feature.voicemail.VoicemailScreen
import kotlinx.coroutines.flow.Flow

private enum class PhoneTab(val label: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Favorites(R.string.nav_favorites, Icons.Filled.Star),
    Recents(R.string.nav_recents, Icons.Filled.History),
    Contacts(R.string.nav_contacts, Icons.Filled.Person),
    Assistant(R.string.nav_assistant, Icons.Filled.AutoAwesome),
}

@Composable
fun PhoneNav(initialNumber: String?, placeImmediately: Boolean, openKeypad: Boolean, requestId: Int) {
    val nav = rememberNavController()
    LaunchedEffect(requestId) {
        if (requestId > 1) {
            nav.navigate("home") {
                popUpTo("home") { inclusive = false }
                launchSingleTop = true
            }
        }
    }
    NavHost(nav, startDestination = "home") {
        composable("home") { PhoneHome(nav, initialNumber, placeImmediately, openKeypad, requestId) }
        composable("search") {
            SearchScreen(
                onBack = { nav.popBackStack() },
                onContact = { nav.navigate("contact/$it") },
                onCallDetail = { key -> nav.navigate("call/${android.net.Uri.encode(key)}") },
            )
        }
        composable("contact/{id}") { ContactDetailScreen(onBack = { nav.popBackStack() }, onEdit = { nav.navigate("edit/$it") }) }
        composable("edit/new") { ContactEditScreen(onBack = { nav.popBackStack() }) }
        composable(
            route = "edit/new?phone={phone}",
            arguments = listOf(navArgument("phone") { nullable = true; defaultValue = null }),
        ) { entry ->
            val prefill = entry.arguments?.getString("phone").orEmpty()
            ContactEditScreen(
                onBack = { nav.popBackStack() },
                initialDraft = if (prefill.isNotBlank()) ContactDraft(phones = listOf(PhoneField(number = prefill, primary = true))) else null,
                initialDraftRequestId = prefill.hashCode(),
            )
        }
        composable("edit/{contactId}") { ContactEditScreen(onBack = { nav.popBackStack() }) }
        composable(
            route = "edit/{contactId}?phone={phone}",
            arguments = listOf(navArgument("phone") { nullable = true; defaultValue = null }),
        ) { ContactEditScreen(onBack = { nav.popBackStack() }) }
        composable(
            route = "pick-contact?phone={phone}",
            arguments = listOf(navArgument("phone") { nullable = true; defaultValue = null }),
        ) { entry ->
            val phone = entry.arguments?.getString("phone").orEmpty()
            ContactsHome(
                nav = nav,
                pickMode = true,
                onPickContact = { contactId ->
                    val encoded = android.net.Uri.encode(phone)
                    nav.navigate("edit/$contactId?phone=$encoded") {
                        popUpTo("pick-contact?phone={phone}") { inclusive = true }
                    }
                },
            )
        }
        composable("settings") { SettingsScreen(nav) }
        composable("backup") { BackupScreen(onBack = { nav.popBackStack() }) }
        composable("blocks") { BlockScreen(onBack = { nav.popBackStack() }, onOpenBlockedCalls = { nav.navigate("blocked_calls") }) }
        composable("blocked_calls") { BlockedCallsScreen(onBack = { nav.popBackStack() }) }
        composable("diagnostics") { DiagnosticsScreen(onBack = { nav.popBackStack() }) }
        composable("privacy") { PrivacyScreen(onBack = { nav.popBackStack() }) }
        composable("terms") { TermsScreen(onBack = { nav.popBackStack() }) }
        composable("help") { HelpScreen(onBack = { nav.popBackStack() }) }
        composable("about") { AboutScreen(onBack = { nav.popBackStack() }) }
        composable("share-app") { ShareAppScreen(onBack = { nav.popBackStack() }) }
        composable("accounts") { AccountsScreen(onBack = { nav.popBackStack() }) }
        composable("voicemail") { VoicemailScreen(onBack = { nav.popBackStack() }) }
        composable("carrier_services") {
            CarrierServicesScreen(onBack = { nav.popBackStack() }, onOpen = { subId -> nav.navigate("carrier_sim/$subId") })
        }
        composable("carrier_sim/{subId}") { CarrierSimScreen(onBack = { nav.popBackStack() }) }
        composable("duplicates") { DuplicatesScreen(onBack = { nav.popBackStack() }) }
        composable("trash") { TrashScreen(onBack = { nav.popBackStack() }) }
        composable("call/{key}") { CallDetailRoute(nav, onBack = { nav.popBackStack() }) }
        composable("groups") {
            GroupsScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate("group/${it.joinToString(",")}") })
        }
        composable("group/{ids}") { entry ->
            GroupMembersScreen(
                groupIds = entry.arguments?.getString("ids").orEmpty()
                    .split(',')
                    .mapNotNull(String::toLongOrNull),
                onBack = { nav.popBackStack() },
                onContact = { nav.navigate("contact/$it") },
            )
        }
    }
}

@Composable
fun ContactsNav(
    initialContactId: Long?,
    pickMode: Boolean,
    requestId: Int,
    onPickContact: (Long) -> Unit,
    insertRequested: Boolean = false,
    insertDraft: ContactDraft? = null,
    onInsertCancelled: () -> Unit = {},
    onInsertSaved: (Long?) -> Unit = {},
) {
    val nav = rememberNavController()
    LaunchedEffect(initialContactId, requestId, insertRequested) {
        if (requestId > 1) {
            nav.navigate("list") {
                popUpTo("list") { inclusive = false }
                launchSingleTop = true
            }
        }
        if (initialContactId != null) {
            nav.navigate("contact/$initialContactId") {
                popUpTo("list") { inclusive = false }
                launchSingleTop = true
            }
        }
        if (insertRequested) {
            nav.navigate("edit/new") { launchSingleTop = true }
        }
    }
    NavHost(nav, startDestination = "list") {
        composable("list") { ContactsHome(nav, pickMode, onPickContact) }
        composable("search") { SearchScreen(onBack = { nav.popBackStack() }, onContact = { nav.navigate("contact/$it") }) }
        composable("contact/{id}") { ContactDetailScreen(onBack = { nav.popBackStack() }, onEdit = { nav.navigate("edit/$it") }) }
        composable("edit/new") {
            ContactEditScreen(
                onBack = { if (insertRequested) onInsertCancelled() else nav.popBackStack() },
                initialDraft = insertDraft.takeIf { insertRequested },
                initialDraftRequestId = requestId,
                onSaved = { rawContactId ->
                    if (insertRequested) onInsertSaved(rawContactId) else nav.popBackStack()
                },
            )
        }
        composable("edit/{contactId}") { ContactEditScreen(onBack = { nav.popBackStack() }) }
        composable(
            route = "edit/{contactId}?phone={phone}",
            arguments = listOf(navArgument("phone") { nullable = true; defaultValue = null }),
        ) { ContactEditScreen(onBack = { nav.popBackStack() }) }
        composable(
            route = "pick-contact?phone={phone}",
            arguments = listOf(navArgument("phone") { nullable = true; defaultValue = null }),
        ) { entry ->
            val phone = entry.arguments?.getString("phone").orEmpty()
            ContactsHome(
                nav = nav,
                pickMode = true,
                onPickContact = { contactId ->
                    val encoded = android.net.Uri.encode(phone)
                    nav.navigate("edit/$contactId?phone=$encoded") {
                        popUpTo("pick-contact?phone={phone}") { inclusive = true }
                    }
                },
            )
        }
        composable("settings") { SettingsScreen(nav) }
        composable("backup") { BackupScreen(onBack = { nav.popBackStack() }) }
        composable("blocks") { BlockScreen(onBack = { nav.popBackStack() }, onOpenBlockedCalls = { nav.navigate("blocked_calls") }) }
        composable("blocked_calls") { BlockedCallsScreen(onBack = { nav.popBackStack() }) }
        composable("diagnostics") { DiagnosticsScreen(onBack = { nav.popBackStack() }) }
        composable("privacy") { PrivacyScreen(onBack = { nav.popBackStack() }) }
        composable("terms") { TermsScreen(onBack = { nav.popBackStack() }) }
        composable("help") { HelpScreen(onBack = { nav.popBackStack() }) }
        composable("about") { AboutScreen(onBack = { nav.popBackStack() }) }
        composable("share-app") { ShareAppScreen(onBack = { nav.popBackStack() }) }
        composable("accounts") { AccountsScreen(onBack = { nav.popBackStack() }) }
        composable("voicemail") { VoicemailScreen(onBack = { nav.popBackStack() }) }
        composable("carrier_services") {
            CarrierServicesScreen(onBack = { nav.popBackStack() }, onOpen = { subId -> nav.navigate("carrier_sim/$subId") })
        }
        composable("carrier_sim/{subId}") { CarrierSimScreen(onBack = { nav.popBackStack() }) }
        composable("duplicates") { DuplicatesScreen(onBack = { nav.popBackStack() }) }
        composable("trash") { TrashScreen(onBack = { nav.popBackStack() }) }
        composable("groups") {
            GroupsScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate("group/${it.joinToString(",")}") })
        }
        composable("group/{ids}") { entry ->
            GroupMembersScreen(
                groupIds = entry.arguments?.getString("ids").orEmpty()
                    .split(',')
                    .mapNotNull(String::toLongOrNull),
                onBack = { nav.popBackStack() },
                onContact = { nav.navigate("contact/$it") },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoneHome(
    nav: NavHostController,
    initialNumber: String?,
    placeImmediately: Boolean,
    openKeypad: Boolean,
    requestId: Int,
) {
    val dial: DialpadViewModel = hiltViewModel()
    val recents: RecentsViewModel = hiltViewModel()
    val recentsUi by recents.ui.collectAsStateWithLifecycle()
    val missedCallCount = (recentsUi.resource as? Resource.Ready)?.data
        ?.count { it.kind == CallKind.MISSED && it.isNew } ?: 0
    var tab by rememberSaveable {
        mutableIntStateOf(
            if (initialNumber.isNullOrBlank() && !openKeypad) PhoneTab.Recents.ordinal
            else PhoneTab.Recents.ordinal,
        )
    }
    // Le pavé devient une feuille modale : l'onglet 4 est l'assistant vocal.
    var showKeypad by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(requestId) {
        if (requestId > 0) {
            if (!initialNumber.isNullOrBlank()) {
                val number = PhoneNumbers.sanitizeDialInput(initialNumber)
                dial.setDigits(number)
                showKeypad = true
                if (placeImmediately) dial.place(number)
            } else if (openKeypad) {
                dial.clear()
                showKeypad = true
            }
        }
    }
    val context = LocalContext.current
    LaunchedEffect(dial) {
        dial.messages.collect { context.toast(messageTextStatic(context, it)) }
    }
    LaunchedEffect(dial) {
        dial.handoff.collect { context.handoffCall(it) }
    }
    val isRecentsTab = PhoneTab.entries[tab] == PhoneTab.Recents
    val recentsSelecting = isRecentsTab && recentsUi.selecting
    BackHandler(enabled = recentsSelecting) {
        recents.clearSelection()
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (recentsSelecting) {
                val groups = recents.groups()
                val allSelected = groups.isNotEmpty() && groups.all { group ->
                    group.entries.all { it.id in recentsUi.selection }
                }
                TopAppBar(
                    title = {
                        Text(
                            stringResource(R.string.selected_count, recentsUi.selection.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { recents.clearSelection() }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.action_cancel))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    actions = {
                        IconButton(onClick = { if (allSelected) recents.clearSelection() else recents.selectAll() }) {
                            Icon(
                                Icons.Filled.SelectAll,
                                stringResource(if (allSelected) R.string.action_deselect_all else R.string.action_select_all),
                            )
                        }
                        IconButton(onClick = { recents.deleteSelected() }) {
                            Icon(
                                Icons.Filled.Delete,
                                stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(PhoneTab.entries[tab].label), fontWeight = FontWeight.SemiBold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    actions = {
                        CreditBadgeHost()
                        IconButton(onClick = { nav.navigate("search") }) { Icon(Icons.Filled.Search, stringResource(R.string.action_search)) }
                        IconButton(onClick = { nav.navigate("groups") }) { Icon(Icons.Filled.Groups, stringResource(R.string.groups_title)) }
                        IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Filled.Settings, stringResource(R.string.action_settings)) }
                    },
                )
            }
        },
        floatingActionButton = {
            when (PhoneTab.entries[tab]) {
                PhoneTab.Contacts -> FloatingActionButton(
                    onClick = { nav.navigate("edit/new") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Filled.Add, stringResource(R.string.contact_new))
                }
                PhoneTab.Recents -> if (!recentsSelecting) {
                    FloatingActionButton(
                        onClick = { showKeypad = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(Icons.Filled.Dialpad, stringResource(R.string.nav_keypad))
                    }
                }
                else -> Unit
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp,
            ) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                    NavigationBar(
                        containerColor = Color.Transparent,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                    ) {
                        PhoneTab.entries.forEachIndexed { index, item ->
                            NavigationBarItem(
                                selected = tab == index,
                                onClick = { tab = index },
                                icon = {
                                    // Étincelle IA signature pour l'onglet Assistant.
                                    if (item == PhoneTab.Assistant) AiSparkIcon(size = 24.dp)
                                    else Icon(item.icon, null)
                                },
                                label = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(stringResource(item.label))
                                        if (index == PhoneTab.Recents.ordinal && missedCallCount > 0) {
                                            Text(
                                                missedCallCount.coerceAtMost(99).toString(),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(AttentionRed)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                                    .semantics {
                                                        contentDescription = context.getString(
                                                            R.string.missed_calls_badge,
                                                            missedCallCount,
                                                        )
                                                    },
                                                color = androidx.compose.ui.graphics.Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                    }
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ),
                            )
                        }
                    }
                    CopyrightFooter(
                        includeNavPadding = false,
                        containerColor = Color.Transparent,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (PhoneTab.entries[tab]) {
                PhoneTab.Favorites -> FavoritesBody(onContact = { nav.navigate("contact/$it") })
                PhoneTab.Recents -> RecentsBody(
                    onDetails = { nav.navigate("call/${android.net.Uri.encode(it)}") },
                    onContactDetails = { nav.navigate("contact/$it") },
                    onCreate = { number ->
                        val route = if (number.isBlank()) "edit/new" else "edit/new?phone=${android.net.Uri.encode(number)}"
                        nav.navigate(route)
                    },
                    onUpdateContact = { number ->
                        if (number.isNotBlank()) nav.navigate("pick-contact?phone=${android.net.Uri.encode(number)}")
                    },
                    vm = recents,
                )
                PhoneTab.Contacts -> ContactListBody(
                    onOpen = { nav.navigate("contact/$it") },
                    onCreate = { nav.navigate("edit/new") },
                )
                PhoneTab.Assistant -> AssistantPanel(onClose = {
                    // Quitter le chat : on sort de la page Assistant.
                    tab = PhoneTab.Recents.ordinal
                })
            }
        }
    }

    // Pavé numériique en feuille modale (l'ancien onglet Keypad).
    if (showKeypad) {
        ModalBottomSheet(
            onDismissRequest = { showKeypad = false },
            // Ouverture directe en pleine hauteur : les touches du pavé sont
            // visibles dès l'apparition de la feuille, sans geste de traction.
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            DialpadBody(
                vm = dial,
                onCreate = { number ->
                    showKeypad = false
                    nav.navigate("edit/new?phone=${android.net.Uri.encode(number)}")
                },
                onUpdate = { number ->
                    showKeypad = false
                    nav.navigate("pick-contact?phone=${android.net.Uri.encode(number)}")
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactsHome(nav: NavHostController, pickMode: Boolean, onPickContact: (Long) -> Unit) {
    // Écran Contacts du lanceur : accès assistant via l'étincelle IA, en miroir du bouton « + ».
    var showAssistant by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.launcher_contacts), fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(onClick = { nav.navigate("search") }) { Icon(Icons.Filled.Search, stringResource(R.string.action_search)) }
                    IconButton(onClick = { nav.navigate("groups") }) { Icon(Icons.Filled.Groups, stringResource(R.string.groups_title)) }
                    IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Filled.Settings, stringResource(R.string.action_settings)) }
                },
            )
        },
        floatingActionButton = {
            if (!pickMode) {
                FloatingActionButton(
                    onClick = { nav.navigate("edit/new") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Filled.Add, stringResource(R.string.contact_new))
                }
            }
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ContactListBody(
                onOpen = { nav.navigate("contact/$it") },
                onCreate = { nav.navigate("edit/new") },
                onPickContact = if (pickMode) onPickContact else null,
            )
            // Étincelle IA en bas à gauche, symétrique du FAB « + » en bas à droite.
            if (!pickMode) {
                FloatingActionButton(
                    onClick = { showAssistant = true },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 16.dp),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    AiSparkIcon(size = 24.dp)
                }
            }
        }
    }
    if (showAssistant) {
        AssistantDialog(onDismiss = { showAssistant = false })
    }
}

@Composable
private fun DialpadBody(
    vm: DialpadViewModel,
    onCreate: (String) -> Unit,
    onUpdate: (String) -> Unit = {},
) {
    val digits by vm.digits.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val sims by vm.sims.collectAsStateWithLifecycle()
    val imei by vm.imei.collectAsStateWithLifecycle()
    val view = LocalView.current
    val shell: ShellViewModel = hiltViewModel()
    val prefs by shell.preferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val numberScroll = rememberScrollState()
    LaunchedEffect(digits) {
        numberScroll.animateScrollTo(numberScroll.maxValue)
    }
    fun tap() {
        if (prefs.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. Zone d'affichage du numéro : hauteur strictement fixe (46.dp + 30.dp) pour ne jamais déplacer le clavier.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (digits.isBlank()) {
                Text(
                    stringResource(R.string.empty_number),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                val digitFontSize = when {
                    digits.length <= 12 -> 28.sp
                    digits.length <= 16 -> 24.sp
                    else -> 20.sp
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = ltrSafe(digits),
                        fontSize = digitFontSize,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.horizontalScroll(numberScroll),
                    )
                }
            }
            // Croix d'effacement : vide le numéro d'un geste pour en composer un autre.
            if (digits.isNotBlank()) {
                IconButton(
                    onClick = { tap(); vm.clear() },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(34.dp),
                ) {
                    Icon(
                        Icons.Filled.Cancel,
                        contentDescription = stringResource(R.string.cd_clear_number),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // Barre d'info/action fixe (30.dp) : pays + bouton « Enregistrer le numéro » sans décaler le clavier.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (digits.isNotBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val split = PhoneNumbers.splitInternational(digits)
                    if (split != null) {
                        val country = java.util.Locale("", split.regionIso).getDisplayCountry(java.util.Locale.getDefault())
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = "+${ltrSafe(split.callingCode)} · $country",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .clickable { onCreate(digits) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                stringResource(R.string.dial_add_contact),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .clickable { onUpdate(digits) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                stringResource(R.string.action_update_contact),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .clickable { context.copyPlain(digits) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                stringResource(R.string.action_copy),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 2. Zone flexible de suggestions : absorbe tout l'espace libre sans jamais bouger le clavier en dessous.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        ) {
            if (suggestions.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    itemsIndexed(suggestions.take(4), key = { index, suggestion -> "sug:$index:${suggestion.contactId}:${suggestion.number}" }) { _, suggestion ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { vm.setDigits(suggestion.number) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Avatar(suggestion.name, suggestion.photoUri, 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        suggestion.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        ltrSafe(suggestion.number),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { tap(); vm.place(suggestion.number, suggestion.contactId) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Call,
                                        contentDescription = stringResource(R.string.action_call),
                                        tint = Color(0xFF2E7D32),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Bloc clavier verrouillé en bas : taille compacte, touches raffinées et position fixe.
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val rows = listOf(
                        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                        listOf("*" to "", "0" to "+", "#" to ""),
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        rows.forEach { row ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                row.forEach { (main, sub) ->
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .combinedClickable(
                                                onClick = { tap(); vm.onKey(main) },
                                                onLongClick = { tap(); vm.longPress(main) },
                                            ),
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Text(
                                                main,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                lineHeight = 22.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            if (sub.isNotEmpty()) {
                                                Text(
                                                    sub,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    letterSpacing = 1.sp,
                                                    lineHeight = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable { tap(); vm.paste(context.pastePlain()) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.ContentPaste,
                                contentDescription = stringResource(R.string.action_paste),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Box(Modifier.weight(1.4f), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .width(112.dp)
                                .height(46.dp)
                                .clip(RoundedCornerShape(23.dp))
                                .background(
                                    if (digits.isBlank()) MaterialTheme.colorScheme.surfaceContainerHighest
                                    else Color(0xFF2E7D32),
                                )
                                .clickable(enabled = digits.isNotBlank()) { tap(); vm.place() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Call,
                                contentDescription = stringResource(R.string.action_call),
                                modifier = Modifier.size(21.dp),
                                tint = if (digits.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f) else Color.White,
                            )
                        }
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (digits.isBlank()) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer)
                                .combinedClickable(
                                    enabled = digits.isNotBlank(),
                                    onClick = { tap(); vm.backspace() },
                                    onLongClick = { tap(); vm.clear() },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Backspace,
                                contentDescription = stringResource(R.string.cd_delete_digit),
                                modifier = Modifier.size(18.dp),
                                tint = if (digits.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                if (sims.count { it.active } >= 2) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        sims.filter { it.active }.joinToString("  ·  ") {
                            "SIM ${it.slotIndex + 1} · ${it.carrier.ifBlank { it.displayName }}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    // *#06# : code appareil — l'IMEI s'affiche ici, sans SIM ni compte Telecom.
    imei?.let { info ->
        AlertDialog(
            onDismissRequest = { vm.dismissImei() },
            title = { Text(stringResource(R.string.imei_title)) },
            text = {
                if (info.guidance) {
                    Text(stringResource(R.string.imei_hidden_hint))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        info.values.forEachIndexed { index, value ->
                            Column {
                                Text(
                                    "IMEI ${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    ltrSafe(value),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (info.guidance) {
                    TextButton(onClick = {
                        vm.dismissImei()
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    }) {
                        Text(stringResource(R.string.action_open_settings))
                    }
                } else {
                    TextButton(onClick = { vm.dismissImei() }) {
                        Text(stringResource(R.string.action_done))
                    }
                }
            },
        )
    }
    SimPickerHost(askSim = vm.askSim, onPick = vm::placeWithSim)
}

fun simLabel(line: SimLine): String {
    val carrier = line.carrier.ifBlank { line.displayName }.ifBlank { "SIM ${line.slotIndex + 1}" }
    val number = line.number?.let { " · ${ltrSafe(it)}" }.orEmpty()
    return "SIM ${line.slotIndex + 1} · $carrier$number"
}

/** Collects a ViewModel's ask-for-SIM events and shows the unified [SimPickerDialog]. */
@Composable
fun SimPickerHost(askSim: Flow<Pair<String, List<SimLine>>>, onPick: (String, Int) -> Unit) {
    var ask by remember { mutableStateOf<Pair<String, List<SimLine>>?>(null) }
    LaunchedEffect(askSim) { askSim.collect { ask = it } }
    ask?.let { (number, lines) ->
        SimPickerDialog(
            number = number,
            lines = lines,
            onPick = { line ->
                ask = null
                onPick(number, line.subscriptionId)
            },
            onDismiss = { ask = null },
        )
    }
}

/**
 * Unified SIM picker for every call entry point (keypad, recents, favorites,
 * contact details). Light-gray rows replace the dark primary buttons, and the
 * number being dialed is shown for context, so the system "call with" dialog
 * is never needed.
 */
@Composable
fun SimPickerDialog(
    number: String,
    lines: List<SimLine>,
    onPick: (SimLine) -> Unit,
    onDismiss: () -> Unit,
    titleRes: Int? = null,
    rowIcon: ImageVector = Icons.Filled.Call,
    footer: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = scheme.surfaceContainer,
        title = {
            Column {
                Text(stringResource(titleRes ?: R.string.sim_sheet_title), style = MaterialTheme.typography.titleLarge)
                if (number.isNotBlank()) {
                    Text(
                        ltrSafe(number),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                lines.forEachIndexed { index, line ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(scheme.surfaceContainerHighest)
                            .clickable { onPick(line) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(scheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                (index + 1).toString(),
                                color = scheme.onPrimary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Text(
                            simLabel(line),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            rowIcon,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(scheme.surfaceContainerHighest)
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurface,
                    )
                }
                footer?.invoke()
            }
        },
        confirmButton = {},
    )
}

fun messageTextStatic(context: android.content.Context, message: UserMessage): String {
    val id = when (message) {
        UserMessage.COPIED -> R.string.msg_copied
        UserMessage.PASTED -> R.string.msg_pasted
        UserMessage.CLIPBOARD_EMPTY -> R.string.msg_clipboard_empty
        UserMessage.CALL_NEEDS_ROLE -> R.string.msg_call_needs_role
        UserMessage.CALL_FAILED -> R.string.msg_call_failed
        UserMessage.CALL_PERMISSION -> R.string.msg_call_permission
        UserMessage.CALL_LOG_WRITE_PERMISSION -> R.string.msg_call_log_write_permission
        UserMessage.SPEED_EMPTY -> R.string.msg_speed_empty
        UserMessage.SAVED -> R.string.msg_saved
        UserMessage.SAVE_EMPTY -> R.string.msg_save_empty
        UserMessage.SAVE_FAILED -> R.string.msg_save_failed
        UserMessage.BLOCKED -> R.string.msg_blocked
        UserMessage.UNBLOCKED -> R.string.msg_unblocked
        UserMessage.DELETED -> R.string.msg_deleted
        UserMessage.IMPORT_OK -> R.string.msg_import_ok
        UserMessage.IMPORT_EMPTY -> R.string.msg_import_empty
        UserMessage.IMPORT_PERMISSION -> R.string.msg_import_permission
        UserMessage.IMPORT_FAILED -> R.string.msg_import_failed
        UserMessage.EXPORT_EMPTY -> R.string.msg_export_empty
        UserMessage.RESTORE_DONE -> R.string.msg_restore
        UserMessage.MERGE_DONE -> R.string.msg_merge_ok
        UserMessage.MERGE_FAILED -> R.string.msg_merge_fail
        UserMessage.SYNC_ASKED -> R.string.msg_sync
        UserMessage.SYNC_UNAVAILABLE -> R.string.msg_sync_no
        UserMessage.INVALID_BIRTHDAY -> R.string.msg_birthday
    }
    return context.getString(id)
}

@Composable
private fun CallDetailRoute(nav: NavHostController, onBack: () -> Unit) {
    val vm: RecentsViewModel = hiltViewModel()
    val entry by nav.currentBackStackEntryAsState()
    val key = entry?.arguments?.getString("key").orEmpty()
    val recentUi by vm.ui.collectAsStateWithLifecycle()
    val callerCache by vm.callerDirectory.collectAsStateWithLifecycle()
    val notesAll by vm.notesByNumber.collectAsStateWithLifecycle()
    val groups = vm.groups()
    val group = groups.firstOrNull { it.key == key }
    val number = group?.displayNumber?.takeIf(String::isNotBlank)
        ?: key.removePrefix("n:").takeIf { key.startsWith("n:") }.orEmpty()
    var contact by remember(key) { mutableStateOf<PhoneIndexEntry?>(null) }
    var callerResolution by remember(number) { mutableStateOf<CallerResolution?>(null) }
    LaunchedEffect(number, callerCache) {
        contact = if (number.isBlank()) null else vm.findContact(number)
        callerResolution = if (number.isBlank() || contact != null) null else vm.resolveCallerDetail(number)
    }
    LaunchedEffect(group?.key, group?.newMissedCount) {
        group?.let(vm::markNewMissedRead)
    }
    val cachedEntry = if (number.isNotBlank()) callerCache[CallerDirectoryStore.keyFor(number)] else null
    val numberNotes = if (number.isBlank()) emptyList<CallNoteEntity>() else notesAll[CallNoteStore.keyFor(number)].orEmpty()
    CallDetailScreen(
        group = group,
        onBack = onBack,
        onCall = vm::call,
        onBlock = vm::block,
        onCreateContact = { num ->
            nav.navigate("edit/new?phone=${android.net.Uri.encode(num)}")
        },
        onUpdateContact = if (contact == null && number.isNotBlank()) {
            { num -> nav.navigate("pick-contact?phone=${android.net.Uri.encode(num)}") }
        } else null,
        isKnownContact = contact != null,
        fallbackNumber = number,
        fallbackName = contact?.name ?: callerResolution?.name ?: cachedEntry?.name?.takeIf { it.isNotBlank() },
        fallbackPhotoUri = contact?.photoUri,
        loading = recentUi.resource == Resource.Loading,
        callerBadge = callerResolution?.badge,
        initialSavedLabel = cachedEntry?.takeIf { it.source == "USER" }?.name.orEmpty(),
        initialMarkedSpam = cachedEntry?.isSpam == true,
        onSaveCallerLabel = if (number.isNotBlank() && group?.name.isNullOrBlank() && contact == null) {
            { labelName, spam -> vm.saveCallerLabel(number, labelName, spam) }
        } else null,
        notes = numberNotes,
        onAddNote = if (number.isNotBlank()) {
            { note, reminderDelay -> vm.saveNote(number, note, reminderDelay) }
        } else null,
        onDeleteNote = vm::deleteNote,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallDetailScreen(
    group: CallGroup?,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onBlock: (String) -> Unit,
    onCreateContact: ((String) -> Unit)? = null,
    onUpdateContact: ((String) -> Unit)? = null,
    isKnownContact: Boolean = false,
    fallbackNumber: String = "",
    fallbackName: String? = null,
    fallbackPhotoUri: String? = null,
    loading: Boolean = false,
    callerBadge: CallerBadge? = null,
    initialSavedLabel: String = "",
    initialMarkedSpam: Boolean = false,
    onSaveCallerLabel: ((String, Boolean) -> Unit)? = null,
    notes: List<CallNoteEntity> = emptyList(),
    onAddNote: ((String, Long?) -> Unit)? = null,
    onDeleteNote: ((Long) -> Unit)? = null,
) {
    val context = LocalContext.current
    var showLabelDialog by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.details_title), fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val privateLabel = stringResource(R.string.call_private)
        val number = group?.displayNumber?.takeIf(String::isNotBlank) ?: fallbackNumber
        val name = group?.name?.takeIf(String::isNotBlank)
            ?: fallbackName?.takeIf(String::isNotBlank)
            ?: displayNumber(number, group?.restricted == true, privateLabel, privateLabel)
        val photoUri = group?.photoUri ?: fallbackPhotoUri
        val canAct = group?.restricted != true && number.isNotBlank()
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Avatar(name, photoUri, 84.dp)
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                name,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (canAct && onSaveCallerLabel != null) {
                                IconButton(
                                    onClick = { showLabelDialog = true },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = stringResource(R.string.cid_edit_name),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                        if (number.isNotBlank() && name != ltrSafe(number)) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { context.copyPlain(number) }
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    ltrSafe(number),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.action_copy),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        if (canAct && callerBadge != null) {
                            Spacer(Modifier.height(6.dp))
                            CallerBadgePill(callerBadge)
                        }
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                group?.let { stringResource(R.string.call_count_label, it.count) }
                                    ?: stringResource(R.string.history_empty),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        if (canAct) {
                            Spacer(Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                CallDetailQuickAction(
                                    icon = Icons.Filled.Call,
                                    label = stringResource(R.string.action_call),
                                    onClick = { onCall(number) },
                                )
                                CallDetailQuickAction(
                                    icon = Icons.AutoMirrored.Filled.Message,
                                    label = stringResource(R.string.action_message),
                                    onClick = { context.sendSmsTo(number) },
                                )
                                CallDetailQuickAction(
                                    icon = Icons.Filled.ContentCopy,
                                    label = stringResource(R.string.action_copy),
                                    onClick = { context.copyPlain(number) },
                                )
                                if (!isKnownContact && onCreateContact != null) {
                                    CallDetailQuickAction(
                                        icon = Icons.Filled.PersonAdd,
                                        label = stringResource(R.string.action_create_contact),
                                        onClick = { onCreateContact(number) },
                                    )
                                }
                                if (!isKnownContact && onUpdateContact != null) {
                                    CallDetailQuickAction(
                                        icon = Icons.Filled.Edit,
                                        label = stringResource(R.string.action_update_contact),
                                        onClick = { onUpdateContact(number) },
                                    )
                                }
                                if (group != null) {
                                    CallDetailQuickAction(
                                        icon = Icons.Filled.Block,
                                        label = stringResource(R.string.action_block),
                                        tint = MaterialTheme.colorScheme.error,
                                        onClick = { onBlock(number) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (group == null && loading) {
                item { androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth()) }
            } else if (group == null && number.isBlank()) {
                item {
                    EmptyState(stringResource(R.string.recents_empty), stringResource(R.string.history_empty))
                }
            } else if (group == null) {
                item {
                    Text(
                        stringResource(R.string.history_empty),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            items(group?.entries.orEmpty(), key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CallKindIcon(entry.kind, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                kindLabel(entry.kind),
                                style = MaterialTheme.typography.titleMedium,
                                color = callKindColor(entry.kind),
                                modifier = Modifier.weight(1f),
                            )
                            if (entry.kind == CallKind.MISSED && entry.isNew) {
                                Text(
                                    "1",
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(AttentionRed)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                relativeLabel(System.currentTimeMillis(), entry.dateMillis),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (entry.durationSec > 0) {
                                Text(
                                    durationLabel(entry.durationSec),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        entry.simLabel?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (onAddNote != null && number.isNotBlank()) {
                item(key = "call_notes_section") {
                    CallNotesSection(
                        number = number,
                        name = name,
                        notes = notes,
                        onAdd = onAddNote,
                        onDelete = onDeleteNote,
                    )
                }
            }
        }
    }
    if (showLabelDialog && onSaveCallerLabel != null) {
        var labelInput by remember(initialSavedLabel) { mutableStateOf(initialSavedLabel) }
        var spamFlag by remember(initialMarkedSpam) { mutableStateOf(initialMarkedSpam) }
        AlertDialog(
            onDismissRequest = { showLabelDialog = false },
            shape = RoundedCornerShape(22.dp),
            title = { Text(stringResource(R.string.cid_edit_name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { if (it.length <= 36) labelInput = it },
                        label = { Text(stringResource(R.string.cid_name_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.cid_mark_spam), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = spamFlag, onCheckedChange = { spamFlag = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveCallerLabel(labelInput, spamFlag)
                        showLabelDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLabelDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun CallDetailQuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Chantier T7 : notes post-appel d'un numéro, affichées dans l'historique. */
@Composable
private fun CallNotesSection(
    number: String,
    name: String?,
    notes: List<CallNoteEntity>,
    onAdd: (String, Long?) -> Unit,
    onDelete: ((Long) -> Unit)?,
) {
    var showDialog by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Filled.Notes,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.call_notes_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showDialog = true }) {
                    Text(stringResource(R.string.call_note_add))
                }
            }
            if (notes.isEmpty()) {
                Text(
                    stringResource(R.string.call_notes_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                notes.forEachIndexed { index, note ->
                    if (index > 0) {
                        androidx.compose.material3.HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                        )
                    }
                    Column {
                        Text(
                            note.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                relativeLabel(System.currentTimeMillis(), note.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (onDelete != null) {
                                TextButton(onClick = { onDelete(note.id) }) {
                                    Text(
                                        stringResource(R.string.action_delete),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showDialog) {
        CallNoteDialog(
            number = number,
            name = name,
            onDismiss = { showDialog = false },
            onSave = { note, reminderDelay ->
                showDialog = false
                onAdd(note, reminderDelay)
            },
        )
    }
}

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onContact: (Long) -> Unit,
    onCallDetail: ((String) -> Unit)? = null,
) {
    val vm: SearchViewModel = hiltViewModel()
    val query by vm.queryState.collectAsStateWithLifecycle()
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    val calls by vm.calls.collectAsStateWithLifecycle()
    val phones by vm.phones.collectAsStateWithLifecycle()
    val results = remember(query, contacts, calls, phones) { vm.results() }
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusRequester) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = vm::setQuery,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp).focusRequester(focusRequester),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text(stringResource(R.string.contacts_search), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    },
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { vm.setQuery("") }) {
                        Icon(Icons.Filled.Close, stringResource(R.string.action_cancel))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (query.isBlank()) return@Column
        if (results.first.isEmpty() && results.second.isEmpty() && results.third.isEmpty()) {
            EmptyState(stringResource(R.string.search_empty), stringResource(R.string.contacts_search))
            return@Column
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (results.third.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.search_favorites).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }
                items(results.third, key = { "f${it.id}" }) { contact ->
                    ContactLine(contact) { onContact(contact.id) }
                }
            }
            if (results.first.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.search_contacts).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )
                }
                items(results.first.take(30), key = { "c${it.id}" }) { contact -> ContactLine(contact) { onContact(contact.id) } }
            }
            if (results.second.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.search_calls).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )
                }
                items(results.second.take(30), key = { "l${it.id}" }) { call ->
                    val canAct = !call.presentationRestricted && call.number.isNotBlank()
                    val groupKey = if (canAct) {
                        "n:" + PhoneNumbers.comparisonKey(call.number).ifBlank { call.number }
                    } else {
                        "private:${call.id}"
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when {
                                        onCallDetail != null -> onCallDetail(groupKey)
                                        canAct -> context.handoffOrPlace(call.number)
                                    }
                                }
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CallKindIcon(call.kind, Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    call.name?.takeIf(String::isNotBlank)
                                        ?: if (call.presentationRestricted || call.number.isBlank()) stringResource(R.string.call_private) else ltrSafe(call.number),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    "${kindLabel(call.kind)} · ${relativeLabel(System.currentTimeMillis(), call.dateMillis)}" +
                                        (if (!call.name.isNullOrBlank() && call.number.isNotBlank()) " · ${ltrSafe(call.number)}" else ""),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = callKindColor(call.kind),
                                )
                            }
                            if (canAct) {
                                IconButton(onClick = { context.handoffOrPlace(call.number) }) {
                                    Icon(Icons.Filled.Call, stringResource(R.string.action_call))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ContactLine(contact: ContactSummary, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(contact.displayName.ifBlank { contact.primaryPhone.orEmpty() }, contact.photoUri, size = 42.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(contact.displayName.ifBlank { stringResource(R.string.contacts_no_name) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = contact.primaryPhone?.let { ltrSafe(it) } ?: contact.organization
                if (sub.isNotBlank()) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
    }
}

private fun android.content.Context.handoffOrPlace(number: String) {
    if (granted(AppPermissions.CALL_PHONE)) handoffCall(number)
}

@Composable
private fun rememberPermissionUnused(): Boolean = LocalContext.current.granted(AppPermissions.READ_CONTACTS)
