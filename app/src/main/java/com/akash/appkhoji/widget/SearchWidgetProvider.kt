package com.akash.appkhoji.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.akash.appkhoji.R
import com.akash.appkhoji.ui.popup.SearchPopupActivity

class SearchWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (widgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(widgetId)
            updateWidget(context, appWidgetManager, widgetId, options)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidget(context, appWidgetManager, appWidgetId, newOptions)
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetId: Int,
        options: Bundle?,
    ) {
        val intent = Intent(context, SearchPopupActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            widgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val minWidthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val layoutRes = if (minWidthDp >= WIDE_BAR_THRESHOLD_DP) {
            // 2+ cells wide: sleek, shorter pill search bar (38dp tall, vertically centered).
            R.layout.widget_search_bar
        } else {
            // 1 cell wide: full-height compact square/pill icon.
            R.layout.widget_search_compact
        }

        val views = RemoteViews(context.packageName, layoutRes).apply {
            setOnClickPendingIntent(R.id.widget_search_root, pendingIntent)
        }
        appWidgetManager.updateAppWidget(widgetId, views)
    }

    companion object {
        private const val WIDE_BAR_THRESHOLD_DP = 115
    }
}
