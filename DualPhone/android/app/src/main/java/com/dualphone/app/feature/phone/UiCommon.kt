package com.dualphone.app.feature.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dualphone.app.R
import com.dualphone.app.core.common.CallKind
import com.dualphone.app.core.common.CallerBadge
import com.dualphone.app.core.common.CallerBadgeKind
import com.dualphone.app.core.common.CapabilityStatus
import com.dualphone.app.core.common.PhoneNumbers
import com.dualphone.app.core.common.RelativeTime
import com.dualphone.app.core.common.TimeBucket
import com.dualphone.app.core.common.formatDurationParts
import com.dualphone.app.core.common.ltrSafe
import com.dualphone.app.core.common.relativeTime
import java.text.DateFormat
import java.util.Date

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

@Composable
fun messageText(message: UserMessage): String = when (message) {
    UserMessage.COPIED -> stringResource(R.string.msg_copied)
    UserMessage.PASTED -> stringResource(R.string.msg_pasted)
    UserMessage.CLIPBOARD_EMPTY -> stringResource(R.string.msg_clipboard_empty)
    UserMessage.CALL_NEEDS_ROLE -> stringResource(R.string.msg_call_needs_role)
    UserMessage.CALL_FAILED -> stringResource(R.string.msg_call_failed)
    UserMessage.CALL_PERMISSION -> stringResource(R.string.msg_call_permission)
    UserMessage.CALL_LOG_WRITE_PERMISSION -> stringResource(R.string.msg_call_log_write_permission)
    UserMessage.SPEED_EMPTY -> stringResource(R.string.msg_speed_empty)
    UserMessage.SAVED -> stringResource(R.string.msg_saved)
    UserMessage.SAVE_EMPTY -> stringResource(R.string.msg_save_empty)
    UserMessage.SAVE_FAILED -> stringResource(R.string.msg_save_failed)
    UserMessage.BLOCKED -> stringResource(R.string.msg_blocked)
    UserMessage.UNBLOCKED -> stringResource(R.string.msg_unblocked)
    UserMessage.DELETED -> stringResource(R.string.msg_deleted)
    UserMessage.IMPORT_OK -> stringResource(R.string.msg_import_ok)
    UserMessage.IMPORT_EMPTY -> stringResource(R.string.msg_import_empty)
    UserMessage.IMPORT_PERMISSION -> stringResource(R.string.msg_import_permission)
    UserMessage.IMPORT_FAILED -> stringResource(R.string.msg_import_failed)
    UserMessage.EXPORT_EMPTY -> stringResource(R.string.msg_export_empty)
    UserMessage.RESTORE_DONE -> stringResource(R.string.msg_restore)
    UserMessage.MERGE_DONE -> stringResource(R.string.msg_merge_ok)
    UserMessage.MERGE_FAILED -> stringResource(R.string.msg_merge_fail)
    UserMessage.SYNC_ASKED -> stringResource(R.string.msg_sync)
    UserMessage.SYNC_UNAVAILABLE -> stringResource(R.string.msg_sync_no)
    UserMessage.INVALID_BIRTHDAY -> stringResource(R.string.msg_birthday)
}

fun Context.toast(text: String) {
    Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}

fun Context.copyPlain(text: String) {
    val cm = getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("dualphone", text))
}

fun Context.pastePlain(): String? {
    val cm = getSystemService(ClipboardManager::class.java) ?: return null
    return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
}

// FLAG_ACTIVITY_NEW_TASK place l'app externe (Sable, composeur système…) dans sa propre tâche :
// sans ce drapeau, elle s'empilerait dans la tâche de DualPhone et le launcher rouvrirait
// l'app externe au lieu de DualPhone (« phone » ou « contacts »).
fun Context.handoffCall(number: String) {
    val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", PhoneNumbers.sanitizeDialInput(number), null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        startActivity(intent)
    } catch (_: Exception) {
        startActivity(
            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", PhoneNumbers.sanitizeDialInput(number), null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * Ouvre la conversation SMS du [number] en privilégiant l'app Sable du pack si elle est installée,
 * puis en retombant sur l'app de messagerie par défaut du système.
 */
fun Context.sendSmsTo(number: String, body: String? = null) {
    val uri = Uri.fromParts("smsto", PhoneNumbers.sanitizeDialInput(number), null)
    val base = Intent(Intent.ACTION_SENDTO, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (!body.isNullOrBlank()) base.putExtra("sms_body", body)
    val preferred = Intent(base).setPackage(SABLE_PACKAGE)
    val target = if (preferred.resolveActivity(packageManager) != null) preferred else base
    runCatching { startActivity(target) }
        .onFailure { runCatching { startActivity(base) } }
}

/** Package de l'app compagnon du pack (Sable, messagerie SMS/MMS). */
const val SABLE_PACKAGE = "app.sable"

@Composable
fun kindLabel(kind: CallKind): String = when (kind) {
    CallKind.INCOMING -> stringResource(R.string.kind_incoming)
    CallKind.OUTGOING -> stringResource(R.string.kind_outgoing)
    CallKind.MISSED -> stringResource(R.string.kind_missed)
    CallKind.REJECTED -> stringResource(R.string.kind_rejected)
    CallKind.BLOCKED -> stringResource(R.string.kind_blocked)
    CallKind.VOICEMAIL -> stringResource(R.string.kind_voicemail)
    CallKind.ANSWERED_EXTERNALLY -> stringResource(R.string.kind_external)
    CallKind.UNKNOWN -> stringResource(R.string.kind_unknown)
}

@Composable
fun callKindColor(kind: CallKind): Color {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (kind) {
        CallKind.MISSED, CallKind.REJECTED, CallKind.BLOCKED ->
            if (darkTheme) Color(0xFFFF6B6B) else Color(0xFFB3261E)
        CallKind.INCOMING, CallKind.ANSWERED_EXTERNALLY ->
            if (darkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
        CallKind.OUTGOING ->
            if (darkTheme) Color(0xFF64B5F6) else Color(0xFF1565C0)
        CallKind.VOICEMAIL ->
            if (darkTheme) Color(0xFFCE93D8) else Color(0xFF7B1FA2)
        CallKind.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
fun CallKindIcon(kind: CallKind, modifier: Modifier = Modifier) {
    val icon = when (kind) {
        CallKind.INCOMING, CallKind.ANSWERED_EXTERNALLY -> Icons.AutoMirrored.Filled.CallReceived
        CallKind.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
        CallKind.MISSED, CallKind.REJECTED, CallKind.BLOCKED -> Icons.AutoMirrored.Filled.CallMissed
        CallKind.VOICEMAIL -> Icons.Filled.Voicemail
        CallKind.UNKNOWN -> Icons.Filled.Call
    }
    Icon(icon, contentDescription = kindLabel(kind), tint = callKindColor(kind), modifier = modifier)
}

@Composable
fun relativeLabel(now: Long, then: Long): String {
    val rel: RelativeTime = relativeTime(now, then)
    return when (rel.bucket) {
        TimeBucket.JUST_NOW -> stringResource(R.string.time_now)
        TimeBucket.MINUTES -> stringResource(R.string.time_minutes, rel.amount)
        TimeBucket.HOURS -> stringResource(R.string.time_hours, rel.amount)
        TimeBucket.DAYS -> stringResource(R.string.time_days, rel.amount)
        TimeBucket.DATE -> DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(then))
    }
}

@Composable
fun durationLabel(seconds: Long): String {
    val (h, m, s) = formatDurationParts(seconds)
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else stringResource(R.string.duration_short, m, s)
}

fun displayNumber(number: String, restricted: Boolean, privateLabel: String, unknownLabel: String): String = when {
    restricted || number.isBlank() -> privateLabel
    else -> ltrSafe(number)
}

@Composable
fun statusLabel(code: String): String = when (code) {
    "available", "sync_on", "dual" -> stringResource(
        when (code) {
            "dual" -> R.string.diag_dual
            "sync_on" -> R.string.diag_sync_on
            else -> R.string.status_available
        },
    )
    "mono" -> stringResource(R.string.diag_mono)
    "none" -> stringResource(R.string.diag_no_sim)
    "permission" -> stringResource(R.string.status_permission)
    "restricted" -> stringResource(R.string.status_restricted)
    "no_account" -> stringResource(R.string.diag_no_account)
    "sync_off" -> stringResource(R.string.diag_sync_off)
    "missing" -> stringResource(R.string.diag_vm_no)
    else -> stringResource(R.string.status_unavailable)
}

fun CapabilityStatus.toCode(): String = when (this) {
    CapabilityStatus.AVAILABLE -> "available"
    CapabilityStatus.UNAVAILABLE -> "unavailable"
    CapabilityStatus.PERMISSION_MISSING -> "permission"
    CapabilityStatus.SYSTEM_RESTRICTED -> "restricted"
}

@Composable
fun callerBadgeText(badge: CallerBadge): String = when (badge.kind) {
    CallerBadgeKind.VERIFIED -> stringResource(R.string.cid_verified)
    CallerBadgeKind.SABLE -> when (badge.detail) {
        "TRANSACTION" -> stringResource(R.string.cid_sms_transaction)
        "ALERT" -> stringResource(R.string.cid_sms_alert)
        "PROMO" -> stringResource(R.string.cid_sms_promo)
        else -> stringResource(R.string.cid_sable_sms)
    }
    CallerBadgeKind.BUSINESS -> when (badge.detail) {
        "HEALTH" -> stringResource(R.string.cid_business_health)
        "FOOD" -> stringResource(R.string.cid_business_food)
        "SHOP" -> stringResource(R.string.cid_business_shop)
        "PUBLIC" -> stringResource(R.string.cid_business_public)
        else -> stringResource(R.string.cid_business_osm)
    }
    CallerBadgeKind.LABEL -> stringResource(R.string.cid_local_note)
    CallerBadgeKind.SPAM -> when (badge.detail) {
        "TELEMARKETING" -> stringResource(R.string.cid_telemarketing)
        else -> stringResource(R.string.cid_spam)
    }
    CallerBadgeKind.SPECIAL -> when (badge.detail) {
        "TOLL_FREE" -> stringResource(R.string.cid_toll_free)
        "CARRIER" -> stringResource(R.string.cid_carrier)
        else -> stringResource(R.string.cid_special)
    }
}

@Composable
fun CallerBadgePill(badge: CallerBadge, modifier: Modifier = Modifier) {
    val (bg, fg) = when (badge.kind) {
        CallerBadgeKind.VERIFIED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        CallerBadgeKind.SPAM -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon = when (badge.kind) {
        CallerBadgeKind.VERIFIED -> Icons.Filled.CheckCircle
        CallerBadgeKind.SABLE -> Icons.AutoMirrored.Filled.Message
        CallerBadgeKind.BUSINESS -> Icons.Filled.Business
        CallerBadgeKind.LABEL -> Icons.Filled.Label
        CallerBadgeKind.SPAM -> Icons.Filled.Warning
        CallerBadgeKind.SPECIAL -> Icons.Filled.Call
    }
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = bg,
        border = BorderStroke(0.5.dp, fg.copy(alpha = 0.25f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(11.dp))
            Text(
                callerBadgeText(badge),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Badge SIM premium de l'écran d'appel : pastille du slot, opérateur et numéro de la ligne. */
@Composable
fun SimBadgePill(
    index: Int?,
    label: String?,
    number: String?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = scheme.surfaceContainerHighest,
        border = BorderStroke(0.8.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(start = 5.dp, end = 13.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    (index ?: 1).toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onPrimary,
                )
            }
            Text(
                text = label ?: "SIM ${index ?: 1}",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            number?.let {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(14.dp)
                        .background(scheme.onSurface.copy(alpha = 0.18f)),
                )
                Text(
                    text = ltrSafe(it),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
