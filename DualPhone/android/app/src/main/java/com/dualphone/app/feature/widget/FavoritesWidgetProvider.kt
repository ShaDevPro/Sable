package com.dualphone.app.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.view.View
import android.widget.RemoteViews
import com.dualphone.app.R
import com.dualphone.app.feature.phone.PhoneActivity
import com.dualphone.app.feature.phone.SABLE_PACKAGE

class FavoritesWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val pending = goAsync()
        Thread {
            try {
                val favorites = loadFavorites(context)
                for (id in ids) manager.updateAppWidget(id, render(context, favorites, id))
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun render(context: Context, favorites: List<Pair<String, String>>, widgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_favorites)
        views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_favorites_label))
        val boxes = listOf(R.id.row1_box, R.id.row2_box, R.id.row3_box, R.id.row4_box)
        val names = listOf(R.id.row1, R.id.row2, R.id.row3, R.id.row4)
        val messageButtons = listOf(R.id.row1_msg, R.id.row2_msg, R.id.row3_msg, R.id.row4_msg)
        boxes.forEachIndexed { index, boxId ->
            val item = favorites.getOrNull(index)
            if (item == null) {
                if (index == 0 && favorites.isEmpty()) {
                    views.setViewVisibility(boxId, View.VISIBLE)
                    views.setTextViewText(names[index], context.getString(R.string.widget_empty))
                    views.setViewVisibility(messageButtons[index], View.GONE)
                    views.setOnClickPendingIntent(names[index], openDialer(context, null, widgetId * 100 + index))
                } else {
                    views.setViewVisibility(boxId, View.GONE)
                }
                return@forEachIndexed
            }
            views.setViewVisibility(boxId, View.VISIBLE)
            views.setTextViewText(names[index], item.first)
            views.setViewVisibility(messageButtons[index], View.VISIBLE)
            views.setOnClickPendingIntent(names[index], openDialer(context, item.second, widgetId * 100 + index))
            views.setOnClickPendingIntent(messageButtons[index], openMessage(context, item.second, widgetId * 100 + index + 50))
        }
        return views
    }

    private fun openDialer(context: Context, number: String?, request: Int): PendingIntent {
        val intent = Intent(context, PhoneActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!number.isNullOrBlank()) {
                action = Intent.ACTION_DIAL
                data = Uri.fromParts("tel", number, null)
            }
        }
        return PendingIntent.getActivity(
            context,
            request,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openMessage(context: Context, number: String, request: Int): PendingIntent {
        val base = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val preferred = Intent(base).setPackage(SABLE_PACKAGE)
        val target = if (preferred.resolveActivity(context.packageManager) != null) preferred else base
        return PendingIntent.getActivity(
            context,
            request,
            target,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun loadFavorites(context: Context): List<Pair<String, String>> {
        if (context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val out = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.STARRED,
            ),
            "${ContactsContract.CommonDataKinds.Phone.STARRED}=1",
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        )?.use { cursor ->
            val name = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val number = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && out.size < 4) {
                val n = cursor.getString(number) ?: continue
                out += (cursor.getString(name) ?: n) to n
            }
        }
        return out
    }
}
