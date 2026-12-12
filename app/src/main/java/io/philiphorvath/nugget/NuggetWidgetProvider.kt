package io.philiphorvath.nugget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class NuggetWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_nugget)
        views.setOnClickPendingIntent(R.id.widget_add, launch(context, voice = false))
        views.setOnClickPendingIntent(R.id.widget_mic, launch(context, voice = true))
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    private fun launch(context: Context, voice: Boolean): PendingIntent {
        val intent = Intent(context, QuickAddActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(QuickAddActivity.EXTRA_VOICE, voice)
        return PendingIntent.getActivity(
            context,
            if (voice) 2 else 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
