package com.example

import android.content.Context
import com.example.data.local.PreferencesManager
import com.example.data.local.RewindDatabase
import com.example.data.provider.AndroidUsageDataProvider
import com.example.data.provider.DemoUsageDataProvider
import com.example.data.provider.UsageBackfillManager
import com.example.data.repository.LiveSessionTracker
import com.example.data.repository.RewindRepository
import com.example.widget.RewindWidgetUpdater

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: RewindDatabase by lazy { RewindDatabase.getInstance(appContext) }
    val preferencesManager: PreferencesManager by lazy { PreferencesManager(appContext) }
    val androidUsageProvider: AndroidUsageDataProvider by lazy { AndroidUsageDataProvider(appContext) }
    val demoUsageProvider: DemoUsageDataProvider by lazy { DemoUsageDataProvider() }
    val liveSessionTracker: LiveSessionTracker by lazy { LiveSessionTracker() }
    val usageBackfillManager: UsageBackfillManager by lazy {
        UsageBackfillManager(appContext, database.usageSessionDao())
    }

    val repository: RewindRepository by lazy {
        RewindRepository(
            appMetaDao = database.appMetaDao(),
            usageDao = database.usageDao(),
            usageSessionDao = database.usageSessionDao(),
            syncQueueDao = database.syncQueueDao(),
            timeHolderDao = database.timeHolderDao(),
            preferencesManager = preferencesManager,
            androidProvider = androidUsageProvider,
            demoProvider = demoUsageProvider,
            backfillManager = usageBackfillManager,
            liveSessionTracker = liveSessionTracker,
            onUsageDataChanged = { RewindWidgetUpdater.refreshAsync(appContext) }
        )
    }
}
