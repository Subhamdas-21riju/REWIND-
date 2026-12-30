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
import com.example.data.local.TimeHolderDao
import com.example.data.local.TimeHolderRuleEntity
import com.example.data.local.UsageDao
import com.example.data.local.UsageSessionDao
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
import com.example.data.model.TimeHolderRule
import com.example.data.model.TimeHolderTargetMode
import com.example.data.model.UserPreferences
import com.example.data.provider.AndroidUsageDataProvider
import com.example.data.provider.DemoUsageDataProvider
import com.example.data.provider.UsageBackfillManager
import com.example.domain.UsageSessionSplitter
import com.example.util.DateUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RewindRepository(
    private val appMetaDao: AppMetaDao,
    private val usageDao: UsageDao,
    private val usageSessionDao: UsageSessionDao,
    private val syncQueueDao: SyncQueueDao,
    private val timeHolderDao: TimeHolderDao,
    private val preferencesManager: PreferencesManager,
    private val androidProvider: AndroidUsageDataProvider,
    private val demoProvider: DemoUsageDataProvider,
    private val backfillManager: UsageBackfillManager,
    val liveSessionTracker: LiveSessionTracker,
    private val onUsageDataChanged: () -> Unit = {}
) {

    private val syncMutex = Mutex()

    val activeSessionFlow: StateFlow<ActiveSessionSnapshot> = liveSessionTracker.activeSessionFlow

    val preferencesFlow: Flow<UserPreferences> = preferencesManager.preferencesFlow

    private val activeSourceFlow: Flow<String> = preferencesFlow.map {
        if (it.demoModeEnabled) "DEMO" else "LIVE"
    }

    val appsFlow: Flow<List<AppMeta>> = appMetaDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val timeHoldersFlow: Flow<List<TimeHolderRule>> = timeHolderDao.observeAll().map { list ->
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

    val allHourlyByDateFlow: Flow<Map<String, List<HourlyBucket>>> = activeSourceFlow.flatMapLatest { source ->
        usageDao.observeAllHourlyUsage(source).map { list ->
            list.map { HourlyBucket(it.dateKey, it.hour, it.activeMinutes, it.dominantPackage) }
                .groupBy { it.dateKey }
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

    suspend fun getTodayPackageDurationMs(packageName: String): Long = withContext(Dispatchers.IO) {
        val sessionMs = usageSessionDao.getPackageDurationForDate(packageName, DateUtil.todayKey())
        if (sessionMs > 0L) sessionMs else androidProvider.getTodayPackageSeconds(packageName) * 1_000L
    }

    fun getLiveTodayPackageSeconds(packageName: String, demoMode: Boolean): Long {
        if (demoMode) return 0L
        return androidProvider.getTodayPackageSeconds(packageName)
    }

    fun resetForegroundTracking() {
        androidProvider.resetForegroundTracking()
    }

    fun isForegroundFullscreenPlayer(): Boolean = androidProvider.isForegroundFullscreenPlayer()

    fun isForegroundCaptureOrShadeActive(): Boolean = androidProvider.isForegroundCaptureOrShadeActive()

    fun inferCategory(packageName: String): AppCategory = androidProvider.inferCategory(packageName)

    suspend fun ensureDemoSeeded() = withContext(Dispatchers.IO) {
        val existing = usageDao.getDailySummaries("DEMO")
        val existingHourlyCount = usageDao.getAllHourlyUsage("DEMO").size
        if (existing.isEmpty() || existingHourlyCount <= 24) {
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
        onUsageDataChanged()
    }

    suspend fun clearAllDemoData() = withContext(Dispatchers.IO) {
        usageDao.clearDailyUsage("DEMO")
        usageDao.clearDailySummaries("DEMO")
        usageDao.clearHourlyUsage("DEMO")
        usageDao.clearDailyUsage("LIVE")
        usageDao.clearDailySummaries("LIVE")
        usageDao.clearHourlyUsage("LIVE")
        usageSessionDao.clearAll()
        appMetaDao.clearAll()
        syncQueueDao.clearAll()
        liveSessionTracker.stopSession(keepAccessibilityFlag = false)
        preferencesManager.setLastSyncedAt(0L)
        preferencesManager.setDemoMode(false)
        preferencesManager.setWrappedUnlockShown(false)
        onUsageDataChanged()
    }

    /**
     * Persists a closed foreground session from RewindAccessibilityService, splitting across
     * local midnight boundaries into permanent UsageSessionEntity rows and updating daily/hourly totals.
     */
    suspend fun recordAccessibilitySession(
        packageName: String,
        appName: String,
        startTimeMs: Long,
        endTimeMs: Long
    ) = withContext(Dispatchers.IO) {
        if (packageName.isBlank() || endTimeMs - startTimeMs < 250L) return@withContext
        val slices = UsageSessionSplitter.splitByMidnight(
            packageName = packageName,
            appName = appName,
            startTime = startTimeMs,
            endTime = endTimeMs,
            source = UsageSessionSplitter.SOURCE_ACCESSIBILITY
        )
        if (slices.isEmpty()) return@withContext

        syncMutex.withLock {
            if (appMetaDao.getByPackage(packageName) == null) {
                val cat = if (packageName == androidProvider.selfPackageName()) {
                    AppCategory.PRODUCTIVE
                } else {
                    inferCategoryQuick(packageName)
                }
                appMetaDao.upsert(
                    AppMetaEntity(
                        packageName = packageName,
                        appName = appName.ifBlank { packageName },
                        category = cat.name,
                        dailyLimitMinutes = if (cat == AppCategory.WASTED) 45 else 0,
                        isPinnedToCapsule = false,
                        colorHex = colorForPkgQuick(packageName),
                        iconKey = "",
                        updatedAt = endTimeMs
                    )
                )
            }
            usageSessionDao.insertAll(slices)
            val affectedDates = slices.mapTo(linkedSetOf()) { it.dateKey }
            rebuildLiveDaysFromSessions(affectedDates)
            liveSessionTracker.activeSessionFlow.value.packageName?.let { activePkg ->
                val updatedBaseMs = usageSessionDao.getPackageDurationForDate(activePkg, DateUtil.todayKey())
                liveSessionTracker.updateBaseDuration(activePkg, updatedBaseMs)
            }
        }
        onUsageDataChanged()
    }

    suspend fun syncLiveUsage(daysBack: Int = 7) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val existingMeta = appMetaDao.getAll().associateBy { it.packageName }
            val knownAppNames = existingMeta.mapValues { it.value.appName }
            val now = System.currentTimeMillis()

            // 1. Run 7-day UsageEvents backfill (carving out any ACCESSIBILITY intervals)
            val backfill = backfillManager.runBackfill(
                daysBack = daysBack.coerceIn(1, 7),
                knownAppNames = knownAppNames
            )

            // 2. Fallback to AndroidUsageDataProvider only for older days (>7d) not yet in usage_sessions
            val legacyOlderPayload = if (daysBack > 7) {
                androidProvider.fetchHistory(daysBack, knownAppNames)
            } else null

            val mergedDiscovered = buildList {
                addAll(backfill.discoveredApps)
                legacyOlderPayload?.apps?.let { addAll(it) }
            }.distinctBy { it.packageName }

            val changedApps = mutableListOf<AppMetaEntity>()
            mergedDiscovered.forEach { app ->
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

            // 3. Rebuild daily_usage & hourly_usage for all days tracked in usage_sessions
            val sessionDates = usageSessionDao.getDistinctDateKeys().toHashSet()
            val rebuildTargets = (sessionDates + backfill.affectedDateKeys).sorted()
            if (rebuildTargets.isNotEmpty()) {
                rebuildLiveDaysFromSessions(rebuildTargets.toSet())
            }

            // 4. Preserve unlock counts and any >7d days without usage_sessions rows
            val summariesToUpsert = linkedMapOf<String, DailySummaryEntity>()
            backfill.dailySummaries.forEach { summariesToUpsert[it.dateKey] = it }
            legacyOlderPayload?.dailySummaries?.forEach { s ->
                summariesToUpsert.putIfAbsent(s.dateKey, s.let { DailySummaryEntity(it.dateKey, "LIVE", it.unlocks, now) })
            }
            if (summariesToUpsert.isNotEmpty()) {
                usageDao.upsertDailySummaries(summariesToUpsert.values.toList())
            }

            if (legacyOlderPayload != null) {
                val olderUsage = legacyOlderPayload.dailyUsage
                    .filter { it.dateKey !in sessionDates }
                    .map { u ->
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
                    }
                val olderHourly = legacyOlderPayload.hourlyBuckets
                    .filter { it.dateKey !in sessionDates }
                    .map { HourlyUsageEntity(it.dateKey, it.hour, "LIVE", it.activeMinutes, it.dominantPackage, now) }
                if (olderUsage.isNotEmpty() || olderHourly.isNotEmpty()) {
                    usageDao.upsertSnapshot(olderUsage, emptyList(), olderHourly)
                }
            }

            liveSessionTracker.activeSessionFlow.value.packageName?.let { activePkg ->
                val updatedBaseMs = usageSessionDao.getPackageDurationForDate(activePkg, DateUtil.todayKey())
                liveSessionTracker.updateBaseDuration(activePkg, updatedBaseMs)
            }

            // Pre-warm icons for top active apps off the main thread
            mergedDiscovered
                .asSequence()
                .map { it.packageName }
                .distinct()
                .take(60)
                .forEach { loadAppIcon(it) }
        }
        onUsageDataChanged()
    }

    private suspend fun rebuildLiveDaysFromSessions(dateKeys: Set<String>) {
        if (dateKeys.isEmpty()) return
        val now = System.currentTimeMillis()
        for (dateKey in dateKeys) {
            val sessions = usageSessionDao.getSessionsForDate(dateKey)
            if (sessions.isEmpty()) {
                // Keep imported/older rows if no sessions exist, unless it's inside the live 7-day window
                continue
            }
            val appMillis = HashMap<String, Long>()
            val appOpens = HashMap<String, Int>()
            sessions.forEach { s ->
                appMillis[s.packageName] = (appMillis[s.packageName] ?: 0L) + s.durationMs
                appOpens[s.packageName] = (appOpens[s.packageName] ?: 0) + 1
            }
            val allocated = AndroidUsageDataProvider.allocateRoundedMinutes(appMillis)
            val dailyEntities = appMillis.keys.mapNotNull { pkg ->
                val mins = allocated[pkg] ?: 0
                if (mins <= 0) null
                else DailyUsageEntity(
                    dateKey = dateKey,
                    packageName = pkg,
                    source = "LIVE",
                    minutes = mins,
                    openCount = appOpens[pkg] ?: 1,
                    updatedAt = now,
                    archivedMinutes = 0,
                    archivedOpens = 0,
                    lastProviderMinutes = mins,
                    lastProviderOpens = appOpens[pkg] ?: 1
                )
            }
            val hourlyBuckets = UsageSessionSplitter.buildHourlyBucketsByDate(sessions)[dateKey].orEmpty()
            val hourlyEntities = hourlyBuckets.map { h ->
                HourlyUsageEntity(
                    dateKey = h.dateKey,
                    hour = h.hour,
                    source = "LIVE",
                    activeMinutes = h.activeMinutes,
                    dominantPackage = h.dominantPackage,
                    updatedAt = now
                )
            }
            usageDao.replaceLiveDayFromSessions(
                dateKey = dateKey,
                dailyUsage = dailyEntities,
                hourlyUsage = hourlyEntities
            )
            // Ensure daily summary exists so Home/Analytics picks up the dateKey immediately
            val existingSummaries = usageDao.getDailySummaries("LIVE")
            if (existingSummaries.none { it.dateKey == dateKey }) {
                usageDao.upsertDailySummaries(listOf(DailySummaryEntity(dateKey, "LIVE", 0, now)))
            }
        }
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
        onUsageDataChanged()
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

    suspend fun saveTimeHolder(rule: TimeHolderRule): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = timeHolderDao.upsert(rule.toEntity(now))
        syncQueueDao.enqueue(
            SyncQueueEntity(entityType = "TIME_HOLDER", entityKey = rule.label, action = if (rule.id == 0L) "CREATE" else "UPDATE", timestamp = now)
        )
        id
    }

    suspend fun setTimeHolderEnabled(id: Long, enabled: Boolean) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        timeHolderDao.setEnabled(id, enabled, now)
        syncQueueDao.enqueue(
            SyncQueueEntity(entityType = "TIME_HOLDER", entityKey = id.toString(), action = if (enabled) "ENABLE" else "DISABLE", timestamp = now)
        )
    }

    suspend fun deleteTimeHolder(id: Long) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        timeHolderDao.deleteById(id)
        syncQueueDao.enqueue(
            SyncQueueEntity(entityType = "TIME_HOLDER", entityKey = id.toString(), action = "DELETE", timestamp = now)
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
        onUsageDataChanged()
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
        onUsageDataChanged()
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

    suspend fun setCapsuleAutoHide(autoHide: Boolean) {
        preferencesManager.setCapsuleAutoHide(autoHide)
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

    suspend fun setWrappedUnlockShown(shown: Boolean) {
        preferencesManager.setWrappedUnlockShown(shown)
    }

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val prefs = preferencesFlow.first()
        val source = if (prefs.demoModeEnabled) "DEMO" else "LIVE"
        val sessions = if (prefs.demoModeEnabled) emptyList() else usageSessionDao.getAll()
        BackupSerializer.exportToJson(
            apps = appMetaDao.getAll(),
            dailyUsage = usageDao.getDailyUsage(source),
            dailySummaries = usageDao.getDailySummaries(source),
            prefs = prefs,
            hourlyUsage = usageDao.getAllHourlyUsage(source),
            timeHolders = timeHolderDao.getAll(),
            usageSessions = sessions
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
            if (backup.hourlyUsage.isNotEmpty()) usageDao.upsertHourlyUsage(backup.hourlyUsage)
            if (backup.usageSessions.isNotEmpty()) {
                val existingIntervals = usageSessionDao.getAll()
                    .map { "${it.packageName}|${it.startTime}|${it.endTime}|${it.source}" }
                    .toHashSet()
                val newSessions = backup.usageSessions.filter { s ->
                    existingIntervals.add("${s.packageName}|${s.startTime}|${s.endTime}|${s.source}")
                }
                if (newSessions.isNotEmpty()) {
                    usageSessionDao.insertAll(newSessions)
                    rebuildLiveDaysFromSessions(newSessions.mapTo(linkedSetOf()) { it.dateKey })
                }
            }
            if (backup.timeHolders.isNotEmpty()) {
                val existingSigs = timeHolderDao.getAll()
                    .map { "${it.label}|${it.startMinutes}|${it.endMinutes}|${it.daysMask}|${it.targetMode}|${it.targetPackagesCsv}" }
                    .toHashSet()
                val toInsert = backup.timeHolders.filter { h ->
                    val sig = "${h.label}|${h.startMinutes}|${h.endMinutes}|${h.daysMask}|${h.targetMode}|${h.targetPackagesCsv}"
                    existingSigs.add(sig)
                }
                if (toInsert.isNotEmpty()) timeHolderDao.upsertAll(toInsert)
            }
            backup.preferences?.let { preferencesManager.replaceAll(it) }
            syncQueueDao.enqueue(
                SyncQueueEntity(entityType = "BACKUP", entityKey = if (isJson) "JSON" else "CSV", action = "IMPORT", timestamp = System.currentTimeMillis())
            )
            onUsageDataChanged()
        }
        parsed
    }

    private fun inferCategoryQuick(packageName: String): AppCategory {
        val lower = packageName.lowercase()
        val wasted = listOf("instagram", "youtube", "netflix", "tiktok", "twitter", "reddit", "facebook", "snapchat", "twitch")
        val prod = listOf("kindle", "keep", "notion", "docs", "sheets", "chatgpt", "openai", "duolingo", "github", "obsidian")
        return when {
            wasted.any { lower.contains(it) } -> AppCategory.WASTED
            prod.any { lower.contains(it) } -> AppCategory.PRODUCTIVE
            else -> AppCategory.NEUTRAL
        }
    }

    private fun colorForPkgQuick(pkg: String): Long {
        val palette = listOf(
            0xFF0D9488, 0xFF2563EB, 0xFFDC2626, 0xFFD946EF,
            0xFFEA580C, 0xFF0284C7, 0xFF16A34A, 0xFF059669
        )
        return palette[(pkg.hashCode() and Int.MAX_VALUE) % palette.size]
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

    private fun TimeHolderRuleEntity.toDomain() = TimeHolderRule(
        id = id,
        label = label,
        startMinutes = startMinutes,
        endMinutes = endMinutes,
        daysMask = daysMask,
        targetMode = runCatching { TimeHolderTargetMode.valueOf(targetMode) }
            .getOrDefault(TimeHolderTargetMode.ALL_WASTED),
        targetPackages = targetPackagesCsv
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet(),
        enabled = enabled,
        updatedAt = updatedAt
    )

    private fun TimeHolderRule.toEntity(now: Long) = TimeHolderRuleEntity(
        id = id,
        label = label.trim().ifBlank { "Time Holder" },
        startMinutes = startMinutes.coerceIn(0, 1439),
        endMinutes = endMinutes.coerceIn(0, 1439),
        daysMask = daysMask.coerceIn(1, 127),
        targetMode = targetMode.name,
        targetPackagesCsv = targetPackages.sorted().joinToString(","),
        enabled = enabled,
        updatedAt = now
    )
}
