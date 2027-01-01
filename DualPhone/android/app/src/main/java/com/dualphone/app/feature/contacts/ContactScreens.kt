package com.dualphone.app.feature.contacts

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualphone.app.R
import com.dualphone.app.core.common.AccountKind
import com.dualphone.app.core.common.AccountRef
import com.dualphone.app.core.common.ContactDraft
import com.dualphone.app.core.common.ContactGroup
import com.dualphone.app.core.common.ContactFilter
import com.dualphone.app.core.common.EmailField
import com.dualphone.app.core.common.GroupMutationResult
import com.dualphone.app.core.common.LinkedActionKind
import com.dualphone.app.core.common.LinkedAppAction
import com.dualphone.app.core.common.LinkedAppKind
import com.dualphone.app.core.common.PhoneField
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.PostalValue
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.common.VCard
import com.dualphone.app.core.common.findLastUsedPhoneKey
import com.dualphone.app.core.common.indexLetters
import com.dualphone.app.core.common.ltrSafe
import com.dualphone.app.core.common.orderPhonesWithLastUsed
import com.dualphone.app.core.common.selectLastUsedContactNumber
import com.dualphone.app.core.common.whatsappDigitsForFallback
import com.dualphone.app.core.common.whatsappChatDigits
import java.util.Locale
import com.dualphone.app.core.designsystem.Avatar
import com.dualphone.app.core.designsystem.ChipRow
import com.dualphone.app.core.designsystem.ConfirmDialog
import com.dualphone.app.core.designsystem.DualButton
import com.dualphone.app.core.designsystem.DualField
import com.dualphone.app.core.designsystem.EmptyState
import com.dualphone.app.core.designsystem.SectionLabel
import com.dualphone.app.core.permissions.AppPermissions
import com.dualphone.app.feature.phone.ContactDetailViewModel
import com.dualphone.app.feature.phone.ContactEditViewModel
import com.dualphone.app.feature.phone.GroupsViewModel
import com.dualphone.app.feature.phone.ContactListViewModel
import com.dualphone.app.feature.phone.ImportViewModel
import com.dualphone.app.feature.phone.SimPickerHost
import com.dualphone.app.feature.phone.CallKindIcon
import com.dualphone.app.feature.phone.CallNoteDialog
import com.dualphone.app.core.database.CallNoteEntity
import com.dualphone.app.feature.phone.CopyrightFooter
import com.dualphone.app.feature.phone.callKindColor
import com.dualphone.app.feature.phone.copyPlain
import com.dualphone.app.feature.phone.displayNumber
import com.dualphone.app.feature.phone.durationLabel
import com.dualphone.app.feature.phone.handoffCall
import com.dualphone.app.feature.phone.sendSmsTo
import com.dualphone.app.feature.phone.kindLabel
import com.dualphone.app.feature.phone.messageTextStatic
import com.dualphone.app.feature.phone.relativeLabel
import com.dualphone.app.feature.phone.toast
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ContactListBody(
    onOpen: (Long) -> Unit,
    onCreate: () -> Unit,
    onPickContact: ((Long) -> Unit)? = null,
    vm: ContactListViewModel = hiltViewModel(),
) {
    val raw by vm.raw.collectAsStateWithLifecycle()
    val filter by vm.filterState.collectAsStateWithLifecycle()
    val accountFilter by vm.accountFilterState.collectAsStateWithLifecycle()
    val query by vm.queryState.collectAsStateWithLifecycle()
    val selection by vm.selectionState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { !it }) context.toast(context.getString(R.string.msg_import_permission))
    }
    val importer: ImportViewModel = hiltViewModel()
    val openVcf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (text == null) importer.reportReadFailure(false) else importer.import(text, null)
        } catch (error: SecurityException) {
            importer.reportReadFailure(true)
        } catch (error: IOException) {
            importer.reportReadFailure(false)
        }
    }
    BackHandler(enabled = onPickContact == null && selection.isNotEmpty()) {
        vm.clearSelection()
    }
    LaunchedEffect(vm) { vm.messages.collect { context.toast(messageTextStatic(context, it)) } }
    LaunchedEffect(importer) {
        importer.messages.collect { message ->
            if (message == com.dualphone.app.feature.phone.UserMessage.IMPORT_PERMISSION) {
                permission.launch(arrayOf(AppPermissions.READ_CONTACTS, AppPermissions.WRITE_CONTACTS))
            } else {
                context.toast(messageTextStatic(context, message))
            }
        }
    }
    LaunchedEffect(importer) {
        importer.importCounts.collect { count ->
            context.toast(context.getString(R.string.msg_import_ok_count, count))
        }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        ContactSearchBar(query, vm::setQuery)
        Spacer(Modifier.height(6.dp))
        ChipRow(
            listOf(
                stringResource(R.string.filter_all) to (filter == ContactFilter.ALL),
                stringResource(R.string.filter_favorites) to (filter == ContactFilter.FAVORITES),
                stringResource(R.string.filter_no_phone) to (filter == ContactFilter.NO_PHONE),
                stringResource(R.string.filter_no_name) to (filter == ContactFilter.NO_NAME),
                stringResource(R.string.filter_recent) to (filter == ContactFilter.RECENT),
            ),
        ) { vm.setFilter(ContactFilter.entries[it]) }
        Spacer(Modifier.height(6.dp))
        ChipRow(
            listOf(
                stringResource(R.string.filter_account_all) to (accountFilter == null),
                stringResource(R.string.account_google) to (accountFilter == AccountKind.GOOGLE),
                stringResource(R.string.account_sim) to (accountFilter == AccountKind.SIM),
                stringResource(R.string.account_phone) to (accountFilter == AccountKind.PHONE),
            ),
        ) { index ->
            val selected = when (index) {
                1 -> AccountKind.GOOGLE
                2 -> AccountKind.SIM
                3 -> AccountKind.PHONE
                else -> null
            }
            vm.setAccountFilter(selected)
        }
        if (onPickContact == null) {
            if (selection.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { vm.clearSelection() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Close, stringResource(R.string.action_cancel), modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(R.string.selected_count, selection.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { vm.deleteSelected() }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Filled.Delete,
                                stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            Modifier
                                .clickable { openVcf.launch(arrayOf("text/x-vcard", "text/vcard", "text/plain")) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text(stringResource(R.string.action_import), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
        when (raw) {
            Resource.PermissionRequired -> {
                EmptyState(stringResource(R.string.contacts_empty), stringResource(R.string.contacts_permission))
                DualButton(stringResource(R.string.action_grant)) {
                    permission.launch(arrayOf(AppPermissions.READ_CONTACTS, AppPermissions.WRITE_CONTACTS))
                }
            }
            is Resource.Error -> EmptyState(stringResource(R.string.msg_save_failed), (raw as Resource.Error).code)
            Resource.Loading -> Text(stringResource(R.string.call_connecting), modifier = Modifier.padding(20.dp))
            is Resource.Ready -> {
                val visible = vm.visible(System.currentTimeMillis())
                if (visible.isEmpty()) {
                    EmptyState(
                        stringResource(if (query.isBlank()) R.string.contacts_empty else R.string.search_empty),
                        stringResource(R.string.contacts_search),
                    )
                    if (query.isBlank() && onPickContact == null) {
                        DualButton(stringResource(R.string.contact_new), onClick = onCreate)
                    }
                } else {
                    val prefs = vm.preferences.collectAsStateWithLifecycle().value
                    val contactPhones by vm.phones.collectAsStateWithLifecycle()
                    val callLogState by vm.calls.collectAsStateWithLifecycle()
                    val latestCallByKey = remember(callLogState) {
                        val entries = (callLogState as? Resource.Ready)?.data.orEmpty()
                        buildMap<String, Long> {
                            for (entry in entries) {
                                val key = PhoneNumbers.comparisonKey(entry.number)
                                if (key.isNotEmpty()) {
                                    val prev = this[key]
                                    if (prev == null || entry.dateMillis > prev) put(key, entry.dateMillis)
                                }
                            }
                        }
                    }
                    val numbersByContactId = remember(contactPhones) {
                        contactPhones.groupBy({ it.contactId }, { it.number })
                    }
                    val letters = indexLetters(visible, prefs.sortByFamily, prefs.nameOrder)
                    Box(Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().padding(end = 28.dp),
                            contentPadding = PaddingValues(bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(visible, key = { it.id }) { contact ->
                                val selected = contact.id in selection
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    when {
                                                        onPickContact != null -> onPickContact(contact.id)
                                                        selection.isEmpty() -> onOpen(contact.id)
                                                        else -> vm.toggle(contact.id)
                                                    }
                                                },
                                                onLongClick = {
                                                    if (onPickContact == null) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        vm.toggle(contact.id)
                                                    }
                                                },
                                            )
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Avatar(contact.displayName, contact.photoUri, size = 42.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(contact.displayName.ifBlank { stringResource(R.string.contacts_no_name) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val displayedPhone = selectLastUsedContactNumber(
                                                numbersByContactId[contact.id].orEmpty(),
                                                latestCallByKey,
                                                contact.primaryPhone,
                                            )
                                            val line = listOfNotNull(displayedPhone?.let { ltrSafe(it) }, contact.organization.takeIf { it.isNotBlank() }).joinToString(" · ")
                                            if (line.isNotBlank()) Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, style = MaterialTheme.typography.bodySmall, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (selection.isNotEmpty()) {
                                            Checkbox(checked = selected, onCheckedChange = { vm.toggle(contact.id) })
                                        } else {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (!displayedPhone.isNullOrBlank() && onPickContact == null) {
                                                    IconButton(
                                                        onClick = { context.copyPlain(displayedPhone) },
                                                        modifier = Modifier.size(32.dp),
                                                    ) {
                                                        Icon(
                                                            Icons.Filled.ContentCopy,
                                                            contentDescription = stringResource(R.string.action_copy),
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                    }
                                                }
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        accountKindLabel(contact.accountKind),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                                    )
                                                    if (contact.starred) {
                                                        Icon(
                                                            Icons.Filled.Star,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(top = 2.dp).size(16.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                            letters.forEach { (letter, index) ->
                                Text(
                                    letter,
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(28.dp).heightIn(min = 24.dp)
                                        .clickable { scope.launch { listState.scrollToItem(index) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(
    onBack: () -> Unit,
    onOpen: (List<Long>) -> Unit,
    vm: GroupsViewModel = hiltViewModel(),
) {
    val groups by vm.groups.collectAsStateWithLifecycle()
    val counts by vm.counts.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val groupPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refresh()
    }
    var createDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<ContactGroup?>(null) }
    var deletingGroup by remember { mutableStateOf<ContactGroup?>(null) }
    var menuGroupId by remember { mutableStateOf<Long?>(null) }
    var groupName by remember { mutableStateOf("") }
    var selectedAccount by remember { mutableStateOf<AccountRef?>(null) }
    var accountMenu by remember { mutableStateOf(false) }

    fun resultText(result: GroupMutationResult): Int = when (result) {
        GroupMutationResult.SUCCESS -> R.string.groups_saved
        GroupMutationResult.PERMISSION_REQUIRED -> R.string.contacts_permission
        GroupMutationResult.INVALID -> R.string.groups_name_required
        GroupMutationResult.DUPLICATE -> R.string.groups_duplicate
        GroupMutationResult.FAILED -> R.string.groups_failed
    }

    fun sourceLabel(name: String?, type: String?, accountCount: Int = 1): String =
        if (accountCount > 1) {
            context.getString(R.string.groups_accounts_count, accountCount)
        } else {
            name?.takeIf(String::isNotBlank) ?: type?.takeIf(String::isNotBlank) ?: context.getString(R.string.groups_device)
        }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.groups_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = {
                    IconButton(onClick = {
                        if (!vm.canWrite()) {
                            groupPermission.launch(AppPermissions.contacts)
                        } else {
                            groupName = ""
                            selectedAccount = accounts.firstOrNull()
                            createDialog = true
                        }
                    }) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.groups_add))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            when {
                contacts == Resource.PermissionRequired ->
                    EmptyState(stringResource(R.string.groups_title), stringResource(R.string.contacts_permission))
                groups.isEmpty() ->
                    EmptyState(stringResource(R.string.groups_title), stringResource(R.string.groups_empty))
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(groups, key = { it.id }) { group ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .clickable { onOpen(group.ids) }
                                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Groups, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(group.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    sourceLabel(group.accountName, group.accountType, group.accountCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                counts[group.id]?.toString().orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                            Box {
                                IconButton(onClick = { menuGroupId = group.id }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.groups_actions))
                                }
                                DropdownMenu(
                                    expanded = menuGroupId == group.id,
                                    onDismissRequest = { menuGroupId = null },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.groups_rename)) },
                                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                        onClick = {
                                            menuGroupId = null
                                            groupName = group.title
                                            editingGroup = group
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.groups_delete)) },
                                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                        onClick = {
                                            menuGroupId = null
                                            deletingGroup = group
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (createDialog || editingGroup != null) {
        val editing = editingGroup
        AlertDialog(
            onDismissRequest = {
                createDialog = false
                editingGroup = null
                accountMenu = false
            },
            title = {
                Text(stringResource(if (editing == null) R.string.groups_add else R.string.groups_rename))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text(stringResource(R.string.groups_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (editing == null) {
                        Text(stringResource(R.string.groups_account), style = MaterialTheme.typography.labelMedium)
                        Box {
                            TextButton(onClick = { accountMenu = true }) {
                                Text(sourceLabel(selectedAccount?.name, selectedAccount?.type))
                            }
                            DropdownMenu(
                                expanded = accountMenu,
                                onDismissRequest = { accountMenu = false },
                            ) {
                                if (accounts.isEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.groups_device)) },
                                        onClick = {
                                            selectedAccount = null
                                            accountMenu = false
                                        },
                                    )
                                } else {
                                    accounts.forEach { account ->
                                        DropdownMenuItem(
                                            text = { Text(sourceLabel(account.name, account.type)) },
                                            onClick = {
                                                selectedAccount = account
                                                accountMenu = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            sourceLabel(editing.accountName, editing.accountType, editing.accountCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val result = if (editing == null) {
                            vm.createGroup(groupName, selectedAccount)
                        } else {
                            vm.renameGroup(editing, groupName)
                        }
                        context.toast(context.getString(resultText(result)))
                        if (result == GroupMutationResult.SUCCESS) {
                            createDialog = false
                            editingGroup = null
                        }
                    }
                }) {
                    Text(stringResource(R.string.groups_save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    createDialog = false
                    editingGroup = null
                    accountMenu = false
                }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    deletingGroup?.let { group ->
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            title = { Text(stringResource(R.string.groups_delete)) },
            text = {
                Text(stringResource(R.string.groups_delete_confirm, group.title, sourceLabel(group.accountName, group.accountType, group.accountCount)))
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val result = vm.deleteGroup(group)
                        context.toast(context.getString(resultText(result)))
                        if (result == GroupMutationResult.SUCCESS) deletingGroup = null
                    }
                }) {
                    Text(stringResource(R.string.groups_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingGroup = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupMembersScreen(
    groupIds: List<Long>,
    onBack: () -> Unit,
    onContact: (Long) -> Unit,
    vm: GroupsViewModel = hiltViewModel(),
) {
    val members by vm.members.collectAsStateWithLifecycle()
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val groupTitle = groups.firstOrNull { group -> group.ids.any { it in groupIds } }?.title
        ?: stringResource(R.string.groups_title)
    LaunchedEffect(groupIds) { vm.loadMembers(groupIds) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(groupTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            when (val state = contacts) {
                Resource.PermissionRequired ->
                    EmptyState(stringResource(R.string.groups_title), stringResource(R.string.contacts_permission))
                is Resource.Ready -> {
                    val visible = state.data.filter { it.id in members }
                    if (visible.isEmpty()) {
                        EmptyState(stringResource(R.string.groups_title), stringResource(R.string.groups_empty))
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(visible, key = { it.id }) { contact ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .clickable { onContact(contact.id) }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Avatar(contact.displayName, contact.photoUri)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            contact.displayName.ifBlank { stringResource(R.string.contacts_no_name) },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        contact.primaryPhone?.let {
                                            Text(ltrSafe(it), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> Text(stringResource(R.string.call_connecting), modifier = Modifier.padding(20.dp))
            }
        }
    }
}

@Composable
private fun ContactSearchBar(query: String, onQueryChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, stringResource(R.string.action_search), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            singleLine = true,
            textStyle = TextStyle(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
            ),
            decorationBox = { innerTextField ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.contacts_search),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Filled.Close, stringResource(R.string.action_cancel))
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

@Composable
fun accountKindLabel(kind: AccountKind): String = when (kind) {
    AccountKind.GOOGLE -> stringResource(R.string.account_google)
    AccountKind.PHONE -> stringResource(R.string.account_phone)
    AccountKind.SIM -> stringResource(R.string.account_sim)
    AccountKind.OTHER -> stringResource(R.string.account_other)
}

@Composable
private fun ContactQuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.widthIn(min = 76.dp).clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Chantier T7 : notes post-appel rattachées au contact, avec ajout (texte ou dictée) et rappel. */
@Composable
private fun ContactCallNotesCard(
    number: String,
    name: String,
    notes: List<CallNoteEntity>,
    onAdd: (String, String, Long?) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    if (number.isBlank() && notes.isEmpty()) return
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
                if (number.isNotBlank()) {
                    TextButton(onClick = { showDialog = true }) {
                        Text(stringResource(R.string.call_note_add))
                    }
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
                        HorizontalDivider(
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
    if (showDialog) {
        CallNoteDialog(
            number = number,
            name = name,
            onDismiss = { showDialog = false },
            onSave = { note, reminderDelay ->
                showDialog = false
                onAdd(number, note, reminderDelay)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ContactDetailScreen(onBack: () -> Unit, onEdit: (Long) -> Unit, vm: ContactDetailViewModel = hiltViewModel()) {
    val details by vm.details.collectAsStateWithLifecycle()
    val calls by vm.calls.collectAsStateWithLifecycle()
    val preferred by vm.preferredSim.collectAsStateWithLifecycle()
    val sims by vm.simLines.collectAsStateWithLifecycle()
    val callNotes by vm.notes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(vm) { vm.messages.collect { context.toast(messageTextStatic(context, it)) } }
    LaunchedEffect(vm) { vm.handoff.collect { context.handoffCall(it) } }
    SimPickerHost(askSim = vm.askSim, onPick = vm::placeWithSim)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(details?.summary?.displayName ?: stringResource(R.string.launcher_contacts), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(onClick = { details?.summary?.let { vm.star(!it.starred) } }) {
                        Icon(
                            Icons.Filled.Star,
                            stringResource(R.string.nav_favorites),
                            tint = if (details?.summary?.starred == true) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    details?.summary?.id?.let { id ->
                        IconButton(onClick = { onEdit(id) }) { Icon(Icons.Filled.Edit, stringResource(R.string.action_edit)) }
                    }
                },
            )
        },
    ) { padding ->
        val contact = details
        if (contact == null) {
            EmptyState(stringResource(R.string.contacts_empty), stringResource(R.string.contacts_permission), Modifier.padding(padding))
            return@Scaffold
        }
        val callEntries = (calls as? Resource.Ready)?.data.orEmpty()
        val lastUsedKey = remember(contact.phones, callEntries) {
            findLastUsedPhoneKey(contact.phones, callEntries)
        }
        val orderedPhones = remember(contact.phones, lastUsedKey) {
            orderPhonesWithLastUsed(contact.phones, lastUsedKey)
        }
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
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
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Avatar(contact.summary.displayName, contact.summary.photoUri, 92.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            contact.summary.displayName.ifBlank { stringResource(R.string.contacts_no_name) },
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        if (contact.summary.organization.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                contact.summary.organization,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                listOf(accountKindLabel(contact.summary.accountKind), contact.account?.name.orEmpty())
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (contact.summary.linked) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.linked_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            orderedPhones.firstOrNull()?.let { phone ->
                                ContactQuickAction(Icons.Filled.Call, stringResource(R.string.action_call)) {
                                    vm.call(phone.value)
                                }
                                ContactQuickAction(Icons.AutoMirrored.Filled.Message, stringResource(R.string.action_message)) {
                                    context.sendSmsTo(phone.value)
                                }
                            }
                            contact.emails.firstOrNull()?.let { email ->
                                ContactQuickAction(Icons.Filled.MailOutline, stringResource(R.string.action_email)) {
                                    context.startActivity(
                                        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${email.value}"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            }
                            ContactQuickAction(Icons.Filled.QrCode2, stringResource(R.string.qr_title)) {
                                qr = true
                            }
                            ContactQuickAction(Icons.Filled.Share, stringResource(R.string.action_share)) {
                                scope.launch {
                                    try {
                                        val vcf = vm.vcard().ifBlank { VCard.write(contact) }
                                        if (vcf.isBlank()) {
                                            context.toast(context.getString(R.string.msg_export_empty))
                                        } else {
                                            shareVcf(context, vcf)
                                            context.toast(context.getString(R.string.msg_export_ok_count, 1))
                                        }
                                    } catch (error: SecurityException) {
                                        context.toast(context.getString(R.string.msg_export_permission))
                                    } catch (error: IOException) {
                                        context.toast(context.getString(R.string.msg_export_failed))
                                    } catch (error: ActivityNotFoundException) {
                                        context.toast(context.getString(R.string.msg_export_failed))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item(key = "contact_call_notes") {
                ContactCallNotesCard(
                    number = orderedPhones.firstOrNull()?.value.orEmpty(),
                    name = contact.summary.displayName,
                    notes = callNotes,
                    onAdd = { number, note, reminderDelay -> vm.saveNote(number, note, reminderDelay) },
                    onDelete = vm::deleteNote,
                )
            }
            itemsIndexed(orderedPhones, key = { index, phone -> "phone:$index:${phone.value}:${phone.type}" }) { _, phone ->
                val isLastUsed = lastUsedKey != null && PhoneNumbers.comparisonKey(phone.value) == lastUsedKey
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                phoneTypeLabel(phone.type),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (isLastUsed) {
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                ) {
                                    Text(
                                        stringResource(R.string.contact_last_used),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (phone.primary) {
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        stringResource(R.string.primary),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ltrSafe(phone.value),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { vm.call(phone.value) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Filled.Call, stringResource(R.string.action_call), modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { context.sendSmsTo(phone.value) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.AutoMirrored.Filled.Message, stringResource(R.string.action_message), modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { context.copyPlain(phone.value); context.toast(context.getString(R.string.msg_copied)) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(Icons.Filled.ContentCopy, stringResource(R.string.action_copy), modifier = Modifier.size(18.dp))
                            }
                            if (!phone.primary) {
                                IconButton(onClick = { vm.setPrimary(phone.value) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Filled.Star, stringResource(R.string.make_primary), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        val hasSyncedWhatsApp = contact.linkedApps.any {
                            it.app == LinkedAppKind.WHATSAPP || it.app == LinkedAppKind.WHATSAPP_BUSINESS
                        }
                        val whatsAppInstalled = remember(context) { isAnyPackageInstalled(context, LinkedAppKind.WHATSAPP.packageNames) }
                        if (!hasSyncedWhatsApp && whatsAppInstalled) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    "WhatsApp",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .clickable {
                                            val digits = whatsappDigitsForFallback(phone.value, Locale.getDefault().country)
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits"))
                                                .setPackage("com.whatsapp")
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            runCatching { context.startActivity(intent) }.onFailure { context.toast(context.getString(R.string.whatsapp_missing)) }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (contact.linkedApps.isNotEmpty()) {
                item {
                    LinkedAppsCard(
                        actions = contact.linkedApps,
                        onLaunch = { action -> launchLinkedAppAction(context, action) },
                    )
                }
            }
            val hasExtra = contact.emails.isNotEmpty() || contact.notes.isNotBlank() || contact.birthday.isNotBlank() ||
                !contact.customRingtone.isNullOrBlank() || contact.relations.isNotEmpty() || contact.websites.isNotEmpty()
            if (hasExtra) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            contact.emails.forEach { email ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            context.startActivity(
                                                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${email.value}"))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Filled.MailOutline, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(10.dp))
                                    Text(email.value, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            if (contact.notes.isNotBlank()) {
                                Column {
                                    Text(stringResource(R.string.notes_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(contact.notes, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            if (contact.birthday.isNotBlank()) {
                                Text("${stringResource(R.string.field_birthday)} · ${ltrSafe(contact.birthday)}", style = MaterialTheme.typography.bodyMedium)
                            }
                            if (!contact.customRingtone.isNullOrBlank()) {
                                val ringtoneName = remember(contact.customRingtone) {
                                    try {
                                        android.media.RingtoneManager.getRingtone(context, Uri.parse(contact.customRingtone))?.getTitle(context)
                                    } catch (_: Exception) { null }
                                }
                                Text("${stringResource(R.string.custom_ringtone)} · ${ringtoneName ?: stringResource(R.string.custom_ringtone)}", style = MaterialTheme.typography.bodyMedium)
                            }
                            contact.relations.forEach {
                                Text("${stringResource(R.string.relation_label)} · ${it.value}", style = MaterialTheme.typography.bodyMedium)
                            }
                            contact.websites.forEach { site ->
                                Text(
                                    site,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(if (site.startsWith("http")) site else "https://$site"))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.SimCard, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(R.string.sim_pref), style = MaterialTheme.typography.titleMedium)
                        }
                        if (sims.count { it.active } < 2) {
                            Text(stringResource(R.string.mono_hidden), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val clearSelected = preferred == null
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (clearSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.clickable { vm.setSim(null) },
                                ) {
                                    Text(
                                        stringResource(R.string.sim_pref_clear),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (clearSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    )
                                }
                                sims.filter { it.active }.forEach { line ->
                                    val selected = preferred == line.subscriptionId
                                    val label = "SIM ${line.slotIndex + 1} · ${line.carrier.ifBlank { line.displayName }}"
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier.clickable { vm.setSim(line.subscriptionId) },
                                    ) {
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { SectionLabel(stringResource(R.string.history_title)) }
            val ready = calls as? Resource.Ready
            val related = ready?.data.orEmpty().filter { entry ->
                contact.phones.any { PhoneNumbers.equivalent(it.value, entry.number) }
            }
            if (related.isEmpty()) item { Text(stringResource(R.string.history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(related.take(20), key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CallKindIcon(entry.kind, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${kindLabel(entry.kind)} · ${displayNumber(entry.number, entry.presentationRestricted, "—", "—")}",
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall,
                                color = callKindColor(entry.kind),
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${relativeLabel(System.currentTimeMillis(), entry.dateMillis)} · ${durationLabel(entry.durationSec)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        entry.simLabel?.let {
                            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        if (contact.phones.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { contact.phones.firstOrNull()?.let { vm.block(it.value) } }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(stringResource(R.string.action_block), style = MaterialTheme.typography.titleMedium)
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { confirm = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(R.string.action_delete), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
    if (confirm) {
        ConfirmDialog(
            stringResource(R.string.action_delete),
            stringResource(R.string.contact_delete_body),
            stringResource(R.string.confirm_yes),
            stringResource(R.string.action_cancel),
            onConfirm = { confirm = false; vm.remove(); onBack() },
            onDismiss = { confirm = false },
        )
    }
    if (qr && details != null) {
        val text = VCard.write(details!!)
        val image = remember(text) { qrImage(text) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { qr = false },
            title = { Text(stringResource(R.string.qr_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.qr_hint))
                    image?.let { Image(it, null, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().height(220.dp)) }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { qr = false }) { Text(stringResource(R.string.action_close)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactEditScreen(
    onBack: () -> Unit,
    initialDraft: ContactDraft? = null,
    initialDraftRequestId: Int = 0,
    onSaved: (Long?) -> Unit = { onBack() },
    vm: ContactEditViewModel = hiltViewModel(),
) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var photoPreview by remember(draft.photoBytes) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(initialDraft, initialDraftRequestId) {
        initialDraft?.let(vm::useInitialDraft)
    }
    LaunchedEffect(draft.photoBytes) {
        photoPreview = draft.photoBytes?.let { bytes ->
            withContext(Dispatchers.IO) {
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@rememberLauncherForActivityResult
        vm.update { it.copy(photoBytes = compress(bytes), photoChanged = true) }
    }
    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            val uri: Uri? = res.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            vm.update { it.copy(customRingtone = uri?.toString()) }
        }
    }
    LaunchedEffect(vm) {
        vm.messages.collect { context.toast(messageTextStatic(context, it)) }
    }
    LaunchedEffect(vm) { vm.savedEvents.collect(onSaved) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (draft.contactId == null) stringResource(R.string.contact_new) else stringResource(R.string.contact_edit)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = { IconButton(onClick = { vm.save() }) { Icon(Icons.Filled.Check, stringResource(R.string.action_save)) } },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 2.dp) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                    DualButton(stringResource(R.string.action_save)) { vm.save() }
                }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val displayName = listOf(draft.givenName, draft.familyName)
                            .filter(String::isNotBlank).joinToString(" ")
                            .ifBlank { draft.phones.firstOrNull()?.number.orEmpty() }
                        if (photoPreview != null) {
                            Image(
                                bitmap = photoPreview!!,
                                contentDescription = stringResource(R.string.cd_avatar),
                                modifier = Modifier.size(64.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Avatar(displayName, draft.photoUri, 64.dp)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.photo_change), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.photo_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Filled.PhotoCamera, null, modifier = Modifier.size(24.dp))
                    }
                    if (draft.photoUri != null || draft.photoBytes != null) {
                        TextButton(
                            onClick = { vm.update { it.copy(photoUri = null, photoBytes = null, photoChanged = true) } },
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Icon(Icons.Filled.Close, null)
                            Text(stringResource(R.string.photo_remove))
                        }
                    }
                }
            }
            item { DualField(draft.givenName, { v -> vm.update { it.copy(givenName = v) } }, stringResource(R.string.field_given)) }
            item { DualField(draft.middleName, { v -> vm.update { it.copy(middleName = v) } }, stringResource(R.string.field_middle)) }
            item { DualField(draft.familyName, { v -> vm.update { it.copy(familyName = v) } }, stringResource(R.string.field_family)) }
            item { DualField(draft.nickname, { v -> vm.update { it.copy(nickname = v) } }, stringResource(R.string.field_nickname)) }
            item { DualField(draft.company, { v -> vm.update { it.copy(company = v) } }, stringResource(R.string.field_company)) }
            item { DualField(draft.jobTitle, { v -> vm.update { it.copy(jobTitle = v) } }, stringResource(R.string.field_job)) }
            item { SectionLabel(stringResource(R.string.field_phone)) }
            items(draft.phones.size) { index ->
                val phone = draft.phones[index]
                DualField(phone.number, { v -> vm.update { d -> d.copy(phones = d.phones.mapIndexed { i, p -> if (i == index) p.copy(number = v) else p }) } }, phoneTypeLabel(phone.type))
                val phoneTypes = listOf(2 to R.string.phone_mobile, 1 to R.string.phone_home, 3 to R.string.phone_work, 12 to R.string.phone_main, 7 to R.string.phone_other)
                ChipRow(phoneTypes.map { (type, label) -> stringResource(label) to (phone.type == type) }) { selectedIndex ->
                    val type = phoneTypes[selectedIndex].first
                    vm.update { d -> d.copy(phones = d.phones.mapIndexed { i, p -> if (i == index) p.copy(type = type) else p }) }
                }
                Text(stringResource(R.string.make_primary), modifier = Modifier.clickable {
                    vm.update { d -> d.copy(phones = d.phones.mapIndexed { i, p -> p.copy(primary = i == index) }) }
                })
            }
            item {
                TextButton(onClick = {
                    vm.update { it.copy(phones = it.phones + PhoneField()) }
                }) {
                    Icon(Icons.Filled.Add, null)
                    Text(stringResource(R.string.add_phone))
                }
            }
            item { SectionLabel(stringResource(R.string.field_email)) }
            items(draft.emails.size) { index ->
                val email = draft.emails[index]
                DualField(email.value, { v -> vm.update { d -> d.copy(emails = d.emails.mapIndexed { i, e -> if (i == index) e.copy(value = v) else e }) } }, stringResource(R.string.field_email))
            }
            item {
                TextButton(onClick = { vm.update { it.copy(emails = it.emails + EmailField()) } }) {
                    Icon(Icons.Filled.Add, null)
                    Text(stringResource(R.string.add_email))
                }
            }
            item { DualField(draft.notes, { v -> vm.update { it.copy(notes = v) } }, stringResource(R.string.field_notes)) }
            item { DualField(draft.birthday, { v -> vm.update { it.copy(birthday = v) } }, stringResource(R.string.field_birthday)) }
            item {
                DualField(
                    draft.websites.firstOrNull().orEmpty(),
                    { value ->
                        vm.update { current ->
                            current.copy(websites = current.websites.updatedFirst(value))
                        }
                    },
                    stringResource(R.string.field_website),
                )
            }
            val address = draft.addresses.firstOrNull() ?: PostalValue("")
            item {
                DualField(address.street, { value ->
                    vm.update { current ->
                        val updated = address.copy(street = value).withFormattedAddress()
                        current.copy(addresses = current.addresses.updatedFirst(updated))
                    }
                }, stringResource(R.string.field_street))
            }
            item {
                DualField(address.city, { value ->
                    vm.update { current ->
                        val updated = address.copy(city = value).withFormattedAddress()
                        current.copy(addresses = current.addresses.updatedFirst(updated))
                    }
                }, stringResource(R.string.field_city))
            }
            item {
                val relation = draft.relations.firstOrNull()?.value.orEmpty()
                DualField(relation, { value ->
                    vm.update { current ->
                        val previous = current.relations.firstOrNull()
                        val updated = previous?.copy(value = value)
                            ?: com.dualphone.app.core.common.LabeledValue(value, 1)
                        current.copy(relations = current.relations.updatedFirst(updated))
                    }
                }, stringResource(R.string.field_relation))
            }
            item {
                SectionLabel(stringResource(R.string.custom_ringtone))
                val ringtoneTitle = remember(draft.customRingtone) {
                    val uriStr = draft.customRingtone
                    if (uriStr.isNullOrBlank()) {
                        null
                    } else {
                        try {
                            val r = android.media.RingtoneManager.getRingtone(context, Uri.parse(uriStr))
                            r?.getTitle(context)
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable {
                            val intent = Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_RINGTONE)
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                val currentUri = draft.customRingtone?.let { Uri.parse(it) }
                                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
                            }
                            ringtonePicker.launch(intent)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            ringtoneTitle ?: stringResource(R.string.default_ringtone),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            stringResource(R.string.custom_ringtone),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!draft.customRingtone.isNullOrBlank()) {
                        IconButton(onClick = { vm.update { it.copy(customRingtone = null) } }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.action_clear))
                        }
                    }
                }
            }
            if (draft.rawContactId == null) {
                item { SectionLabel(stringResource(R.string.choose_account)) }
                itemsIndexed(accounts, key = { index, account -> "account:$index:${account.type ?: "local"}:${account.name.orEmpty()}" }) { _, account ->
                    val selected = draft.account == account || (draft.account == null && account.type == null && account.name == null)
                    Text(
                        "${accountKindLabel(account.kind)} ${account.name.orEmpty()}",
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { vm.update { it.copy(account = account) } }
                            .padding(12.dp),
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

private fun <T> List<T>.updatedFirst(value: T): List<T> =
    if (isEmpty()) listOf(value) else toMutableList().also { it[0] = value }

private fun PostalValue.withFormattedAddress() = copy(
    formatted = listOf(street, city, region, postcode, country)
        .filter { it.isNotBlank() }
        .joinToString(", "),
)

@Composable
private fun phoneTypeLabel(type: Int): String = when (type) {
    1 -> stringResource(R.string.phone_home)
    3 -> stringResource(R.string.phone_work)
    12 -> stringResource(R.string.phone_main)
    7 -> stringResource(R.string.phone_other)
    else -> stringResource(R.string.phone_mobile)
}

private fun compress(bytes: ByteArray): ByteArray = runCatching {
    val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
    val max = 512
    val scale = minOf(max / bitmap.width.toFloat(), max / bitmap.height.toFloat(), 1f)
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
    out.toByteArray()
}.getOrDefault(bytes)

private fun qrImage(text: String): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    val matrix = QRCodeWriter().encode(text.take(1500), BarcodeFormat.QR_CODE, 512, 512)
    val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    for (x in 0 until 512) for (y in 0 until 512) bmp.setPixel(x, y, if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE)
    bmp.asImageBitmap()
}.getOrNull()

private fun shareVcf(context: android.content.Context, vcf: String) {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "contact.vcf")
    file.writeText(vcf)
    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/x-vcard"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkedAppsCard(
    actions: List<LinkedAppAction>,
    onLaunch: (LinkedAppAction) -> Unit,
) {
    val grouped = remember(actions) { actions.groupBy { it.app } }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(R.string.contact_linked_apps),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            grouped.forEach { (app, appActions) ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val phoneNumbers =
                        if (app == LinkedAppKind.WHATSAPP || app == LinkedAppKind.WHATSAPP_BUSINESS) {
                            appActions
                                .mapNotNull { whatsappChatDigits(it.phoneNumber, Locale.getDefault().country) }
                                .distinct()
                        } else {
                            emptyList()
                        }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            app.displayName,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (phoneNumbers.isNotEmpty()) {
                            val numberText = phoneNumbers.joinToString(" · ") { ltrSafe("+$it") }
                            val numberDescription = stringResource(
                                R.string.linked_phone_number,
                                numberText,
                            )
                            Text(
                                numberText,
                                modifier = Modifier.semantics {
                                    contentDescription = numberDescription
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        appActions.forEach { item ->
                            val (icon, label) = when (item.action) {
                                LinkedActionKind.MESSAGE -> Icons.AutoMirrored.Filled.Message to stringResource(R.string.linked_action_message)
                                LinkedActionKind.VOICE_CALL -> Icons.Filled.Call to stringResource(R.string.linked_action_call)
                                LinkedActionKind.VIDEO_CALL -> Icons.Filled.Videocam to stringResource(R.string.linked_action_video)
                            }
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.clickable { onLaunch(item) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun launchLinkedAppAction(context: Context, action: LinkedAppAction) {
    val isWhatsApp = action.app == LinkedAppKind.WHATSAPP || action.app == LinkedAppKind.WHATSAPP_BUSINESS
    if (isWhatsApp && action.action == LinkedActionKind.MESSAGE) {
        val digits = whatsappChatDigits(action.phoneNumber, Locale.getDefault().country)
        if (digits == null) {
            context.toast(context.getString(R.string.linked_app_unavailable))
            return
        }
        val chatIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits"))
            .setPackage(action.targetPackage)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(chatIntent) }
            .onFailure { context.toast(context.getString(R.string.linked_app_unavailable)) }
        return
    }

    val dataUri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, action.dataId)
    val targeted = Intent(Intent.ACTION_VIEW)
        .setDataAndType(dataUri, action.mimeType)
        .setPackage(action.targetPackage)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(targeted) }
        .onFailure {
            if (isWhatsApp) {
                context.toast(context.getString(R.string.linked_app_unavailable))
            } else {
                val generic = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(dataUri, action.mimeType)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(generic) }
                    .onFailure { context.toast(context.getString(R.string.linked_app_unavailable)) }
            }
        }
}

private fun isAnyPackageInstalled(context: Context, packages: List<String>): Boolean =
    packages.any { pkg ->
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }
