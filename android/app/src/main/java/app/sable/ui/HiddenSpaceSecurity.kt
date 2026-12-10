package app.sable.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.sable.R
import kotlinx.coroutines.launch

enum class HiddenPasswordPurpose { Access, Hide, Manage }

private enum class HiddenPasswordStep { Verify, Manage, New, Confirm }

@Composable
fun HiddenSpaceGate(onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.hidden_gate_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.hidden_gate_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onUnlock, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.hidden_gate_action))
            }
        }
    }
}

@Composable
fun HiddenPasswordDialog(
    purpose: HiddenPasswordPurpose,
    passwordSet: Boolean,
    onVerify: suspend (String) -> Boolean,
    onSave: (String?) -> Unit,
    onAuthorized: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var step by remember(purpose, passwordSet) {
        mutableStateOf(if (passwordSet) HiddenPasswordStep.Verify else HiddenPasswordStep.New)
    }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val wrongPassword = stringResource(R.string.hidden_password_wrong)
    val passwordMismatch = stringResource(R.string.hidden_password_mismatch)
    val passwordTooShort = stringResource(R.string.hidden_password_length)

    when (step) {
        HiddenPasswordStep.Verify -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.hidden_password_enter), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.hidden_password_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(64); error = null },
                        label = { Text(stringResource(R.string.hidden_password_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(14.dp),
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(
                    enabled = password.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        scope.launch {
                            if (onVerify(password)) {
                                if (purpose == HiddenPasswordPurpose.Manage) {
                                    password = ""
                                    step = HiddenPasswordStep.Manage
                                } else {
                                    onAuthorized()
                                }
                            } else {
                                error = wrongPassword
                                password = ""
                            }
                        }
                    },
                ) { Text(stringResource(R.string.hidden_gate_action)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )

        HiddenPasswordStep.Manage -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.hidden_password_manage), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
            text = { Text(stringResource(R.string.hidden_password_manage_help), color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = { step = HiddenPasswordStep.New; error = null },
                    shape = RoundedCornerShape(12.dp),
                ) { Text(stringResource(R.string.hidden_password_change)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { onSave(null); onDismiss() }) {
                        Text(stringResource(R.string.hidden_password_remove), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )

        HiddenPasswordStep.New -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = {
                Text(
                    stringResource(if (passwordSet) R.string.hidden_password_change else R.string.hidden_password_create),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.hidden_password_length), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(64); error = null },
                        label = { Text(stringResource(R.string.hidden_password_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(14.dp),
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (password.length >= 4) {
                            error = null
                            step = HiddenPasswordStep.Confirm
                        } else error = passwordTooShort
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text(stringResource(R.string.action_continue)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )

        HiddenPasswordStep.Confirm -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.hidden_password_confirm), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it.take(64); error = null },
                        label = { Text(stringResource(R.string.hidden_password_confirm)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(14.dp),
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            confirmation != password -> {
                                error = passwordMismatch
                                confirmation = ""
                            }
                            else -> {
                                onSave(password)
                                if (purpose == HiddenPasswordPurpose.Manage) onDismiss() else onAuthorized()
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
