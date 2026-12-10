package app.sable.ui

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
import app.sable.BuildConfig
import app.sable.R
import app.sable.update.AppReleaseInfo
import app.sable.update.downloadAndVerifyUpdate
import app.sable.update.fetchLatestAppRelease
import app.sable.update.isUpdateSnoozed
import app.sable.update.shouldCheckForUpdate
import app.sable.update.snoozeUpdate
import app.sable.update.UpdateChecksumException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val APP_ID = "sable"
private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

@Composable
fun AppUpdatePromptHost() {
    val context = LocalContext.current
    val activity = context as? Activity ?: return
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<AppReleaseInfo?>(null) }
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
                release = null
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
    AlertDialog(
        onDismissRequest = {
            if (!downloading) {
                snoozeUpdate(context, currentRelease.versionName)
                release = null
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
                                release = null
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
                                    release = null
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
                    release = null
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
