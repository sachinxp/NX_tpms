package com.example.treel_tpms.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.treel_tpms.MainActivity
import com.example.treel_tpms.R
import com.example.treel_tpms.data.db.AppDatabase
import com.example.treel_tpms.data.model.TyrePosition
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class TpmsWidgetReceiver : AppWidgetProvider() {

    @Inject
    lateinit var database: AppDatabase

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    private fun updateWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        scope.launch {
            val readings = database.sensorReadingDao().getAllReadings().first()

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.tpms_widget)

                val intent = Intent(context, MainActivity::class.java)
                val pendingIntent = PendingIntent.getActivity(
                    context, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

                if (readings.isEmpty()) {
                    views.setTextViewText(R.id.widget_status, "Status: Monitoring")
                } else {
                    val latest = readings.first()
                    val pos = latest.tyrePosition.name.replace("_", " ")
                    views.setTextViewText(R.id.widget_status, "$pos: ${"%.1f".format(latest.pressurePsi)} PSI")
                }

                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // Handle updates from service if needed
    }
}
