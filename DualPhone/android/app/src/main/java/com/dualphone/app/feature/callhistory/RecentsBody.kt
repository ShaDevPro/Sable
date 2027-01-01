package com.dualphone.app.feature.callhistory

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualphone.app.R
import com.dualphone.app.core.callerid.PrefixClassifier
import com.dualphone.app.core.common.CallFilter
import com.dualphone.app.core.common.CallGroup
import com.dualphone.app.core.common.CallerBadge
import com.dualphone.app.core.common.PhoneIndexEntry
import com.dualphone.app.core.common.ltrSafe
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.database.CallerDirectoryStore
import com.dualphone.app.core.database.CallerEntryEntity
import com.dualphone.app.core.designsystem.AttentionRed
import com.dualphone.app.core.designsystem.Avatar
import com.dualphone.app.core.designsystem.ChipRow
import com.dualphone.app.core.designsystem.DualButton
import com.dualphone.app.core.designsystem.EmptyState
import com.dualphone.app.feature.phone.CallKindIcon
import com.dualphone.app.feature.phone.RecentsViewModel
import com.dualphone.app.feature.phone.callKindColor
import com.dualphone.app.feature.phone.callerBadgeText
import com.dualphone.app.feature.phone.copyPlain
import com.dualphone.app.feature.phone.displayNumber
import com.dualphone.app.feature.phone.durationLabel
import com.dualphone.app.feature.phone.handoffCall
import com.dualphone.app.feature.phone.kindLabel
import com.dualphone.app.feature.phone.messageTextStatic
import com.dualphone.app.feature.phone.relativeLabel
import com.dualphone.app.feature.phone.sendSmsTo
import com.dualphone.app.feature.phone.SimPickerHost
import com.dualphone.app.feature.phone.toast
import kotlinx.coroutines.launch
import com.dualphone.app.feature.widget.WidgetPromoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentsBody(
    onDetails: (String) -> Unit,
    onContactDetails: (Long) -> Unit,
    onCreate: (String) -> Unit,
    onUpdateContact: (String) -> Unit = {},
    vm: RecentsViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val callerCache by vm.callerDirectory.collectAsStateWithLifecycle()
    val contactsByNumber by vm.contactByNumber.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    LaunchedEffect(vm) {
        vm.messages.collect { context.toast(messageTextStatic(context, it)) }
    }
    LaunchedEffect(vm) {
        vm.handoff.collect { context.handoffCall(it) }
    }
    SimPickerHost(askSim = vm.askSim, onPick = vm::placeWithSim)
    DisposableEffect(lifecycle, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refresh()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        ChipRow(
            listOf(
                stringResource(R.string.recents_all) to (ui.filter == CallFilter.ALL),
                stringResource(R.string.recents_in) to (ui.filter == CallFilter.INCOMING),
                stringResource(R.string.recents_out) to (ui.filter == CallFilter.OUTGOING),
                stringResource(R.string.recents_missed) to (ui.filter == CallFilter.MISSED),
                stringResource(R.string.recents_rejected) to (ui.filter == CallFilter.REJECTED),
            ),
        ) { index ->
            vm.setFilter(CallFilter.entries[index])
        }
        if (ui.filter == CallFilter.MISSED) {
            Spacer(Modifier.padding(2.dp))
            MissedSummaryCard()
        }
        Spacer(Modifier.padding(4.dp))
        when (val resource = ui.resource) {
            Resource.Loading -> Text(stringResource(R.string.call_connecting), modifier = Modifier.padding(24.dp))
            Resource.PermissionRequired -> Column(Modifier.padding(8.dp)) {
                EmptyState(stringResource(R.string.recents_empty), stringResource(R.string.recents_permission))
                DualButton(stringResource(R.string.action_grant), onClick = {
                    permission.launch(arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG))
                })
            }
            is Resource.Error -> EmptyState(stringResource(R.string.msg_call_failed), resource.code)
            is Resource.Ready -> {
                val groups = vm.groups()
                val listState = rememberLazyListState()
                val topSignature = groups.firstOrNull()?.let { "${it.key}:${it.latest.id}" }
                var previousTopSignature by rememberSaveable { mutableStateOf<String?>(null) }
                LaunchedEffect(topSignature) {
                    if (topSignature != null && topSignature != previousTopSignature) {
                        previousTopSignature = topSignature
                        if (!listState.isScrollInProgress) {
                            listState.scrollToItem(0)
                        }
                    }
                }
                LaunchedEffect(ui.filter, ui.query) {
                    if (!listState.isScrollInProgress) {
                        listState.scrollToItem(0)
                    }
                }
                if (groups.isEmpty()) {
                    EmptyState(stringResource(R.string.recents_empty), stringResource(R.string.history_empty))
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 84.dp),
                    ) {
                        // Invitation widget (une seule fois, jamais si deja pose).
                        item { WidgetPromoCard() }
                        items(groups, key = { it.key }) { group ->
                            val canContact = !group.restricted && group.displayNumber.isNotBlank()
                            val swipeState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    when (value) {
                                        SwipeToDismissBoxValue.StartToEnd -> if (canContact) vm.call(group.displayNumber)
                                        SwipeToDismissBoxValue.EndToStart -> if (canContact) {
                                            context.sendSmsTo(group.displayNumber)
                                        }
                                        SwipeToDismissBoxValue.Settled -> Unit
                                    }
                                    false
                                },
                                positionalThreshold = { totalDistance -> totalDistance * 0.35f },
                            )
                            SwipeToDismissBox(
                                state = swipeState,
                                enableDismissFromStartToEnd = canContact,
                                enableDismissFromEndToStart = canContact,
                                gesturesEnabled = !ui.selecting,
                                backgroundContent = {
                                    val direction = swipeState.dismissDirection
                                    val isCall = direction == SwipeToDismissBoxValue.StartToEnd
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                        contentAlignment = if (isCall) Alignment.CenterStart else Alignment.CenterEnd,
                                    ) {
                                        if (direction != SwipeToDismissBoxValue.Settled) {
                                            Row(
                                                Modifier.padding(horizontal = 24.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    if (isCall) Icons.Filled.Call else Icons.AutoMirrored.Filled.Message,
                                                    contentDescription = null,
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(stringResource(if (isCall) R.string.action_call else R.string.action_message))
                                            }
                                        }
                                    }
                                },
                            ) {
                                val numberKey = if (!group.restricted) CallerDirectoryStore.keyFor(group.displayNumber) else ""
                                val contactMatch = numberKey.takeIf { it.isNotEmpty() }?.let { contactsByNumber[it] }
                                GroupRow(
                                    group = group,
                                    contactMatch = contactMatch,
                                    callerEntry = if (contactMatch == null && group.name == null && !group.restricted) {
                                        callerCache[numberKey]
                                    } else null,
                                    selection = ui.selection,
                                    selecting = ui.selecting,
                                    onOpen = { onDetails(group.key) },
                                    onContact = {
                                        if (!canContact) {
                                            onDetails(group.key)
                                        } else {
                                            scope.launch {
                                                val contactId = vm.findContactId(group.displayNumber)
                                                if (contactId == null) onDetails(group.key) else onContactDetails(contactId)
                                            }
                                        }
                                    },
                                    onCall = {
                                        vm.markNewMissedRead(group)
                                        vm.call(group.displayNumber)
                                    },
                                    onToggle = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        vm.toggle(group)
                                    },
                                    onCreate = { onCreate(group.displayNumber) },
                                    onUpdateContact = { onUpdateContact(group.displayNumber) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupRow(
    group: CallGroup,
    contactMatch: PhoneIndexEntry?,
    callerEntry: CallerEntryEntity?,
    selection: Set<Long>,
    selecting: Boolean,
    onOpen: () -> Unit,
    onContact: () -> Unit,
    onCall: () -> Unit,
    onToggle: () -> Unit,
    onCreate: () -> Unit,
    onUpdateContact: () -> Unit,
) {
    val context = LocalContext.current
    val privateLabel = stringResource(R.string.call_private)
    val selected = group.entries.all { it.id in selection }
    val isSavedContact = contactMatch != null || group.name != null
    val resolvedName = contactMatch?.name?.takeIf { it.isNotBlank() }
        ?: group.name
        ?: callerEntry?.name?.takeIf { it.isNotBlank() }
    val resolvedPhotoUri = contactMatch?.photoUri?.takeIf { it.isNotBlank() } ?: group.photoUri
    val prefixTag = remember(group.displayNumber, isSavedContact, group.restricted) {
        if (!isSavedContact && !group.restricted) PrefixClassifier.classify(group.displayNumber) else null
    }
    val clueBadge = when {
        callerEntry?.isSpam == true -> CallerBadge(com.dualphone.app.core.common.CallerBadgeKind.SPAM)
        callerEntry?.source in setOf("OSM", "WIKIDATA") && !resolvedName.isNullOrBlank() ->
            CallerBadge(com.dualphone.app.core.common.CallerBadgeKind.BUSINESS, callerEntry?.badge)
        callerEntry?.source == "USER" && !resolvedName.isNullOrBlank() ->
            CallerBadge(com.dualphone.app.core.common.CallerBadgeKind.LABEL)
        prefixTag != null -> CallerBadge(prefixTag.kind, prefixTag.tag)
        else -> null
    }
    val clueText = clueBadge?.let { " · ${callerBadgeText(it)}" }.orEmpty()
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { if (!selecting) onOpen() else onToggle() },
                    onLongClick = onToggle,
                )
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(
                resolvedName ?: group.displayNumber,
                resolvedPhotoUri,
                size = 44.dp,
                modifier = Modifier.clickable(enabled = !selecting, onClick = onContact),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        resolvedName ?: displayNumber(group.displayNumber, group.restricted, privateLabel, privateLabel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (group.newMissedCount > 0) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    group.latest.simLabel?.takeIf { it.isNotBlank() }?.let { sim ->
                        SimTagBadge(sim)
                    }
                    if (group.newMissedCount > 0) {
                        Text(
                            group.newMissedCount.coerceAtMost(99).toString(),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AttentionRed)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            color = androidx.compose.ui.graphics.Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                if (!resolvedName.isNullOrBlank() && !group.restricted && group.displayNumber.isNotBlank()) {
                    Text(
                        ltrSafe(group.displayNumber),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CallKindIcon(group.latest.kind, Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    val durationPart = if (group.latest.durationSec > 0) " · ${durationLabel(group.latest.durationSec)}" else ""
                    Text(
                        "${kindLabel(group.latest.kind)} · ${relativeLabel(System.currentTimeMillis(), group.latest.dateMillis)}" +
                            durationPart +
                            clueText +
                            if (group.count > 1) " · ${stringResource(R.string.call_count_short, group.count)}" else "",
                        modifier = Modifier.weight(1f),
                        color = callKindColor(group.latest.kind),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (!group.restricted && group.displayNumber.isNotBlank() && !selecting) {
                IconButton(
                    onClick = { context.copyPlain(group.displayNumber) },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.action_copy),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (!isSavedContact) {
                    var contactMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = { contactMenu = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                Icons.Filled.PersonAdd,
                                contentDescription = stringResource(R.string.action_create_contact),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = contactMenu,
                            onDismissRequest = { contactMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_create_contact)) },
                                leadingIcon = { Icon(Icons.Filled.PersonAdd, null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    contactMenu = false
                                    onCreate()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_update_contact)) },
                                leadingIcon = { Icon(Icons.Filled.Edit, null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    contactMenu = false
                                    onUpdateContact()
                                },
                            )
                        }
                    }
                }
            }
            if (selecting) {
                IconButton(onClick = onToggle) {
                    Icon(
                        if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        stringResource(R.string.action_select),
                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                IconButton(onClick = onCall) {
                    Icon(
                        Icons.Filled.Call,
                        stringResource(R.string.action_call),
                        tint = if (!group.restricted && group.displayNumber.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SimTagBadge(sim: String) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                Icons.Filled.SimCard,
                contentDescription = null,
                modifier = Modifier.size(10.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                sim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.widthIn(max = 84.dp),
            )
        }
    }
}
