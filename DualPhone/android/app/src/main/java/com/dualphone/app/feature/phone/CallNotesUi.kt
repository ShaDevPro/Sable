package com.dualphone.app.feature.phone

import android.Manifest
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dualphone.app.R
import java.util.Calendar
import java.util.Locale

/** Délai de rappel choisi par l'utilisateur pour « Rappeler X » (T7). */
enum class CallReminderOption { NONE, ONE_HOUR, TOMORROW_MORNING, CUSTOM }

/**
 * Chantier T7 : dialogue post-appel « Ajouter une note » — saisie texte ou
 * dictée vocale (SpeechRecognizer, comme l'assistant) + option « Rappel »
 * (1 h, demain matin, heure choisie) servie par WorkManager.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallNoteDialog(
    number: String,
    name: String?,
    onDismiss: () -> Unit,
    onSave: (note: String, reminderDelayMs: Long?) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var micDenied by remember { mutableStateOf(false) }
    var reminder by remember { mutableStateOf(CallReminderOption.NONE) }
    var customHour by remember { mutableStateOf(9) }
    var customMinute by remember { mutableStateOf(0) }
    var showTimePicker by remember { mutableStateOf(false) }

    // Dictée : la base mémorise le texte saisi avant le micro ; le partiel
    // s'affiche en direct et le final s'accumule après la base.
    var dictationBase by remember { mutableStateOf("") }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
        }
    }

    val startDictation: () -> Unit = {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching { recognizer?.destroy() }
            val rec = SpeechRecognizer.createSpeechRecognizer(context)
            rec.setRecognitionListener(NoteRecognitionListener(
                handlePartial = { partial ->
                    text = (dictationBase + " " + partial).trim()
                },
                handleFinal = { final ->
                    val merged = (dictationBase + " " + final).trim()
                    text = merged
                    dictationBase = merged
                    listening = false
                },
                handleError = {
                    // Échec (silence, service occupé) : on restaure la saisie d'avant la dictée.
                    text = dictationBase
                    listening = false
                },
            ))
            rec.startListening(
                com.dualphone.app.agent.AgentVoice.buildSpeechIntent(
                    Locale.getDefault().toLanguageTag(),
                ),
            )
            recognizer = rec
            dictationBase = text
            listening = true
            micDenied = false
        }
    }
    val stopDictation: () -> Unit = {
        runCatching { recognizer?.cancel() }
        listening = false
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startDictation() else micDenied = true
    }

    val stopAndDismiss = {
        if (listening) stopDictation()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = stopAndDismiss,
        title = {
            Text(
                stringResource(
                    R.string.call_note_title,
                    name?.takeIf(String::isNotBlank) ?: number,
                ),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        dictationBase = it
                    },
                    label = { Text(stringResource(R.string.call_note_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 6,
                    trailingIcon = {
                        IconButton(onClick = {
                            if (listening) stopDictation() else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) startDictation() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }) {
                            Icon(
                                if (listening) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = stringResource(
                                    if (listening) R.string.call_note_dictation_stop
                                    else R.string.call_note_dictation_start,
                                ),
                                tint = if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                )
                if (listening) {
                    Text(
                        stringResource(R.string.call_note_listening),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (micDenied) {
                    Text(
                        stringResource(R.string.call_note_mic_denied),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.call_note_reminder_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilterChip(
                        selected = reminder == CallReminderOption.ONE_HOUR,
                        onClick = {
                            reminder =
                                if (reminder == CallReminderOption.ONE_HOUR) CallReminderOption.NONE
                                else CallReminderOption.ONE_HOUR
                        },
                        label = { Text(stringResource(R.string.call_note_reminder_1h)) },
                    )
                    FilterChip(
                        selected = reminder == CallReminderOption.TOMORROW_MORNING,
                        onClick = {
                            reminder =
                                if (reminder == CallReminderOption.TOMORROW_MORNING) CallReminderOption.NONE
                                else CallReminderOption.TOMORROW_MORNING
                        },
                        label = { Text(stringResource(R.string.call_note_reminder_tomorrow)) },
                    )
                    FilterChip(
                        selected = reminder == CallReminderOption.CUSTOM,
                        onClick = {
                            if (reminder == CallReminderOption.CUSTOM) {
                                reminder = CallReminderOption.NONE
                            } else {
                                showTimePicker = true
                            }
                        },
                        label = {
                            Text(
                                if (reminder == CallReminderOption.CUSTOM) {
                                    "%02d:%02d".format(customHour, customMinute)
                                } else {
                                    stringResource(R.string.call_note_reminder_choose)
                                },
                            )
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (listening) stopDictation()
                    val delay = callReminderDelayMs(reminder, customHour, customMinute)
                    onSave(text, delay)
                },
                enabled = text.isNotBlank() || reminder != CallReminderOption.NONE,
            ) {
                Text(stringResource(R.string.call_note_save))
            }
        },
        dismissButton = {
            TextButton(onClick = stopAndDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = customHour,
            initialMinute = customMinute,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context),
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.call_note_reminder_pick_title)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    customHour = state.hour
                    customMinute = state.minute
                    reminder = CallReminderOption.CUSTOM
                    showTimePicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** Convertit l'option de rappel en délai effectif (millisecondes), ou null. */
fun callReminderDelayMs(option: CallReminderOption, hour: Int, minute: Int): Long? = when (option) {
    CallReminderOption.NONE -> null
    CallReminderOption.ONE_HOUR -> 60L * 60 * 1000
    CallReminderOption.TOMORROW_MORNING -> {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DATE, 1)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        (cal.timeInMillis - System.currentTimeMillis()).coerceAtLeast(60_000L)
    }
    CallReminderOption.CUSTOM -> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        var delay = cal.timeInMillis - System.currentTimeMillis()
        if (delay < 60_000L) delay += 24L * 60 * 60 * 1000
        delay
    }
}

/** Adaptateur SpeechRecognizer minimal pour la dictée des notes d'appel. */
private class NoteRecognitionListener(
    private val handlePartial: (String) -> Unit,
    private val handleFinal: (String) -> Unit,
    private val handleError: (Int) -> Unit,
) : android.speech.RecognitionListener {
    override fun onReadyForSpeech(params: android.os.Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onError(error: Int) = handleError(error)
    override fun onResults(results: android.os.Bundle?) {
        val text = results
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            .orEmpty()
        if (text.isNotBlank()) handleFinal(text) else handleError(SpeechRecognizer.ERROR_NO_MATCH)
    }

    override fun onPartialResults(partialResults: android.os.Bundle?) {
        val text = partialResults
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            .orEmpty()
        if (text.isNotBlank()) handlePartial(text)
    }

    override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
}
