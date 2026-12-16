package com.dualphone.app.feature.settings

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dualphone.app.BuildConfig
import com.dualphone.app.R
import com.dualphone.app.core.update.fetchLatestAppRelease
import com.dualphone.app.feature.phone.CopyrightFooter
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    InfoDocumentScreen(
        title = stringResource(R.string.settings_privacy),
        intro = R.string.info_privacy_intro,
        sections = listOf(
            R.string.info_privacy_device_title to R.string.info_privacy_device_body,
            R.string.info_privacy_online_title to R.string.info_privacy_online_body,
            R.string.info_privacy_backup_title to R.string.info_privacy_backup_body,
            R.string.info_privacy_controls_title to R.string.info_privacy_controls_body,
        ),
        onBack = onBack,
    )
}

@Composable
fun TermsScreen(onBack: () -> Unit) {
    InfoDocumentScreen(
        title = stringResource(R.string.settings_terms),
        intro = R.string.info_terms_intro,
        sections = listOf(
            R.string.info_terms_scope_title to R.string.info_terms_scope_body,
            R.string.info_terms_responsibility_title to R.string.info_terms_responsibility_body,
            R.string.info_terms_services_title to R.string.info_terms_services_body,
            R.string.info_terms_availability_title to R.string.info_terms_availability_body,
            R.string.info_terms_contact_title to R.string.info_terms_contact_body,
        ),
        onBack = onBack,
    )
}

@Composable
fun HelpScreen(onBack: () -> Unit) {
    InfoDocumentScreen(
        title = stringResource(R.string.settings_help),
        intro = R.string.info_help_intro,
        sections = listOf(
            R.string.info_help_default_title to R.string.info_help_default_body,
            R.string.info_help_permissions_title to R.string.info_help_permissions_body,
            R.string.info_help_sim_title to R.string.info_help_sim_body,
            R.string.info_help_backup_title to R.string.info_help_backup_body,
            R.string.info_help_contact_title to R.string.info_help_contact_body,
        ),
        onBack = onBack,
    )
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    InfoPage(title = stringResource(R.string.settings_about), onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.info_about_description), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.info_about_developer), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.info_about_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ManualUpdateCheckButton(appId = "dualphone")
                }
            }
        }
    }
}

private enum class ManualUpdateOutcome { AVAILABLE, CURRENT, FAILED }

private data class ManualUpdateResult(
    val outcome: ManualUpdateOutcome,
    val versionName: String? = null,
)

@Composable
private fun ManualUpdateCheckButton(appId: String) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ManualUpdateResult?>(null) }

    Button(
        onClick = {
            checking = true
            scope.launch {
                try {
                    val latest = fetchLatestAppRelease(appId, BuildConfig.VERSION_NAME)
                    result = if (latest.updateAvailable) {
                        ManualUpdateResult(ManualUpdateOutcome.AVAILABLE, latest.versionName)
                    } else {
                        ManualUpdateResult(ManualUpdateOutcome.CURRENT, BuildConfig.VERSION_NAME)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w("AppUpdate", "Could not manually check for an update", error)
                    result = ManualUpdateResult(ManualUpdateOutcome.FAILED)
                } finally {
                    checking = false
                }
            }
        },
        enabled = !checking,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (checking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(Icons.Filled.Refresh, contentDescription = null)
            }
            Text(
                stringResource(if (checking) R.string.update_checking else R.string.update_check_action),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }

    result?.let { checkResult ->
        val resultColor = when (checkResult.outcome) {
            ManualUpdateOutcome.AVAILABLE -> MaterialTheme.colorScheme.primary
            ManualUpdateOutcome.CURRENT -> MaterialTheme.colorScheme.tertiary
            ManualUpdateOutcome.FAILED -> MaterialTheme.colorScheme.error
        }
        val resultIcon = when (checkResult.outcome) {
            ManualUpdateOutcome.AVAILABLE -> Icons.Filled.Refresh
            ManualUpdateOutcome.CURRENT -> Icons.Filled.CheckCircle
            ManualUpdateOutcome.FAILED -> Icons.Filled.ErrorOutline
        }
        AlertDialog(
            onDismissRequest = { result = null },
            icon = {
                Surface(
                    shape = CircleShape,
                    color = resultColor.copy(alpha = 0.12f),
                ) {
                    Icon(
                        resultIcon,
                        contentDescription = null,
                        modifier = Modifier.padding(12.dp).size(28.dp),
                        tint = resultColor,
                    )
                }
            },
            title = {
                Text(
                    stringResource(
                        when (checkResult.outcome) {
                            ManualUpdateOutcome.AVAILABLE -> R.string.update_available_title
                            ManualUpdateOutcome.CURRENT -> R.string.update_check_current_title
                            ManualUpdateOutcome.FAILED -> R.string.update_check_failed_title
                        },
                    ),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        when (checkResult.outcome) {
                            ManualUpdateOutcome.AVAILABLE ->
                                stringResource(R.string.update_available_message, stringResource(R.string.app_name))
                            ManualUpdateOutcome.CURRENT ->
                                stringResource(R.string.update_check_current_message)
                            ManualUpdateOutcome.FAILED ->
                                stringResource(R.string.update_check_failed_message)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    checkResult.versionName?.let { versionName ->
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                stringResource(R.string.update_version_label, versionName),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { result = null }) {
                    Text(stringResource(R.string.update_check_close))
                }
            },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

@Composable
fun ShareAppScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var downloadUrl by remember { mutableStateOf<String?>(null) }
    var shareLinkLoading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try {
            downloadUrl = fetchLatestAppRelease("dualphone", BuildConfig.VERSION_NAME).downloadUrl
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("AppShare", "Could not load the current release download link", error)
        } finally {
            shareLinkLoading = false
        }
    }
    val verifiedDownloadUrl = downloadUrl?.takeIf(::isHttpsDownloadUrl)
    val qrBitmap = remember(verifiedDownloadUrl) { verifiedDownloadUrl?.let(::createQrBitmap) }

    InfoPage(title = stringResource(R.string.settings_share), onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.info_share_intro),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (verifiedDownloadUrl != null && qrBitmap != null) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.info_share_qr_description),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.padding(18.dp).size(250.dp),
                    )
                }
                Text(verifiedDownloadUrl, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Button(
                    onClick = {
                        val message = context.getString(
                            R.string.info_share_message,
                            context.getString(R.string.app_name),
                            verifiedDownloadUrl,
                        )
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, message)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.settings_share)))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.info_share_action))
                }
            } else {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Text(
                        stringResource(if (shareLinkLoading) R.string.info_share_loading else R.string.info_share_pending),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoDocumentScreen(
    title: String,
    intro: Int,
    sections: List<Pair<Int, Int>>,
    onBack: () -> Unit,
) {
    InfoPage(title = title, onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(intro), style = MaterialTheme.typography.bodyLarge)
            sections.forEach { (heading, body) ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(heading), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = onBack) {
                        androidx.compose.material3.Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding -> content(padding) }
}

private fun isHttpsDownloadUrl(url: String): Boolean {
    val uri = Uri.parse(url)
    return uri.scheme == "https" && !uri.host.isNullOrBlank()
}

private fun createQrBitmap(url: String): Bitmap {
    val size = 768
    val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size) { index ->
        if (matrix[index % size, index / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}
