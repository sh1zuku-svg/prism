package com.lampa.nativeapp.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.lampa.nativeapp.LampaApplication
import com.lampa.nativeapp.MainActivity
import com.lampa.nativeapp.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class LampaContinueWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, LampaContinueWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                onUpdate(context, mgr, ids)
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? LampaApplication
                val items = app?.container?.repository?.observeContinueWatching()?.first()?.take(3).orEmpty()

                for (widgetId in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_continue_watching)

                    val openHomeIntent = PendingIntent.getActivity(
                        context,
                        0,
                        Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_header, openHomeIntent)

                    val refreshIntent = PendingIntent.getBroadcast(
                        context,
                        1,
                        Intent(context, LampaContinueWidgetProvider::class.java).apply { action = ACTION_REFRESH },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_refresh, refreshIntent)

                    val rowIds = listOf(
                        Triple(R.id.widget_row_1, R.id.widget_title_1, R.id.widget_meta_1),
                        Triple(R.id.widget_row_2, R.id.widget_title_2, R.id.widget_meta_2),
                        Triple(R.id.widget_row_3, R.id.widget_title_3, R.id.widget_meta_3)
                    )

                    if (items.isEmpty()) {
                        views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                        views.setOnClickPendingIntent(R.id.widget_empty, openHomeIntent)
                        rowIds.forEach { (r, _, _) -> views.setViewVisibility(r, View.GONE) }
                    } else {
                        views.setViewVisibility(R.id.widget_empty, View.GONE)
                        rowIds.forEachIndexed { idx, (rowId, titleId, metaId) ->
                            val item = items.getOrNull(idx)
                            if (item == null) {
                                views.setViewVisibility(rowId, View.GONE)
                            } else {
                                views.setViewVisibility(rowId, View.VISIBLE)
                                views.setTextViewText(titleId, item.title)
                                val pct = item.progressPercent
                                val meta = when {
                                    pct != null && pct > 0 -> "$pct%"
                                    item.year.isNotBlank() -> item.year
                                    else -> item.mediaType.apiValue.uppercase()
                                }
                                views.setTextViewText(metaId, meta)

                                val detailIntent = PendingIntent.getActivity(
                                    context,
                                    100 + idx,
                                    Intent(context, MainActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        putExtra("extra_card_id", item.id)
                                        putExtra("extra_media_type", item.mediaType.apiValue)
                                    },
                                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                                )
                                views.setOnClickPendingIntent(rowId, detailIntent)
                            }
                        }
                    }

                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ACTION_REFRESH = "com.lampa.nativeapp.widget.ACTION_REFRESH"

        fun requestUpdate(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, LampaContinueWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, LampaContinueWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
