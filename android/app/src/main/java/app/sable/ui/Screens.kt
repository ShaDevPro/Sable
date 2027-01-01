package app.sable.ui

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.provider.Telephony
import android.util.Log
import android.widget.Toast
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonPin
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import app.sable.domain.OpenGraphExtractor
import app.sable.domain.OpenGraphMetadata
import app.sable.domain.PhoneExtractor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import app.sable.AppGraph
import app.sable.BuildConfig
import app.sable.LocalGraph
import app.sable.R
import app.sable.ai.AiContextMessage
import app.sable.ai.AiPrompt
import app.sable.ai.AiPromptBuilder
import app.sable.ai.AiTimeoutException
import app.sable.ai.AiTone
import app.sable.ai.AiWritingAction
import app.sable.data.AiSettings
import app.sable.data.BlockPolicy
import app.sable.data.CompanionBridge
import app.sable.data.SharedBlockCache
import app.sable.data.Settings
import app.sable.db.ConversationEntity
import app.sable.db.LabelEntity
import app.sable.db.MessageEntity
import app.sable.db.RuleEntity
import app.sable.db.TemplateEntity
import app.sable.domain.LinkSafety
import app.sable.domain.LocationLinks
import app.sable.domain.MessageCategory
import app.sable.domain.OtpDetector
import app.sable.domain.SmsSegmenter
import app.sable.domain.TemplateRenderer
import app.sable.domain.formatDigits
import app.sable.telephony.CallEntry
import app.sable.telephony.CallHistory
import app.sable.telephony.Phonebook
import app.sable.telephony.Sims
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

private fun <T : ViewModel> factory(create: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <M : ViewModel> create(modelClass: Class<M>): M {
            @Suppress("UNCHECKED_CAST")
            return create() as M
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimpleTop(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
        },
        actions = { actions() },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTop(title: String, number: String, onBack: () -> Unit, actions: @Composable () -> Unit) {
    val context = LocalContext.current
    TopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (number.isNotBlank()) {
                    Modifier.clickable {
                        copy(context, number)
                        Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                    }
                } else Modifier,
            ) {
                ContactAvatar(title, number, size = 36.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (number.isNotBlank() && title != number) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                number,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.copy),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
        },
        actions = {
            if (number.isNotBlank()) {
                IconButton(onClick = {
                    copy(context, number)
                    Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy))
                }
            }
            actions()
        },
    )
}

/** En-tête du menu déroulant de conversation : rappelle le contact consulté. */
@Composable
private fun ChatMenuHeader(title: String, number: String?) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .let { mod ->
                if (!number.isNullOrBlank()) {
                    mod.clickable {
                        copy(context, number)
                        Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                    }
                } else mod
            }
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!number.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    number,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.copy),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

/** Entrée du menu déroulant : pastille d'icône, libellé et sous-titre, estompée si désactivée. */
@Composable
private fun ChatMenuItem(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val contentColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (enabled) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var to by remember { mutableStateOf(graph.composeNumbers) }
    var body by remember { mutableStateOf(graph.composeBody) }
    var broadcast by remember { mutableStateOf(false) }
    var subId by remember { mutableIntStateOf(-1) }
    var scheduledAt by remember { mutableLongStateOf(0L) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingDate by remember { mutableStateOf(LocalDate.now()) }
    var easternDigits by remember { mutableStateOf(false) }
    var attachment by remember { mutableStateOf<Triple<ByteArray, String, String>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showContactSearch by remember { mutableStateOf(false) }
    val sims = remember { Sims.active(context) }
    val snack = remember { SnackbarHostState() }
    val info = SmsSegmenter.analyze(body)
    LaunchedEffect(Unit) {
        graph.composeNumbers = ""
        graph.composeBody = ""
        val settings = graph.settings.get()
        subId = settings.defaultSubId
        easternDigits = settings.easternDigits
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = displayName(context, uri) ?: "file"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) attachment = Triple(bytes, mime, name)
        }
    }
    var pendingShareLocation by remember { mutableStateOf(false) }
    fun insertLocation() {
        scope.launch {
            val location = withContext(Dispatchers.IO) { requestCurrentLocation(context) }
            if (location == null) {
                if (!locationServicesEnabled(context)) {
                    val result = snack.showSnackbar(
                        message = context.getString(R.string.location_disabled),
                        actionLabel = context.getString(R.string.location_enable),
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) openLocationSettings(context)
                } else {
                    snack.showSnackbar(context.getString(R.string.location_unavailable))
                }
                return@launch
            }
            val link = LocationLinks.webUri(location.first, location.second)
            body = if (body.isBlank()) link else body.trimEnd() + "\n" + link
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted && pendingShareLocation) {
            insertLocation()
        } else if (!granted) {
            scope.launch { snack.showSnackbar(context.getString(R.string.location_denied)) }
        }
        pendingShareLocation = false
    }
    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.new_message), onBack) },
        snackbarHost = { SnackbarHost(snack) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = to,
                onValueChange = { to = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.to_hint)) },
                singleLine = true,
            )
            Text(stringResource(R.string.group_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChoiceRow {
                TextButton(
                    onClick = { showContactSearch = true },
                ) { Text(stringResource(R.string.search_contacts)) }
                TextButton(onClick = { pickFile.launch("*/*") }) { Text(stringResource(R.string.attach)) }
                TextButton(onClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        insertLocation()
                    } else {
                        pendingShareLocation = true
                        locationPermission.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                        )
                    }
                }) { Text(stringResource(R.string.location)) }
            }
            attachment?.let { file ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            file.third,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        IconButton(
                            onClick = { attachment = null },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.remove_attachment),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                label = { Text(stringResource(R.string.message_hint)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textDirection = TextDirection.Content,
                    fontFamily = fontFor(body, LocalLayoutDirection.current == LayoutDirection.Rtl),
                ),
            )
            Text(
                stringResource(R.string.segments_line, info.encoding, info.segments, info.remainingInSegment),
                style = MaterialTheme.typography.labelMedium,
            )
            if (info.switchedBecause == "arabic" || info.switchedBecause == "emoji") {
                Text(stringResource(R.string.ucs2_warning), color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodyMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.broadcast), modifier = Modifier.weight(1f))
                Switch(checked = broadcast, onCheckedChange = { broadcast = it })
            }
            Text(stringResource(R.string.broadcast_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.sim_default), style = MaterialTheme.typography.labelMedium)
            ChoiceRow {
                Choice(stringResource(R.string.sim_default), subId < 0) { subId = -1 }
                sims.forEach { sim ->
                    Choice(sim.label, subId == sim.subscriptionId) { subId = sim.subscriptionId }
                }
            }
            Text(stringResource(R.string.schedule), style = MaterialTheme.typography.labelMedium)
            ChoiceRow {
                Choice(stringResource(R.string.schedule_clear), scheduledAt == 0L) { scheduledAt = 0L }
                Choice(stringResource(R.string.schedule_1m), false) { scheduledAt = System.currentTimeMillis() + 60_000 }
                Choice(stringResource(R.string.schedule_1h), false) { scheduledAt = System.currentTimeMillis() + 3_600_000 }
                Choice(stringResource(R.string.schedule_tomorrow), false) {
                    val zone = ZoneId.systemDefault()
                    scheduledAt = LocalDate.now(zone).plusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
                }
                Choice(stringResource(R.string.schedule_custom), false) {
                    val zone = ZoneId.systemDefault()
                    pendingDate = Instant.ofEpochMilli(scheduledAt.takeIf { it > 0 } ?: System.currentTimeMillis())
                        .atZone(zone).toLocalDate()
                    showDatePicker = true
                }
            }
            if (scheduledAt > 0L) {
                Text(
                    stringResource(R.string.schedule_at, formatWhen(context, scheduledAt, easternDigits, Locale.getDefault())),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    val addresses = to.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                    if (addresses.isEmpty()) {
                        error = context.getString(R.string.error_recipient)
                        return@Button
                    }
                    if (body.isBlank() && attachment == null) {
                        error = context.getString(R.string.error_empty)
                        return@Button
                    }
                    error = null
                    scope.launch {
                        val conversationId = runCatching {
                            withContext(Dispatchers.IO) {
                                val file = attachment
                                val sendAt = scheduledAt.takeIf { it > 0 }
                                val messageId = when {
                                    file != null || (addresses.size > 1 && !broadcast) -> graph.messaging.sendMms(
                                        addresses,
                                        body,
                                        subId,
                                        file?.first,
                                        file?.second,
                                        file?.third,
                                    )
                                    broadcast -> {
                                        graph.messaging.broadcast(addresses, body, subId, scheduledAt = sendAt)
                                        0L
                                    }
                                    else -> graph.messaging.queueSms(
                                        addresses,
                                        body,
                                        subId,
                                        null,
                                        immediate = false,
                                        scheduledAt = sendAt,
                                    )
                                }
                                if (broadcast) {
                                    graph.db.conversations().byKey(app.sable.telephony.Addresses.key(listOf(addresses.first())))?.id ?: 0L
                                } else {
                                    graph.db.messages().get(messageId)?.conversationId ?: 0L
                                }
                            }
                        }.getOrElse {
                            error = if (it.message == "too_large") context.getString(R.string.error_too_large) else context.getString(R.string.error_generic)
                            -1L
                        }
                        if (conversationId > 0) onOpen(conversationId) else if (conversationId == 0L) onBack()
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.send)) }
        }
    }
    if (showContactSearch) {
        ContactSearchSheet(
            onDismiss = { showContactSearch = false },
            onSelect = { number ->
                to = if (to.isBlank()) number else "${to.trimEnd()}, $number"
                error = null
                showContactSearch = false
            },
        )
    }
    if (showDatePicker) {
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = pendingDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { millis ->
                        pendingDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                    showTimePicker = true
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.link_cancel)) }
            },
        ) {
            DatePicker(
                state = dateState,
                title = { Text(stringResource(R.string.schedule_pick_date), modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
            )
        }
    }
    if (showTimePicker) {
        val zone = ZoneId.systemDefault()
        val preset = scheduledAt.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(zone) }
        val timeState = rememberTimePickerState(
            initialHour = preset?.hour ?: 9,
            initialMinute = preset?.minute ?: 0,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            shape = RoundedCornerShape(24.dp),
            confirmButton = {
                Button(onClick = {
                    scheduledAt = pendingDate.atTime(timeState.hour, timeState.minute)
                        .atZone(zone).toInstant().toEpochMilli()
                    showTimePicker = false
                }, shape = RoundedCornerShape(12.dp)) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.link_cancel)) }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.schedule_pick_time), fontWeight = FontWeight.Bold)
                }
            },
            text = { TimePicker(state = timeState) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactSearchSheet(onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    var contactsPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<ContactSuggestion>()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        contactsPermission = granted
    }

    LaunchedEffect(contactsPermission) {
        if (contactsPermission) {
            delay(150)
            focusRequester.requestFocus()
        }
    }
    LaunchedEffect(contactsPermission, query) {
        val searchTerm = query.trim()
        if (!contactsPermission || searchTerm.isBlank()) {
            results = emptyList()
            searching = false
            searchError = null
            return@LaunchedEffect
        }
        searchError = null
        results = emptyList()
        searching = true
        delay(200)
        results = try {
            withContext(Dispatchers.IO) { searchContacts(context, searchTerm) }
        } catch (_: SecurityException) {
            searchError = context.getString(R.string.contacts_permission_denied)
            emptyList()
        } finally {
            searching = false
        }
    }

    SableModalSheet(
        title = stringResource(R.string.search_contacts),
        icon = Icons.Filled.Search,
        scrollable = false,
        onDismiss = onDismiss,
    ) {
        if (!contactsPermission) {
            SheetSectionCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.contacts_permission_denied),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.contacts_permission_action))
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                placeholder = { Text(stringResource(R.string.contact_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(18.dp))
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
            )
            when {
                searchError != null -> Text(searchError.orEmpty(), color = MaterialTheme.colorScheme.error)
                searching -> LinearProgressIndicator(Modifier.fillMaxWidth())
                query.isBlank() -> Text(
                    stringResource(R.string.contact_search_prompt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                results.isEmpty() -> Text(
                    stringResource(R.string.contact_search_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(results, key = { it.number }) { contact ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { onSelect(contact.number) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ContactAvatar(contact.name, contact.number, size = 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        contact.name.ifBlank { contact.number },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (contact.name.isNotBlank()) {
                                        Text(
                                            contact.number,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun ChoiceRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

class ChatViewModel(private val graph: AppGraph, private val conversationId: Long) : ViewModel() {
    val conversation = graph.db.conversations().observe(conversationId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val messages = graph.messaging.messages(conversationId).cachedIn(viewModelScope)
    var replyTo by mutableStateOf<MessageEntity?>(null)

    fun send(
        body: String,
        subId: Int,
        scheduledAt: Long? = null,
        attachment: Triple<ByteArray, String, String>? = null,
        respectContactSim: Boolean = true,
        onQueuedSms: (Long) -> Unit = {},
    ) = viewModelScope.launch(Dispatchers.IO) {
        val conversation = graph.db.conversations().get(conversationId) ?: return@launch
        val addresses = graph.db.participants().forConversation(conversationId).map { it.address }.ifEmpty {
            conversation.addressKey.split("|")
        }
        val effectiveSubId = if (respectContactSim) {
            val contactId = if (!conversation.isGroup && addresses.size == 1) {
                Phonebook.contactId(graph.app, addresses.first())
            } else null
            val sharedSim = contactId?.let { CompanionBridge.readContactSim(graph.app, it) }
            if (sharedSim?.providerAvailable == true && sharedSim.found) {
                sharedSim.subscriptionId ?: -1
            } else subId
        } else subId
        val reply = replyTo?.id
        replyTo = null
        if (attachment != null || conversation.isGroup || addresses.size > 1) {
            graph.messaging.sendMms(addresses, body, effectiveSubId, attachment?.first, attachment?.second, attachment?.third)
        } else {
            val messageId = graph.messaging.queueSms(
                addresses,
                body,
                effectiveSubId,
                reply,
                immediate = false,
                scheduledAt = scheduledAt,
            )
            withContext(Dispatchers.Main) { onQueuedSms(messageId) }
        }
        graph.db.conversations().setDraft(conversationId, "")
    }

    init {
        viewModelScope.launch(Dispatchers.IO) { graph.messaging.markRead(conversationId) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(id: Long, onBack: () -> Unit, onOpenAiSettings: () -> Unit) {
    LaunchedEffect(id) {
        if (id <= 0L) onBack()
    }
    val graph = LocalGraph.current
    val context = LocalContext.current
    val vm: ChatViewModel = viewModel(key = "chat-$id", factory = factory { ChatViewModel(graph, id) })
    val conversation by vm.conversation.collectAsState()
    val paging = vm.messages.collectAsLazyPagingItems()
    val messagesListState = rememberLazyListState()
    val newestMessageId = if (paging.itemCount > 0) paging.peek(0)?.id else null
    var previousNewestMessageId by rememberSaveable(id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(newestMessageId, paging.itemCount) {
        if (newestMessageId != null && newestMessageId != previousNewestMessageId) {
            val wasInitialized = previousNewestMessageId != null
            previousNewestMessageId = newestMessageId
            if (wasInitialized && messagesListState.firstVisibleItemIndex <= 2 && !messagesListState.isScrollInProgress) {
                messagesListState.scrollToItem(0)
            }
        }
    }
    val settings by graph.settings.flow.collectAsState(initial = Settings())
    var draft by remember { mutableStateOf("") }
    var loadedDraft by remember { mutableStateOf(false) }
    var unlocked by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<MessageEntity?>(null) }
    var detailsMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var link by remember { mutableStateOf<String?>(null) }
    var showTemplates by remember { mutableStateOf(false) }
    var showConversationSettings by remember { mutableStateOf(false) }
    var showAiAssistant by remember { mutableStateOf(false) }
    var initialAiAction by remember { mutableStateOf<AiWritingAction?>(null) }
    var securityCheckMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var translations by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var translatingIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var smartReplies by remember { mutableStateOf<List<String>>(emptyList()) }
    var loadingSmartReplies by remember { mutableStateOf(false) }
    var attachment by remember { mutableStateOf<Triple<ByteArray, String, String>?>(null) }
    var scheduledAt by remember { mutableLongStateOf(0L) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var selectedSubIdOverride by remember { mutableIntStateOf(-99) }
    val activeSims = remember { Sims.active(context) }
    val aiSettings by graph.aiSettings.flow.collectAsState(initial = AiSettings())
    val aiConfigured = aiSettings.cloudEnabled
    var overflowExpanded by remember { mutableStateOf(false) }
    var showLabels by remember { mutableStateOf(false) }
    var showCallLog by remember { mutableStateOf(false) }
    var callEntries by remember { mutableStateOf<List<CallEntry>>(emptyList()) }
    val callLogPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showCallLog = true
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = displayName(context, uri) ?: "file"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) attachment = Triple(bytes, mime, name)
        }
    }
    val templates by graph.db.templates().forAddress(conversation?.addressKey?.substringBefore("|").orEmpty()).collectAsState(initial = emptyList())
    val labels by graph.db.labels().observe().collectAsState(initial = emptyList())
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val conv = conversation
    val locked = conv?.privateLocked == true && !unlocked
    var pendingShareLocation by remember { mutableStateOf(false) }
    fun shareLocation() {
        scope.launch {
            val location = withContext(Dispatchers.IO) { requestCurrentLocation(context) }
            if (location == null) {
                if (!locationServicesEnabled(context)) {
                    val result = snack.showSnackbar(
                        message = context.getString(R.string.location_disabled),
                        actionLabel = context.getString(R.string.location_enable),
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) openLocationSettings(context)
                } else {
                    snack.showSnackbar(context.getString(R.string.location_unavailable))
                }
                return@launch
            }
            val link = LocationLinks.webUri(location.first, location.second)
            draft = if (draft.isBlank()) link else draft.trimEnd() + "\n" + link
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted && pendingShareLocation) {
            shareLocation()
        } else if (!granted) {
            scope.launch { snack.showSnackbar(context.getString(R.string.location_denied)) }
        }
        pendingShareLocation = false
    }
    fun requestShareLocation() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            shareLocation()
        } else {
            pendingShareLocation = true
            locationPermission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }
    fun sendDraft() {
        if (draft.isBlank() && attachment == null) return
        val text = draft
        val file = attachment
        val whenMs = scheduledAt.takeIf { it > 0L }
        val explicitSim = selectedSubIdOverride != -99
        val subToUse = if (explicitSim) selectedSubIdOverride else (conv?.subscriptionId ?: -1)
        draft = ""
        attachment = null
        scheduledAt = 0L
        vm.send(
            body = text,
            subId = subToUse,
            scheduledAt = whenMs,
            attachment = file,
            respectContactSim = !explicitSim,
            onQueuedSms = { messageId ->
                if (whenMs == null && settings.undoSeconds > 0 && conv?.isGroup != true) {
                    scope.launch {
                        snack.currentSnackbarData?.dismiss()
                        val res = snack.showSnackbar(
                            message = context.getString(R.string.undo_banner),
                            actionLabel = context.getString(R.string.undo_send),
                            duration = SnackbarDuration.Short,
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            withContext(Dispatchers.IO) { graph.messaging.cancelQueued(messageId) }
                            if (draft.isBlank()) draft = text
                        }
                    }
                }
            },
        )
    }
    fun triggerSmartReplies() {
        if (loadingSmartReplies || conv == null || !aiConfigured) return
        loadingSmartReplies = true
        scope.launch {
            try {
                val recentMessages = withContext(Dispatchers.IO) {
                    graph.db.messages().forConversation(id)
                        .sortedWith(compareBy<MessageEntity> { it.timestamp }.thenBy { it.id })
                        .takeLast(4)
                        .map { msg ->
                            val text = graph.messaging.reveal(msg)
                            AiContextMessage(
                                role = if (isOutgoingMessage(msg)) context.getString(R.string.you) else "Contact",
                                text = text,
                                sensitive = OtpDetector.detect(msg.address, text) != null,
                            )
                        }
                }
                val prompt = AiPromptBuilder.buildSmartReplies(recentMessages, Locale.getDefault().displayLanguage)
                val raw = graph.ai.complete(prompt)
                val lines = raw.lines()
                    .map { it.replace(Regex("""^\s*(\d+[\.\)]|-|\*)\s*"""), "").replace("\"", "").trim() }
                    .filter { it.isNotBlank() && !it.startsWith("{") && it.length <= 80 }
                    .take(3)
                smartReplies = lines
            } catch (_: Exception) {
                smartReplies = emptyList()
            } finally {
                loadingSmartReplies = false
            }
        }
    }
    DisposableEffect(conv?.privateLocked) {
        val window = (context as? Activity)?.window
        if (conv?.privateLocked == true) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LaunchedEffect(conv?.draft, loadedDraft) {
        if (!loadedDraft && conv != null) {
            draft = conv.draft
            loadedDraft = true
        }
    }
    LaunchedEffect(draft, loadedDraft) {
        if (!loadedDraft) return@LaunchedEffect
        delay(400)
        graph.db.conversations().setDraft(id, draft)
    }
    LaunchedEffect(conv?.privateLocked) {
        if (conv?.privateLocked == true && !unlocked) {
            unlockPrivate(context, { unlocked = true }, {})
        }
    }
    LaunchedEffect(showCallLog, conv?.addressKey) {
        if (showCallLog) {
            val number = conv?.addressKey?.substringBefore("|").orEmpty()
            callEntries = withContext(Dispatchers.IO) { CallHistory.recent(context, number) }
        }
    }
    Scaffold(
        topBar = {
            ChatTop(
                title = conv?.title ?: stringResource(R.string.inbox_title),
                number = if (conv?.isGroup == true) "" else conv?.addressKey?.substringBefore('|').orEmpty(),
                onBack = onBack,
            ) {
                Box {
                    IconButton(onClick = { overflowExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.conversation_options))
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                        shape = RoundedCornerShape(22.dp),
                        containerColor = MaterialTheme.colorScheme.surface,
                        shadowElevation = 10.dp,
                        modifier = Modifier.width(292.dp),
                    ) {
                        ChatMenuHeader(
                            title = conv?.title ?: stringResource(R.string.inbox_title),
                            number = if (conv?.isGroup == true) null else conv?.addressKey?.substringBefore('|')?.takeIf { it.isNotBlank() },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        ChatMenuItem(
                            icon = Icons.Filled.Settings,
                            label = stringResource(R.string.conversation_settings),
                            subtitle = stringResource(R.string.conversation_settings_sub),
                            enabled = conv != null,
                        ) {
                            overflowExpanded = false
                            showConversationSettings = true
                        }
                        ChatMenuItem(
                            icon = Icons.AutoMirrored.Filled.Message,
                            label = stringResource(R.string.templates),
                            subtitle = stringResource(R.string.conversation_templates_sub),
                        ) {
                            overflowExpanded = false
                            showTemplates = true
                        }
                        ChatMenuItem(
                            icon = Icons.Filled.Summarize,
                            label = stringResource(R.string.ai_action_summarize),
                            subtitle = stringResource(R.string.conversation_summarize_sub),
                            enabled = conv != null && aiConfigured,
                        ) {
                            overflowExpanded = false
                            initialAiAction = AiWritingAction.SUMMARIZE
                            showAiAssistant = true
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        ChatMenuItem(
                            icon = Icons.Filled.History,
                            label = stringResource(R.string.call_log_title),
                            subtitle = stringResource(R.string.conversation_call_log_sub),
                            enabled = conv != null && conv?.isGroup != true,
                        ) {
                            overflowExpanded = false
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
                                showCallLog = true
                            } else {
                                callLogPermission.launch(Manifest.permission.READ_CALL_LOG)
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (!locked) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    vm.replyTo?.let { quoted ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.quoted) + " · " + graph.messaging.reveal(quoted).take(80),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(
                                    onClick = { vm.replyTo = null },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    attachment?.let { file ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    file.third,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(onClick = { attachment = null }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.remove_attachment), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    if (scheduledAt > 0L) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    stringResource(R.string.schedule_at, formatWhen(context, scheduledAt, settings.easternDigits, Locale.getDefault())),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(onClick = { scheduledAt = 0L }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    if (smartReplies.isNotEmpty() || loadingSmartReplies) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (loadingSmartReplies) {
                                AssistChip(
                                    onClick = {},
                                    label = { Text(stringResource(R.string.ai_generating)) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                )
                            } else {
                                smartReplies.forEach { reply ->
                                    SuggestionChip(
                                        onClick = {
                                            draft = reply
                                            smartReplies = emptyList()
                                        },
                                        label = { Text(reply, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        colors = SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        ),
                                    )
                                }
                                IconButton(
                                    onClick = { smartReplies = emptyList() },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    } else if (draft.isEmpty() && attachment == null && (aiConfigured || conv?.isGroup != true || activeSims.size >= 2)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (aiConfigured) {
                                AssistChip(
                                    onClick = { triggerSmartReplies() },
                                    label = { Text(stringResource(R.string.ai_smart_replies_chip), style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                )
                            }
                            if (conv?.isGroup != true) {
                                AssistChip(
                                    onClick = { requestShareLocation() },
                                    label = { Text(stringResource(R.string.share_location), style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                )
                            }
                            if (activeSims.size >= 2) {
                                val displayedSub = if (selectedSubIdOverride != -99) selectedSubIdOverride else (conv?.subscriptionId ?: -1)
                                val currentSim = activeSims.firstOrNull { it.subscriptionId == displayedSub }
                                val chipLabel = currentSim?.let { stringResource(R.string.sim_badge, it.slot + 1) } ?: stringResource(R.string.sim_default)
                                AssistChip(
                                    onClick = {
                                        val cycle = listOf(-1) + activeSims.map { it.subscriptionId }
                                        val curIdx = cycle.indexOf(displayedSub)
                                        selectedSubIdOverride = cycle[(curIdx + 1) % cycle.size]
                                    },
                                    label = { Text(chipLabel, style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = {
                                        Icon(Icons.Filled.SimCard, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                )
                            }
                        }
                    }
                    val info = SmsSegmenter.analyze(draft)
                    if (draft.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Text(
                                stringResource(R.string.segments_line, info.encoding, info.segments, info.remainingInSegment),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 1.dp,
                    ) {
                        val canSend = draft.isNotBlank() || attachment != null
                        val canSchedule = attachment == null && conv?.isGroup != true
                        var showComposerActions by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box {
                                val hasActiveAction = attachment != null || scheduledAt > 0L
                                IconButton(
                                    onClick = { showComposerActions = true },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        contentDescription = stringResource(R.string.message_options_title),
                                        tint = if (hasActiveAction) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = showComposerActions,
                                    onDismissRequest = { showComposerActions = false },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    tonalElevation = 4.dp,
                                    shadowElevation = 6.dp,
                                ) {
                                    ComposerMenuAction(
                                        icon = Icons.Filled.AutoAwesome,
                                        label = stringResource(R.string.ai_assistant_title),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        onClick = {
                                            showComposerActions = false
                                            initialAiAction = null
                                            showAiAssistant = true
                                        },
                                    )
                                    ComposerMenuAction(
                                        icon = Icons.Filled.AttachFile,
                                        label = stringResource(R.string.attach),
                                        containerColor = if (attachment != null) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.secondaryContainer,
                                        iconTint = if (attachment != null) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSecondaryContainer,
                                        onClick = {
                                            showComposerActions = false
                                            scheduledAt = 0L
                                            pickFile.launch("*/*")
                                        },
                                    )
                                    ComposerMenuAction(
                                        icon = Icons.Filled.Schedule,
                                        label = stringResource(R.string.schedule),
                                        enabled = canSchedule,
                                        containerColor = if (scheduledAt > 0L) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.tertiaryContainer,
                                        iconTint = if (scheduledAt > 0L) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onTertiaryContainer,
                                        onClick = {
                                            showComposerActions = false
                                            showScheduleDialog = true
                                        },
                                    )
                                }
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp, vertical = 8.dp)
                                    .heightIn(max = 112.dp),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textDirection = TextDirection.Content,
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                                maxLines = 5,
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (draft.isEmpty()) {
                                            Text(
                                                stringResource(R.string.message_hint),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                            )
                            IconButton(
                                onClick = { sendDraft() },
                                enabled = canSend,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canSend) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    ),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.send),
                                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (conv == null) {
            Box(Modifier.fillMaxSize().padding(padding))
        } else if (locked) {
            Column(Modifier.fillMaxSize().padding(padding).padding(28.dp), verticalArrangement = Arrangement.Center) {
                Text(stringResource(R.string.private_hidden), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { unlockPrivate(context, { unlocked = true }, {}) }) {
                    Text(stringResource(R.string.private_unlock_title))
                }
            }
        } else {
            LazyColumn(
                state = messagesListState,
                modifier = Modifier.fillMaxSize().padding(padding),
                reverseLayout = true,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(count = paging.itemCount, key = { index -> paging.peek(index)?.id ?: index.toLong() }) { index ->
                    val message = paging[index] ?: return@items
                    if (message.status == "reaction") return@items
                    val older = (index + 1 until paging.itemCount)
                        .asSequence()
                        .mapNotNull { paging.peek(it) }
                        .firstOrNull { it.status != "reaction" }
                    val showDayHeader = older == null || dayOf(older.timestamp) != dayOf(message.timestamp)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (showDayHeader) {
                            Text(
                                formatDayLabel(context, message.timestamp, settings.easternDigits, Locale.getDefault()),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        MessageBubble(
                            graph,
                            message,
                            settings.easternDigits,
                            conv,
                            translation = translations[message.id],
                            translationPending = message.id in translatingIds,
                        ) { menuFor = message }
                    }
                }
            }
        }
    }
    if (showScheduleDialog) {
        val zone = ZoneId.systemDefault()
        SableModalSheet(
            title = stringResource(R.string.schedule),
            icon = Icons.Filled.Schedule,
            onDismiss = { showScheduleDialog = false },
        ) {
            SheetSectionCard {
                val options = listOf(
                    Triple(Icons.AutoMirrored.Filled.Send, stringResource(R.string.schedule_clear), 0L),
                    Triple(Icons.Filled.Timer, stringResource(R.string.schedule_1m), System.currentTimeMillis() + 60_000L),
                    Triple(Icons.Filled.Schedule, stringResource(R.string.schedule_1h), System.currentTimeMillis() + 3_600_000L),
                    Triple(
                        Icons.Filled.Schedule,
                        stringResource(R.string.schedule_tomorrow),
                        LocalDate.now(zone).plusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
                    ),
                )
                options.forEachIndexed { idx, (optIcon, label, targetMs) ->
                    SheetActionRow(
                        icon = optIcon,
                        label = label,
                        active = (targetMs == 0L && scheduledAt == 0L),
                        onClick = {
                            scheduledAt = targetMs
                            showScheduleDialog = false
                        },
                    )
                    if (idx < options.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    }
                }
            }
        }
    }
    if (showConversationSettings && conv != null) {
        SableModalSheet(
            title = stringResource(R.string.conversation_settings),
            subtitle = conv.title,
            icon = Icons.Filled.Settings,
            onDismiss = { showConversationSettings = false },
        ) {
            ConversationTools(
                conv,
                graph,
                context,
                onLabels = {
                    showConversationSettings = false
                    showLabels = true
                },
            )
        }
    }
    if (showTemplates) {
        SableModalSheet(
            title = stringResource(R.string.templates),
            icon = Icons.AutoMirrored.Filled.Message,
            onDismiss = { showTemplates = false },
        ) {
            if (templates.isEmpty()) {
                SheetSectionCard {
                    Text(
                        stringResource(R.string.templates_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                SheetSectionCard {
                    templates.forEachIndexed { idx, template ->
                        val rendered = TemplateRenderer.render(template.body, conv?.title.orEmpty())
                        SheetActionRow(
                            icon = Icons.Filled.FormatQuote,
                            label = template.title,
                            subtitle = rendered,
                            onClick = {
                                draft = rendered
                                showTemplates = false
                            },
                        )
                        if (idx < templates.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        }
                    }
                }
            }
        }
    }
    if (showLabels) {
        LabelAssignDialog(labels, id, graph) { showLabels = false }
    }
    if (showAiAssistant && conv != null) {
        AiAssistDialog(
            graph = graph,
            conversation = conv,
            draft = draft,
            initialAction = initialAiAction,
            onDismiss = {
                showAiAssistant = false
                initialAiAction = null
            },
            onOpenSettings = onOpenAiSettings,
            onUseDraft = { draft = it },
        )
    }
    menuFor?.let { message ->
        val revealed = graph.messaging.reveal(message)
        val menuOtp = if (!isOutgoingMessage(message)) OtpDetector.detect(message.address, revealed) else null
        val urls = remember(message.id, revealed) { LinkSafety.urls(revealed) }
        val extractedPhones = remember(message.id, revealed) { PhoneExtractor.numbers(revealed) }
        val senderNumber = message.address.trim().takeIf { it.isNotBlank() }
        SableModalSheet(
            title = stringResource(R.string.message_options_title),
            subtitle = "${formatWhen(context, message.timestamp, settings.easternDigits, Locale.getDefault())} · ${plainStatus(context, message.status)}",
            icon = Icons.AutoMirrored.Filled.Message,
            onDismiss = { menuFor = null },
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("👍", "❤️", "😂", "😮", "😢", "😡").forEach { emoji ->
                        val selectedReaction = message.reactionEmoji == emoji
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selectedReaction) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent,
                                )
                                .clickable {
                                    scope.launch(Dispatchers.IO) {
                                        graph.messaging.reactToMessage(message.id, emoji)
                                    }
                                    menuFor = null
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            }
            if (revealed.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = revealed,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
            if (menuOtp != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SheetActionRow(
                        icon = Icons.Filled.ContentCopy,
                        label = stringResource(R.string.copy_code_value, menuOtp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { copy(context, menuOtp); menuFor = null },
                    )
                }
            }
            SheetSectionCard {
                SheetActionRow(Icons.Filled.ContentCopy, stringResource(R.string.copy)) {
                    copy(context, revealed); menuFor = null
                }
                if (senderNumber != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(Icons.Filled.ContentCopy, "${stringResource(R.string.copy)} · $senderNumber") {
                        copy(context, senderNumber)
                        Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                        menuFor = null
                    }
                }
                extractedPhones.filter { it != senderNumber }.forEach { phoneNum ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(Icons.Filled.ContentCopy, "${stringResource(R.string.copy)} · $phoneNum") {
                        copy(context, phoneNum)
                        Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                        menuFor = null
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                SheetActionRow(Icons.Filled.FormatQuote, stringResource(R.string.quote)) {
                    vm.replyTo = message; menuFor = null
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                SheetActionRow(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.forward)) {
                    graph.composeBody = revealed
                    graph.intents.value++
                    menuFor = null
                    onBack()
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                SheetActionRow(Icons.Filled.Share, stringResource(R.string.share)) {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, revealed), null))
                    menuFor = null
                }
            }
            SheetSectionCard {
                SheetActionRow(
                    icon = Icons.Filled.Star,
                    label = stringResource(R.string.star),
                    tint = if (message.starred) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurface,
                    active = message.starred,
                ) {
                    scope.launch(Dispatchers.IO) { graph.db.messages().update(message.copy(starred = !message.starred, pinned = message.pinned)) }
                    menuFor = null
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                SheetActionRow(
                    icon = Icons.Filled.PushPin,
                    label = if (message.pinned) stringResource(R.string.unpin) else stringResource(R.string.pin),
                    tint = if (message.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    active = message.pinned,
                ) {
                    scope.launch(Dispatchers.IO) { graph.db.messages().update(message.copy(pinned = !message.pinned)) }
                    menuFor = null
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                SheetActionRow(Icons.Filled.Notifications, stringResource(R.string.remind)) {
                    scope.launch(Dispatchers.IO) { graph.messaging.remind(message.id, System.currentTimeMillis() + 3_600_000) }
                    menuFor = null
                }
                if (message.status == "failed") {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(Icons.Filled.Refresh, stringResource(R.string.resend), tint = MaterialTheme.colorScheme.primary) {
                        scope.launch(Dispatchers.IO) { graph.messaging.resend(message.id) }
                        menuFor = null
                    }
                }
                if (message.status == "queued" || message.status == "scheduled") {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(Icons.Filled.Close, stringResource(R.string.cancel_send), tint = MaterialTheme.colorScheme.error) {
                        scope.launch(Dispatchers.IO) { graph.messaging.cancelQueued(message.id) }
                        menuFor = null
                    }
                }
                if (message.status == "download") {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(Icons.Filled.Download, stringResource(R.string.download_mms), tint = MaterialTheme.colorScheme.primary) {
                        scope.launch(Dispatchers.IO) { graph.messaging.downloadMms(message.id) }
                        menuFor = null
                    }
                }
            }
            SheetSectionCard {
                SheetActionRow(Icons.Filled.Info, stringResource(R.string.details)) {
                    detailsMessage = message
                    menuFor = null
                }
                if (aiConfigured) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(
                        icon = Icons.Filled.Shield,
                        label = stringResource(R.string.ai_security_check),
                        tint = MaterialTheme.colorScheme.primary,
                    ) {
                        securityCheckMessage = message
                        menuFor = null
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(
                        icon = Icons.Filled.Translate,
                        label = stringResource(
                            if (message.id in translatingIds) R.string.ai_translating else R.string.ai_action_translate,
                        ),
                        tint = MaterialTheme.colorScheme.primary,
                    ) {
                        val messageId = message.id
                        menuFor = null
                        if (messageId !in translatingIds) {
                            translatingIds = translatingIds + messageId
                            scope.launch {
                                val text = withContext(Dispatchers.IO) { graph.messaging.reveal(message) }
                                val result = if (text.isBlank()) {
                                    null
                                } else {
                                    runCatching {
                                        graph.ai.complete(
                                            AiPromptBuilder.buildMessageTranslation(text, Locale.getDefault().displayLanguage),
                                        )
                                    }.getOrNull()
                                }
                                if (!result.isNullOrBlank()) {
                                    translations = translations + (messageId to result.trim())
                                }
                                translatingIds = translatingIds - messageId
                            }
                        }
                    }
                }
                urls.forEach { url ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(
                        icon = Icons.Filled.Link,
                        label = url,
                        tint = MaterialTheme.colorScheme.tertiary,
                    ) {
                        link = url
                        menuFor = null
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SheetActionRow(
                    icon = Icons.Filled.Delete,
                    label = stringResource(R.string.delete),
                    tint = MaterialTheme.colorScheme.error,
                ) {
                    scope.launch(Dispatchers.IO) { graph.messaging.deleteMessage(message.id) }
                    menuFor = null
                }
            }
        }
    }
    detailsMessage?.let { msg ->
        val slot = activeSims.firstOrNull { it.subscriptionId == msg.subscriptionId }
        val simText = slot?.label ?: if (msg.subscriptionId >= 0) stringResource(R.string.sim_badge, msg.subscriptionId) else stringResource(R.string.sim_default)
        SableModalSheet(
            title = stringResource(R.string.details),
            icon = Icons.Filled.Info,
            onDismiss = { detailsMessage = null },
        ) {
            SheetSectionCard {
                SheetActionRow(
                    icon = Icons.Filled.CheckCircle,
                    label = stringResource(R.string.detail_status),
                    subtitle = plainStatus(context, msg.status),
                    enabled = false,
                    onClick = {},
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                SheetActionRow(
                    icon = Icons.Filled.Schedule,
                    label = stringResource(R.string.detail_date),
                    subtitle = formatWhen(context, msg.timestamp, settings.easternDigits, Locale.getDefault()),
                    enabled = false,
                    onClick = {},
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                SheetActionRow(
                    icon = Icons.Filled.SimCard,
                    label = stringResource(R.string.detail_sim),
                    subtitle = simText,
                    enabled = false,
                    onClick = {},
                )
            }
        }
    }
    if (showCallLog) {
        val grantedNow = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        SableModalSheet(
            title = stringResource(R.string.call_log_title),
            subtitle = conv?.title,
            icon = Icons.Filled.History,
            scrollable = false,
            onDismiss = { showCallLog = false },
        ) {
            when {
                !grantedNow -> SheetSectionCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            stringResource(R.string.call_log_permission),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { callLogPermission.launch(Manifest.permission.READ_CALL_LOG) },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.call_log_grant))
                        }
                    }
                }
                callEntries.isEmpty() -> SheetSectionCard {
                    Text(
                        stringResource(R.string.call_log_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                else -> LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(callEntries) { entry ->
                        val outgoing = entry.type == android.provider.CallLog.Calls.OUTGOING_TYPE
                        val missed = entry.type == android.provider.CallLog.Calls.MISSED_TYPE || entry.type == android.provider.CallLog.Calls.REJECTED_TYPE
                        val label = when {
                            outgoing -> stringResource(R.string.call_outgoing)
                            missed -> stringResource(R.string.call_missed)
                            else -> stringResource(R.string.call_incoming)
                        }
                        val tint = when {
                            missed -> MaterialTheme.colorScheme.error
                            outgoing -> MaterialTheme.colorScheme.primary
                            else -> Color(0xFF2E7D32)
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(tint.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(
                                        formatWhen(context, entry.date, settings.easternDigits, Locale.getDefault()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (entry.durationSec > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        Text(
                                            "${entry.durationSec / 60}:${(entry.durationSec % 60).toString().padStart(2, '0')}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    link?.let { url ->
        val verdict = LinkSafety.inspect(url)
        AlertDialog(
            onDismissRequest = { link = null },
            shape = RoundedCornerShape(24.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(22.dp))
                }
            },
            title = { Text(stringResource(R.string.link_warning_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            verdict.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    Text(
                        stringResource(R.string.link_warning_body, verdict.reasons.joinToString().ifBlank { url }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(verdict.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        link = null
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text(stringResource(R.string.link_open)) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (settings.linkExpand && verdict.shortener) {
                        TextButton(onClick = {
                            scope.launch {
                                val expanded = expandShort(url)
                                link = expanded
                            }
                        }) { Text(stringResource(R.string.link_expand)) }
                    }
                    TextButton(onClick = { link = null }) { Text(stringResource(R.string.link_cancel)) }
                }
            },
        )
    }
    securityCheckMessage?.let { secMsg ->
        SecurityCheckDialog(
            graph = graph,
            message = secMsg,
            onDismiss = { securityCheckMessage = null },
            onOpenSettings = onOpenAiSettings,
        )
    }
    snack.hashCode()
}

private fun aiErrorMessage(context: Context, error: Exception): String = when {
    error is AiTimeoutException -> context.getString(R.string.ai_request_timeout)
    error.message == "ai_backend_not_configured" ->
        context.getString(R.string.ai_backend_not_configured)
    error.message == "ai_rate_limited" -> context.getString(R.string.ai_rate_limited)
    error.message == "ai_unavailable" || error.message == "ai_network_error" ->
        context.getString(R.string.ai_backend_unavailable)
    else -> context.getString(R.string.ai_error_generic)
}

private fun toneLabel(tone: AiTone): Int = when (tone) {
    AiTone.NATURAL -> R.string.ai_tone_natural
    AiTone.PROFESSIONAL -> R.string.ai_tone_professional
    AiTone.FRIENDLY -> R.string.ai_tone_friendly
    AiTone.CONCISE -> R.string.ai_tone_concise
    AiTone.POLITE -> R.string.ai_tone_polite
}

@Composable
private fun AiAssistDialog(
    graph: AppGraph,
    conversation: ConversationEntity,
    draft: String,
    initialAction: AiWritingAction? = null,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onUseDraft: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by graph.aiSettings.flow.collectAsState(initial = AiSettings())
    val configured = settings.cloudEnabled
    val isRestricted = conversation.privateLocked || conversation.spam ||
        conversation.category == MessageCategory.OTP.name ||
        conversation.categoryOverride == MessageCategory.OTP.name

    var selectedTone by remember { mutableStateOf(AiTone.NATURAL) }
    var customInstruction by remember { mutableStateOf("") }
    var generatedText by remember { mutableStateOf("") }
    var isStreaming by remember { mutableStateOf(false) }
    var showingPreview by remember { mutableStateOf(initialAction != null) }
    var currentAction by remember { mutableStateOf<AiWritingAction?>(initialAction) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var generationJob by remember { mutableStateOf<Job?>(null) }

    fun generate(action: AiWritingAction, instruction: String? = null) {
        if (isStreaming || !configured || isRestricted) return
        isStreaming = true
        showingPreview = true
        generatedText = ""
        errorMessage = null
        currentAction = action
        generationJob?.cancel()
        generationJob = scope.launch {
            try {
                val recentMessages = withContext(Dispatchers.IO) {
                    graph.db.messages().forConversation(conversation.id)
                        .sortedWith(compareBy<MessageEntity> { it.timestamp }.thenBy { it.id })
                        .takeLast(5)
                        .map { message ->
                            val text = graph.messaging.reveal(message)
                            AiContextMessage(
                                role = if (isOutgoingMessage(message)) context.getString(R.string.you) else "Contact",
                                text = text,
                                sensitive = OtpDetector.detect(message.address, text) != null,
                            )
                        }
                }
                val draftSensitive = OtpDetector.detect(
                    conversation.addressKey.substringBefore('|'),
                    draft,
                ) != null
                val prompt = AiPromptBuilder.build(
                    action = action,
                    draft = draft,
                    history = recentMessages,
                    language = Locale.getDefault().displayLanguage,
                    draftSensitive = draftSensitive,
                    tone = selectedTone,
                    customInstruction = instruction,
                )
                val fullResult = graph.ai.completeStream(
                    prompt = prompt,
                    onChunk = { chunk ->
                        generatedText += chunk
                    },
                )
                if (generatedText.isBlank()) {
                    generatedText = fullResult
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                errorMessage = aiErrorMessage(context, error)
            } finally {
                isStreaming = false
            }
        }
    }

    var initialTriggered by remember(initialAction) { mutableStateOf(false) }
    LaunchedEffect(initialAction, configured, isRestricted) {
        if (initialAction != null && configured && !isRestricted && !initialTriggered) {
            initialTriggered = true
            generate(initialAction)
        }
    }

    SableModalSheet(
        title = stringResource(if (showingPreview) R.string.ai_preview_title else R.string.ai_assistant_title),
        subtitle = null,
        icon = Icons.Filled.AutoAwesome,
        onDismiss = {
            generationJob?.cancel()
            onDismiss()
        },
    ) {
        if (!configured) {
            SheetSectionCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.ai_setup_required), style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = { onDismiss(); onOpenSettings() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.ai_open_settings))
                    }
                }
            }
        } else if (isRestricted) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(R.string.ai_restricted_conversation),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else if (!showingPreview) {
            Text(
                stringResource(R.string.ai_tone_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiTone.entries.forEach { tone ->
                    val isSelected = tone == selectedTone
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedTone = tone },
                    ) {
                        Text(
                            stringResource(toneLabel(tone)),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            SheetSectionCard {
                SheetActionRow(Icons.Filled.Reply, stringResource(R.string.ai_action_reply), tint = MaterialTheme.colorScheme.primary) {
                    generate(AiWritingAction.REPLY)
                }
                if (draft.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(Icons.Filled.AutoFixHigh, stringResource(R.string.ai_action_improve)) {
                        generate(AiWritingAction.IMPROVE)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(Icons.Filled.Compress, stringResource(R.string.ai_action_shorten)) {
                        generate(AiWritingAction.SHORTEN)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SheetActionRow(Icons.Filled.Translate, stringResource(R.string.ai_action_translate)) {
                        generate(AiWritingAction.TRANSLATE)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                SheetActionRow(Icons.Filled.Summarize, stringResource(R.string.ai_action_summarize)) {
                    generate(AiWritingAction.SUMMARIZE)
                }
            }

            Text(
                stringResource(R.string.ai_action_custom),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = customInstruction,
                    onValueChange = { customInstruction = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.ai_custom_prompt_placeholder), style = MaterialTheme.typography.bodySmall) },
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3,
                )
                IconButton(
                    onClick = { generate(AiWritingAction.CUSTOM, customInstruction) },
                    enabled = customInstruction.isNotBlank(),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (customInstruction.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.send),
                        tint = if (customInstruction.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else {
            if (isStreaming) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    stringResource(R.string.ai_generating),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = generatedText,
                onValueChange = { generatedText = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp),
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(16.dp),
            )

            val segInfo = SmsSegmenter.analyze(generatedText)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${generatedText.length} car.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${segInfo.segments} SMS (${segInfo.encoding})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        onUseDraft(generatedText)
                        onDismiss()
                    },
                    enabled = generatedText.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.ai_use_replace), maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onUseDraft(if (draft.isBlank()) generatedText else "$draft\n$generatedText")
                        onDismiss()
                    },
                    enabled = generatedText.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.ai_use_append), maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { showingPreview = false }) {
                    Text(stringResource(R.string.ai_back_to_actions))
                }
                Row {
                    IconButton(
                        onClick = {
                            copy(context, generatedText)
                            Toast.makeText(context, context.getString(R.string.ai_copied), Toast.LENGTH_SHORT).show()
                        },
                        enabled = generatedText.isNotBlank(),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.ai_copy))
                    }
                    IconButton(
                        onClick = {
                            currentAction?.let { generate(it, customInstruction) }
                        },
                        enabled = !isStreaming && currentAction != null,
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.ai_regenerate))
                    }
                }
            }
        }

        errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SecurityCheckDialog(
    graph: AppGraph,
    message: MessageEntity,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by graph.aiSettings.flow.collectAsState(initial = AiSettings())
    val configured = settings.cloudEnabled
    var analysisResult by remember { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val revealedText = remember(message) { graph.messaging.reveal(message) }

    fun runAnalysis() {
        if (!configured || isAnalyzing) return
        isAnalyzing = true
        analysisResult = ""
        errorMessage = null
        scope.launch {
            try {
                val prompt = AiPromptBuilder.buildSecurityCheck(
                    messageText = revealedText,
                    sender = message.address,
                    language = Locale.getDefault().displayLanguage,
                )
                val fullResult = graph.ai.completeStream(
                    prompt = prompt,
                    onChunk = { chunk ->
                        analysisResult += chunk
                    },
                )
                if (analysisResult.isBlank()) {
                    analysisResult = fullResult
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                errorMessage = aiErrorMessage(context, error)
            } finally {
                isAnalyzing = false
            }
        }
    }

    LaunchedEffect(message.id) {
        if (configured) {
            runAnalysis()
        }
    }

    SableModalSheet(
        title = stringResource(R.string.ai_security_title),
        icon = Icons.Filled.Shield,
        onDismiss = onDismiss,
    ) {
        if (!configured) {
            SheetSectionCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.ai_setup_required), style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = { onOpenSettings(); onDismiss() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.ai_open_settings))
                    }
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = revealedText.take(140),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isAnalyzing) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    stringResource(R.string.ai_generating),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (analysisResult.isNotBlank()) {
                SheetSectionCard {
                    Text(
                        text = analysisResult,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
            errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Button(onClick = { runAnalysis() }, shape = RoundedCornerShape(12.dp)) {
                    Text(stringResource(R.string.ai_regenerate))
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    graph: AppGraph,
    message: MessageEntity,
    eastern: Boolean,
    conversation: ConversationEntity,
    translation: String? = null,
    translationPending: Boolean = false,
    onLong: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val mine = isOutgoingMessage(message)
    val bubbleAlignment = if (mine) Alignment.End else Alignment.Start
    val isDark = isSystemInDarkTheme()
    val youLabel = stringResource(R.string.bubble_sender_you)
    val initialSender = if (mine) {
        youLabel
    } else {
        conversation.title.takeIf { !conversation.isGroup && it.isNotBlank() }
            ?: message.address.ifBlank { conversation.title }
    }
    val resolvedGroupSender by produceState<String?>(
        initialValue = null,
        mine,
        message.address,
        conversation.title,
        conversation.isGroup,
    ) {
        if (!mine && (conversation.isGroup || conversation.title.isBlank()) && message.address.isNotBlank()) {
            value = withContext(Dispatchers.IO) {
                Phonebook.lookup(context, message.address).first?.takeIf(String::isNotBlank)
            }
        }
    }
    val senderBadgeLabel = if (mine) {
        youLabel
    } else {
        resolvedGroupSender ?: initialSender
    }.ifBlank { message.address }
    val body = graph.messaging.reveal(message)
    val otp = if (!mine) OtpDetector.detect(message.address, body) else null
    val shown = body
    val codeRange = remember(shown, otp) { otp?.let { OtpDetector.findCodeRange(shown, it) } }
    var codeCopied by remember(message.id, otp) { mutableStateOf(false) }
    LaunchedEffect(codeCopied) {
        if (codeCopied) {
            delay(2_000)
            codeCopied = false
        }
    }
    val firstUrl = remember(shown) { LinkSafety.urls(shown).firstOrNull() }
    val locationCoords = remember(shown) { LocationLinks.inText(shown) }
    var ogData by remember(firstUrl) { mutableStateOf<OpenGraphMetadata?>(OpenGraphExtractor.cached(firstUrl)) }
    var viewingImage by remember { mutableStateOf<app.sable.db.AttachmentEntity?>(null) }
    LaunchedEffect(firstUrl, locationCoords) {
        if (firstUrl != null && locationCoords == null && ogData == null) {
            ogData = withContext(Dispatchers.IO) { OpenGraphExtractor.fetch(firstUrl) }
        }
    }
    var parts by remember(message.id) { mutableStateOf<List<app.sable.db.AttachmentEntity>>(emptyList()) }
    LaunchedEffect(message.id) {
        parts = withContext(Dispatchers.IO) { graph.db.attachments().forMessage(message.id) }
    }
    Column(Modifier.fillMaxWidth()) {
        val timeText = formatClock(message.timestamp, eastern, Locale.getDefault())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (senderBadgeLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isDark) Color(0xFF232323) else Color(0xFFEBEAE6),
                    border = BorderStroke(
                        width = 0.6.dp,
                        color = if (isDark) Color(0xFF3A3A3A) else Color(0xFFD5D3CC),
                    ),
                    modifier = Modifier.widthIn(max = 220.dp),
                ) {
                    Text(
                        text = senderBadgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fontFor(senderBadgeLabel, false),
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.15.sp,
                        ),
                        color = if (isDark) Color(0xFFD2D0CA) else Color(0xFF52504B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(modifier = Modifier.align(bubbleAlignment)) {
            Column(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (mine) SentMessageBubble else ReceivedMessageBubble)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLong()
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (message.replyToId != null) {
                    Text(stringResource(R.string.quoted), color = if (mine) SentMessageText else MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelSmall)
                }
                if (shown.isNotBlank()) {
                    val textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = fontFor(shown, false),
                        textDirection = TextDirection.Content,
                    )
                    val baseColor = if (mine) SentMessageText else MaterialTheme.colorScheme.onSurface
                    val activeCodeRange = if (codeRange != null && !mine) codeRange else null
                    val phoneRanges = remember(shown, activeCodeRange) { PhoneExtractor.findRanges(shown, activeCodeRange) }
                    if (activeCodeRange != null || phoneRanges.isNotEmpty()) {
                        val highlightBg = MaterialTheme.colorScheme.primaryContainer
                        val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
                        val linkColor = if (mine) SentMessageText else MaterialTheme.colorScheme.primary
                        val styled = buildAnnotatedString {
                            var cursor = 0
                            val tokens = buildList {
                                if (activeCodeRange != null) add(Triple(activeCodeRange, "otp", ""))
                                phoneRanges.forEach { (r, clean) -> add(Triple(r, "phone", clean)) }
                            }.sortedBy { it.first.first }
                            for ((range, kind, payload) in tokens) {
                                if (range.first < cursor) continue
                                if (range.first > cursor) append(shown.substring(cursor, range.first))
                                val slice = shown.substring(range.first, (range.last + 1).coerceAtMost(shown.length))
                                if (kind == "otp") {
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.Bold,
                                            color = highlightFg,
                                            background = highlightBg,
                                        ),
                                    ) { append(slice) }
                                } else {
                                    pushLink(
                                        LinkAnnotation.Clickable(
                                            tag = "phone",
                                            styles = TextLinkStyles(
                                                style = SpanStyle(
                                                    color = linkColor,
                                                    fontWeight = FontWeight.Medium,
                                                    textDecoration = TextDecoration.Underline,
                                                ),
                                            ),
                                        ) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            copy(context, payload)
                                            Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                                        },
                                    )
                                    append(slice)
                                    pop()
                                }
                                cursor = (range.last + 1).coerceAtMost(shown.length)
                            }
                            if (cursor < shown.length) append(shown.substring(cursor))
                        }
                        Text(
                            styled,
                            color = baseColor,
                            style = textStyle,
                        )
                    } else {
                        Text(
                            shown,
                            color = baseColor,
                            style = textStyle,
                        )
                    }
                }
                parts.forEach { part ->
                    if (part.mime.startsWith("image/")) {
                        AsyncImage(
                            model = File(part.path),
                            contentDescription = part.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .padding(top = 8.dp, bottom = 4.dp)
                                .size(196.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewingImage = part },
                        )
                    } else {
                        Text(part.name ?: part.mime, style = MaterialTheme.typography.labelMedium, color = if (mine) SentMessageText else MaterialTheme.colorScheme.onSurface)
                    }
                }
                if (locationCoords != null) {
                    val (lat, lng) = locationCoords
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (mine) SentMessageText.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 4.dp)
                            .fillMaxWidth()
                            .clickable { openMaps(context, lat, lng) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = if (mine) SentMessageText else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.location_shared),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (mine) SentMessageText else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    formatDigits(String.format(Locale.US, "%.5f, %.5f", lat, lng), eastern),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (mine) SentMessageText.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    stringResource(R.string.open_in_maps),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (mine) SentMessageText.copy(alpha = 0.8f) else MaterialTheme.colorScheme.primary,
                                )
                            }
                            Icon(
                                Icons.Filled.OpenInNew,
                                contentDescription = stringResource(R.string.open_in_maps),
                                tint = if (mine) SentMessageText.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    val og = ogData ?: firstUrl?.let { OpenGraphExtractor.fallback(it) }
                    if (og != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (mine) SentMessageText.copy(alpha = 0.15f)
                                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .padding(top = 8.dp, bottom = 4.dp)
                                .fillMaxWidth()
                                .clickable {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(og.url)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                },
                        ) {
                            Column {
                                if (!og.imageUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = og.imageUrl,
                                        contentDescription = og.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(130.dp)
                                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
                                    )
                                }
                                Column(Modifier.padding(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(
                                            Icons.Filled.Public,
                                            contentDescription = null,
                                            tint = if (mine) SentMessageText.copy(alpha = 0.8f) else MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            og.domain,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (mine) SentMessageText.copy(alpha = 0.8f) else MaterialTheme.colorScheme.tertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!og.title.isNullOrBlank()) {
                                        Text(
                                            og.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (mine) SentMessageText else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!og.description.isNullOrBlank()) {
                                        Text(
                                            og.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (mine) SentMessageText.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (translationPending) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (mine) SentMessageText.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 4.dp)
                            .fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Filled.Translate,
                                contentDescription = null,
                                tint = if (mine) SentMessageText.copy(alpha = 0.85f) else MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                stringResource(R.string.ai_translating),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (mine) SentMessageText.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                translation?.takeIf { it.isNotBlank() }?.let { translated ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (mine) SentMessageText.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 4.dp)
                            .fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Translate,
                                    contentDescription = stringResource(R.string.ai_translation),
                                    tint = if (mine) SentMessageText.copy(alpha = 0.85f) else MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    stringResource(R.string.ai_translation),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (mine) SentMessageText.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                translated,
                                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                                color = if (mine) SentMessageText else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                val statusBadgeLabel = buildString {
                    append(plainStatus(context, message.status))
                    if (message.starred) append(" ★")
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (mine) {
                        SentMessageText.copy(alpha = 0.10f)
                    } else if (isDark) {
                        Color(0xFF333333)
                    } else {
                        Color(0xFFDFDCD6)
                    },
                    border = BorderStroke(
                        width = 0.5.dp,
                        color = if (mine) {
                            SentMessageText.copy(alpha = 0.18f)
                        } else if (isDark) {
                            Color(0xFF474747)
                        } else {
                            Color(0xFFC9C5BE)
                        },
                    ),
                ) {
                    Text(
                        text = statusBadgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = if (mine) SentMessageText.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            if (!message.reactionEmoji.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(if (mine) Alignment.BottomStart else Alignment.BottomEnd)
                        .padding(horizontal = 4.dp),
                ) {
                    Text(
                        message.reactionEmoji,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (message.status == "failed") {
            messageFailureReason(context, message.error)?.let { reason ->
                Text(
                    text = reason,
                    modifier = Modifier
                        .align(bubbleAlignment)
                        .widthIn(max = 220.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (otp != null) {
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (codeCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (codeCopied) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (codeCopied) 0.8f else 0.35f),
                ),
                modifier = Modifier
                    .align(bubbleAlignment)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        copy(context, otp)
                        codeCopied = true
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        if (codeCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (codeCopied) {
                            stringResource(R.string.code_copied, otp)
                        } else {
                            stringResource(R.string.copy_code_value, otp)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
    viewingImage?.let { img ->
        Dialog(
            onDismissRequest = { viewingImage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f)),
            ) {
                AsyncImage(
                    model = File(img.path),
                    contentDescription = img.name ?: stringResource(R.string.media_viewer_title),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { viewingImage = null }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), tint = Color.White)
                    }
                    IconButton(onClick = {
                        runCatching {
                            val file = File(img.path)
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = img.mime
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(Intent.createChooser(share, img.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share), tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationTools(conversation: ConversationEntity, graph: AppGraph, context: Context, onLabels: () -> Unit) {
    val scope = rememberCoroutineScope()
    val address = conversation.addressKey.substringBefore("|")
    val sharedBlocks by SharedBlockCache.snapshot.collectAsState()
    val isBlocked = if (sharedBlocks.ready) SharedBlockCache.contains(address) else conversation.blocked
    val sims = remember { Sims.active(context) }
    var sharedSim by remember(address) { mutableStateOf<Int?>(null) }
    var hasSharedSim by remember(address) { mutableStateOf(false) }
    LaunchedEffect(address) {
        val contactId = withContext(Dispatchers.IO) { Phonebook.contactId(context, address) }
        if (contactId != null) {
            val shared = CompanionBridge.readContactSim(context, contactId)
            hasSharedSim = shared.providerAvailable && shared.found
            sharedSim = shared.subscriptionId
        }
    }
    val selectedSim = if (hasSharedSim) sharedSim ?: -1 else conversation.subscriptionId
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.category), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChoiceRow {
                MessageCategory.entries.forEach { category ->
                    Choice(stringResource(categoryLabel(category)), (conversation.categoryOverride ?: conversation.category) == category.name) {
                        scope.launch(Dispatchers.IO) {
                            graph.db.conversations().update(conversation.copy(categoryOverride = category.name))
                        }
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        ) {
            Column {
                ToolActionRow(Icons.Filled.Call, stringResource(R.string.call)) { context.openDialer(address) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ToolActionRow(Icons.Filled.PersonAdd, stringResource(R.string.add_contact)) { context.openContactInsert(address) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                if (conversation.spam) {
                    ToolActionRow(Icons.Filled.CheckCircle, stringResource(R.string.not_spam)) {
                        scope.launch(Dispatchers.IO) { graph.messaging.unblock(address) }
                    }
                } else {
                    ToolActionRow(
                        Icons.Filled.Block,
                        if (isBlocked) stringResource(R.string.unblock) else stringResource(R.string.block),
                        tint = MaterialTheme.colorScheme.error,
                    ) {
                        scope.launch(Dispatchers.IO) {
                            if (isBlocked) graph.messaging.unblock(address) else graph.messaging.block(address, false)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    ToolActionRow(Icons.Filled.Warning, stringResource(R.string.report_spam), tint = MaterialTheme.colorScheme.error) {
                        scope.launch(Dispatchers.IO) { graph.messaging.block(address, true) }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ToolActionRow(
                    Icons.Filled.Lock,
                    if (conversation.privateLocked) stringResource(R.string.private_unlock) else stringResource(R.string.private_lock),
                ) {
                    scope.launch(Dispatchers.IO) { graph.messaging.setPrivate(conversation.id, !conversation.privateLocked) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ToolActionRow(Icons.Filled.Label, stringResource(R.string.labels)) { onLabels() }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ToolActionRow(Icons.Filled.Schedule, stringResource(R.string.snooze)) {
                    scope.launch(Dispatchers.IO) { graph.messaging.snooze(conversation.id, System.currentTimeMillis() + 3_600_000) }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.conversation_sim), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChoiceRow {
                Choice(stringResource(R.string.sim_default), selectedSim < 0) {
                    scope.launch(Dispatchers.IO) {
                        val contactId = Phonebook.contactId(context, address)
                        if (contactId != null) CompanionBridge.writeContactSim(context, contactId, -1)
                        graph.db.conversations().update(conversation.copy(subscriptionId = -1))
                        withContext(Dispatchers.Main) {
                            hasSharedSim = contactId != null
                            sharedSim = if (contactId != null) -1 else null
                        }
                    }
                }
                sims.forEach { sim ->
                    Choice(sim.label, selectedSim == sim.subscriptionId) {
                        scope.launch(Dispatchers.IO) {
                            val contactId = Phonebook.contactId(context, address)
                            if (contactId != null) CompanionBridge.writeContactSim(context, contactId, sim.subscriptionId)
                            graph.db.conversations().update(conversation.copy(subscriptionId = sim.subscriptionId))
                            withContext(Dispatchers.Main) {
                                hasSharedSim = contactId != null
                                sharedSim = sim.subscriptionId.takeIf { contactId != null }
                            }
                        }
                    }
                }
            }
        }
        val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                scope.launch(Dispatchers.IO) { graph.db.conversations().update(conversation.copy(customSound = uri.toString())) }
            }
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        ) {
            Column {
                ToolActionRow(Icons.Filled.Notifications, stringResource(R.string.custom_sound)) { soundPicker.launch(arrayOf("audio/*")) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Filled.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(R.string.bypass_dnd), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = conversation.bypassDnd,
                        onCheckedChange = { checked ->
                            scope.launch(Dispatchers.IO) { graph.db.conversations().update(conversation.copy(bypassDnd = checked)) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tint)
    }
}

private fun Context.openContactInsert(address: String) {
    // FLAG_ACTIVITY_NEW_TASK : l'app externe (DualPhone / éditeur de contacts) doit vivre dans sa
    // propre tâche, sinon elle s'empile dans celle de Sable et le launcher la rouvre au-dessus.
    val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
        putExtra(ContactsContract.Intents.Insert.PHONE, address)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val dualPhoneIntent = Intent(intent).setPackage("com.dualphone.app")
    val target = dualPhoneIntent.takeIf { it.resolveActivity(packageManager) != null } ?: intent
    try {
        startActivity(target)
    } catch (error: ActivityNotFoundException) {
        Log.e("SableContacts", "No contact editor can handle the add-contact action", error)
        Toast.makeText(this, getString(R.string.error_generic), Toast.LENGTH_LONG).show()
    }
}

internal fun Context.openDialer(address: String) {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$address"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val dualPhoneIntent = Intent(intent).setPackage("com.dualphone.app")
    val target = dualPhoneIntent.takeIf { it.resolveActivity(packageManager) != null } ?: intent
    try {
        startActivity(target)
    } catch (error: ActivityNotFoundException) {
        Log.e("SableDialer", "No dialer can handle the dial action", error)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SableModalSheet(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    scrollable: Boolean = true,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Surface(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.outlineVariant,
            ) {}
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(iconTint.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (scrollable) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 540.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            } else {
                content()
            }
        }
    }
}

@Composable
private fun SheetSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .let { if (enabled) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = if (active) 0.18f else 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (active) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private data class SableChoiceOption<T>(
    val key: T,
    val label: String,
    val icon: ImageVector? = null,
    val subtitle: String? = null,
)

@Composable
private fun <T> SableChoiceSheet(
    title: String,
    icon: ImageVector,
    options: List<SableChoiceOption<T>>,
    selectedKey: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    SableModalSheet(title = title, icon = icon, onDismiss = onDismiss) {
        SheetSectionCard {
            options.forEachIndexed { idx, opt ->
                val isSelected = opt.key == selectedKey
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            else Color.Transparent,
                        )
                        .clickable { onSelect(opt.key) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (opt.icon != null) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    (if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        .copy(alpha = 0.12f),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                opt.icon,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            opt.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        if (!opt.subtitle.isNullOrBlank()) {
                            Text(
                                opt.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    RadioButton(selected = isSelected, onClick = null)
                }
                if (idx < options.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                }
            }
        }
    }
}

@Composable
private fun LabelAssignDialog(labels: List<LabelEntity>, conversationId: Long, graph: AppGraph, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var assigned by remember { mutableStateOf(setOf<Long>()) }
    LaunchedEffect(Unit) {
        assigned = withContext(Dispatchers.IO) { graph.db.labels().idsFor(conversationId).toSet() }
    }
    SableModalSheet(
        title = stringResource(R.string.labels),
        icon = Icons.Filled.Label,
        onDismiss = onClose,
    ) {
        if (labels.isEmpty()) {
            SheetSectionCard {
                Text(
                    stringResource(R.string.labels_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            SheetSectionCard {
                labels.forEachIndexed { idx, label ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Label, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                        Text(label.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(
                            checked = label.id in assigned,
                            onCheckedChange = { on ->
                                assigned = if (on) assigned + label.id else assigned - label.id
                                scope.launch(Dispatchers.IO) {
                                    if (on) graph.db.labels().assign(app.sable.db.ConversationLabelEntity(conversationId, label.id))
                                    else graph.db.labels().unassign(conversationId, label.id)
                                }
                            },
                        )
                    }
                    if (idx < labels.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    }
                }
            }
        }
    }
}

private data class SettingSubAction(
    val labelRes: Int,
    val subtitle: String,
    val route: String,
    val icon: ImageVector,
)

/** Footer fixe de copyright, affiché en bas des pages principales. */
@Composable
fun CopyrightFooter(
    modifier: Modifier = Modifier,
    includeNavPadding: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.background,
) {
    val footerModifier = if (includeNavPadding) Modifier.navigationBarsPadding() else Modifier
    Surface(color = containerColor, modifier = modifier) {
        Text(
            text = "© 2026 S.H.A. dev",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = footerModifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, open: (String) -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.settings.flow.collectAsState(initial = Settings())
    val scope = rememberCoroutineScope()
    val sims = remember { Sims.active(context) }

    fun update(block: (Settings) -> Settings) {
        scope.launch { graph.settings.update(block) }
    }

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showWidgetHelp by remember { mutableStateOf(false) }
    var showUndoDialog by remember { mutableStateOf(false) }
    var showSimDialog by remember { mutableStateOf(false) }
    var showMmsDialog by remember { mutableStateOf(false) }
    var showSwipeStartDialog by remember { mutableStateOf(false) }
    var showSwipeEndDialog by remember { mutableStateOf(false) }
    var showOtpDaysDialog by remember { mutableStateOf(false) }
    var otpDaysInput by remember { mutableStateOf(settings.otpDeleteDays.toString()) }

    var isDefaultSms by remember {
        mutableStateOf(graph.messaging.isDefaultSms())
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefaultSms = graph.messaging.isDefaultSms()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefaultSms = graph.messaging.isDefaultSms()
    }

    fun requestDefaultSms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS))
                return
            }
        }
        try {
            val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
            roleLauncher.launch(intent)
        } catch (_: Exception) {}
    }

    val currentLangLabel = when (settings.language) {
        "en" -> stringResource(R.string.lang_en)
        "fr" -> stringResource(R.string.lang_fr)
        "ar" -> stringResource(R.string.lang_ar)
        else -> stringResource(R.string.lang_system)
    }

    val currentThemeLabel = when (settings.theme) {
        "light" -> stringResource(R.string.theme_light)
        "dark" -> stringResource(R.string.theme_dark)
        else -> stringResource(R.string.theme_system)
    }

    val simDisplay = if (settings.defaultSubId < 0) {
        stringResource(R.string.sim_default)
    } else {
        sims.firstOrNull { it.subscriptionId == settings.defaultSubId }?.label ?: "SIM ${settings.defaultSubId}"
    }

    val mmsDisplay = when (settings.mmsDownload) {
        "always" -> stringResource(R.string.mms_always)
        "wifi" -> stringResource(R.string.mms_wifi)
        else -> stringResource(R.string.mms_never)
    }

    @Composable
    fun swipeActionLabel(key: String): String = when (key) {
        "archive" -> stringResource(R.string.archive)
        "read" -> stringResource(R.string.mark_read)
        "delete" -> stringResource(R.string.delete)
        "mute" -> stringResource(R.string.mute)
        "pin" -> stringResource(R.string.pin)
        "snooze" -> stringResource(R.string.snooze)
        else -> key
    }

    if (showLanguageDialog) {
        SableChoiceSheet(
            title = stringResource(R.string.settings_language),
            icon = Icons.Filled.Language,
            options = listOf(
                SableChoiceOption("", stringResource(R.string.lang_system), Icons.Filled.Language),
                SableChoiceOption("fr", stringResource(R.string.lang_fr), Icons.Filled.Language),
                SableChoiceOption("en", stringResource(R.string.lang_en), Icons.Filled.Language),
                SableChoiceOption("ar", stringResource(R.string.lang_ar), Icons.Filled.Language),
            ),
            selectedKey = settings.language,
            onSelect = { tag ->
                if (tag.isBlank()) {
                    update { it.copy(language = "") }
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
                } else {
                    setLang(graph, tag)
                }
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showWidgetHelp) {
        WidgetPinHelpDialog(onDismiss = { showWidgetHelp = false })
    }

    if (showThemeDialog) {
        SableChoiceSheet(
            title = stringResource(R.string.settings_theme),
            icon = Icons.Filled.Palette,
            options = listOf(
                SableChoiceOption("", stringResource(R.string.theme_system), Icons.Filled.Palette),
                SableChoiceOption("light", stringResource(R.string.theme_light), Icons.Filled.Palette),
                SableChoiceOption("dark", stringResource(R.string.theme_dark), Icons.Filled.DarkMode),
            ),
            selectedKey = settings.theme,
            onSelect = { tag ->
                update { it.copy(theme = tag) }
                applyThemeMode(tag)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false },
        )
    }

    if (showUndoDialog) {
        SableChoiceSheet(
            title = stringResource(R.string.settings_undo),
            icon = Icons.Filled.Timer,
            options = (3..10).map { sec ->
                SableChoiceOption(sec, stringResource(R.string.undo_seconds_fmt, sec), Icons.Filled.Timer)
            },
            selectedKey = settings.undoSeconds,
            onSelect = { sec ->
                update { it.copy(undoSeconds = sec) }
                showUndoDialog = false
            },
            onDismiss = { showUndoDialog = false },
        )
    }

    if (showSimDialog) {
        SableChoiceSheet(
            title = stringResource(R.string.settings_sim),
            icon = Icons.Filled.SimCard,
            options = listOf(SableChoiceOption(-1, stringResource(R.string.sim_default), Icons.Filled.SimCard)) +
                sims.map { sim -> SableChoiceOption(sim.subscriptionId, sim.label, Icons.Filled.SimCard) },
            selectedKey = if (settings.defaultSubId < 0) -1 else settings.defaultSubId,
            onSelect = { subId ->
                update { it.copy(defaultSubId = subId) }
                showSimDialog = false
            },
            onDismiss = { showSimDialog = false },
        )
    }

    if (showMmsDialog) {
        SableChoiceSheet(
            title = stringResource(R.string.settings_mms),
            icon = Icons.Filled.Image,
            options = listOf(
                SableChoiceOption("always", stringResource(R.string.mms_always), Icons.Filled.Download),
                SableChoiceOption("wifi", stringResource(R.string.mms_wifi), Icons.Filled.Public),
                SableChoiceOption("never", stringResource(R.string.mms_never), Icons.Filled.TouchApp),
            ),
            selectedKey = settings.mmsDownload,
            onSelect = { key ->
                update { it.copy(mmsDownload = key) }
                showMmsDialog = false
            },
            onDismiss = { showMmsDialog = false },
        )
    }

    if (showOtpDaysDialog) {
        AlertDialog(
            onDismissRequest = { showOtpDaysDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.settings_otp_days), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.settings_otp_days_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = otpDaysInput,
                        onValueChange = { value ->
                            if (value.isEmpty() || (value.length <= 3 && value.all(Char::isDigit))) {
                                otpDaysInput = value
                            }
                        },
                        label = { Text(stringResource(R.string.otp_days_label)) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val days = otpDaysInput.toIntOrNull()?.coerceIn(0, 365) ?: settings.otpDeleteDays
                        otpDaysInput = days.toString()
                        update { it.copy(otpDeleteDays = days) }
                        showOtpDaysDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showOtpDaysDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }

    val swipeOptions = listOf(
        SableChoiceOption("archive", stringResource(R.string.archive), Icons.Filled.Swipe),
        SableChoiceOption("read", stringResource(R.string.mark_read), Icons.Filled.DoneAll),
        SableChoiceOption("delete", stringResource(R.string.delete), Icons.Filled.Delete),
        SableChoiceOption("mute", stringResource(R.string.mute), Icons.Filled.NotificationsOff),
        SableChoiceOption("pin", stringResource(R.string.pin), Icons.Filled.PushPin),
        SableChoiceOption("snooze", stringResource(R.string.snooze), Icons.Filled.Schedule),
    )

    if (showSwipeStartDialog) {
        SableChoiceSheet(
            title = stringResource(R.string.settings_swipe_start),
            icon = Icons.Filled.Swipe,
            options = swipeOptions,
            selectedKey = settings.swipeStart,
            onSelect = { key ->
                update { it.copy(swipeStart = key) }
                showSwipeStartDialog = false
            },
            onDismiss = { showSwipeStartDialog = false },
        )
    }

    if (showSwipeEndDialog) {
        SableChoiceSheet(
            title = stringResource(R.string.settings_swipe_end),
            icon = Icons.Filled.Swipe,
            options = swipeOptions,
            selectedKey = settings.swipeEnd,
            onSelect = { key ->
                update { it.copy(swipeEnd = key) }
                showSwipeEndDialog = false
            },
            onDismiss = { showSwipeEndDialog = false },
        )
    }

    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.settings_title), onBack) },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // HERO APP CARD
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Message,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Sable", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.hero_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (isDefaultSms) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.clickable {
                                    if (!isDefaultSms) requestDefaultSms()
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (isDefaultSms) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = if (isDefaultSms) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (isDefaultSms) stringResource(R.string.default_sms_yes) else stringResource(R.string.default_sms_set),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isDefaultSms) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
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
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // SECTION 1: APPARENCE & LANGUE
            item {
                SettingsSection(
                    title = stringResource(R.string.settings_section_app),
                    icon = Icons.Filled.Palette,
                    iconTint = MaterialTheme.colorScheme.primary,
                ) {
                    SettingsChoiceItem(
                        title = stringResource(R.string.settings_language),
                        value = currentLangLabel,
                        icon = Icons.Filled.Language,
                        iconTint = MaterialTheme.colorScheme.primary,
                        onClick = { showLanguageDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsChoiceItem(
                        title = stringResource(R.string.settings_theme),
                        value = currentThemeLabel,
                        icon = Icons.Filled.DarkMode,
                        iconTint = MaterialTheme.colorScheme.primary,
                        onClick = { showThemeDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsToggleRow(
                        label = stringResource(R.string.settings_digits),
                        subtitle = stringResource(R.string.settings_digits_sub),
                        checked = settings.easternDigits,
                        icon = Icons.Filled.FormatQuote,
                        iconTint = MaterialTheme.colorScheme.primary,
                        onChange = { update { s -> s.copy(easternDigits = it) } },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsChoiceItem(
                        title = stringResource(R.string.widget_settings_title),
                        value = "",
                        icon = Icons.Filled.Widgets,
                        iconTint = MaterialTheme.colorScheme.primary,
                        onClick = { if (!WidgetPromo.requestPin(context)) showWidgetHelp = true },
                    )
                }
            }

            // SECTION 2: ENVOI & MESSAGES
            item {
                SettingsSection(
                    title = stringResource(R.string.settings_section_messages),
                    description = stringResource(R.string.settings_messages_hint),
                    icon = Icons.AutoMirrored.Filled.Send,
                    iconTint = Color(0xFF00668B),
                ) {
                    SettingsChoiceItem(
                        title = stringResource(R.string.settings_undo),
                        value = "${settings.undoSeconds} s",
                        icon = Icons.Filled.History,
                        iconTint = Color(0xFF00668B),
                        onClick = { showUndoDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsChoiceItem(
                        title = stringResource(R.string.settings_sim),
                        value = simDisplay,
                        icon = Icons.Filled.SimCard,
                        iconTint = Color(0xFF00668B),
                        onClick = { showSimDialog = true },
                    )
                }
            }

            // SECTION 3: MMS & RÉSEAU
            item {
                SettingsSection(
                    title = stringResource(R.string.settings_section_mms),
                    description = stringResource(R.string.settings_mms_hint),
                    icon = Icons.Filled.Image,
                    iconTint = Color(0xFF006C50),
                ) {
                    SettingsChoiceItem(
                        title = stringResource(R.string.settings_mms),
                        value = mmsDisplay,
                        icon = Icons.Filled.Download,
                        iconTint = Color(0xFF006C50),
                        onClick = { showMmsDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsToggleRow(
                        label = stringResource(R.string.settings_roaming),
                        subtitle = stringResource(R.string.settings_roaming_sub),
                        checked = settings.mmsRoaming,
                        icon = Icons.Filled.Public,
                        iconTint = Color(0xFF006C50),
                        onChange = { update { s -> s.copy(mmsRoaming = it) } },
                    )
                }
            }

            // SECTION 4: SÉCURITÉ & CONFIDENTIALITÉ
            item {
                SettingsSection(
                    title = stringResource(R.string.settings_section_privacy),
                    description = stringResource(R.string.settings_privacy_hint),
                    icon = Icons.Filled.Shield,
                    iconTint = Color(0xFFBA1A1A),
                ) {
                    SettingsToggleRow(
                        label = stringResource(R.string.settings_otp_mask),
                        subtitle = stringResource(R.string.settings_otp_mask_sub),
                        checked = settings.otpMask,
                        icon = Icons.Filled.Lock,
                        iconTint = Color(0xFFBA1A1A),
                        onChange = { update { s -> s.copy(otpMask = it) } },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsChoiceItem(
                        title = stringResource(R.string.settings_otp_days_title),
                        value = if (settings.otpDeleteDays <= 0) stringResource(R.string.otp_keep) else stringResource(R.string.otp_after_days, settings.otpDeleteDays),
                        icon = Icons.Filled.Timer,
                        iconTint = Color(0xFFBA1A1A),
                        onClick = { showOtpDaysDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsToggleRow(
                        label = stringResource(R.string.settings_links),
                        subtitle = stringResource(R.string.settings_links_sub),
                        checked = settings.linkExpand,
                        icon = Icons.Filled.Link,
                        iconTint = Color(0xFFBA1A1A),
                        onChange = { update { s -> s.copy(linkExpand = it) } },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsToggleRow(
                        label = stringResource(R.string.settings_app_lock),
                        subtitle = stringResource(R.string.settings_app_lock_hint),
                        checked = settings.appLock,
                        icon = Icons.Filled.Shield,
                        iconTint = Color(0xFFBA1A1A),
                        onChange = { update { s -> s.copy(appLock = it) } },
                    )
                }
            }

            // SECTION 5: NOTIFICATIONS & ALERTES
            item {
                SettingsSection(
                    title = stringResource(R.string.settings_section_notifications),
                    description = stringResource(R.string.settings_notifications_hint),
                    icon = Icons.Filled.Notifications,
                    iconTint = Color(0xFFB56A00),
                ) {
                    SettingsToggleRow(
                        label = stringResource(R.string.settings_delivery),
                        subtitle = stringResource(R.string.settings_delivery_sub),
                        checked = settings.deliveryReports,
                        icon = Icons.Filled.DoneAll,
                        iconTint = Color(0xFFB56A00),
                        onChange = { update { s -> s.copy(deliveryReports = it) } },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsToggleRow(
                        label = stringResource(R.string.settings_bubbles),
                        subtitle = stringResource(R.string.settings_bubbles_sub),
                        checked = settings.bubbles,
                        icon = Icons.Filled.TouchApp,
                        iconTint = Color(0xFFB56A00),
                        onChange = { update { s -> s.copy(bubbles = it) } },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsToggleRow(
                        label = stringResource(R.string.settings_channels),
                        subtitle = stringResource(R.string.settings_channels_sub),
                        checked = settings.perContactChannel,
                        icon = Icons.Filled.PersonPin,
                        iconTint = Color(0xFFB56A00),
                        onChange = { update { s -> s.copy(perContactChannel = it) } },
                    )
                }
            }

            // SECTION 6: GESTES DE BALAYAGE
            item {
                SettingsSection(
                    title = stringResource(R.string.settings_section_gestures),
                    description = stringResource(R.string.settings_gestures_hint),
                    icon = Icons.Filled.Swipe,
                    iconTint = Color(0xFF7D5260),
                ) {
                    SettingsChoiceItem(
                        title = stringResource(R.string.settings_swipe_start),
                        value = swipeActionLabel(settings.swipeStart),
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        iconTint = Color(0xFF7D5260),
                        onClick = { showSwipeStartDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsChoiceItem(
                        title = stringResource(R.string.settings_swipe_end),
                        value = swipeActionLabel(settings.swipeEnd),
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        iconTint = Color(0xFF7D5260),
                        onClick = { showSwipeEndDialog = true },
                    )
                }
            }

            // SECTION 7: OUTILS AVANCÉS
            item {
                SettingsSection(
                    title = stringResource(R.string.settings_more),
                    description = stringResource(R.string.settings_more_hint),
                    icon = Icons.Filled.Settings,
                    iconTint = Color(0xFF386A20),
                ) {
                    // Ré-import à la demande : Sable relit la base SMS/MMS du téléphone (idempotent).
                    var importing by remember { mutableStateOf(false) }
                    var importedCount by remember { mutableIntStateOf(-1) }
                    SettingsActionRow(
                        label = stringResource(R.string.settings_import_title),
                        subtitle = when {
                            importing -> stringResource(R.string.settings_import_running, importedCount.coerceAtLeast(0))
                            importedCount >= 0 -> stringResource(R.string.settings_import_done, importedCount)
                            else -> stringResource(R.string.settings_import_sub)
                        },
                        icon = Icons.Filled.Download,
                        iconTint = Color(0xFF386A20),
                        onClick = {
                            if (!importing) {
                                importing = true
                                importedCount = 0
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        graph.messaging.importAll { n -> scope.launch { importedCount = n } }
                                    }
                                    importing = false
                                }
                            }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    val actions = listOf(
                        SettingSubAction(R.string.ai_assistant_title, stringResource(R.string.settings_ai_sub), "ai-settings", Icons.Filled.AutoAwesome),
                        SettingSubAction(R.string.backup_title, stringResource(R.string.settings_backup_sub), "backup", Icons.Filled.CloudUpload),
                        SettingSubAction(R.string.cleaner_title, stringResource(R.string.settings_cleaner_sub), "cleaner", Icons.Filled.CleaningServices),
                        SettingSubAction(R.string.templates_title, stringResource(R.string.settings_templates_sub), "templates", Icons.Filled.FormatQuote),
                        SettingSubAction(R.string.labels_title, stringResource(R.string.settings_labels_sub), "labels", Icons.Filled.Label),
                        SettingSubAction(R.string.rules_title, stringResource(R.string.settings_rules_sub), "rules", Icons.Filled.FilterList),
                        SettingSubAction(R.string.settings_block_list, stringResource(R.string.settings_screening_sub), "screening", Icons.Filled.Block),
                        SettingSubAction(R.string.scheduled_title, stringResource(R.string.settings_scheduled_sub), "scheduled", Icons.Filled.Schedule),
                        SettingSubAction(R.string.reminders_title, stringResource(R.string.settings_reminders_sub), "reminders", Icons.Filled.NotificationsActive),
                    )
                    actions.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        SettingsActionRow(
                            label = stringResource(item.labelRes),
                            subtitle = item.subtitle,
                            icon = item.icon,
                            iconTint = Color(0xFF386A20),
                            onClick = { open(item.route) },
                        )
                    }
                }
            }

            item {
                SettingsSection(
                    title = stringResource(R.string.settings_info),
                    description = stringResource(R.string.settings_info_hint),
                    icon = Icons.Filled.Info,
                    iconTint = MaterialTheme.colorScheme.primary,
                ) {
                    val infoActions = listOf(
                        SettingSubAction(R.string.settings_privacy_page, stringResource(R.string.settings_privacy_page_sub), "privacy-policy", Icons.Filled.Lock),
                        SettingSubAction(R.string.settings_terms, stringResource(R.string.settings_terms_sub), "terms", Icons.Filled.Info),
                        SettingSubAction(R.string.settings_help, stringResource(R.string.settings_help_sub), "help", Icons.Filled.Info),
                        SettingSubAction(R.string.settings_about, stringResource(R.string.settings_about_sub), "about", Icons.Filled.Info),
                        SettingSubAction(R.string.settings_share, stringResource(R.string.settings_share_sub), "share-app", Icons.Filled.Share),
                    )
                    infoActions.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        SettingsActionRow(
                            label = stringResource(item.labelRes),
                            subtitle = item.subtitle,
                            icon = item.icon,
                            iconTint = MaterialTheme.colorScheme.primary,
                            onClick = { open(item.route) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(onBack: () -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.aiSettings.flow.collectAsState(initial = AiSettings())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.ai_assistant_title), onBack) },
        bottomBar = { CopyrightFooter() },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SettingsSection(
                    title = stringResource(R.string.ai_assistant_title),
                    description = stringResource(R.string.ai_context_notice),
                ) {
                    SettingsToggleRow(
                        label = stringResource(R.string.ai_cloud_enabled),
                        checked = settings.cloudEnabled,
                        icon = Icons.Filled.AutoAwesome,
                        onChange = { enabled ->
                            scope.launch {
                                try {
                                    graph.aiSettings.setCloudEnabled(enabled)
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (_: Exception) {
                                    snackbar.showSnackbar(context.getString(R.string.ai_error_generic))
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    description: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(iconTint.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, null, modifier = Modifier.size(17.dp), tint = iconTint)
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (icon != null) iconTint else MaterialTheme.colorScheme.onSurface,
                    )
                    if (description != null) {
                        Text(
                            description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
            )
            content()
        }
    }
}

@Composable
private fun SettingsFieldLabel(label: String) {
    Text(label, style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun SettingsChoiceRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun SettingsChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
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
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsChoiceItem(
    title: String,
    value: String,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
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
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
    }
}

@Composable
private fun SettingsActionRow(
    label: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    trailingBadge: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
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
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (trailingBadge != null) {
            Text(
                trailingBadge,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
    }
}

@Composable
private fun SwipeChoices(current: String, onPick: (String) -> Unit) {
    val options = listOf(
        "archive" to R.string.archive,
        "read" to R.string.mark_read,
        "delete" to R.string.delete,
        "mute" to R.string.mute,
        "pin" to R.string.pin,
        "snooze" to R.string.snooze,
    )
    SettingsChoiceRow {
        options.forEach { (key, label) ->
            SettingsChoice(stringResource(label), current == key) { onPick(key) }
        }
    }
}

private fun setLang(graph: AppGraph, tag: String) {
    graph.scope.launch { graph.settings.update { it.copy(language = tag) } }
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
}

private fun applyThemeMode(tag: String) {
    AppCompatDelegate.setDefaultNightMode(
        when (tag) {
            "light" -> AppCompatDelegate.MODE_NIGHT_NO
            "dark" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val graph = LocalGraph.current
    val settings by graph.settings.flow.collectAsState(initial = Settings())
    var pass by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) { graph.backup.exportJson(uri, pass.ifBlank { null }) }
    }
    val exportXml = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) { graph.backup.exportXml(uri, pass.ifBlank { null }) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val count = graph.backup.import(uri, pass.ifBlank { null })
            note = count.toString()
        }
    }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch { graph.settings.update { it.copy(backupTree = uri.toString()) } }
        }
    }
    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.backup_title), onBack) },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("Chiffrement de la sauvegarde", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            stringResource(R.string.backup_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            label = { Text(stringResource(R.string.backup_pass)) },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00668B).copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = Color(0xFF00668B), modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("Exportation & Importation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { exportJson.launch("sable-backup.json") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.backup_export_json))
                        }
                        FilledTonalButton(
                            onClick = { exportXml.launch("sable-sms.xml") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.backup_export_xml))
                        }
                        FilledTonalButton(
                            onClick = { import.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.backup_import))
                        }
                        if (note.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.backup_done, note.toIntOrNull() ?: 0),
                                    modifier = Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF386A20).copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Schedule, contentDescription = null, tint = Color(0xFF386A20), modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(R.string.backup_schedule), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        SettingsChoiceRow {
                            listOf(0 to "Jamais", 1 to "1 jour", 7 to "7 jours", 30 to "30 jours").forEach { (days, label) ->
                                SettingsChoice(label, settings.backupDays == days) {
                                    scope.launch {
                                        graph.settings.update { it.copy(backupDays = days, backupPass = if (pass.isBlank()) it.backupPass else graph.vault.encrypt(pass)) }
                                        graph.scheduleBackup(days)
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        TextButton(
                            onClick = { tree.launch(null) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(settings.backupTree.ifBlank { "Sélectionner le dossier de sauvegarde auto" })
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanerScreen(onBack: () -> Unit) {
    val graph = LocalGraph.current
    var otp by remember { mutableStateOf(true) }
    var large by remember { mutableStateOf(false) }
    var dupes by remember { mutableStateOf(false) }
    var removed by remember { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.cleaner_title), onBack) },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    SettingsToggleRow(
                        label = stringResource(R.string.cleaner_otp),
                        subtitle = stringResource(R.string.cleaner_otp_sub),
                        checked = otp,
                        icon = Icons.Filled.Timer,
                        iconTint = MaterialTheme.colorScheme.primary,
                        onChange = { otp = it },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsToggleRow(
                        label = stringResource(R.string.cleaner_large),
                        subtitle = stringResource(R.string.cleaner_large_sub),
                        checked = large,
                        icon = Icons.Filled.Image,
                        iconTint = Color(0xFF006C50),
                        onChange = { large = it },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    SettingsToggleRow(
                        label = stringResource(R.string.cleaner_dupes),
                        subtitle = stringResource(R.string.cleaner_dupes_sub),
                        checked = dupes,
                        icon = Icons.Filled.CleaningServices,
                        iconTint = Color(0xFFB56A00),
                        onChange = { dupes = it },
                    )
                }
            }
            Button(
                onClick = {
                    scope.launch(Dispatchers.IO) { removed = graph.messaging.cleanup(otp, large, dupes) }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.cleaner_run), fontWeight = FontWeight.Bold)
            }
            if (removed >= 0) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            stringResource(R.string.cleaner_result, removed),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(onBack: () -> Unit) {
    val graph = LocalGraph.current
    val templates by graph.db.templates().observe().collectAsState(initial = emptyList())
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.templates_title), onBack) },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.templates_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text(stringResource(R.string.template_title_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                        OutlinedTextField(
                            value = body,
                            onValueChange = { body = it },
                            label = { Text(stringResource(R.string.template_body_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                        )
                        Button(
                            onClick = {
                                if (title.isNotBlank() && body.isNotBlank()) {
                                    scope.launch(Dispatchers.IO) {
                                        graph.db.templates().insert(TemplateEntity(title = title.trim(), body = body.trim()))
                                    }
                                    title = ""
                                    body = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            enabled = title.isNotBlank() && body.isNotBlank(),
                        ) {
                            Text(stringResource(R.string.add), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (templates.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.templates_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(templates, key = { it.id }) { template ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(template.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(template.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { scope.launch(Dispatchers.IO) { graph.db.templates().delete(template.id) } }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabelsScreen(onBack: () -> Unit) {
    val graph = LocalGraph.current
    val labels by graph.db.labels().observe().collectAsState(initial = emptyList())
    var name by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.labels_title), onBack) },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(R.string.label_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                        Button(
                            onClick = {
                                if (name.isNotBlank()) {
                                    scope.launch(Dispatchers.IO) { graph.db.labels().insert(LabelEntity(name = name.trim())) }
                                    name = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            enabled = name.isNotBlank(),
                        ) {
                            Text(stringResource(R.string.add), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (labels.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.labels_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(labels, key = { it.id }) { label ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Label, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(label.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { scope.launch(Dispatchers.IO) { graph.db.labels().delete(label.id) } }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(onBack: () -> Unit) {
    val graph = LocalGraph.current
    val rules by graph.db.rules().observe().collectAsState(initial = emptyList())
    var field by remember { mutableStateOf("body") }
    var contains by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(MessageCategory.OTP.name) }
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.rules_title), onBack) },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.rules_new), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        SettingsChoiceRow {
                            SettingsChoice(stringResource(R.string.rule_field_body), field == "body") { field = "body" }
                            SettingsChoice(stringResource(R.string.rule_field_sender), field == "sender") { field = "sender" }
                        }
                        OutlinedTextField(
                            value = contains,
                            onValueChange = { contains = it },
                            label = { Text(stringResource(R.string.rule_contains)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                        Text(stringResource(R.string.rules_target_category), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SettingsChoiceRow {
                            MessageCategory.entries.forEach { item ->
                                SettingsChoice(stringResource(categoryLabel(item)), category == item.name) { category = item.name }
                            }
                        }
                        Button(
                            onClick = {
                                if (contains.isNotBlank()) {
                                    scope.launch(Dispatchers.IO) {
                                        graph.db.rules().insert(RuleEntity(field = field, contains = contains.trim(), category = category))
                                    }
                                    contains = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            enabled = contains.isNotBlank(),
                        ) {
                            Text(stringResource(R.string.add), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (rules.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.rules_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    val catName = MessageCategory.entries.firstOrNull { it.name == rule.category }
                        ?.let { stringResource(categoryLabel(it)) } ?: rule.category
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(
                                        if (rule.field == "body") R.string.rule_match_body else R.string.rule_match_sender,
                                        rule.contains,
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    stringResource(R.string.rule_category_result, catName),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(onClick = { scope.launch(Dispatchers.IO) { graph.db.rules().delete(rule.id) } }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---- Filtrage appels/SMS (partagé avec DualPhone) : écran complet + verrouillage PIN ----

private val SCREENING_MODES = listOf("BLACKLIST", "WHITELIST", "CONTACTS_ONLY", "BLOCK_UNKNOWN")

private fun formatMinutesOfDay(minutes: Int): String {
    val safe = ((minutes % (24 * 60)) + 24 * 60) % (24 * 60)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

private fun formatScreeningAt(at: Long): String =
    java.text.SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(java.util.Date(at))

@Composable
private fun screeningModeLabel(mode: String): String = stringResource(
    when (mode) {
        "WHITELIST" -> R.string.block_mode_whitelist
        "CONTACTS_ONLY" -> R.string.block_mode_contacts_only
        "BLOCK_UNKNOWN" -> R.string.block_mode_block_unknown
        else -> R.string.block_mode_blacklist
    },
)

@Composable
private fun screeningModeHelp(mode: String): String = stringResource(
    when (mode) {
        "WHITELIST" -> R.string.block_mode_whitelist_help
        "CONTACTS_ONLY" -> R.string.block_mode_contacts_only_help
        "BLOCK_UNKNOWN" -> R.string.block_mode_block_unknown_help
        else -> R.string.block_mode_blacklist_help
    },
)

@Composable
private fun ScreeningEmpty(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ScreeningNumberRow(
    number: String,
    icon: ImageVector,
    iconTint: Color,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(CircleShape).background(iconTint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(number, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        TextButton(onClick = onAction) { Text(actionLabel, color = MaterialTheme.colorScheme.error) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreeningTimeRow(label: String, minutes: Int, onChange: (Int) -> Unit) {
    var show by remember { mutableStateOf(false) }
    SettingsChoiceItem(
        title = label,
        value = formatMinutesOfDay(minutes),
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
            shape = RoundedCornerShape(24.dp),
            confirmButton = {
                Button(
                    onClick = { onChange(state.hour * 60 + state.minute); show = false },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.action_done))
                }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text(stringResource(R.string.action_cancel)) } },
            text = { TimePicker(state = state) },
        )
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
        shape = RoundedCornerShape(14.dp),
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Barrière de déverrouillage : exige le code PIN avant d'afficher les réglages de filtrage. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreeningPinGate(onBack: () -> Unit, onVerify: suspend (String) -> Boolean, onUnlocked: () -> Unit) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Scaffold(topBar = { SimpleTop(stringResource(R.string.screening_pin_unlock_title), onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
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
        PinStep.Root -> SableModalSheet(
            title = stringResource(R.string.screening_lock_title),
            icon = Icons.Filled.Lock,
            onDismiss = onDismiss,
        ) {
            SheetSectionCard {
                SheetActionRow(Icons.Filled.Lock, stringResource(R.string.screening_pin_change)) {
                    pendingChange = true; error = null; step = PinStep.Verify
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                SheetActionRow(Icons.Filled.Delete, stringResource(R.string.screening_pin_disable), tint = MaterialTheme.colorScheme.error) {
                    pendingChange = false; error = null; step = PinStep.Verify
                }
            }
        }

        PinStep.Verify -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(if (pendingChange) R.string.screening_pin_change else R.string.screening_pin_disable), fontWeight = FontWeight.Bold) },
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
                Button(
                    enabled = current.length == 6,
                    shape = RoundedCornerShape(12.dp),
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
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.screening_pin_set), fontWeight = FontWeight.Bold) },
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
                Button(
                    shape = RoundedCornerShape(12.dp),
                    onClick = { if (newPin.length == 6) { error = null; step = PinStep.Confirm } else error = tooShort },
                ) {
                    Text(stringResource(R.string.action_continue))
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )

        PinStep.Confirm -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.screening_pin_confirm), fontWeight = FontWeight.Bold) },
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
                Button(
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        when {
                            confirm.length != 6 -> error = tooShort
                            confirm != newPin -> { error = mismatch; confirm = "" }
                            else -> { onSave(newPin); onDismiss() }
                        }
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreeningLockCard(
    lockEnabled: Boolean,
    onVerify: suspend (String) -> Boolean,
    onSetPin: (String?) -> Unit,
    onLockSet: () -> Unit,
) {
    var dialog by remember { mutableStateOf<PinDialogMode?>(null) }
    SettingsSection(
        title = stringResource(R.string.screening_lock_title),
        description = stringResource(R.string.screening_lock_help),
        icon = Icons.Filled.Lock,
        iconTint = Color(0xFF6A1B9A),
    ) {
        SettingsChoiceItem(
            title = stringResource(R.string.screening_lock_title),
            value = if (lockEnabled) stringResource(R.string.screening_lock_on) else stringResource(R.string.screening_lock_off),
            icon = Icons.Filled.Lock,
            iconTint = Color(0xFF6A1B9A),
            onClick = { dialog = if (lockEnabled) PinDialogMode.Manage else PinDialogMode.Setup },
        )
    }
    dialog?.let { mode ->
        ScreeningPinDialog(
            mode = mode,
            onVerify = onVerify,
            onSave = { pin -> onSetPin(pin); if (pin != null) onLockSet() },
            onDismiss = { dialog = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreeningScreen(onBack: () -> Unit, onOpenRejected: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val lockEnabled by graph.settings.screeningLockFlow.collectAsState(initial = false)
    var unlocked by remember { mutableStateOf(false) }
    // Si un code PIN protège le filtrage, exiger sa saisie avant d'afficher les réglages.
    if (lockEnabled && !unlocked) {
        ScreeningPinGate(
            onBack = onBack,
            onVerify = { graph.settings.screeningPinMatches(it) },
            onUnlocked = { unlocked = true },
        )
        return
    }
    val blockedNumbers by graph.settings.sharedBlockedFlow.collectAsState(initial = emptySet())
    val allowedNumbers by graph.settings.sharedAllowedFlow.collectAsState(initial = emptySet())
    val policy by graph.settings.blockPolicyFlow.collectAsState(initial = BlockPolicy())
    var tab by remember { mutableIntStateOf(0) }
    var number by remember { mutableStateOf("") }
    var allowedNumber by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_block_list)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = onOpenRejected) {
                        Icon(Icons.AutoMirrored.Filled.Message, contentDescription = stringResource(R.string.blocked_sms_title))
                    }
                },
            )
        },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.block_tab_blacklist)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.block_tab_whitelist)) })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(stringResource(R.string.block_tab_policy)) })
            }
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (tab) {
                    0 -> {
                        item {
                            ScreeningNumberInput(
                                value = number,
                                onValue = { number = it },
                                hint = stringResource(R.string.number_hint),
                                help = stringResource(R.string.block_local_only),
                                action = stringResource(R.string.block_add),
                                onAdd = {
                                    val target = number
                                    number = ""
                                    scope.launch(Dispatchers.IO) { graph.messaging.block(target, false) }
                                },
                            )
                        }
                        if (blockedNumbers.isEmpty()) {
                            item { ScreeningEmpty(stringResource(R.string.block_empty)) }
                        } else {
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.blocked_title),
                                    icon = Icons.Filled.Block,
                                    iconTint = Color(0xFFD32F2F),
                                ) {
                                    blockedNumbers.sorted().forEachIndexed { index, item ->
                                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                        ScreeningNumberRow(
                                            number = item,
                                            icon = Icons.Filled.Block,
                                            iconTint = Color(0xFFD32F2F),
                                            actionLabel = stringResource(R.string.unblock),
                                            onAction = { scope.launch(Dispatchers.IO) { graph.messaging.unblock(item) } },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        item {
                            ScreeningNumberInput(
                                value = allowedNumber,
                                onValue = { allowedNumber = it },
                                hint = stringResource(R.string.number_hint),
                                help = stringResource(R.string.block_whitelist_subtitle),
                                action = stringResource(R.string.block_whitelist_add),
                                onAdd = {
                                    val target = allowedNumber
                                    allowedNumber = ""
                                    scope.launch(Dispatchers.IO) { graph.settings.setSharedAllowedNumber(target, true) }
                                },
                            )
                        }
                        if (allowedNumbers.isEmpty()) {
                            item { ScreeningEmpty(stringResource(R.string.block_whitelist_empty)) }
                        } else {
                            item {
                                SettingsSection(
                                    title = stringResource(R.string.block_tab_whitelist),
                                    icon = Icons.Filled.CheckCircle,
                                    iconTint = Color(0xFF2E7D32),
                                ) {
                                    allowedNumbers.sorted().forEachIndexed { index, item ->
                                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                        ScreeningNumberRow(
                                            number = item,
                                            icon = Icons.Filled.CheckCircle,
                                            iconTint = Color(0xFF2E7D32),
                                            actionLabel = stringResource(R.string.block_remove),
                                            onAction = { scope.launch(Dispatchers.IO) { graph.settings.setSharedAllowedNumber(item, false) } },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        item {
                            SettingsSection(
                                title = stringResource(R.string.block_mode_title),
                                icon = Icons.Filled.Shield,
                                iconTint = Color(0xFFD32F2F),
                            ) {
                                SCREENING_MODES.forEachIndexed { index, mode ->
                                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    val selected = policy.mode == mode
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .selectable(selected = selected, role = Role.RadioButton, onClick = {
                                                scope.launch(Dispatchers.IO) { graph.settings.setBlockPolicy(policy.copy(mode = mode)) }
                                            })
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    (if (selected) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.12f),
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                if (selected) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp),
                                                tint = if (selected) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(screeningModeLabel(mode), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                            Spacer(Modifier.height(2.dp))
                                            Text(screeningModeHelp(mode), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        RadioButton(selected = selected, onClick = null)
                                    }
                                }
                            }
                        }
                        item {
                            SettingsSection(
                                title = stringResource(R.string.block_silent_title),
                                icon = Icons.Filled.Notifications,
                                iconTint = Color(0xFF1565C0),
                            ) {
                                SettingsToggleRow(
                                    label = stringResource(R.string.block_silent_title),
                                    checked = policy.silentEnabled,
                                    subtitle = stringResource(R.string.block_silent_help),
                                    icon = Icons.Filled.Notifications,
                                    iconTint = Color(0xFF1565C0),
                                    onChange = { scope.launch(Dispatchers.IO) { graph.settings.setBlockPolicy(policy.copy(silentEnabled = it)) } },
                                )
                                if (policy.silentEnabled) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    ScreeningTimeRow(stringResource(R.string.block_silent_start), policy.silentStartMin) {
                                        scope.launch(Dispatchers.IO) { graph.settings.setBlockPolicy(policy.copy(silentStartMin = it)) }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    ScreeningTimeRow(stringResource(R.string.block_silent_end), policy.silentEndMin) {
                                        scope.launch(Dispatchers.IO) { graph.settings.setBlockPolicy(policy.copy(silentEndMin = it)) }
                                    }
                                }
                            }
                        }
                        item {
                            ScreeningLockCard(
                                lockEnabled = lockEnabled,
                                onVerify = { graph.settings.screeningPinMatches(it) },
                                onSetPin = { pin -> scope.launch(Dispatchers.IO) { graph.settings.setScreeningPin(pin) } },
                                onLockSet = { unlocked = true },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreeningNumberInput(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    help: String,
    action: String,
    onAdd: () -> Unit,
) {
    SettingsSection(title = hint, icon = Icons.Filled.Add, iconTint = Color(0xFF1565C0)) {
        Column(Modifier.padding(16.dp)) {
            Text(help, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = value,
                onValueChange = onValue,
                label = { Text(hint) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { if (value.isNotBlank()) onAdd() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(action) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedScreen(onBack: () -> Unit, onOpen: (Long) -> Unit = {}) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val rejected by graph.db.conversations().observeBlocked().collectAsState(initial = emptyList())
    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.blocked_sms_title), onBack) },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        if (rejected.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.blocked_sms_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(rejected, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpen(item.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.title.ifBlank { item.addressKey },
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    if (item.snippet.isBlank()) formatScreeningAt(item.timestamp) else item.snippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = {
                                    scope.launch(Dispatchers.IO) {
                                        val address = graph.db.participants().forConversation(item.id).firstOrNull()?.address
                                            ?: item.title
                                        graph.messaging.unblock(address)
                                    }
                                },
                            ) { Text(stringResource(R.string.unblock), color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
}

private data class MessageSearchHit(val message: MessageEntity, val name: String?, val preview: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.settings.flow.collectAsState(initial = Settings())
    val focusRequester = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    var mediaOnly by remember { mutableStateOf(false) }
    var linkOnly by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<MessageSearchHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(150)
        focusRequester.requestFocus()
    }
    LaunchedEffect(query, mediaOnly, linkOnly, selectedCategory) {
        val term = query.trim()
        if (term.length < 2 && !mediaOnly && !linkOnly && selectedCategory.isEmpty()) {
            hits = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(180)
        hits = withContext(Dispatchers.IO) {
            runCatching {
                graph.messaging.search(
                    query = term,
                    sender = "",
                    fromTs = 0,
                    toTs = 0,
                    mediaOnly = mediaOnly,
                    linkOnly = linkOnly,
                    category = selectedCategory,
                    sub = -999,
                    includePrivate = false,
                )
            }
                .getOrDefault(emptyList())
                .map { message ->
                    val revealed = graph.messaging.reveal(message).ifBlank { message.body }
                    MessageSearchHit(
                        message = message,
                        name = Phonebook.lookup(context, message.address).first,
                        preview = revealed.ifBlank { message.mimeSummary ?: "…" },
                    )
                }
        }
        searching = false
    }
    Scaffold(topBar = { SimpleTop(stringResource(R.string.search_messages_title), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp).focusRequester(focusRequester),
                        singleLine = true,
                        decorationBox = { inner ->
                            Box {
                                if (query.isEmpty()) {
                                    Text(
                                        stringResource(R.string.search_messages_hint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SettingsChoiceRow {
                SettingsChoice(stringResource(R.string.cat_all), !mediaOnly && !linkOnly && selectedCategory.isEmpty()) {
                    mediaOnly = false
                    linkOnly = false
                    selectedCategory = ""
                }
                SettingsChoice(stringResource(R.string.filter_media), mediaOnly) { mediaOnly = !mediaOnly }
                SettingsChoice(stringResource(R.string.filter_links), linkOnly) { linkOnly = !linkOnly }
                MessageCategory.entries.forEach { cat ->
                    SettingsChoice(stringResource(categoryLabel(cat)), selectedCategory == cat.name) {
                        selectedCategory = if (selectedCategory == cat.name) "" else cat.name
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            val hasFilters = mediaOnly || linkOnly || selectedCategory.isNotEmpty()
            when {
                query.trim().length < 2 && !hasFilters -> Text(
                    stringResource(R.string.search_messages_prompt),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                searching -> LinearProgressIndicator(Modifier.fillMaxWidth())
                hits.isEmpty() -> Text(
                    stringResource(R.string.search_messages_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(hits, key = { it.message.id }) { hit ->
                        val message = hit.message
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpen(message.conversationId) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ContactAvatar(hit.name ?: message.address, message.address, size = 42.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            hit.name ?: message.address,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            formatClock(message.timestamp, settings.easternDigits, Locale.getDefault()),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        hit.preview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledScreen(onBack: () -> Unit) {
    val graph = LocalGraph.current
    var items by remember { mutableStateOf<List<MessageEntity>>(emptyList()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) { graph.db.messages().pendingSends() }
    }
    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.scheduled_title), onBack) },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.scheduled_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items, key = { it.id }) { message ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    message.address,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                ) {
                                    Text(
                                        plainStatus(LocalContext.current, message.status),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                graph.messaging.reveal(message).ifBlank { message.body },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            val next = message.sendAt + 3_600_000
                                            graph.db.messages().update(message.copy(sendAt = next, status = "scheduled"))
                                            graph.messaging.reschedulePending()
                                            items = graph.db.messages().pendingSends()
                                        }
                                    },
                                ) {
                                    Text(stringResource(R.string.scheduled_shift))
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            graph.messaging.cancelQueued(message.id)
                                            items = graph.db.messages().pendingSends()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(stringResource(R.string.cancel_send))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun categoryLabel(category: MessageCategory): Int = when (category) {
    MessageCategory.PERSONAL -> R.string.cat_personal
    MessageCategory.TRANSACTION -> R.string.cat_transaction
    MessageCategory.OTP -> R.string.cat_otp
    MessageCategory.PROMO -> R.string.cat_promo
    MessageCategory.ALERT -> R.string.cat_alert
}

/** Écran des rappels extraits des SMS : rendez-vous, échéances, à valider. */
@Composable
fun RemindersScreen(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by graph.db.engagements().observePending().collectAsState(initial = emptyList())
    val dateFormat = remember {
        java.time.format.DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", Locale.getDefault())
    }
    Scaffold(
        topBar = { SimpleTop(stringResource(R.string.reminders_title), onBack) },
        bottomBar = { CopyrightFooter() },
    ) { padding ->
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.reminders_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items, key = { it.id }) { engagement ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 2.dp,
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    engagement.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (engagement.dueAt > 0L) {
                                    java.time.Instant.ofEpochMilli(engagement.dueAt)
                                        .atZone(java.time.ZoneId.systemDefault())
                                        .format(dateFormat)
                                } else {
                                    stringResource(R.string.reminders_no_date)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(onClick = { onOpen(engagement.conversationId) }) {
                                    Text(stringResource(R.string.reminders_open_conversation))
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            graph.db.engagements().delete(engagement.id)
                                            app.sable.worker.EngagementWorker.cancel(context, engagement.id)
                                        }
                                    },
                                ) {
                                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            graph.db.engagements().complete(engagement.id)
                                            app.sable.worker.EngagementWorker.cancel(context, engagement.id)
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(stringResource(R.string.reminders_done))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun plainStatus(context: Context, status: String): String = when (status) {
    "queued" -> context.getString(R.string.status_queued)
    "scheduled" -> context.getString(R.string.status_scheduled)
    "sending" -> context.getString(R.string.status_sending)
    "sent" -> context.getString(R.string.status_sent)
    "awaiting_delivery" -> context.getString(R.string.status_awaiting_delivery)
    "delivered" -> context.getString(R.string.status_delivered)
    "delivery_failed" -> context.getString(R.string.status_delivery_failed)
    "failed" -> context.getString(R.string.status_failed)
    "received" -> context.getString(R.string.status_received)
    "download" -> context.getString(R.string.status_download)
    "downloading" -> context.getString(R.string.status_downloading)
    else -> status
}

private fun messageFailureReason(context: Context, error: String?): String? {
    error?.takeIf { it.startsWith("generic_") }
        ?.substringAfter("generic_")
        ?.toIntOrNull()
        ?.let { return context.getString(R.string.sms_error_generic_code, it) }
    val reason = when (error) {
        "generic", "permission" -> R.string.sms_error_generic
        "no_service" -> R.string.sms_error_no_service
        "radio_off" -> R.string.sms_error_radio_off
        "null_pdu", "invalid_message" -> R.string.sms_error_invalid_message
        "limit_exceeded" -> R.string.sms_error_limit_exceeded
        "fdn_check_failure" -> R.string.sms_error_fdn_check_failure
        "security_exception" -> R.string.sms_error_security
        "invalid_subscription" -> R.string.sms_error_invalid_subscription
        "unsupported" -> R.string.sms_error_unsupported
        "send_exception" -> R.string.sms_error_send_exception
        else -> null
    } ?: return null
    return context.getString(reason)
}

private fun isOutgoingMessage(message: MessageEntity): Boolean =
    message.direction == "out" ||
        (message.status == "failed" && (!message.isMms || message.error != "download"))

private fun dayOf(timestamp: Long): LocalDate =
    java.time.Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("sable", text))
}

private data class ContactSuggestion(val name: String, val number: String)

private fun searchContacts(context: Context, query: String): List<ContactSuggestion> {
    val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI.buildUpon().appendPath(query).build()
    return context.contentResolver.query(
        uri,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        ),
        null,
        null,
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
    )?.use { cursor ->
        val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val numberIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val results = linkedMapOf<String, ContactSuggestion>()
        while (cursor.moveToNext() && results.size < 20) {
            val name = cursor.getString(nameIndex).orEmpty()
            val number = cursor.getString(numberIndex).orEmpty()
            if (number.isNotBlank()) results.putIfAbsent(number, ContactSuggestion(name, number))
        }
        results.values.toList()
    }.orEmpty()
}

private fun displayName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }

/** Vrai si l'utilisateur a activé la localisation dans les réglages système (GPS/réseau). */
private fun locationServicesEnabled(context: Context): Boolean {
    val manager = context.getSystemService(LocationManager::class.java) ?: return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return runCatching { manager.isLocationEnabled }.getOrDefault(false)
    }
    @Suppress("DEPRECATION")
    return runCatching {
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }.getOrDefault(false)
}

/** Ouvre l'écran système permettant d'activer la localisation. */
private fun openLocationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * Obtient une position : d'abord le dernier point connu, sinon une mesure fraîche (timeout 10 s).
 * Renvoie null si aucune position n'est disponible.
 */
private suspend fun requestCurrentLocation(context: Context): Pair<Double, Double>? {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    val providers = buildList {
        if (fine && runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
            add(LocationManager.GPS_PROVIDER)
        }
        if (runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
            add(LocationManager.NETWORK_PROVIDER)
        }
    }
    for (provider in providers) {
        runCatching { manager.getLastKnownLocation(provider) }.getOrNull()?.let { return it.latitude to it.longitude }
    }
    if (providers.isEmpty()) return null
    return withTimeoutOrNull(10_000) {
        suspendCancellableCoroutine { cont ->
            val provider = providers.first()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.getCurrentLocation(provider, null, context.mainExecutor) { location ->
                    if (cont.isActive) cont.resume(location?.let { it.latitude to it.longitude })
                }
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (cont.isActive) cont.resume(location.latitude to location.longitude)
                    }
                }
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                cont.invokeOnCancellation { runCatching { manager.removeUpdates(listener) } }
            }
        }
    }
}

/** Ouvre l'application de cartes sur les coordonnées (scheme geo:, repli sur Google Maps web). */
private fun openMaps(context: Context, latitude: Double, longitude: Double) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(LocationLinks.mapsUri(latitude, longitude)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: ActivityNotFoundException) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(LocationLinks.webUri(latitude, longitude)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val canAuth = remember {
        activity != null &&
            BiometricManager.from(activity).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }
    LaunchedEffect(Unit) {
        if (canAuth) unlockPrivate(context, onOk = onUnlocked, onFail = {})
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.lock_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(if (canAuth) R.string.lock_body else R.string.lock_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            if (canAuth) {
                Button(onClick = { unlockPrivate(context, onOk = onUnlocked, onFail = {}) }) {
                    Text(stringResource(R.string.lock_unlock))
                }
            } else {
                TextButton(onClick = onUnlocked) { Text(stringResource(R.string.lock_open_anyway)) }
            }
        }
    }
}

private fun unlockPrivate(context: Context, onOk: () -> Unit, onFail: () -> Unit) {
    val activity = context as? FragmentActivity ?: return onFail()
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val can = BiometricManager.from(activity).canAuthenticate(authenticators)
    if (can != BiometricManager.BIOMETRIC_SUCCESS) {
        onFail()
        return
    }
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onFail()
        },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(R.string.private_unlock_title))
        .setSubtitle(activity.getString(R.string.private_unlock_body))
        .setAllowedAuthenticators(authenticators)
        .build()
    prompt.authenticate(info)
}

private suspend fun expandShort(url: String): String = withContext(Dispatchers.IO) {
    var current = url
    repeat(4) {
        val connection = (URL(current).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "GET"
            connectTimeout = 4000
            readTimeout = 4000
            setRequestProperty("User-Agent", "Sable")
        }
        val next = runCatching { connection.getHeaderField("Location") }.getOrNull()
        connection.disconnect()
        if (next.isNullOrBlank()) return@withContext current
        current = if (next.startsWith("http")) next else URL(URL(current), next).toString()
    }
    current
}

@Composable
private fun ComposerMenuAction(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    iconTint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        enabled = enabled,
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (enabled) containerColor else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (enabled) iconTint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        text = {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        },
    )
}

@Suppress("unused")
private val keepFlow = flow<Int> { emit(0) }
