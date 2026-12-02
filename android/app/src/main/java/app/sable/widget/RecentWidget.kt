package app.sable.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import app.sable.MainActivity
import app.sable.R
import app.sable.SableApp
import app.sable.db.ConversationEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RecentWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val conversations = load(context)
                for (id in ids) manager.updateAppWidget(id, render(context, conversations))
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val CALL_CODE_OFFSET = 100_000

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, RecentWidget::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val appContext = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                val conversations = load(appContext)
                for (id in ids) manager.updateAppWidget(id, render(appContext, conversations))
            }
        }

        private suspend fun load(context: Context): List<ConversationEntity> = runCatching {
            val app = context.applicationContext as? SableApp ?: return@runCatching emptyList()
            app.graph.db.conversations().recent(4)
        }.getOrDefault(emptyList())

        private fun render(context: Context, conversations: List<ConversationEntity>): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_recent)
            val rows = listOf(R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3, R.id.widget_row_4)
            val titles = listOf(R.id.widget_title_1, R.id.widget_title_2, R.id.widget_title_3, R.id.widget_title_4)
            val snippets = listOf(R.id.widget_snippet_1, R.id.widget_snippet_2, R.id.widget_snippet_3, R.id.widget_snippet_4)
            val callButtons = listOf(R.id.widget_call_1, R.id.widget_call_2, R.id.widget_call_3, R.id.widget_call_4)
            rows.forEachIndexed { index, row ->
                val conversation = conversations.getOrNull(index)
                if (conversation == null) {
                    views.setViewVisibility(row, View.GONE)
                } else {
                    views.setViewVisibility(row, View.VISIBLE)
                    views.setTextViewText(titles[index], conversation.title)
                    views.setTextViewText(
                        snippets[index],
                        if (conversation.privateLocked) context.getString(R.string.notif_private) else conversation.snippet,
                    )
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        data = Uri.parse("sable://conversation/${conversation.id}")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    views.setOnClickPendingIntent(
                        row,
                        PendingIntent.getActivity(
                            context,
                            conversation.id.toInt(),
                            openIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                    bindCall(context, views, callButtons[index], conversation)
                }
            }
            return views
        }

        private fun bindCall(context: Context, views: RemoteViews, buttonId: Int, conversation: ConversationEntity) {
            val address = conversation.addressKey.substringBefore("|")
            if (conversation.isGroup || address.isBlank()) {
                views.setViewVisibility(buttonId, View.GONE)
                return
            }
            views.setViewVisibility(buttonId, View.VISIBLE)
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$address")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val dualPhoneIntent = Intent(dialIntent).setPackage("com.dualphone.app")
            val target = dualPhoneIntent.takeIf { it.resolveActivity(context.packageManager) != null } ?: dialIntent
            views.setOnClickPendingIntent(
                buttonId,
                PendingIntent.getActivity(
                    context,
                    conversation.id.toInt() + CALL_CODE_OFFSET,
                    target,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
    }
}
