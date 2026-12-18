package app.sable.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.sable.R
import app.sable.widget.AssistantWidgetProvider

/**
 * Invitation à poser le widget météo/assistant sur l'écran d'accueil.
 *
 * Anti-spam garanti : la carte s'affiche au maximum UNE fois (flag persistant),
 * jamais si le widget est déjà posé, et une demande d'épinglage réussie la
 * retire définitivement. L'entrée dans les réglages reste disponible sans
 * jamais relancer d'affichage automatique.
 */
object WidgetPromo {

    private const val PREFS = "widget_promo"
    private const val KEY_DISMISSED = "dismissed"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDismissed(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DISMISSED, false)

    /** Vu/agie : plus jamais d'affichage automatique. */
    fun dismiss(context: Context) {
        prefs(context).edit().putBoolean(KEY_DISMISSED, true).apply()
    }

    /** Vrai si au moins une instance du widget est déjà posée sur l'écran d'accueil. */
    fun isWidgetAdded(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        val ids = manager.getAppWidgetIds(ComponentName(context, AssistantWidgetProvider::class.java))
        return ids != null && ids.isNotEmpty()
    }

    /**
     * Demande au lanceur d'épingler le widget (dialog système, Android 8+).
     * Renvoie false si le lanceur ne supporte pas l'épinglage : afficher
     * alors les instructions manuelles.
     */
    fun requestPin(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(context, AssistantWidgetProvider::class.java)
        val ok = runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
        if (ok) dismiss(context)
        return ok
    }
}

/**
 * Carte premium « météo sur l'écran d'accueil » : dégradé de conteneurs,
 * pastille icône météo, bouton d'ajout natif (requestPinAppWidget) et
 * fermeture définitive. Invisible si déjà posée/agie.
 */
@Composable
fun WidgetPromoCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var visible by rememberSaveable { mutableStateOf(true) }
    var showHelp by remember { mutableStateOf(false) }
    if (!visible) return
    val alreadyAdded = remember { WidgetPromo.isWidgetAdded(context) }
    val alreadyDismissed = remember { WidgetPromo.isDismissed(context) }
    if (alreadyAdded || alreadyDismissed) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.60f),
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.50f),
                    ),
                ),
            )
            .padding(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_w_cloudy),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.widget_promo_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        stringResource(R.string.widget_promo_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        WidgetPromo.dismiss(context)
                        visible = false
                    },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.close),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    if (!WidgetPromo.requestPin(context)) showHelp = true
                    if (WidgetPromo.isDismissed(context)) visible = false
                }) {
                    Text(stringResource(R.string.widget_promo_add))
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    WidgetPromo.dismiss(context)
                    visible = false
                }) {
                    Text(stringResource(R.string.widget_promo_later))
                }
            }
        }
    }

    if (showHelp) {
        WidgetPinHelpDialog(onDismiss = { showHelp = false })
    }
}

/** Dialogue de secours : instructions manuelles si le lanceur refuse l'épinglage. */
@Composable
fun WidgetPinHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.widget_help_title)) },
        text = { Text(stringResource(R.string.widget_help_body)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.widget_help_ok)) }
        },
    )
}
