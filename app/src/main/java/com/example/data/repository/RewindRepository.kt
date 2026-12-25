package com.example.data.repository

import android.graphics.Bitmap
import com.example.data.backup.BackupSerializer
import com.example.data.backup.ImportedBackup
import com.example.data.local.AppMetaDao
import com.example.data.local.AppMetaEntity
import com.example.data.local.DailySummaryEntity
import com.example.data.local.DailyUsageEntity
import com.example.data.local.HourlyUsageEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.SyncQueueDao
import com.example.data.local.SyncQueueEntity
import com.example.data.local.UsageDao
import com.example.data.model.AppCategory
import com.example.data.model.AppMeta
import com.example.data.model.CapsuleCorner
import com.example.data.model.DailyAppUsage
import com.example.data.model.DailySummary
import com.example.data.model.HourlyBucket
import com.example.data.model.PillTimerMode
import com.example.data.model.RoastTone
import com.example.data.model.SyncStatus
import com.example.data.model.ThemePreference
import com.example.data.model.UserPreferences
import com.example.data.provider.AndroidUsageDataProvider
import com.example.data.provider.DemoUsageDataProvider
import com.example.util.DateUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RewindRepository(
    private val appMetaDao: AppMetaDao,
    private val usageDao: UsageDao,
    private val syncQueueDao: SyncQueueDao,
    private val preferencesManager: PreferencesManager,
    private val androidProvider: AndroidUsageDataProvider,
    private val demoProvider: DemoUsageDataProvider
) {

    val preferencesFlow: Flow<UserPreferences> = preferencesManager.preferencesFlow

    private val activeSourceFlow: Flow<String> = preferencesFlow.map {
        if (it.demoModeEnabled) "DEMO" else "LIVE"
    }

    val appsFlow: Flow<List<AppMeta>> = appMetaDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val dailyUsageFlow: Flow<List<DailyAppUsage>> = activeSourceFlow.flatMapLatest { source ->
        usageDao.observeDailyUsage(source).map { list ->
            list.map { DailyAppUsage(it.dateKey, it.packageName, it.minutes, it.openCount) }
        }
    }

    val dailySummariesFlow: Flow<List<DailySummary>> = activeSourceFlow.flatMapLatest { source ->
        usageDao.observeDailySummaries(source).map { list ->
            list.map { DailySummary(it.dateKey, it.unlocks, it.source) }
        }
    }

    val todayHourlyFlow: Flow<List<HourlyBucket>> = activeSourceFlow.flatMapLatest { source ->
        usageDao.observeHourlyUsage(source, DateUtil.todayKey()).map { list ->
            list.map { HourlyBucket(it.dateKey, it.hour, it.activeMinutes, it.dominantPackage) }
        }
    }

    val syncStatusFlow: Flow<SyncStatus> = combine(
        usageDao.observeTotalUsageRows(),
        syncQueueDao.observePendingCount(),
        preferencesFlow
    ) { rows, pending, prefs ->
        SyncStatus(
            localRecordCount = rows,
            pendingQueueCount = pending,
            lastSyncedAt = prefs.lastSyncedAt
        )
    }

    fun getCachedAppIcon(packageName: String): Bitmap? = androidProvider.getCachedIcon(packageName)

    fun loadAppIcon(packageName: String): Bitmap? = androidProvider.loadAppIcon(packageName)

    fun getForegroundPackage(demoMode: Boolean): String? {
        return if (demoMode) demoProvider.getForegroundPackage() else androidProvider.getForegroundPackage()
    }

    fun getLiveTodayPackageSeconds(packageName: String, demoMode: Boolean): Long {
        if (demoMode) return 0L
        return androidProvider.getTodayPackageSeconds(packageName)
    }

    fun resetForegroundTracking() {
        androidProvider.resetForegroundTracking()
    }

    suspend fun ensureDemoSeeded() = withContext(Dispatchers.IO) {
        val existing = usageDao.getDailySummaries("DEMO")
        if (existing.isEmpty()) {
            seedDemoData(forceReset = false)
        }
    }

    suspend fun seedDemoData(forceReset: Boolean = true) = withContext(Dispatchers.IO) {
        val payload = demoProvider.fetchHistory(380)
        val now = System.currentTimeMillis()
        val existingMeta = appMetaDao.getAll().associateBy { it.packageName }
        val mergedApps = payload.apps.map { app ->
            val current = existingMeta[app.packageName]
            if (current != null && !forceReset) current
            else app.toEntity(now)
        }
        if (forceReset) {
            appMetaDao.clearNonLiveApps()
            syncQueueDao.clearAll()
        }
        appMetaDao.upsertAll(mergedApps)
        usageDao.replaceSourceSnapshot(
            source = "DEMO",
            forceClear = forceReset,
            dailyUsage = payload.dailyUsage.map {
                DailyUsageEntity(it.dateKey, it.packageName, "DEMO", it.minutes, it.openCount, now)
            },
            dailySummaries = payload.dailySummaries.map {
                DailySummaryEntity(it.dateKey, "DEMO", it.unlocks, now)
            },
            hourlyUsage = payload.hourlyBuckets.map {
                HourlyUsageEntity(it.dateKey, it.hour, "DEMO", it.activeMinutes, it.dominantPackage, now)
            }
        )
        if (forceReset) {
            preferencesManager.setDemoMode(true)
        }
        preferencesManager.setLastSyncedAt(now)
    }

    suspend fun clearAllDemoData() = withContext(Dispatchers.IO) {
        usageDao.clearDailyUsage("DEMO")
        usageDao.clearDailySummaries("DEMO")
        usageDao.clearHourlyUsage("DEMO")
        usageDao.clearDailyUsage("LIVE")
        usageDao.clearDailySummaries("LIVE")
        usageDao.clearHourlyUsage("LIVE")
        appMetaDao.clearAll()
        syncQueueDao.clearAll()
        preferencesManager.setLastSyncedAt(0L)
        preferencesManager.setDemoMode(false)
    }

    suspend fun syncLiveUsage(daysBack: Int = 10) = withContext(Dispatchers.IO) {
        val existingMeta = appMetaDao.getAll().associateBy { it.packageName }
        val knownAppNames = existingMeta.mapValues { it.value.appName }
        val payload = androidProvider.fetchHistory(daysBack, knownAppNames)
        if (payload.apps.isEmpty() && payload.dailyUsage.isEmpty()) return@withContext

        val now = System.currentTimeMillis()
        val changedApps = mutableListOf<AppMetaEntity>()
        payload.apps.forEach { app ->
            val prev = existingMeta[app.packageName]
            if (prev == null) {
                changedApps.add(app.toEntity(now))
            } else if (prev.appName != app.appName) {
                changedApps.add(prev.copy(appName = app.appName))
            }
        }
        if (changedApps.isNotEmpty()) {
            appMetaDao.upsertAll(changedApps)
        }

        val existingUsageMap = usageDao.getDailyUsage("LIVE")
            .associateBy { it.dateKey to it.packageName }

        val reconciledUsage = payload.dailyUsage.map { u ->
            val prev = existingUsageMap[u.dateKey to u.packageName]
            if (prev == null) {
                DailyUsageEntity(
                    dateKey = u.dateKey,
                    packageName = u.packageName,
                    source = "LIVE",
                    minutes = u.minutes,
                    openCount = u.openCount,
                    updatedAt = now,
                    archivedMinutes = 0,
                    archivedOpens = 0,
                    lastProviderMinutes = u.minutes,
                    lastProviderOpens = u.openCount
                )
            } else {
                val (archivedMin, totalMin, lastProvMin) = if (u.minutes >= prev.lastProviderMinutes) {
                    Triple(prev.archivedMinutes, prev.archivedMinutes + u.minutes, u.minutes)
                } else {
                    val newArchived = prev.archivedMinutes + prev.lastProviderMinutes
                    Triple(newArchived, newArchived + u.minutes, u.minutes)
                }
                val (archivedOp, totalOp, lastProvOp) = if (u.openCount >= prev.lastProviderOpens) {
                    Triple(prev.archivedOpens, prev.archivedOpens + u.openCount, u.openCount)
                } else {
                    val newArchivedOp = prev.archivedOpens + prev.lastProviderOpens
                    Triple(newArchivedOp, newArchivedOp + u.openCount, u.openCount)
                }
                DailyUsageEntity(
                    dateKey = u.dateKey,
                    packageName = u.packageName,
                    source = "LIVE",
                    minutes = totalMin,
                    openCount = totalOp,
                    updatedAt = now,
                    archivedMinutes = archivedMin,
                    archivedOpens = archivedOp,
                    lastProviderMinutes = lastProvMin,
                    lastProviderOpens = lastProvOp
                )
            }
        }
        usageDao.upsertSnapshot(
            dailyUsage = reconciledUsage,
            dailySummaries = payload.dailySummaries.map {
                DailySummaryEntity(it.dateKey, "LIVE", it.unlocks, now)
            },
            hourlyUsage = payload.hourlyBuckets.map {
                HourlyUsageEntity(it.dateKey, it.hour, "LIVE", it.activeMinutes, it.dominantPackage, now)
            }
        )
        // Pre-warm icons for top active apps off the main thread so Home/Apps render instantly
        payload.dailyUsage
            .asSequence()
            .sortedByDescending { it.minutes }
            .map { it.packageName }
            .distinct()
            .take(45)
            .forEach { androidProvider.loadAppIcon(it) }
    }

    suspend fun reconcileAndFlushSync(): SyncStatus = withContext(Dispatchers.IO) {
        val prefs = preferencesFlow.first()
        if (prefs.demoModeEnabled) {
            ensureDemoSeeded()
        } else {
            syncLiveUsage(daysBack = 10)
        }
        val now = System.currentTimeMillis()
        syncQueueDao.markAllSynced()
        syncQueueDao.pruneOldSynced(now - 7 * 24 * 3_600_000L)
        preferencesManager.setLastSyncedAt(now)
        SyncStatus(
            localRecordCount = usageDao.getDailyUsage(if (prefs.demoModeEnabled) "DEMO" else "LIVE").size,
            pendingQueueCount = 0,
            lastSyncedAt = now
        )
    }

    suspend fun updateAppCategory(packageName: String, category: AppCategory) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        appMetaDao.updateCategory(packageName, category.name, now)
        syncQueueDao.enqueue(
            SyncQueueEntity(entityType = "APP_META", entityKey = packageName, action = "CLASSIFY_${category.name}", timestamp = now)
        )
    }

    suspend fun updateAppLimit(packageName: String, limitMinutes: Int) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        appMetaDao.updateLimit(packageName, limitMinutes.coerceAtLeast(0), now)
        syncQueueDao.enqueue(
            SyncQueueEntity(entityType = "APP_META", entityKey = packageName, action = "LIMIT_$limitMinutes", timestamp = now)
        )
    }

    suspend fun updateAppPinned(packageName: String, pinned: Boolean) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        appMetaDao.updatePinned(packageName, pinned, now)
        syncQueueDao.enqueue(
            SyncQueueEntity(entityType = "APP_META", entityKey = packageName, action = if (pinned) "PIN" else "UNPIN", timestamp = now)
        )
    }

    suspend fun addDemoMinutes(packageName: String, extraMinutes: Int) = withContext(Dispatchers.IO) {
        val prefs = preferencesFlow.first()
        val source = if (prefs.demoModeEnabled) "DEMO" else "LIVE"
        val today = DateUtil.todayKey()
        val existing = usageDao.getDailyUsage(source).firstOrNull { it.dateKey == today && it.packageName == packageName }
        val now = System.currentTimeMillis()
        val nextMin = (existing?.minutes ?: 0) + extraMinutes
        usageDao.upsertDailyUsage(
            listOf(
                DailyUsageEntity(
                    dateKey = today,
                    packageName = packageName,
                    source = source,
                    minutes = nextMin,
                    openCount = (existing?.openCount ?: 0) + 1,
                    updatedAt = now,
                    archivedMinutes = (existing?.archivedMinutes ?: 0) + extraMinutes,
                    archivedOpens = (existing?.archivedOpens ?: 0) + 1,
                    lastProviderMinutes = existing?.lastProviderMinutes ?: 0,
                    lastProviderOpens = existing?.lastProviderOpens ?: 0
                )
            )
        )
        syncQueueDao.enqueue(
            SyncQueueEntity(entityType = "USAGE", entityKey = "${today}_$packageName", action = "ADD_${extraMinutes}M", timestamp = now)
        )
    }

    suspend fun setDailyWastedLimit(minutes: Int) {
        preferencesManager.setDailyWastedLimit(minutes)
        syncQueueDao.enqueue(SyncQueueEntity(entityType = "PREFS", entityKey = "daily_limit", action = "UPDATE", timestamp = System.currentTimeMillis()))
    }

    suspend fun setRoastTone(tone: RoastTone) {
        preferencesManager.setRoastTone(tone)
        syncQueueDao.enqueue(SyncQueueEntity(entityType = "PREFS", entityKey = "roast_tone", action = tone.name, timestamp = System.currentTimeMillis()))
    }

    suspend fun setTheme(theme: ThemePreference) {
        preferencesManager.setTheme(theme)
    }

    suspend fun setDemoMode(enabled: Boolean) {
        preferencesManager.setDemoMode(enabled)
        if (enabled) ensureDemoSeeded() else syncLiveUsage(daysBack = 10)
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        preferencesManager.setOnboardingCompleted(done)
    }

    suspend fun setCapsuleEnabled(enabled: Boolean) {
        preferencesManager.setCapsuleEnabled(enabled)
    }

    suspend fun setCapsuleAutoSwitch(autoSwitch: Boolean) {
        preferencesManager.setCapsuleAutoSwitch(autoSwitch)
    }

    suspend fun setCapsuleOpacity(opacity: Float) {
        preferencesManager.setCapsuleOpacity(opacity)
    }

    suspend fun setCapsuleScale(scale: Float) {
        preferencesManager.setCapsuleScale(scale)
    }

    suspend fun setCapsuleCorner(corner: CapsuleCorner) {
        preferencesManager.setCapsuleCorner(corner)
    }

    suspend fun setCapsuleTimerMode(mode: PillTimerMode) {
        preferencesManager.setCapsuleTimerMode(mode)
    }

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val prefs = preferencesFlow.first()
        val source = if (prefs.demoModeEnabled) "DEMO" else "LIVE"
        BackupSerializer.exportToJson(
            apps = appMetaDao.getAll(),
            dailyUsage = usageDao.getDailyUsage(source),
            dailySummaries = usageDao.getDailySummaries(source),
            prefs = prefs
        )
    }

    suspend fun exportCsv(): String = withContext(Dispatchers.IO) {
        val prefs = preferencesFlow.first()
        val source = if (prefs.demoModeEnabled) "DEMO" else "LIVE"
        BackupSerializer.exportToCsv(
            dailyUsage = usageDao.getDailyUsage(source),
            dailySummaries = usageDao.getDailySummaries(source)
        )
    }

    suspend fun importBackup(raw: String, isJson: Boolean): Result<ImportedBackup> = withContext(Dispatchers.IO) {
        val prefs = preferencesFlow.first()
        val fallbackSource = if (prefs.demoModeEnabled) "DEMO" else "LIVE"
        val parsed = if (isJson) BackupSerializer.importFromJson(raw)
        else BackupSerializer.importFromCsv(raw, fallbackSource)

        parsed.onSuccess { backup ->
            if (backup.apps.isNotEmpty()) appMetaDao.upsertAll(backup.apps)
            if (backup.dailyUsage.isNotEmpty()) usageDao.upsertDailyUsage(backup.dailyUsage)
            if (backup.dailySummaries.isNotEmpty()) usageDao.upsertDailySummaries(backup.dailySummaries)
            backup.preferences?.let { preferencesManager.replaceAll(it) }
            syncQueueDao.enqueue(
                SyncQueueEntity(entityType = "BACKUP", entityKey = if (isJson) "JSON" else "CSV", action = "IMPORT", timestamp = System.currentTimeMillis())
            )
        }
        parsed
    }

    private fun AppMetaEntity.toDomain() = AppMeta(
        packageName = packageName,
        appName = appName,
        category = runCatching { AppCategory.valueOf(category) }.getOrDefault(AppCategory.NEUTRAL),
        dailyLimitMinutes = dailyLimitMinutes,
        isPinnedToCapsule = isPinnedToCapsule,
        colorHex = colorHex,
        iconKey = iconKey,
        updatedAt = updatedAt
    )

    private fun AppMeta.toEntity(now: Long) = AppMetaEntity(
        packageName = packageName,
        appName = appName,
        category = category.name,
        dailyLimitMinutes = dailyLimitMinutes,
        isPinnedToCapsule = isPinnedToCapsule,
        colorHex = colorHex,
        iconKey = iconKey,
        updatedAt = now
    )
}
