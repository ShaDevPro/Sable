package com.dualphone.app.feature.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dualphone.app.R
import com.dualphone.app.core.callerid.TruecallerOAuthVerifier
import com.truecaller.android.sdk.oAuth.CodeVerifierUtil
import com.truecaller.android.sdk.oAuth.TcOAuthCallback
import com.truecaller.android.sdk.oAuth.TcOAuthData
import com.truecaller.android.sdk.oAuth.TcOAuthError
import com.truecaller.android.sdk.oAuth.TcSdk
import com.truecaller.android.sdk.oAuth.TcSdkOptions
import java.math.BigInteger
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TruecallerSdkTestCard() {
    val activity = LocalContext.current.findActivity()
    val scope = rememberCoroutineScope()
    val verifier = remember { TruecallerOAuthVerifier() }
    var statusRes by rememberSaveable {
        mutableStateOf(R.string.truecaller_test_initializing)
    }
    var diagnostic by rememberSaveable { mutableStateOf<String?>(null) }
    var verifiedPhone by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingState by rememberSaveable { mutableStateOf("") }
    var pendingCodeVerifier by rememberSaveable { mutableStateOf("") }
    var sdkReady by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val callback = remember(activity, scope) {
        object : TcOAuthCallback {
            override fun onSdkReady() {
                activity?.runOnUiThread {
                    try {
                        sdkReady = TcSdk.getInstance().isOAuthFlowUsable
                        statusRes = if (sdkReady) {
                            R.string.truecaller_test_ready
                        } else {
                            R.string.truecaller_test_unavailable
                        }
                    } catch (_: RuntimeException) {
                        sdkReady = false
                        statusRes = R.string.truecaller_test_unavailable
                    }
                }
            }

            override fun onSuccess(tcOAuthData: TcOAuthData) {
                activity?.runOnUiThread {
                    val expectedState = pendingState
                    val codeVerifier = pendingCodeVerifier
                    pendingState = ""
                    pendingCodeVerifier = ""
                    if (expectedState.isBlank() || tcOAuthData.state != expectedState) {
                        busy = false
                        statusRes = R.string.truecaller_test_failed
                        diagnostic = "STATE_MISMATCH"
                        return@runOnUiThread
                    }
                    if (tcOAuthData.authorizationCode.isBlank() || codeVerifier.isBlank()) {
                        busy = false
                        statusRes = R.string.truecaller_test_failed
                        diagnostic = "AUTH_RESPONSE_INCOMPLETE"
                        return@runOnUiThread
                    }
                    if (!tcOAuthData.scopesGranted.containsAll(listOf("openid", "phone"))) {
                        busy = false
                        statusRes = R.string.truecaller_test_failed
                        diagnostic = "REQUIRED_SCOPE_NOT_GRANTED"
                        return@runOnUiThread
                    }
                    statusRes = R.string.truecaller_test_fetching_profile
                    scope.launch {
                        try {
                            val phone = withContext(Dispatchers.IO) {
                                verifier.fetchVerifiedPhoneNumber(
                                    tcOAuthData.authorizationCode,
                                    codeVerifier,
                                )
                            }
                            verifiedPhone = phone
                            diagnostic = null
                            statusRes = R.string.truecaller_test_verified
                        } catch (error: Exception) {
                            diagnostic = safeDiagnostic(error)
                            statusRes = R.string.truecaller_test_failed
                        } finally {
                            busy = false
                        }
                    }
                }
            }

            override fun onFailure(tcOAuthError: TcOAuthError) {
                activity?.runOnUiThread {
                    pendingState = ""
                    pendingCodeVerifier = ""
                    busy = false
                    statusRes = R.string.truecaller_test_failed
                    diagnostic = "SDK_${tcOAuthError.errorCode}"
                }
            }

            override fun onVerificationRequired(tcOAuthError: TcOAuthError?) {
                activity?.runOnUiThread {
                    pendingState = ""
                    pendingCodeVerifier = ""
                    busy = false
                    statusRes = R.string.truecaller_test_unavailable
                    diagnostic = "SDK_${tcOAuthError?.errorCode ?: "UNKNOWN"}"
                }
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val host = activity
        if (host != null) {
            try {
                TcSdk.getInstance().onActivityResultObtained(
                    host,
                    result.resultCode,
                    result.data,
                )
            } catch (_: RuntimeException) {
                busy = false
                statusRes = R.string.truecaller_test_failed
                diagnostic = "ACTIVITY_RESULT_FAILED"
            }
        } else {
            busy = false
            statusRes = R.string.truecaller_test_failed
            diagnostic = "ACTIVITY_UNAVAILABLE"
        }
    }

    LaunchedEffect(activity, verifier.isConfigured, callback) {
        sdkReady = false
        if (!verifier.isConfigured) {
            statusRes = R.string.truecaller_test_missing_client_id
            return@LaunchedEffect
        }
        val host = activity
        if (host == null) {
            statusRes = R.string.truecaller_test_unavailable
            diagnostic = "ACTIVITY_UNAVAILABLE"
            return@LaunchedEffect
        }
        statusRes = R.string.truecaller_test_initializing
        try {
            val options = TcSdkOptions.Builder(host, callback)
                .sdkOptions(TcSdkOptions.OPTION_VERIFY_ONLY_TC_USERS)
                .build()
            withContext(Dispatchers.IO) {
                TcSdk.clear()
                TcSdk.initAsync(options)
            }
        } catch (_: RuntimeException) {
            statusRes = R.string.truecaller_test_failed
            diagnostic = "SDK_INIT_FAILED"
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.truecaller_test_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                stringResource(R.string.truecaller_test_explanation),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    val host = activity
                    if (host == null || !sdkReady || busy) return@Button
                    try {
                        val state = BigInteger(130, SecureRandom()).toString(32)
                        val codeVerifier = CodeVerifierUtil.generateRandomCodeVerifier()
                        val codeChallenge = CodeVerifierUtil.getCodeChallenge(codeVerifier)
                        if (codeChallenge.isNullOrBlank()) {
                            statusRes = R.string.truecaller_test_failed
                            diagnostic = "CODE_CHALLENGE_FAILED"
                            return@Button
                        }
                        pendingState = state
                        pendingCodeVerifier = codeVerifier
                        verifiedPhone = null
                        diagnostic = null
                        busy = true
                        statusRes = R.string.truecaller_test_waiting
                        TcSdk.getInstance().setOAuthState(state)
                        TcSdk.getInstance().setOAuthScopes(arrayOf("openid", "phone"))
                        TcSdk.getInstance().setCodeChallenge(codeChallenge)
                        TcSdk.getInstance().getAuthorizationCode(host, launcher)
                    } catch (_: RuntimeException) {
                        pendingState = ""
                        pendingCodeVerifier = ""
                        busy = false
                        statusRes = R.string.truecaller_test_failed
                        diagnostic = "AUTH_START_FAILED"
                    }
                },
                enabled = sdkReady && !busy,
            ) {
                Text(stringResource(R.string.truecaller_test_button))
            }
            Text(
                stringResource(statusRes),
                color = if (statusRes == R.string.truecaller_test_verified) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                style = MaterialTheme.typography.bodySmall,
            )
            verifiedPhone?.let { phone ->
                Text(
                    stringResource(R.string.truecaller_test_verified_number, phone),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            diagnostic?.let { code ->
                Text(
                    stringResource(R.string.truecaller_test_diagnostic, code),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun safeDiagnostic(error: Exception): String =
    error.message?.takeIf { it.matches(Regex("[A-Z0-9_]+")) } ?: "VERIFICATION_FAILED"

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
