package com.dualphone.app.feature.favorites

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualphone.app.R
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.Resource
import com.dualphone.app.core.common.fold
import com.dualphone.app.core.common.ltrSafe
import com.dualphone.app.core.designsystem.Avatar
import com.dualphone.app.core.designsystem.EmptyState
import com.dualphone.app.core.designsystem.SectionLabel
import com.dualphone.app.feature.phone.FavoritesViewModel
import com.dualphone.app.feature.phone.SimPickerHost
import com.dualphone.app.feature.phone.handoffCall
import com.dualphone.app.feature.phone.messageTextStatic
import com.dualphone.app.feature.phone.toast

@Composable
fun FavoritesBody(onContact: (Long) -> Unit, vm: FavoritesViewModel = hiltViewModel()) {
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    val slots by vm.slots.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var picking by remember { mutableIntStateOf(-1) }
    LaunchedEffect(vm) {
        vm.messages.collect { context.toast(messageTextStatic(context, it)) }
    }
    LaunchedEffect(vm) { vm.handoff.collect { context.handoffCall(it) } }
    SimPickerHost(askSim = vm.askSim, onPick = vm::placeWithSim)
    val ordered = vm.ordered()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionLabel(stringResource(R.string.speed_title)) }
        items(slots, key = { it.slot }) { slot ->
            val assigned = !slot.number.isNullOrBlank()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val number = slot.number
                            if (number.isNullOrBlank()) picking = slot.slot else vm.call(number)
                        }
                        .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (assigned) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            slot.slot.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (assigned) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            slot.name?.takeIf(String::isNotBlank) ?: stringResource(R.string.speed_empty),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (assigned) FontWeight.Medium else FontWeight.Normal,
                            color = if (assigned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        slot.number?.let {
                            Text(
                                ltrSafe(it),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!assigned) {
                        IconButton(onClick = { picking = slot.slot }) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = stringResource(R.string.speed_assign),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        IconButton(onClick = { vm.call(slot.number!!) }) {
                            Icon(
                                Icons.Filled.Call,
                                contentDescription = stringResource(R.string.action_call),
                                tint = Color(0xFF2E7D32),
                            )
                        }
                        IconButton(onClick = { vm.clear(slot.slot) }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        item { SectionLabel(stringResource(R.string.nav_favorites)) }
        when (contacts) {
            Resource.PermissionRequired -> item {
                EmptyState(stringResource(R.string.favorites_empty), stringResource(R.string.contacts_permission))
            }
            is Resource.Ready -> {
                if (ordered.isEmpty()) {
                    item { EmptyState(stringResource(R.string.favorites_empty), stringResource(R.string.no_favorites_speed)) }
                }
                itemsIndexed(ordered, key = { _, c -> c.id }) { index, contact ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onContact(contact.id) }
                                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(contact.displayName, contact.photoUri, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    contact.displayName.ifBlank { stringResource(R.string.contacts_no_name) },
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                contact.primaryPhone?.let {
                                    Text(
                                        ltrSafe(it),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { vm.move(contact.id, true) },
                                enabled = index > 0,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Filled.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.move_up),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { vm.move(contact.id, false) },
                                enabled = index < ordered.lastIndex,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.move_down),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            contact.primaryPhone?.let { number ->
                                IconButton(onClick = { vm.call(number) }) {
                                    Icon(
                                        Icons.Filled.Call,
                                        contentDescription = stringResource(R.string.action_call),
                                        tint = Color(0xFF2E7D32),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            else -> item { Text(stringResource(R.string.call_connecting), modifier = Modifier.padding(16.dp)) }
        }
    }
    if (picking > 0) {
        var search by remember(picking) { mutableStateOf("") }
        val allWithPhone = (contacts as? Resource.Ready)?.data.orEmpty()
            .filter { !it.primaryPhone.isNullOrBlank() }
            .sortedWith(compareByDescending<com.dualphone.app.core.common.ContactSummary> { it.starred }.thenBy { fold(it.displayName) })
        val filtered = remember(search, allWithPhone) {
            val q = search.trim()
            if (q.isEmpty()) allWithPhone
            else {
                val folded = fold(q)
                val qDigits = PhoneNumbers.digits(q)
                allWithPhone.filter { contact ->
                    fold(contact.displayName).contains(folded) ||
                        (qDigits.isNotEmpty() && PhoneNumbers.digits(contact.primaryPhone.orEmpty()).contains(qDigits))
                }
            }
        }
        AlertDialog(
            onDismissRequest = { picking = -1 },
            title = { Text("${stringResource(R.string.speed_title)} · $picking") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.contacts_search)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                    if (allWithPhone.isEmpty()) {
                        Text(
                            stringResource(R.string.speed_no_contacts),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else if (filtered.isEmpty()) {
                        Text(
                            stringResource(R.string.search_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(filtered, key = { it.id }) { contact ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                vm.assign(picking, contact)
                                                picking = -1
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Avatar(contact.displayName, contact.photoUri, size = 36.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                contact.displayName.ifBlank { contact.primaryPhone.orEmpty() },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            contact.primaryPhone?.let {
                                                Text(
                                                    ltrSafe(it),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (contact.starred) {
                                            Icon(
                                                Icons.Filled.Star,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { picking = -1 }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
