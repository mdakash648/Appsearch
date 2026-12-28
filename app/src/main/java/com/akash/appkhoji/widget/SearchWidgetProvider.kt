package com.akash.appkhoji.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.akash.appkhoji.R
import com.akash.appkhoji.ui.popup.SearchPopupActivity

class SearchWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val intent = Intent(context, SearchPopupActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_search_bar)
            views.setOnClickPendingIntent(R.id.widget_search_root, pendingIntent)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
