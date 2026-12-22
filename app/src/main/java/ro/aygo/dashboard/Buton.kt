package ro.aygo.dashboard

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Butonul mare de pe ecranul principal. Nu se actualizeaza singur, deci nu consuma nimic. */
class Buton : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, id: IntArray) {
        val v = RemoteViews(c.packageName, R.layout.buton)
        v.setOnClickPendingIntent(R.id.buton, PendingIntent.getActivity(c, 9, Intent(c, Sigla::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT))
        m.updateAppWidget(id, v)
    }
}
