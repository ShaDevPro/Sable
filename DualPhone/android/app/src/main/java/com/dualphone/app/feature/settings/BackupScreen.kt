package com.dualphone.app.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualphone.app.R
import com.dualphone.app.core.backup.BackupManager
import com.dualphone.app.core.backup.BackupOptions
import com.dualphone.app.feature.phone.CopyrightFooter
import com.dualphone.app.feature.phone.BackupViewModel

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun BackupScreen(onBack: () -> Unit, viewModel: BackupViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val errorCode = state.errorCode
    var includePreferences by remember { mutableStateOf(true) }
    var includeLocalData by remember { mutableStateOf(true) }
    var includeCallLog by remember { mutableStateOf(false) }
    var includeContacts by remember { mutableStateOf(true) }
    var passphrase by remember { mutableStateOf("") }
    var showRestoreWarning by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<Uri?>(null) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    val readPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingExport?.let { uri ->
            viewModel.export(
                uri,
                passphrase.takeIf(String::isNotBlank),
                BackupOptions(includePreferences, includeLocalData, includeCallLog, includeContacts),
            )
            pendingExport = null
        }
    }
    val writePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingImport?.let { uri ->
            viewModel.import(uri, passphrase.takeIf(String::isNotBlank), includeCallLog, includeContacts)
            pendingImport = null
        }
    }
    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val needCallLog = includeCallLog &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED
            val needContacts = includeContacts &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
            when {
                needCallLog -> {
                    pendingExport = uri
                    readPermission.launch(Manifest.permission.READ_CALL_LOG)
                }
                needContacts -> {
                    pendingExport = uri
                    readPermission.launch(Manifest.permission.READ_CONTACTS)
                }
                else -> viewModel.export(
                    uri,
                    passphrase.takeIf(String::isNotBlank),
                    BackupOptions(includePreferences, includeLocalData, includeCallLog, includeContacts),
                )
            }
        }
    }
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val needCallLogWrite = includeCallLog &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG) != PackageManager.PERMISSION_GRANTED
            val needContactsWrite = includeContacts &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED
            when {
                needCallLogWrite -> {
                    pendingImport = uri
                    writePermission.launch(Manifest.permission.WRITE_CALL_LOG)
                }
                needContactsWrite -> {
                    pendingImport = uri
                    writePermission.launch(Manifest.permission.WRITE_CONTACTS)
                }
                else -> viewModel.import(uri, passphrase.takeIf(String::isNotBlank), includeCallLog, includeContacts)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_title), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(R.string.backup_intro),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            BackupSection(title = stringResource(R.string.backup_select_sections), icon = Icons.Filled.Backup) {
                BackupCheckRow(
                    label = stringResource(R.string.backup_preferences),
                    checked = includePreferences,
                    onCheckedChange = { includePreferences = it },
                )
                BackupCheckRow(
                    label = stringResource(R.string.backup_local_data),
                    checked = includeLocalData,
                    onCheckedChange = { includeLocalData = it },
                )
                BackupCheckRow(
                    label = stringResource(R.string.backup_call_log),
                    checked = includeCallLog,
                    onCheckedChange = { includeCallLog = it },
                )
                BackupCheckRow(
                    label = stringResource(R.string.backup_contacts),
                    checked = includeContacts,
                    onCheckedChange = { includeContacts = it },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Text(
                    stringResource(R.string.backup_contacts_note),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            BackupSection(title = stringResource(R.string.backup_export), icon = Icons.Filled.Backup) {
                Text(
                    stringResource(R.string.backup_password_help),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text(stringResource(R.string.backup_password_optional)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                )
                Button(
                    onClick = { createDocument.launch("DualPhone-backup.json") },
                    enabled = !state.running &&
                        (includePreferences || includeLocalData || includeCallLog || includeContacts),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Filled.Backup, contentDescription = null)
                    Spacer(Modifier.height(0.dp))
                    Text(stringResource(R.string.backup_export), modifier = Modifier.padding(start = 8.dp))
                }
            }

            BackupSection(title = stringResource(R.string.backup_restore), icon = Icons.Filled.Restore) {
                Text(
                    stringResource(R.string.backup_restore_warning),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { showRestoreWarning = true },
                    enabled = !state.running,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null)
                    Text(stringResource(R.string.backup_restore), modifier = Modifier.padding(start = 8.dp))
                }
            }

            when {
                state.running -> Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.backup_running), modifier = Modifier.padding(start = 12.dp))
                }
                state.count != null -> BackupResult(stringResource(R.string.backup_result, state.count ?: 0), isError = false)
                errorCode != null -> BackupResult(
                    text = stringResource(errorString(errorCode)),
                    isError = true,
                )
            }
        }
    }

    if (showRestoreWarning) {
        AlertDialog(
            onDismissRequest = { showRestoreWarning = false },
            shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Filled.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.backup_restore), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
            text = { Text(stringResource(R.string.backup_restore_warning)) },
            confirmButton = {
                Button(
                    onClick = {
                        showRestoreWarning = false
                        openDocument.launch(arrayOf("application/json", "text/plain"))
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text(stringResource(R.string.backup_continue)) }
            },
            dismissButton = { TextButton(onClick = { showRestoreWarning = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun BackupSection(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, modifier = Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            content()
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun BackupCheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, modifier = Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun BackupResult(text: String, isError: Boolean) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text,
            modifier = Modifier.padding(16.dp),
            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private fun errorString(code: String): Int = when (code) {
    BackupManager.ERROR_PASSWORD_REQUIRED -> R.string.backup_error_password_required
    BackupManager.ERROR_BAD_PASSWORD -> R.string.backup_error_bad_password
    BackupManager.ERROR_PERMISSION -> R.string.backup_error_permission
    BackupManager.ERROR_READ -> R.string.backup_error_read
    BackupManager.ERROR_WRITE -> R.string.backup_error_write
    BackupManager.ERROR_VERSION -> R.string.backup_error_version
    BackupManager.ERROR_CALL_LOG -> R.string.backup_error_call_log
    BackupManager.ERROR_CONTACTS -> R.string.backup_error_contacts
    else -> R.string.backup_error_invalid
}
