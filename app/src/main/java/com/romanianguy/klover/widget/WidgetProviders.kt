package com.romanianguy.klover.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import org.koin.core.context.GlobalContext

// the widgets are drawn by WidgetUpdater, which lives as long as the app process; these only wake it
abstract class KloverWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) = refresh()

    override fun onEnabled(context: Context) = refresh()

    // a new day changes the streak, and so does the clock being set
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> refresh()
        }
    }

    private fun refresh() {
        GlobalContext.getOrNull()?.get<WidgetUpdater>()?.refresh()
    }
}

class ContinueWidgetProvider : KloverWidgetProvider()

class StreakWidgetProvider : KloverWidgetProvider()
