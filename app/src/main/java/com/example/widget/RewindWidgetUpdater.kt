package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.example.RewindApplication
import com.example.data.model.AppCategory
import com.example.util.DateUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object RewindWidgetUpdater {

    private val asyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAsync(context: Context) {
        val appContext = context.applicationContext
        asyncScope.launch {
            updateAll(appContext)
        }
    }

    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return

        val todayIds = manager.getAppWidgetIds(ComponentName(appContext, TodayWastedWidgetProvider::class.java))
        val yearWastedIds = manager.getAppWidgetIds(ComponentName(appContext, YearWastedWidgetProvider::class.java))
        val yearProdIds = manager.getAppWidgetIds(ComponentName(appContext, YearProductiveWidgetProvider::class.java))

        if (todayIds.isEmpty() && yearWastedIds.isEmpty() && yearProdIds.isEmpty()) return

        val container = (appContext as? RewindApplication)?.container ?: return
        val prefs = container.preferencesManager.preferencesFlow.first()
        val source = if (prefs.demoModeEnabled) "DEMO" else "LIVE"
        val apps = container.database.appMetaDao().getAll()
        val catByPkg = apps.associate { entity ->
            entity.packageName to runCatching { AppCategory.valueOf(entity.category) }.getOrDefault(AppCategory.NEUTRAL)
        }
        val usageRows = container.database.usageDao().getDailyUsage(source)

        val todayKey = DateUtil.todayKey()
        val yearPrefix = "${DateUtil.currentYear()}-"

        var todayTotal = 0
        var todayWasted = 0
        var yearTotal = 0
        var yearWasted = 0
        var yearProductive = 0

        for (row in usageRows) {
            val mins = row.minutes.coerceAtLeast(0)
            if (mins == 0) continue
            val cat = catByPkg[row.packageName] ?: AppCategory.NEUTRAL

            if (row.dateKey == todayKey) {
                todayTotal += mins
                if (cat == AppCategory.WASTED) todayWasted += mins
            }
            if (row.dateKey.startsWith(yearPrefix)) {
                yearTotal += mins
                when (cat) {
                    AppCategory.WASTED -> yearWasted += mins
                    AppCategory.PRODUCTIVE -> yearProductive += mins
                    AppCategory.NEUTRAL -> Unit
                }
            }
        }

        if (todayIds.isNotEmpty()) {
            val views = RewindWidgetRenderer.buildRemoteViews(
                context = appContext,
                kind = RewindWidgetKind.TODAY_WASTED,
                metric = WidgetMetricSnapshot(
                    minutes = todayWasted,
                    sharePercent = RewindWidgetRenderer.computePercent(todayWasted, todayTotal)
                )
            )
            manager.updateAppWidget(todayIds, views)
        }

        if (yearWastedIds.isNotEmpty()) {
            val views = RewindWidgetRenderer.buildRemoteViews(
                context = appContext,
                kind = RewindWidgetKind.YEAR_WASTED,
                metric = WidgetMetricSnapshot(
                    minutes = yearWasted,
                    sharePercent = RewindWidgetRenderer.computePercent(yearWasted, yearTotal)
                )
            )
            manager.updateAppWidget(yearWastedIds, views)
        }

        if (yearProdIds.isNotEmpty()) {
            val views = RewindWidgetRenderer.buildRemoteViews(
                context = appContext,
                kind = RewindWidgetKind.YEAR_PRODUCTIVE,
                metric = WidgetMetricSnapshot(
                    minutes = yearProductive,
                    sharePercent = RewindWidgetRenderer.computePercent(yearProductive, yearTotal)
                )
            )
            manager.updateAppWidget(yearProdIds, views)
        }
    }
}
