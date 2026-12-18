package com.dualphone.app.feature.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.dualphone.app.BuildConfig
import com.dualphone.app.R
import com.dualphone.app.core.common.AppLanguage
import com.dualphone.app.core.common.BlockMode
import com.dualphone.app.core.common.NameOrder
import com.dualphone.app.core.common.SyncReason
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.designsystem.DualButton
import com.dualphone.app.core.designsystem.DualField
import com.dualphone.app.core.designsystem.EmptyState
import com.dualphone.app.core.permissions.AppPermissions
import com.dualphone.app.core.permissions.granted
import com.dualphone.app.feature.phone.AccountsViewModel
import com.dualphone.app.feature.phone.BlockListViewModel
import com.dualphone.app.feature.phone.CopyrightFooter
import com.dualphone.app.feature.phone.DiagnosticsViewModel
import com.dualphone.app.feature.phone.DuplicateViewModel
import com.dualphone.app.feature.phone.ShellViewModel
import com.dualphone.app.feature.phone.TrashViewModel
import com.dualphone.app.feature.phone.messageTextStatic
import com.dualphone.app.feature.phone.simLabel
import com.dualphone.app.feature.phone.statusLabel
import com.dualphone.app.feature.phone.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.dualphone.app.feature.widget.WidgetPromo
import com.dualphone.app.feature.widget.WidgetPinHelpDialog

@Composable
fun OnboardingScreen(shell: ShellViewModel = hiltViewModel(), telecom: com.dualphone.app.core.telecom.TelecomGateway? = null) {
    val vm: com.dualphone.app.feature.phone.DialpadViewModel = hiltViewModel()
    val prefs by shell.preferences.collectAsStateWithLifecycle()
    val sims by vm.sims.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 10

    // Re-vérifie les autorisations dès que l'écran reprend le focus (retour du dialogue système).
    var permTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val contactsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }
    val phonePerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { permTick++ }

    val gateway = remember { (context.applicationContext as com.dualphone.app.DualPhoneApplication).telecomGateway() }
    val contactsOk = remember(permTick) { context.granted(AppPermissions.READ_CONTACTS) }
    val phoneOk = remember(permTick) {
        context.granted(AppPermissions.CALL_PHONE) && context.granted(AppPermissions.READ_CALL_LOG)
    }
    val isDefaultDialer = remember(permTick) { gateway.isDefaultDialer() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp)) {
                    DualButton(
                        text = if (step == totalSteps - 1) stringResource(R.string.onb_done) else stringResource(R.string.action_continue),
                    ) {
                        if (step == totalSteps - 1) shell.finishOnboarding() else step += 1
                    }
                    if (step < totalSteps - 1) {
                        Spacer(Modifier.height(8.dp))
                        DualButton(stringResource(R.string.action_skip), secondary = true) { shell.finishOnboarding() }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(20.dp))
            OnbHero()
            Spacer(Modifier.height(22.dp))
            OnbProgress(step = step, total = totalSteps)
            Spacer(Modifier.height(22.dp))
            when (step) {
                0 -> OnbStepCard {
                    OnbHeading(Icons.Filled.Phone, Color(0xFF1E88E5), stringResource(R.string.onb_phone_title), stringResource(R.string.onb_phone_body))
                }
                1 -> OnbStepCard {
                    OnbHeading(Icons.Filled.Contacts, Color(0xFF00897B), stringResource(R.string.onb_contacts_title), stringResource(R.string.onb_contacts_body))
                }
                2 -> OnbStepCard {
                    OnbHeading(Icons.Filled.Language, Color(0xFF009688), stringResource(R.string.onb_language_title), stringResource(R.string.onb_language_body))
                    Spacer(Modifier.height(14.dp))
                    OnbChoice(stringResource(R.string.settings_language_system), prefs.language == AppLanguage.SYSTEM) { shell.setLanguage(AppLanguage.SYSTEM) }
                    OnbChoice(stringResource(R.string.lang_fr), prefs.language == AppLanguage.FR) { shell.setLanguage(AppLanguage.FR) }
                    OnbChoice(stringResource(R.string.lang_en), prefs.language == AppLanguage.EN) { shell.setLanguage(AppLanguage.EN) }
                    OnbChoice(stringResource(R.string.lang_ar), prefs.language == AppLanguage.AR) { shell.setLanguage(AppLanguage.AR) }
                }
                3 -> OnbStepCard {
                    OnbHeading(Icons.Filled.Palette, MaterialTheme.colorScheme.primary, stringResource(R.string.onb_theme_title), stringResource(R.string.onb_theme_body))
                    Spacer(Modifier.height(14.dp))
                    ThemeChoices(prefs.themeMode) { shell.setTheme(it) }
                }
                4 -> OnbStepCard {
                    OnbHeading(Icons.Filled.Security, Color(0xFFF57C00), stringResource(R.string.onb_perm_title), stringResource(R.string.onb_perm_body))
                }
                5 -> OnbPermissionCard(
                    icon = Icons.Filled.Contacts,
                    tint = Color(0xFF00897B),
                    title = stringResource(R.string.perm_contacts),
                    body = stringResource(R.string.onb_contacts_perm),
                    granted = contactsOk,
                ) { contactsPerm.launch(AppPermissions.contacts) }
                6 -> OnbPermissionCard(
                    icon = Icons.Filled.Phone,
                    tint = Color(0xFF1E88E5),
                    title = stringResource(R.string.perm_phone),
                    body = stringResource(R.string.onb_calls_perm),
                    granted = phoneOk,
                ) { phonePerm.launch(AppPermissions.phone + AppPermissions.callLog) }
                7 -> OnbStepCard {
                    OnbHeading(Icons.Filled.SimCard, Color(0xFF00897B), stringResource(R.string.onb_sim_title), stringResource(R.string.onb_sim_body))
                    Spacer(Modifier.height(14.dp))
                    val active = sims.filter { it.active }
                    OnbNote(
                        when {
                            active.size >= 2 -> active.joinToString("\n") { simLabel(it) }
                            active.size == 1 -> stringResource(R.string.onb_sim_mono)
                            else -> stringResource(R.string.onb_sim_none)
                        },
                    )
                }
                8 -> OnbStepCard {
                    OnbHeading(Icons.Filled.AutoAwesome, Color(0xFF6A1B9A), stringResource(R.string.onb_ai_title), stringResource(R.string.onb_ai_body))
                }
                else -> OnbStepCard {
                    OnbHeading(Icons.Filled.Shield, Color(0xFF6A1B9A), stringResource(R.string.onb_role_title), stringResource(R.string.onb_role_body))
                    Spacer(Modifier.height(16.dp))
                    OnbStatusChip(granted = isDefaultDialer)
                    Spacer(Modifier.height(14.dp))
                    DualButton(stringResource(R.string.action_make_default)) {
                        val intent = gateway.dialerRoleIntent()
                        if (intent != null) role.launch(intent) else context.toast(context.getString(R.string.dialer_yes))
                    }
                    if (Build.VERSION.SDK_INT >= 33) {
                        Spacer(Modifier.height(8.dp))
                        DualButton(stringResource(R.string.action_notifications), secondary = true) {
                            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun OnbHero() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Call, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("DUALPHONE", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(stringResource(R.string.onb_greeting), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OnbProgress(step: Int, total: Int) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.onb_step, step + 1, total),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.weight(1f))
            Text("${((step + 1) * 100) / total}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth((step + 1).toFloat() / total)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun OnbStepCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(Modifier.padding(20.dp), content = content)
    }
}

@Composable
private fun OnbHeading(icon: ImageVector, tint: Color, title: String, body: String) {
    Box(
        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
    Spacer(Modifier.height(14.dp))
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    Spacer(Modifier.height(8.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun OnbNote(text: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun OnbStatusChip(granted: Boolean) {
    val tint = if (granted) Color(0xFF2E7D32) else Color(0xFFF57C00)
    Row(
        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(tint.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (granted) stringResource(R.string.perm_granted) else stringResource(R.string.perm_denied),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = tint,
        )
    }
}

@Composable
private fun OnbPermissionCard(icon: ImageVector, tint: Color, title: String, body: String, granted: Boolean, onGrant: () -> Unit) {
    OnbStepCard {
        OnbHeading(icon, tint, title, body)
        Spacer(Modifier.height(16.dp))
        OnbStatusChip(granted)
        if (!granted) {
            Spacer(Modifier.height(14.dp))
            DualButton(stringResource(R.string.action_grant), onClick = onGrant)
        }
    }
}

@Composable
private fun OnbChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        )
        if (selected) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
    }
}

// -------------------------------------------------------------
// SPLASH PREMIÈRE INSTALLATION
// -------------------------------------------------------------

/** Fond de marque affiché pendant la lecture des préférences : suit le thème clair/sombre. */
@Composable
fun SplashBackdrop() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
}

/**
 * Splash premium affiché uniquement à la toute première installation :
 * l'appelant le monte tant que [UserPreferences.splashSeen] est faux.
 */
@Composable
fun SplashScreen(onFinish: () -> Unit) {
    var play by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (play) 1f else 0f, animationSpec = tween(700, easing = FastOutSlowInEasing), label = "splashAlpha")
    val scale by animateFloatAsState(if (play) 1f else 0.82f, animationSpec = tween(800, easing = FastOutSlowInEasing), label = "splashScale")
    val rise by animateFloatAsState(if (play) 0f else 26f, animationSpec = tween(800, easing = FastOutSlowInEasing), label = "splashRise")
    LaunchedEffect(Unit) {
        play = true
        delay(1500)
        onFinish()
    }
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
                translationY = rise
            },
        ) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(30.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Call, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(52.dp))
            }
            Spacer(Modifier.height(26.dp))
            Text(
                "DUALPHONE",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                letterSpacing = 6.sp,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.splash_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ThemeChoices(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        ThemeCard(stringResource(R.string.theme_light), current == ThemeMode.LIGHT, light = true) { onSelect(ThemeMode.LIGHT) }
        ThemeCard(stringResource(R.string.theme_dark), current == ThemeMode.DARK, light = false) { onSelect(ThemeMode.DARK) }
        ThemeCard(stringResource(R.string.theme_system), current == ThemeMode.SYSTEM, light = null) { onSelect(ThemeMode.SYSTEM) }
    }
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.theme_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ThemeCard(label: String, selected: Boolean, light: Boolean?, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick).padding(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp))) {
            val left = if (light == false) androidx.compose.ui.graphics.Color(0xFF080808) else androidx.compose.ui.graphics.Color(0xFFFFFFFF)
            val right = if (light == true) androidx.compose.ui.graphics.Color(0xFFFFFFFF) else androidx.compose.ui.graphics.Color(0xFF141414)
            Spacer(Modifier.weight(1f).fillMaxSize().background(left))
            Spacer(Modifier.weight(1f).fillMaxSize().background(right))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
    }
}

// -------------------------------------------------------------
// PREMIUM SETTINGS COMPONENTS
// -------------------------------------------------------------

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(Modifier.padding(vertical = 6.dp), content = content)
    }
}

@Composable
private fun SettingsCardHeader(title: String, icon: ImageVector, tint: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, modifier = Modifier.size(17.dp), tint = tint)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = tint,
        )
    }
}

@Composable
private fun PremiumSettingItem(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = iconTint)
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        } else if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
        }
    }
}

// -------------------------------------------------------------
// MAIN SETTINGS SCREEN
// -------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(nav: NavHostController, shell: ShellViewModel = hiltViewModel()) {
    val prefs by shell.preferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val app = context.applicationContext as com.dualphone.app.DualPhoneApplication
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showWidgetHelp by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showNameOrderDialog by remember { mutableStateOf(false) }
    var showSimDialog by remember { mutableStateOf(false) }
    var showQuickRepliesDialog by remember { mutableStateOf(false) }

    val gateway = app.telecomGateway()
    val isDefaultDialer = gateway.isDefaultDialer()
    val simLines = remember { gateway.simLines().filter { it.active } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // HERO CARD
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("DualPhone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(stringResource(R.string.hero_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    "v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (isDefaultDialer) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.clickable(enabled = !isDefaultDialer) {
                                gateway.dialerRoleIntent()?.let { role.launch(it) }
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (isDefaultDialer) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = if (isDefaultDialer) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (isDefaultDialer) stringResource(R.string.dialer_yes) else stringResource(R.string.action_make_default),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDefaultDialer) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // 1. APPARENCE & LANGUE
            item {
                SettingsCard {
                    SettingsCardHeader(
                        title = stringResource(R.string.settings_appearance),
                        icon = Icons.Filled.Palette,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    val themeLabel = when (prefs.themeMode) {
                        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                        ThemeMode.DARK -> stringResource(R.string.theme_dark)
                        ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                    }
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_theme),
                        subtitle = themeLabel,
                        icon = Icons.Filled.Palette,
                        iconTint = MaterialTheme.colorScheme.primary,
                        onClick = { showThemeDialog = true },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    val langLabel = when (prefs.language) {
                        AppLanguage.SYSTEM -> stringResource(R.string.settings_language_system)
                        AppLanguage.FR -> stringResource(R.string.lang_fr)
                        AppLanguage.EN -> stringResource(R.string.lang_en)
                        AppLanguage.AR -> stringResource(R.string.lang_ar)
                    }
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_language),
                        subtitle = langLabel,
                        icon = Icons.Filled.Language,
                        iconTint = Color(0xFF009688),
                        onClick = { showLanguageDialog = true },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_haptics),
                        subtitle = stringResource(R.string.settings_haptics_sub),
                        icon = Icons.Filled.Vibration,
                        iconTint = Color(0xFFE91E63),
                        trailing = {
                            Switch(checked = prefs.haptics, onCheckedChange = shell::setHaptics)
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.widget_settings_title),
                        subtitle = stringResource(R.string.widget_settings_sub),
                        icon = Icons.Filled.Widgets,
                        iconTint = Color(0xFF7E57C2),
                        onClick = { if (!WidgetPromo.requestPin(context)) showWidgetHelp = true },
                    )
                }
            }

            // 2. TÉLÉPHONIE & APPELS
            item {
                SettingsCard {
                    SettingsCardHeader(
                        title = stringResource(R.string.settings_calling),
                        icon = Icons.Filled.Phone,
                        tint = Color(0xFF2E7D32),
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_default_dialer),
                        subtitle = if (isDefaultDialer) stringResource(R.string.dialer_yes) else stringResource(R.string.dialer_no),
                        icon = Icons.Filled.Call,
                        iconTint = Color(0xFF2E7D32),
                        onClick = { gateway.dialerRoleIntent()?.let { role.launch(it) } },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    val isScreening = gateway.isCallScreeningRoleHeld()
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_screening),
                        subtitle = if (isScreening) stringResource(R.string.screening_yes) else stringResource(R.string.screening_no),
                        icon = Icons.Filled.Security,
                        iconTint = Color(0xFF1565C0),
                        // Rôle de filtrage déjà détenu → ouvrir la page de filtrage ; sinon demander le rôle.
                        onClick = { gateway.screeningRoleIntent()?.let { role.launch(it) } ?: nav.navigate("blocks") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    val selectedSim = prefs.preferredSubscriptionId?.let { subId ->
                        simLines.firstOrNull { it.subscriptionId == subId }
                    }
                    val simLabelText = when {
                        prefs.preferredSubscriptionId == null -> stringResource(R.string.sim_pref_ask)
                        selectedSim != null -> simLabel(selectedSim)
                        else -> "SIM ${prefs.preferredSubscriptionId}"
                    }
                    PremiumSettingItem(
                        title = stringResource(R.string.sim_pref),
                        subtitle = simLabelText,
                        icon = Icons.Filled.SimCard,
                        iconTint = Color(0xFFF57C00),
                        onClick = { showSimDialog = true },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_voicemail),
                        subtitle = stringResource(R.string.vm_body),
                        icon = Icons.Filled.Voicemail,
                        iconTint = Color(0xFF673AB7),
                        onClick = { nav.navigate("voicemail") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.svc_title),
                        subtitle = stringResource(R.string.svc_wait_desc),
                        icon = Icons.Filled.SimCard,
                        iconTint = Color(0xFF00897B),
                        onClick = { nav.navigate("carrier_services") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_ringtone),
                        subtitle = stringResource(R.string.system_managed),
                        icon = Icons.Filled.VolumeUp,
                        iconTint = Color(0xFF00ACC1),
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_notifications),
                        subtitle = stringResource(R.string.system_managed),
                        icon = Icons.Filled.Notifications,
                        iconTint = Color(0xFFFF9800),
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_vibrate_answer),
                        subtitle = stringResource(R.string.settings_vibrate_answer_sub),
                        icon = Icons.Filled.Vibration,
                        iconTint = Color(0xFF8E24AA),
                        trailing = {
                            Switch(checked = prefs.vibrateOnAnswer, onCheckedChange = shell::setVibrateOnAnswer)
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_vibrate_hangup),
                        subtitle = stringResource(R.string.settings_vibrate_hangup_sub),
                        icon = Icons.Filled.CallEnd,
                        iconTint = Color(0xFFE53935),
                        trailing = {
                            Switch(checked = prefs.vibrateOnHangup, onCheckedChange = shell::setVibrateOnHangup)
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_quick_replies),
                        subtitle = stringResource(R.string.quick_replies_hint),
                        icon = Icons.Filled.Sms,
                        iconTint = Color(0xFF00897B),
                        onClick = { showQuickRepliesDialog = true },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_caller_id),
                        subtitle = stringResource(R.string.settings_caller_id_sub),
                        icon = Icons.Filled.Shield,
                        iconTint = Color(0xFF3949AB),
                        trailing = {
                            Switch(checked = prefs.callerIdEnabled, onCheckedChange = shell::setCallerIdEnabled)
                        },
                    )
                }
            }

            // 3. CONTACTS & RÉPERTOIRE
            item {
                SettingsCard {
                    SettingsCardHeader(
                        title = stringResource(R.string.settings_contacts),
                        icon = Icons.Filled.Contacts,
                        tint = Color(0xFF1976D2),
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    val orderLabel = if (prefs.nameOrder == NameOrder.GIVEN_FIRST) stringResource(R.string.order_given) else stringResource(R.string.order_family)
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_name_order),
                        subtitle = orderLabel,
                        icon = Icons.Filled.Person,
                        iconTint = Color(0xFF1976D2),
                        onClick = { showNameOrderDialog = true },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.sort_family),
                        subtitle = stringResource(R.string.settings_sort_family_sub),
                        icon = Icons.Filled.SortByAlpha,
                        iconTint = Color(0xFF0288D1),
                        trailing = {
                            Switch(checked = prefs.sortByFamily, onCheckedChange = shell::setSortByFamily)
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.duplicates_title),
                        subtitle = stringResource(R.string.settings_duplicates_sub),
                        icon = Icons.Filled.Merge,
                        iconTint = Color(0xFF7B1FA2),
                        onClick = { nav.navigate("duplicates") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.trash_title),
                        subtitle = stringResource(R.string.trash_limit),
                        icon = Icons.Filled.Delete,
                        iconTint = Color(0xFFD32F2F),
                        onClick = { nav.navigate("trash") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.backup_title),
                        subtitle = stringResource(R.string.backup_settings_sub),
                        icon = Icons.Filled.Backup,
                        iconTint = MaterialTheme.colorScheme.primary,
                        onClick = { nav.navigate("backup") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_accounts),
                        subtitle = stringResource(R.string.settings_accounts_sub),
                        icon = Icons.Filled.Sync,
                        iconTint = Color(0xFF388E3C),
                        onClick = { nav.navigate("accounts") },
                    )
                }
            }

            // 4. SÉCURITÉ & BLOCAGE
            item {
                SettingsCard {
                    SettingsCardHeader(
                        title = stringResource(R.string.settings_block_list),
                        icon = Icons.Filled.Shield,
                        tint = Color(0xFFD32F2F),
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_block_list),
                        subtitle = blockModeLabel(prefs.blockMode),
                        icon = Icons.Filled.Shield,
                        iconTint = Color(0xFFE64A19),
                        onClick = { nav.navigate("blocks") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_privacy),
                        subtitle = stringResource(R.string.settings_privacy_sub),
                        icon = Icons.Filled.Lock,
                        iconTint = Color(0xFF455A64),
                        onClick = { nav.navigate("privacy") },
                    )
                }
            }

            // 5. DIAGNOSTICS & SYSTÈME
            item {
                SettingsCard {
                    SettingsCardHeader(
                        title = stringResource(R.string.settings_about),
                        icon = Icons.Filled.Info,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_diagnostics),
                        subtitle = stringResource(R.string.settings_diagnostics_sub),
                        icon = Icons.Filled.Info,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        onClick = { nav.navigate("diagnostics") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    val contactsOk = context.granted(AppPermissions.READ_CONTACTS)
                    val callLogOk = context.granted(AppPermissions.READ_CALL_LOG)
                    val phoneOk = context.granted(AppPermissions.CALL_PHONE)
                    val permsGranted = listOf(contactsOk, callLogOk, phoneOk).count { it }
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_permissions),
                        subtitle = stringResource(R.string.settings_permissions_count, permsGranted, 3),
                        icon = Icons.Filled.Check,
                        iconTint = if (permsGranted == 3) Color(0xFF2E7D32) else Color(0xFFF57C00),
                        onClick = { perms.launch(AppPermissions.contacts + AppPermissions.callLog + AppPermissions.phone) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_version),
                        subtitle = "${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        icon = Icons.Filled.CheckCircle,
                        iconTint = Color(0xFF00897B),
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_terms),
                        subtitle = stringResource(R.string.settings_terms_sub),
                        icon = Icons.Filled.Info,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        onClick = { nav.navigate("terms") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_help),
                        subtitle = stringResource(R.string.settings_help_sub),
                        icon = Icons.Filled.Info,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        onClick = { nav.navigate("help") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_share),
                        subtitle = stringResource(R.string.settings_share_sub),
                        icon = Icons.Filled.Info,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        onClick = { nav.navigate("share-app") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = stringResource(R.string.settings_about),
                        subtitle = stringResource(R.string.settings_about_sub),
                        icon = Icons.Filled.Info,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        onClick = { nav.navigate("about") },
                    )
                }
            }
        }
    }

    // THEME SELECTION DIALOG
    if (showWidgetHelp) {
        WidgetPinHelpDialog(onDismiss = { showWidgetHelp = false })
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text(stringResource(R.string.settings_theme)) },
            text = {
                Column {
                    listOf(
                        ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                        ThemeMode.LIGHT to stringResource(R.string.theme_light),
                        ThemeMode.DARK to stringResource(R.string.theme_dark),
                    ).forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    shell.setTheme(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = prefs.themeMode == mode, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text(stringResource(R.string.action_done)) }
            },
        )
    }

    // LANGUAGE SELECTION DIALOG
    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                Column {
                    listOf(
                        AppLanguage.SYSTEM to stringResource(R.string.settings_language_system),
                        AppLanguage.FR to stringResource(R.string.lang_fr),
                        AppLanguage.EN to stringResource(R.string.lang_en),
                        AppLanguage.AR to stringResource(R.string.lang_ar),
                    ).forEach { (lang, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    shell.setLanguage(lang)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = prefs.language == lang, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text(stringResource(R.string.action_done)) }
            },
        )
    }

    // NAME ORDER DIALOG
    if (showNameOrderDialog) {
        AlertDialog(
            onDismissRequest = { showNameOrderDialog = false },
            title = { Text(stringResource(R.string.settings_name_order)) },
            text = {
                Column {
                    listOf(
                        NameOrder.GIVEN_FIRST to stringResource(R.string.order_given),
                        NameOrder.FAMILY_FIRST to stringResource(R.string.order_family),
                    ).forEach { (order, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    shell.setNameOrder(order)
                                    showNameOrderDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = prefs.nameOrder == order, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNameOrderDialog = false }) { Text(stringResource(R.string.action_done)) }
            },
        )
    }

    // SIM PREFERENCE DIALOG
    if (showSimDialog) {
        AlertDialog(
            onDismissRequest = { showSimDialog = false },
            title = { Text(stringResource(R.string.sim_pref)) },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                shell.setPreferredSim(null)
                                showSimDialog = false
                            }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = prefs.preferredSubscriptionId == null, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.sim_pref_ask), style = MaterialTheme.typography.bodyLarge)
                    }
                    if (simLines.isEmpty()) {
                        Text(
                            stringResource(R.string.diag_no_sim),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        )
                    } else {
                        simLines.forEach { line ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        shell.setPreferredSim(line.subscriptionId)
                                        showSimDialog = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = prefs.preferredSubscriptionId == line.subscriptionId, onClick = null)
                                Spacer(Modifier.width(12.dp))
                                Text(simLabel(line), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSimDialog = false }) { Text(stringResource(R.string.action_done)) }
            },
        )
    }

    // QUICK REPLIES DIALOG
    if (showQuickRepliesDialog) {
        val defaults = listOf(
            stringResource(R.string.quick_reply_1),
            stringResource(R.string.quick_reply_2),
            stringResource(R.string.quick_reply_3),
            stringResource(R.string.quick_reply_4),
        )
        var replies by remember(showQuickRepliesDialog) {
            mutableStateOf(List(defaults.size) { prefs.quickReplies.getOrElse(it) { defaults[it] } })
        }
        AlertDialog(
            onDismissRequest = { showQuickRepliesDialog = false },
            title = { Text(stringResource(R.string.settings_quick_replies)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    replies.forEachIndexed { index, value ->
                        DualField(
                            value = value,
                            onValue = { updated -> replies = replies.toMutableList().also { it[index] = updated } },
                            label = "${stringResource(R.string.action_message)} ${index + 1}",
                        )
                    }
                    TextButton(
                        onClick = { replies = defaults },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text(stringResource(R.string.quick_replies_reset)) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    shell.setQuickReplies(replies.map(String::trim).filter(String::isNotEmpty))
                    showQuickRepliesDialog = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showQuickRepliesDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

// -------------------------------------------------------------
// SUB-SCREENS MODERNISÉS
// -------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBack: () -> Unit, vm: DiagnosticsViewModel = hiltViewModel()) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.diag_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SettingsCard {
                    rows.forEachIndexed { index, row ->
                        if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        val title = when (row.id) {
                            "dialer" -> stringResource(R.string.diag_dialer)
                            "screening" -> stringResource(R.string.diag_screening)
                            "sims" -> stringResource(R.string.diag_sims)
                            "contacts" -> stringResource(R.string.diag_contacts)
                            "write" -> stringResource(R.string.diag_write)
                            "google" -> stringResource(R.string.diag_google)
                            "voicemail" -> stringResource(R.string.diag_voicemail)
                            "visual_vm" -> stringResource(R.string.diag_visual)
                            "recording" -> stringResource(R.string.diag_recording)
                            else -> stringResource(R.string.diag_block)
                        }
                        PremiumSettingItem(
                            title = title,
                            subtitle = statusLabel(row.code),
                            icon = Icons.Filled.CheckCircle,
                            iconTint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            item {
                Text(stringResource(R.string.diagnostics_foot), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.fsi_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockScreen(
    onBack: () -> Unit,
    onOpenBlockedCalls: () -> Unit = {},
    shell: ShellViewModel = hiltViewModel(),
    vm: BlockListViewModel = hiltViewModel(),
) {
    val lockEnabled by shell.screeningLockEnabled.collectAsStateWithLifecycle()
    var unlocked by rememberSaveable { mutableStateOf(false) }
    // Si un code PIN protège le filtrage, exiger sa saisie avant d'afficher les réglages.
    if (lockEnabled && !unlocked) {
        ScreeningPinGate(
            onBack = onBack,
            onVerify = { shell.screeningPinMatches(it) },
            onUnlocked = { unlocked = true },
        )
        return
    }
    val local by vm.local.collectAsStateWithLifecycle()
    val allowed by vm.allowed.collectAsStateWithLifecycle()
    val system by vm.system.collectAsStateWithLifecycle()
    val can by vm.canSystem.collectAsStateWithLifecycle()
    val prefs by shell.preferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var number by remember { mutableStateOf("") }
    var allowedNumber by remember { mutableStateOf("") }
    LaunchedEffectFix(vm) { context.toast(messageTextStatic(context, it)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_block_list), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = {
                    IconButton(onClick = onOpenBlockedCalls) {
                        Icon(Icons.Filled.Call, stringResource(R.string.blocked_calls_title))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.block_tab_blacklist)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.block_tab_whitelist)) })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(stringResource(R.string.block_tab_policy)) })
            }
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (tab) {
                    0 -> blacklistTab(vm, local, system, can, number) { number = it }
                    1 -> whitelistTab(vm, allowed, allowedNumber) { allowedNumber = it }
                    else -> policyTab(shell, prefs, onLockSet = { unlocked = true })
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.blacklistTab(
    vm: BlockListViewModel,
    local: List<com.dualphone.app.core.database.BlockedEntity>,
    system: List<String>,
    can: Boolean,
    number: String,
    onNumber: (String) -> Unit,
) {
    item {
        SettingsCard {
            Column(Modifier.padding(16.dp)) {
                Text(
                    if (can) stringResource(R.string.block_system) else stringResource(R.string.block_local_only),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                DualField(number, onNumber, stringResource(R.string.number_hint))
                Spacer(Modifier.height(10.dp))
                DualButton(stringResource(R.string.block_add)) { if (number.isNotBlank()) { vm.block(number); onNumber("") } }
            }
        }
    }
    if (local.isEmpty() && system.isEmpty()) {
        item { EmptyState(stringResource(R.string.block_empty), stringResource(R.string.block_unknown_help)) }
    } else {
        item {
            SettingsCard {
                local.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = row.display,
                        subtitle = stringResource(R.string.blocked_locally),
                        icon = Icons.Filled.Block,
                        iconTint = Color(0xFFD32F2F),
                        trailing = {
                            TextButton(onClick = { vm.unblock(row.display) }) {
                                Text(stringResource(R.string.unblock_short), color = MaterialTheme.colorScheme.error)
                            }
                        },
                    )
                }
                system.forEach { row ->
                    PremiumSettingItem(
                        title = row,
                        subtitle = stringResource(R.string.block_system),
                        icon = Icons.Filled.Shield,
                        iconTint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.whitelistTab(
    vm: BlockListViewModel,
    allowed: List<com.dualphone.app.core.database.AllowedEntity>,
    number: String,
    onNumber: (String) -> Unit,
) {
    item {
        SettingsCard {
            Column(Modifier.padding(16.dp)) {
                Text(
                    stringResource(R.string.block_whitelist_subtitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                DualField(number, onNumber, stringResource(R.string.number_hint))
                Spacer(Modifier.height(10.dp))
                DualButton(stringResource(R.string.block_whitelist_add)) { if (number.isNotBlank()) { vm.allow(number); onNumber("") } }
            }
        }
    }
    if (allowed.isEmpty()) {
        item { EmptyState(stringResource(R.string.block_whitelist_empty), stringResource(R.string.block_whitelist_subtitle)) }
    } else {
        item {
            SettingsCard {
                allowed.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    PremiumSettingItem(
                        title = row.display,
                        subtitle = stringResource(R.string.block_whitelist_subtitle),
                        icon = Icons.Filled.CheckCircle,
                        iconTint = Color(0xFF2E7D32),
                        trailing = {
                            TextButton(onClick = { vm.unallow(row.display) }) {
                                Text(stringResource(R.string.unblock_short), color = MaterialTheme.colorScheme.error)
                            }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun androidx.compose.foundation.lazy.LazyListScope.policyTab(
    shell: ShellViewModel,
    prefs: com.dualphone.app.core.common.UserPreferences,
    onLockSet: () -> Unit,
) {
    item {
        SettingsCard {
            SettingsCardHeader(
                title = stringResource(R.string.block_mode_title),
                icon = Icons.Filled.Shield,
                tint = Color(0xFFD32F2F),
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            BlockMode.entries.forEach { mode ->
                val selected = prefs.blockMode == mode
                PremiumSettingItem(
                    title = blockModeLabel(mode),
                    subtitle = blockModeHelp(mode),
                    icon = if (selected) Icons.Filled.CheckCircle else Icons.Filled.Block,
                    iconTint = if (selected) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = { shell.setBlockMode(mode) },
                    trailing = { RadioButton(selected = selected, onClick = { shell.setBlockMode(mode) }) },
                )
            }
        }
    }
    item {
        SettingsCard {
            SettingsCardHeader(
                title = stringResource(R.string.block_suspicious_title),
                icon = Icons.Filled.Security,
                tint = Color(0xFFB71C1C),
            )
            PremiumSettingItem(
                title = stringResource(R.string.block_suspicious_title),
                subtitle = stringResource(R.string.block_suspicious_help),
                icon = Icons.Filled.Security,
                iconTint = Color(0xFFB71C1C),
                trailing = {
                    Switch(
                        checked = prefs.blockSuspicious,
                        onCheckedChange = { shell.setBlockSuspicious(it) },
                    )
                },
            )
        }
    }
    item {
        SettingsCard {
            SettingsCardHeader(
                title = stringResource(R.string.block_silent_title),
                icon = Icons.Filled.Notifications,
                tint = Color(0xFF1565C0),
            )
            PremiumSettingItem(
                title = stringResource(R.string.block_silent_title),
                subtitle = stringResource(R.string.block_silent_help),
                icon = Icons.Filled.Notifications,
                iconTint = Color(0xFF1565C0),
                trailing = {
                    Switch(
                        checked = prefs.silentEnabled,
                        onCheckedChange = { shell.setSilentWindow(it, prefs.silentStartMin, prefs.silentEndMin) },
                    )
                },
            )
            if (prefs.silentEnabled) {
                HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                TimeSettingItem(stringResource(R.string.block_silent_start), prefs.silentStartMin) {
                    shell.setSilentWindow(true, it, prefs.silentEndMin)
                }
                HorizontalDivider(modifier = Modifier.padding(start = 70.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                TimeSettingItem(stringResource(R.string.block_silent_end), prefs.silentEndMin) {
                    shell.setSilentWindow(true, prefs.silentStartMin, it)
                }
            }
        }
    }
    item {
        ScreeningLockCard(shell, onLockSet)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreeningLockCard(shell: ShellViewModel, onLockSet: () -> Unit) {
    val context = LocalContext.current
    val lockEnabled by shell.screeningLockEnabled.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<PinDialogMode?>(null) }
    SettingsCard {
        SettingsCardHeader(
            title = stringResource(R.string.screening_lock_title),
            icon = Icons.Filled.Lock,
            tint = Color(0xFF6A1B9A),
        )
        PremiumSettingItem(
            title = stringResource(R.string.screening_lock_title),
            subtitle = if (lockEnabled) stringResource(R.string.screening_lock_on) else stringResource(R.string.screening_lock_off),
            icon = if (lockEnabled) Icons.Filled.Lock else Icons.Filled.LockOpen,
            iconTint = Color(0xFF6A1B9A),
            onClick = { dialog = if (lockEnabled) PinDialogMode.Manage else PinDialogMode.Setup },
            trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        )
    }
    dialog?.let { mode ->
        ScreeningPinDialog(
            mode = mode,
            onVerify = { shell.screeningPinMatches(it) },
            onSave = { pin ->
                shell.setScreeningPin(pin)
                if (pin != null) onLockSet()
                context.toast(context.getString(if (pin == null) R.string.screening_pin_removed else R.string.screening_pin_saved))
            },
            onDismiss = { dialog = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeSettingItem(label: String, minutes: Int, onChange: (Int) -> Unit) {
    var show by remember { mutableStateOf(false) }
    PremiumSettingItem(
        title = label,
        subtitle = formatMinutesOfDay(minutes),
        icon = Icons.Filled.Schedule,
        iconTint = Color(0xFF1565C0),
        onClick = { show = true },
    )
    if (show) {
        val state = rememberTimePickerState(
            initialHour = (minutes / 60) % 24,
            initialMinute = minutes % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(state.hour * 60 + state.minute)
                    show = false
                }) { Text(stringResource(R.string.action_done)) }
            },
            dismissButton = {
                TextButton(onClick = { show = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            text = { TimePicker(state = state) },
        )
    }
}

private fun formatMinutesOfDay(minutes: Int): String {
    val safe = ((minutes % (24 * 60)) + 24 * 60) % (24 * 60)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

private fun formatBlockedAt(at: Long): String =
    java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(at))

@Composable
private fun blockModeLabel(mode: BlockMode): String = stringResource(
    when (mode) {
        BlockMode.BLACKLIST -> R.string.block_mode_blacklist
        BlockMode.WHITELIST -> R.string.block_mode_whitelist
        BlockMode.CONTACTS_ONLY -> R.string.block_mode_contacts_only
        BlockMode.BLOCK_UNKNOWN -> R.string.block_mode_block_unknown
    },
)

@Composable
private fun blockModeHelp(mode: BlockMode): String = stringResource(
    when (mode) {
        BlockMode.BLACKLIST -> R.string.block_mode_blacklist_help
        BlockMode.WHITELIST -> R.string.block_mode_whitelist_help
        BlockMode.CONTACTS_ONLY -> R.string.block_mode_contacts_only_help
        BlockMode.BLOCK_UNKNOWN -> R.string.block_mode_block_unknown_help
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedCallsScreen(
    onBack: () -> Unit,
    vm: BlockListViewModel = hiltViewModel(),
) {
    val calls by vm.blockedCalls.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.blocked_calls_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = {
                    if (calls.isNotEmpty()) {
                        TextButton(onClick = { vm.clearBlockedCalls() }) {
                            Text(stringResource(R.string.blocked_calls_clear), color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (calls.isEmpty()) {
                item { EmptyState(stringResource(R.string.blocked_calls_empty), stringResource(R.string.block_silent_help)) }
            } else {
                items(calls.size) { index ->
                    val row = calls[index]
                    SettingsCard {
                        PremiumSettingItem(
                            title = row.name?.takeIf { it.isNotBlank() } ?: row.number.ifBlank { "—" },
                            subtitle = blockedReasonLabel(row.reason) + " · " + formatBlockedAt(row.at),
                            icon = Icons.Filled.Block,
                            iconTint = Color(0xFFD32F2F),
                            trailing = {
                                TextButton(onClick = {
                                    val target = row.number
                                    if (target.isNotBlank()) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_DIAL,
                                                    android.net.Uri.parse("tel:" + android.net.Uri.encode(target)),
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    }
                                }) {
                                    Text(stringResource(R.string.action_call_back))
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun blockedReasonLabel(reason: String): String = stringResource(
    when (reason) {
        "BLACKLIST" -> R.string.blocked_reason_blacklist
        "WHITELIST" -> R.string.blocked_reason_whitelist
        "UNKNOWN" -> R.string.blocked_reason_unknown
        "SUSPICIOUS" -> R.string.blocked_reason_suspicious
        else -> R.string.blocked_reason_policy
    },
)

@Composable
private fun LaunchedEffectFix(vm: BlockListViewModel, onMessage: (com.dualphone.app.feature.phone.UserMessage) -> Unit) {
    androidx.compose.runtime.LaunchedEffect(vm) { vm.messages.collect { onMessage(it) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(onBack: () -> Unit, vm: AccountsViewModel = hiltViewModel()) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(vm) { vm.messages.collect { context.toast(messageTextStatic(context, it)) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_accounts), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SettingsCard {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.accounts_sync_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        val status = sync
                        Text(
                            when (status?.reason) {
                                SyncReason.OK -> stringResource(R.string.sync_on)
                                SyncReason.SYNC_OFF -> stringResource(R.string.sync_off)
                                SyncReason.NO_ACCOUNT, null -> stringResource(R.string.sync_no_account)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(10.dp))
                        DualButton(stringResource(R.string.sync_request)) { vm.request() }
                    }
                }
            }
            item {
                SettingsCard {
                    accounts.forEachIndexed { index, account ->
                        if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        PremiumSettingItem(
                            title = com.dualphone.app.feature.contacts.accountKindLabel(account.kind) + " " + account.name.orEmpty(),
                            subtitle = if (account.syncEnabled) stringResource(R.string.sync_on) else account.type ?: stringResource(R.string.account_phone),
                            icon = Icons.Filled.Sync,
                            iconTint = Color(0xFF388E3C),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicatesScreen(onBack: () -> Unit, vm: DuplicateViewModel = hiltViewModel()) {
    val hits by vm.hits.collectAsStateWithLifecycle()
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(vm) { vm.messages.collect { context.toast(messageTextStatic(context, it)) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.duplicates_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (hits.isEmpty()) {
                item {
                    EmptyState(stringResource(R.string.duplicates_empty), stringResource(R.string.duplicates_phone))
                }
            } else {
                items(hits.size) { index ->
                    val hit = hits[index]
                    SettingsCard {
                        PremiumSettingItem(
                            title = hit.title,
                            subtitle = if (hit.reason == "phone") stringResource(R.string.duplicates_phone) else stringResource(R.string.duplicates_name),
                            icon = Icons.Filled.Merge,
                            iconTint = Color(0xFF7B1FA2),
                            trailing = {
                                TextButton(onClick = { vm.merge(hit) }) {
                                    Text(stringResource(R.string.action_merge))
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(onBack: () -> Unit, vm: TrashViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(vm) { vm.messages.collect { context.toast(messageTextStatic(context, it)) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.trash_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(stringResource(R.string.trash_limit), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            if (items.isEmpty()) {
                item {
                    EmptyState(stringResource(R.string.trash_empty), stringResource(R.string.trash_limit))
                }
            } else {
                item {
                    DualButton(stringResource(R.string.action_restore)) { vm.restoreAll() }
                }
                item {
                    SettingsCard {
                        items.forEachIndexed { index, contact ->
                            if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            PremiumSettingItem(
                                title = "#${contact.rawId}",
                                subtitle = contact.accountLabel,
                                icon = Icons.Filled.Delete,
                                iconTint = Color(0xFFD32F2F),
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class PinDialogMode { Setup, Manage }

private enum class PinStep { Root, Verify, New, Confirm }

/** Champ à 6 chiffres masqué, partagé par la barrière et le dialogue de code PIN. */
@Composable
private fun PinField(value: String, onValue: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onValue(raw.filter(Char::isDigit).take(6)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Barrière de déverrouillage : exige le code PIN avant d'afficher les réglages de filtrage. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreeningPinGate(
    onBack: () -> Unit,
    onVerify: suspend (String) -> Boolean,
    onUnlocked: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.screening_pin_unlock_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Lock, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.screening_pin_unlock_help),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            PinField(pin, { pin = it; error = false }, stringResource(R.string.screening_pin_unlock_title))
            if (error) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.screening_pin_wrong), color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { scope.launch { if (onVerify(pin)) onUnlocked() else { error = true; pin = "" } } },
                enabled = pin.length == 6,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.screening_unlock)) }
        }
    }
}

/** Définition, modification ou désactivation du code PIN à 6 chiffres. */
@Composable
private fun ScreeningPinDialog(
    mode: PinDialogMode,
    onVerify: suspend (String) -> Boolean,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(if (mode == PinDialogMode.Setup) PinStep.New else PinStep.Root) }
    var pendingChange by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val wrong = stringResource(R.string.screening_pin_wrong)
    val mismatch = stringResource(R.string.screening_pin_mismatch)
    val tooShort = stringResource(R.string.screening_pin_length)

    when (step) {
        PinStep.Root -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.screening_lock_title)) },
            text = {
                Column {
                    TextButton(
                        onClick = { pendingChange = true; error = null; step = PinStep.Verify },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.screening_pin_change)) }
                    TextButton(
                        onClick = { pendingChange = false; error = null; step = PinStep.Verify },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.screening_pin_disable), color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )

        PinStep.Verify -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(if (pendingChange) R.string.screening_pin_change else R.string.screening_pin_disable)) },
            text = {
                Column {
                    PinField(current, { current = it; error = null }, stringResource(R.string.screening_pin_enter_current))
                    error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = current.length == 6,
                    onClick = {
                        scope.launch {
                            when {
                                !onVerify(current) -> { error = wrong; current = "" }
                                pendingChange -> { current = ""; error = null; step = PinStep.New }
                                else -> { onSave(null); onDismiss() }
                            }
                        }
                    },
                ) { Text(stringResource(R.string.action_continue)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )

        PinStep.New -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.screening_pin_set)) },
            text = {
                Column {
                    PinField(newPin, { newPin = it; error = null }, stringResource(R.string.screening_pin_new))
                    error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { if (newPin.length == 6) { error = null; step = PinStep.Confirm } else error = tooShort }) {
                    Text(stringResource(R.string.action_continue))
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )

        PinStep.Confirm -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.screening_pin_confirm)) },
            text = {
                Column {
                    PinField(confirm, { confirm = it; error = null }, stringResource(R.string.screening_pin_confirm))
                    error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
                            confirm.length != 6 -> error = tooShort
                            confirm != newPin -> { error = mismatch; confirm = "" }
                            else -> { onSave(newPin); onDismiss() }
                        }
                    },
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
