package com.dualphone.app.core.update

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dualphone.app.BuildConfig
import com.dualphone.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val APP_ID = "dualphone"
private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

@Composable
fun AppUpdatePromptHost() {
    val context = LocalContext.current
    var release by remember { mutableStateOf<AppReleaseInfo?>(null) }

    LaunchedEffect(Unit) {
        if (!shouldCheckForUpdate(context)) return@LaunchedEffect
        try {
            val latest = fetchLatestAppRelease(APP_ID, BuildConfig.VERSION_NAME)
            if (latest.updateAvailable && !isUpdateSnoozed(context, latest.versionName)) {
                release = latest
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("AppUpdate", "Could not check for an update", error)
        }
    }

    val currentRelease = release ?: return
    AppUpdatePromptDialog(
        release = currentRelease,
        onDismiss = { release = null },
    )
}

/**
 * Popup de mise à jour complet : badge de version, téléchargement vérifié
 * (SHA-256), gestion de la permission « sources inconnues », puis installateur
 * système. Réutilisé par le host automatique et par la vérification manuelle
 * de l'écran « À propos ».
 */
@Composable
fun AppUpdatePromptDialog(
    release: AppReleaseInfo,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity ?: return
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<Int?>(null) }
    var pendingInstallUri by remember { mutableStateOf<Uri?>(null) }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val uri = pendingInstallUri
        if (uri == null) {
            downloading = false
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
        ) {
            try {
                launchApkInstaller(activity, uri)
                pendingInstallUri = null
                onDismiss()
            } catch (error: Exception) {
                Log.w("AppUpdate", "Could not launch Android's APK installer", error)
                errorMessage = R.string.update_install_failed
            } finally {
                downloading = false
            }
        } else {
            errorMessage = R.string.update_unknown_sources_required
            downloading = false
        }
    }

    val currentRelease = release
    AlertDialog(
        onDismissRequest = {
            if (!downloading) {
                snoozeUpdate(context, currentRelease.versionName)
                onDismiss()
            }
        },
        title = {
            Text(stringResource(R.string.update_available_title), fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text(stringResource(R.string.update_available_message, stringResource(R.string.app_name)))
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                    ) {
                        Text(
                            stringResource(R.string.update_version_label, currentRelease.versionName),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (downloading) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.update_downloading), style = MaterialTheme.typography.bodySmall)
                }
                errorMessage?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.update_install_confirmation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    errorMessage = null
                    val existingApk = pendingInstallUri
                    if (existingApk != null) {
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                !context.packageManager.canRequestPackageInstalls()
                            ) {
                                downloading = true
                                installPermissionLauncher.launch(
                                    Intent(
                                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:${context.packageName}"),
                                    ),
                                )
                            } else {
                                launchApkInstaller(activity, existingApk)
                                pendingInstallUri = null
                                onDismiss()
                            }
                        } catch (error: ActivityNotFoundException) {
                            Log.w("AppUpdate", "Could not open Android install settings", error)
                            errorMessage = R.string.update_unknown_sources_required
                            downloading = false
                        }
                    } else {
                        downloading = true
                        scope.launch {
                            try {
                                val apkUri = downloadAndVerifyUpdate(context, currentRelease)
                                pendingInstallUri = apkUri
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                    !context.packageManager.canRequestPackageInstalls()
                                ) {
                                    installPermissionLauncher.launch(
                                        Intent(
                                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:${context.packageName}"),
                                        ),
                                    )
                                } else {
                                    launchApkInstaller(activity, apkUri)
                                    pendingInstallUri = null
                                    onDismiss()
                                    downloading = false
                                }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: UpdateChecksumException) {
                                Log.e("AppUpdate", "Downloaded APK checksum verification failed", error)
                                errorMessage = R.string.update_checksum_failed
                                downloading = false
                            } catch (error: Exception) {
                                Log.e("AppUpdate", "Could not download or install the update", error)
                                errorMessage = R.string.update_download_failed
                                downloading = false
                            }
                        }
                    }
                },
            ) {
                Text(stringResource(if (downloading) R.string.update_downloading else R.string.update_action))
            }
        },
        dismissButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    snoozeUpdate(context, currentRelease.versionName)
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.update_later))
            }
        },
    )
}

private fun launchApkInstaller(activity: Activity, uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, APK_MIME_TYPE)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    activity.startActivity(intent)
}
