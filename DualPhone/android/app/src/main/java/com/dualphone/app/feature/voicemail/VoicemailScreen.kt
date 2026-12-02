package com.dualphone.app.feature.voicemail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualphone.app.R
import com.dualphone.app.core.common.PlaceCallResult
import com.dualphone.app.core.common.ltrSafe
import com.dualphone.app.core.designsystem.DualButton
import com.dualphone.app.feature.phone.CopyrightFooter
import com.dualphone.app.feature.phone.VoicemailViewModel
import com.dualphone.app.feature.phone.handoffCall
import com.dualphone.app.feature.phone.toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoicemailScreen(onBack: () -> Unit, vm: VoicemailViewModel = hiltViewModel()) {
    val lines by vm.lines.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_voicemail)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(20.dp)) {
            Text(stringResource(R.string.vm_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            if (lines.isEmpty()) {
                Text(stringResource(R.string.vm_missing), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            lines.forEach { line ->
                val label = if (line.slotIndex == null) {
                    stringResource(R.string.vm_default_label)
                } else {
                    stringResource(R.string.vm_sim_label, line.slotIndex + 1, line.carrier.orEmpty())
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                ) {
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        line.number?.let(::ltrSafe) ?: stringResource(R.string.vm_missing),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    DualButton(
                        stringResource(R.string.vm_call),
                        enabled = !line.number.isNullOrBlank(),
                    ) {
                        when (val result = vm.call(line.subscriptionId)) {
                            is PlaceCallResult.NeedsRole -> context.handoffCall(result.number)
                            PlaceCallResult.Placed -> Unit
                            else -> context.toast(context.getString(R.string.msg_call_failed))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
