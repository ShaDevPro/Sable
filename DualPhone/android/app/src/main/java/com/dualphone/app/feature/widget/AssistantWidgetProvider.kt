package com.dualphone.app.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.dualphone.app.R

/**
 * Widget « Assistant IA » : posé sur l'écran d'accueil depuis le sélecteur
 * de widgets natif, un appui ouvre directement le dialogue vocal de
 * l'assistant — sans ouvrir l'application. Appels, SMS (via Sable),
 * contacts, recherche internet : tout se pilote depuis la popup flottante,
 * qui se referme d'elle-même dès qu'une action confirmée est exécutée.
 */
class AssistantWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, render(context))
    }

    private fun render(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_assistant)
        views.setOnClickPendingIntent(R.id.widget_root, openAssistant(context))
        return views
    }

    private fun openAssistant(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            REQUEST_ASSISTANT,
            Intent(context, AssistantWidgetActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private companion object {
        const val REQUEST_ASSISTANT = 8100
    }
}
