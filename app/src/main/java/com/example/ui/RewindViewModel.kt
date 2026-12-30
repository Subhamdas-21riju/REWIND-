package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import com.example.RewindApplication
import com.example.data.model.AppCategory
import com.example.data.model.AppMeta
import com.example.data.model.CapsuleCorner
import com.example.data.model.DailyAppUsage
import com.example.data.model.DailySummary
import com.example.data.model.DateRangePreset
import com.example.data.model.HourlyBucket
import com.example.data.model.NavTab
import com.example.data.model.PillTimerMode
import com.example.data.model.RoastTone
import com.example.data.model.SyncStatus
import com.example.data.model.ThemePreference
import com.example.data.model.TimeHolderRule
import com.example.data.model.UserPreferences
import com.example.data.repository.ActiveSessionSnapshot
import com.example.data.repository.RewindRepository
import com.example.domain.MonthlyTrendPoint
import com.example.domain.RegretSummary
import com.example.domain.RoastAlert
import com.example.domain.RoastEngine
import com.example.domain.ShareCardRenderer
import com.example.domain.UsageAggregate
import com.example.domain.UsageAggregator
import com.example.domain.WrappedGenerator
import com.example.domain.WrappedSlide
import com.example.service.CapsuleDiagnosticSnapshot
import com.example.service.CapsuleDiagnostics
import com.example.service.CapsuleOverlayController
import com.example.service.FloatingCapsuleService
import com.example.service.RewindAccessibilityService
import com.example.util.DateUtil
import com.example.util.PermissionHelper
import com.example.util.PermissionStatusSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class MonthlyWrappedSummary(
    val yearMonth: String,
    val monthTitle: String,
    val shortTitle: String,
    val stats: UsageAggregate,
    val previousStats: UsageAggregate? = null
)

sealed interface WrappedSelection {
    data class Month(val yearMonth: String) : WrappedSelection
    data object Annual : WrappedSelection
}

@Immutable
data class WrappedState(
    val isHubOpen: Boolean = false,
    val isOpen: Boolean = false,
    val isAnnual: Boolean = false,
    val periodTitle: String = "",
    val slides: List<WrappedSlide> = emptyList(),
    val stats: UsageAggregate? = null,
    val daysTracked: Int = 0,
    val latestEndedMonth: MonthlyWrappedSummary? = null,
    val previousMonths: List<MonthlyWrappedSummary> = emptyList(),
    val annualUnlocked: Boolean = false
) {
    val isUnlocked: Boolean get() = daysTracked >= 30
}

@Immutable
data class RewindUiState(
    val isLoading: Boolean = true,
    val preferences: UserPreferences = UserPreferences(),
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(false, false, false, false),
    val activeTab: NavTab = NavTab.HOME,
    val apps: List<AppMeta> = emptyList(),
    val todayAggregate: UsageAggregate = UsageAggregator.aggregate(emptyList(), emptyList(), emptyList(), emptyList()),
    val yesterdayTotalMinutes: Int? = null,
    val analyticsPreset: DateRangePreset = DateRangePreset.WEEK,
    val customStartDate: String? = null,
    val customEndDate: String? = null,
    val analyticsAggregate: UsageAggregate = UsageAggregator.aggregate(emptyList(), emptyList(), emptyList(), emptyList()),
    val quarterPreview: UsageAggregate = UsageAggregator.aggregate(emptyList(), emptyList(), emptyList(), emptyList()),
    val yearPreview: UsageAggregate = UsageAggregator.aggregate(emptyList(), emptyList(), emptyList(), emptyList()),
    val allTimePreview: UsageAggregate = UsageAggregator.aggregate(emptyList(), emptyList(), emptyList(), emptyList()),
    val monthAggregate: UsageAggregate = UsageAggregator.aggregate(emptyList(), emptyList(), emptyList(), emptyList()),
    val yearAggregate: UsageAggregate = UsageAggregator.aggregate(emptyList(), emptyList(), emptyList(), emptyList()),
    val regretSummary: RegretSummary = UsageAggregator.buildRegretSummary(emptyList(), emptyList(), emptyList(), emptyList()),
    val trend12Months: List<MonthlyTrendPoint> = emptyList(),
    val todayHourly: List<HourlyBucket> = emptyList(),
    val hourlyByDate: Map<String, List<HourlyBucket>> = emptyMap(),
    val roastAlert: RoastAlert? = null,
    val syncStatus: SyncStatus = SyncStatus(),
    val selectedAppForSheet: AppMeta? = null,
    val selectedAppHistory: List<Pair<String, Int>> = emptyList(),
    val wrappedState: WrappedState = WrappedState(),
    val timeHolders: List<TimeHolderRule> = emptyList(),
    val activeSession: ActiveSessionSnapshot = ActiveSessionSnapshot(),
    val importStatusMessage: String? = null,
    val importInProgress: Boolean = false,
    val allSortedDates: List<String> = emptyList()
)

class RewindViewModel(
    application: Application,
    private val repository: RewindRepository
) : AndroidViewModel(application) {

    private val activeTab = MutableStateFlow(NavTab.HOME)
    private val analyticsPreset = MutableStateFlow(DateRangePreset.WEEK)
    private val customRange = MutableStateFlow<Pair<String?, String?>>(null to null)
    private val roastVariant = MutableStateFlow(0)
    private val selectedAppPkg = MutableStateFlow<String?>(null)
    private val wrappedHubOpen = MutableStateFlow(false)
    private val wrappedSelection = MutableStateFlow<WrappedSelection?>(null)
    private val permissionsState = MutableStateFlow(PermissionHelper.snapshot(application))
    private val importStatus = MutableStateFlow<Pair<Boolean, String?>>(false to null)
    private var lastAutoSyncElapsedMs: Long = 0L

    private val _toastEvent = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastEvent: SharedFlow<String> = _toastEvent.asSharedFlow()

    val capsuleDiagnostics: StateFlow<CapsuleDiagnosticSnapshot> = CapsuleDiagnostics.state

    private val metaExtras = combine(
        wrappedHubOpen,
        wrappedSelection,
        permissionsState,
        importStatus,
        combine(repository.timeHoldersFlow, repository.activeSessionFlow) { holders, active -> holders to active }
    ) { hubOpen, selection, perms, imp, (holders, active) ->
        MetaExtraSnapshot(hubOpen, selection, perms, imp.first, imp.second, holders, active)
    }

    private val dataFlow = combine(
        repository.preferencesFlow,
        repository.appsFlow,
        repository.dailyUsageFlow,
        repository.dailySummariesFlow,
        repository.allHourlyByDateFlow
    ) { prefs, apps, usage, summaries, hourlyByDate ->
        DataSnapshot(prefs, apps, usage, summaries, hourlyByDate)
    }

    private val baseAggregatesFlow = dataFlow
        .map { data ->
            val sortedKeys = data.summaries.map { it.dateKey }.distinct().sorted()
            val appMap = data.apps.associateBy { it.packageName }
            val unlocksMap = data.summaries.associate { it.dateKey to it.unlocks }
            val usageByDate = data.usage.groupBy { it.dateKey }

            val todayKeys = UsageAggregator.filterKeys(sortedKeys, DateRangePreset.TODAY)
            val weekKeys = UsageAggregator.filterKeys(sortedKeys, DateRangePreset.WEEK)
            val prevWeekKeys = if (sortedKeys.size > 7) sortedKeys.dropLast(7).takeLast(7) else emptyList()
            val monthKeys = UsageAggregator.filterKeys(sortedKeys, DateRangePreset.MONTH)
            val quarterKeys = UsageAggregator.filterKeys(sortedKeys, DateRangePreset.QUARTER)
            val yearKeys = UsageAggregator.filterKeys(sortedKeys, DateRangePreset.YEAR)

            val todayAgg = UsageAggregator.aggregatePreGrouped(data.apps, appMap, unlocksMap, usageByDate, todayKeys)
            val yesterdayKey = DateUtil.dateKeyDaysAgo(1)
            val yesterdayTotalMinutes = if (usageByDate.containsKey(yesterdayKey) || sortedKeys.contains(yesterdayKey)) {
                usageByDate[yesterdayKey].orEmpty()
                    .filter { appMap.containsKey(it.packageName) }
                    .sumOf { it.minutes.coerceAtLeast(0) }
            } else null
            val weekAgg = UsageAggregator.aggregatePreGrouped(data.apps, appMap, unlocksMap, usageByDate, weekKeys)
            val prevWeekAgg = if (prevWeekKeys.isNotEmpty()) {
                UsageAggregator.aggregatePreGrouped(data.apps, appMap, unlocksMap, usageByDate, prevWeekKeys)
            } else null
            val monthAgg = UsageAggregator.aggregatePreGrouped(data.apps, appMap, unlocksMap, usageByDate, monthKeys)
            val prevMonthKeys = if (sortedKeys.size > 30) sortedKeys.dropLast(30).takeLast(30) else emptyList()
            val prevMonthAgg = if (prevMonthKeys.isNotEmpty()) {
                UsageAggregator.aggregatePreGrouped(data.apps, appMap, unlocksMap, usageByDate, prevMonthKeys)
            } else null
            val quarterAgg = UsageAggregator.aggregatePreGrouped(data.apps, appMap, unlocksMap, usageByDate, quarterKeys)
            val yearAgg = UsageAggregator.aggregatePreGrouped(data.apps, appMap, unlocksMap, usageByDate, yearKeys)
            val allAgg = UsageAggregator.aggregatePreGrouped(data.apps, appMap, unlocksMap, usageByDate, sortedKeys)

            val regret = UsageAggregator.buildRegretSummaryFromAggregates(
                today = todayAgg,
                week = weekAgg,
                previousWeek = prevWeekAgg,
                month = monthAgg,
                year = yearAgg,
                all = allAgg,
                totalDaysTracked = sortedKeys.size
            )
            val trend = UsageAggregator.monthlyTrend(data.apps, data.usage, 12)

            val currentYm = DateUtil.currentYearMonth()
            val keysByMonth = sortedKeys.groupBy { dk -> dk.take(7) }
            val endedMonthEntries = keysByMonth.entries
                .filter { (ym, _) -> ym.length == 7 && ym < currentYm }
                .sortedBy { it.key }
            val monthlySummariesAsc = mutableListOf<MonthlyWrappedSummary>()
            var prevEndedAgg: UsageAggregate? = null
            endedMonthEntries.forEach { (ym, keys) ->
                val mAgg = UsageAggregator.aggregatePreGrouped(data.apps, appMap, unlocksMap, usageByDate, keys)
                monthlySummariesAsc.add(
                    MonthlyWrappedSummary(
                        yearMonth = ym,
                        monthTitle = DateUtil.formatYearMonthTitle(ym),
                        shortTitle = DateUtil.formatYearMonthName(ym),
                        stats = mAgg,
                        previousStats = prevEndedAgg
                    )
                )
                prevEndedAgg = mAgg
            }
            val isMonthUnlocked = sortedKeys.size >= 30
            val effectiveSummaries = when {
                !isMonthUnlocked -> emptyList()
                monthlySummariesAsc.isNotEmpty() -> monthlySummariesAsc
                else -> listOf(
                    MonthlyWrappedSummary(
                        yearMonth = currentYm,
                        monthTitle = DateUtil.formatYearMonthTitle(currentYm),
                        shortTitle = DateUtil.formatYearMonthName(currentYm),
                        stats = monthAgg,
                        previousStats = prevMonthAgg
                    )
                )
            }
            val latestEndedMonth = effectiveSummaries.lastOrNull()
            val previousEndedMonths = if (effectiveSummaries.size > 1) {
                effectiveSummaries.dropLast(1).asReversed()
            } else emptyList()
            val annualUnlocked = endedMonthEntries.size >= 12 || sortedKeys.size >= 365

            BaseAggregates(
                data = data,
                sortedKeys = sortedKeys,
                appMap = appMap,
                unlocksMap = unlocksMap,
                usageByDate = usageByDate,
                todayAgg = todayAgg,
                yesterdayTotalMinutes = yesterdayTotalMinutes,
                weekAgg = weekAgg,
                monthAgg = monthAgg,
                prevMonthAgg = prevMonthAgg,
                quarterAgg = quarterAgg,
                yearAgg = yearAgg,
                allAgg = allAgg,
                regret = regret,
                trend = trend,
                latestEndedMonth = latestEndedMonth,
                previousEndedMonths = previousEndedMonths,
                annualUnlocked = annualUnlocked
            )
        }
        .flowOn(Dispatchers.Default)

    private val aggregatedDataFlow = combine(
        baseAggregatesFlow,
        analyticsPreset,
        customRange
    ) { base, preset, custom ->
        val analyticsAgg = when (preset) {
            DateRangePreset.TODAY -> base.todayAgg
            DateRangePreset.WEEK -> base.weekAgg
            DateRangePreset.MONTH -> base.monthAgg
            DateRangePreset.QUARTER -> base.quarterAgg
            DateRangePreset.YEAR -> base.yearAgg
            DateRangePreset.ALL -> base.allAgg
            DateRangePreset.CUSTOM -> {
                val keys = UsageAggregator.filterKeys(base.sortedKeys, preset, custom.first, custom.second)
                UsageAggregator.aggregatePreGrouped(base.data.apps, base.appMap, base.unlocksMap, base.usageByDate, keys)
            }
        }
        AggregatedSnapshot(
            data = base.data,
            preset = preset,
            customStart = custom.first,
            customEnd = custom.second,
            sortedKeys = base.sortedKeys,
            todayAgg = base.todayAgg,
            yesterdayTotalMinutes = base.yesterdayTotalMinutes,
            analyticsAgg = analyticsAgg,
            quarterAgg = base.quarterAgg,
            yearAgg = base.yearAgg,
            allAgg = base.allAgg,
            monthAgg = base.monthAgg,
            prevMonthAgg = base.prevMonthAgg,
            regret = base.regret,
            trend = base.trend,
            latestEndedMonth = base.latestEndedMonth,
            previousEndedMonths = base.previousEndedMonths,
            annualUnlocked = base.annualUnlocked
        )
    }.flowOn(Dispatchers.Default)

    private val fastUiFlow = combine(
        activeTab,
        roastVariant,
        selectedAppPkg
    ) { tab, variant, sheetPkg ->
        Triple(tab, variant, sheetPkg)
    }

    val uiState: StateFlow<RewindUiState> = combine(
        aggregatedDataFlow,
        repository.syncStatusFlow,
        fastUiFlow,
        metaExtras
    ) { agg, sync, (tab, variant, sheetPkg), meta ->
        val data = agg.data
        val roast = RoastEngine.evaluate(agg.todayAgg, data.preferences.dailyWastedLimitMinutes, data.preferences.roastTone, variant)

        val selectedApp = sheetPkg?.let { pkg -> data.apps.firstOrNull { it.packageName == pkg } }
        val selectedHistory = if (selectedApp != null) {
            val byDate = data.usage.filter { it.packageName == selectedApp.packageName }.associate { it.dateKey to it.minutes }
            agg.sortedKeys.map { dk -> dk to (byDate[dk] ?: 0) }
        } else emptyList()

        val daysTracked = agg.sortedKeys.size
        val selection = meta.wrappedSelection
        val selectedMonthSummary = when (selection) {
            is WrappedSelection.Month -> {
                if (agg.latestEndedMonth?.yearMonth == selection.yearMonth) agg.latestEndedMonth
                else agg.previousEndedMonths.firstOrNull { it.yearMonth == selection.yearMonth }
                    ?: agg.latestEndedMonth
            }
            else -> null
        }
        val wIsAnnual = selection is WrappedSelection.Annual
        val wPeriodTitle = when (selection) {
            is WrappedSelection.Annual -> "${DateUtil.currentYear()} Annual"
            is WrappedSelection.Month -> selectedMonthSummary?.monthTitle
                ?: DateUtil.formatYearMonthTitle(selection.yearMonth)
            null -> ""
        }
        val wStats = when (selection) {
            is WrappedSelection.Annual -> agg.yearAgg
            is WrappedSelection.Month -> selectedMonthSummary?.stats ?: agg.monthAgg
            null -> null
        }
        val wPrevStats = when (selection) {
            is WrappedSelection.Month -> selectedMonthSummary?.previousStats
            else -> null
        }
        val wSlides = if (selection != null && wStats != null) {
            WrappedGenerator.generate(
                isAnnual = wIsAnnual,
                stats = wStats,
                previousStats = wPrevStats,
                periodTitle = wPeriodTitle
            )
        } else emptyList()

        RewindUiState(
            isLoading = false,
            preferences = data.preferences,
            permissions = meta.permissions,
            activeTab = tab,
            apps = data.apps,
            todayAggregate = agg.todayAgg,
            yesterdayTotalMinutes = agg.yesterdayTotalMinutes,
            analyticsPreset = agg.preset,
            customStartDate = agg.customStart,
            customEndDate = agg.customEnd,
            analyticsAggregate = agg.analyticsAgg,
            quarterPreview = agg.quarterAgg,
            yearPreview = agg.yearAgg,
            allTimePreview = agg.allAgg,
            monthAggregate = agg.monthAgg,
            yearAggregate = agg.yearAgg,
            regretSummary = agg.regret,
            trend12Months = agg.trend,
            todayHourly = data.hourlyByDate[DateUtil.todayKey()].orEmpty(),
            hourlyByDate = data.hourlyByDate,
            roastAlert = roast,
            syncStatus = sync,
            selectedAppForSheet = selectedApp,
            selectedAppHistory = selectedHistory,
            wrappedState = WrappedState(
                isHubOpen = meta.wrappedHubOpen,
                isOpen = selection != null,
                isAnnual = wIsAnnual,
                periodTitle = wPeriodTitle,
                slides = wSlides,
                stats = wStats,
                daysTracked = daysTracked,
                latestEndedMonth = agg.latestEndedMonth,
                previousMonths = agg.previousEndedMonths,
                annualUnlocked = agg.annualUnlocked
            ),
            timeHolders = meta.timeHolders,
            activeSession = meta.activeSession,
            importStatusMessage = meta.importMessage,
            importInProgress = meta.importInProgress,
            allSortedDates = agg.sortedKeys
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = RewindUiState()
        )

    init {
        viewModelScope.launch {
            if (repository.preferencesFlow.first().demoModeEnabled) {
                repository.ensureDemoSeeded()
            }
        }
        viewModelScope.launch {
            aggregatedDataFlow.collect { agg ->
                val prefs = agg.data.preferences
                if (!prefs.demoModeEnabled &&
                    prefs.onboardingCompleted &&
                    !prefs.wrappedUnlockShown &&
                    agg.sortedKeys.size >= 30 &&
                    wrappedSelection.value == null
                ) {
                    repository.setWrappedUnlockShown(true)
                    val targetYm = agg.latestEndedMonth?.yearMonth
                    if (targetYm != null) {
                        wrappedHubOpen.value = true
                        wrappedSelection.value = WrappedSelection.Month(targetYm)
                    }
                }
            }
        }
        refreshPermissions(forceFullSync = true)
    }

    fun getCachedAppIcon(packageName: String): Bitmap? = repository.getCachedAppIcon(packageName)

    suspend fun loadAppIconAsync(packageName: String): Bitmap? = withContext(Dispatchers.IO) {
        repository.loadAppIcon(packageName)
    }

    fun loadAppIcon(packageName: String): Bitmap? = repository.loadAppIcon(packageName)

    fun refreshPermissions(forceFullSync: Boolean = false) {
        val snap = PermissionHelper.snapshot(getApplication())
        permissionsState.value = snap
        ensureCapsuleServiceRunning(
            capsuleEnabled = uiState.value.preferences.capsuleEnabled,
            overlayGranted = snap.overlayGranted,
            hasPinnedApps = uiState.value.apps.any { it.isPinnedToCapsule },
            hasEnabledTimeHolders = uiState.value.timeHolders.any { it.enabled }
        )
        if (snap.usageAccessGranted) {
            val now = SystemClock.elapsedRealtime()
            if (forceFullSync || now - lastAutoSyncElapsedMs >= 3_000L) {
                lastAutoSyncElapsedMs = now
                viewModelScope.launch {
                    repository.syncLiveUsage(daysBack = if (forceFullSync) 10 else 1)
                }
            }
        }
    }

    fun completeOnboardingLive() {
        viewModelScope.launch {
            repository.setDemoMode(false)
            repository.setOnboardingCompleted(true)
            if (PermissionHelper.hasUsageStatsPermission(getApplication())) {
                repository.syncLiveUsage(daysBack = 10)
            }
        }
    }

    fun startInDemoMode() {
        viewModelScope.launch {
            repository.ensureDemoSeeded()
            repository.setDemoMode(true)
            repository.setOnboardingCompleted(true)
            _toastEvent.emit("Loaded 380 days of Demo Mode history")
        }
    }

    fun selectTab(tab: NavTab) {
        activeTab.value = tab
    }

    fun selectAnalyticsPreset(preset: DateRangePreset) {
        analyticsPreset.value = preset
    }

    fun openYearAnalyticsFromWidget() {
        wrappedHubOpen.value = false
        wrappedSelection.value = null
        selectedAppPkg.value = null
        analyticsPreset.value = DateRangePreset.YEAR
        activeTab.value = NavTab.ANALYTICS
    }

    fun applyCustomDateRange(start: String, end: String) {
        customRange.value = start to end
        analyticsPreset.value = DateRangePreset.CUSTOM
    }

    fun refreshRoast() {
        roastVariant.value += 1
    }

    fun openAppDetail(packageName: String) {
        selectedAppPkg.value = packageName
    }

    fun closeAppDetail() {
        selectedAppPkg.value = null
    }

    fun setAppCategory(packageName: String, category: AppCategory) {
        viewModelScope.launch {
            repository.updateAppCategory(packageName, category)
            _toastEvent.emit("Classified as ${category.label}")
        }
    }

    fun setAppLimit(packageName: String, limitMinutes: Int) {
        viewModelScope.launch {
            repository.updateAppLimit(packageName, limitMinutes)
        }
    }

    fun setAppPinned(packageName: String, pinned: Boolean) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repository.updateAppPinned(packageName, pinned)
            if (pinned) {
                if (PermissionHelper.hasOverlayPermission(ctx) || PermissionHelper.hasAccessibilityServiceEnabled(ctx)) {
                    if (!uiState.value.preferences.capsuleEnabled) {
                        repository.setCapsuleEnabled(true)
                    }
                    ensureCapsuleServiceRunning(
                        capsuleEnabled = true,
                        overlayGranted = PermissionHelper.hasOverlayPermission(ctx),
                        hasPinnedApps = true
                    )
                    _toastEvent.emit("Pinned to Pop Timer Pill")
                } else {
                    _toastEvent.emit("Pinned! Enable Overlay or Accessibility in Settings")
                }
            } else {
                val remainingPinned = uiState.value.apps.any { it.isPinnedToCapsule && it.packageName != packageName }
                ensureCapsuleServiceRunning(
                    capsuleEnabled = uiState.value.preferences.capsuleEnabled,
                    overlayGranted = uiState.value.permissions.overlayGranted,
                    hasPinnedApps = remainingPinned
                )
                _toastEvent.emit("Removed from Pop Timer Pill")
            }
        }
    }

    fun saveTimeHolder(rule: TimeHolderRule) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repository.saveTimeHolder(rule)
            val anyEnabled = rule.enabled || uiState.value.timeHolders.any { it.enabled && it.id != rule.id }
            ensureCapsuleServiceRunning(hasEnabledTimeHolders = anyEnabled)
            if (rule.enabled && !PermissionHelper.hasAccessibilityServiceEnabled(ctx) && !PermissionHelper.hasOverlayPermission(ctx)) {
                _toastEvent.emit("Saved! Enable Accessibility Service or Overlay to enforce Time Holders")
            } else {
                _toastEvent.emit(if (rule.id == 0L) "Time Holder created" else "Time Holder updated")
            }
        }
    }

    fun toggleTimeHolder(id: Long, enabled: Boolean) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repository.setTimeHolderEnabled(id, enabled)
            val anyEnabled = enabled || uiState.value.timeHolders.any { it.enabled && it.id != id }
            ensureCapsuleServiceRunning(hasEnabledTimeHolders = anyEnabled)
            if (enabled && !PermissionHelper.hasAccessibilityServiceEnabled(ctx) && !PermissionHelper.hasOverlayPermission(ctx)) {
                _toastEvent.emit("Enable Accessibility Service or Overlay in Settings to enforce")
            }
        }
    }

    fun deleteTimeHolder(id: Long) {
        viewModelScope.launch {
            repository.deleteTimeHolder(id)
            val anyEnabled = uiState.value.timeHolders.any { it.enabled && it.id != id }
            ensureCapsuleServiceRunning(hasEnabledTimeHolders = anyEnabled)
            _toastEvent.emit("Time Holder deleted")
        }
    }

    fun ensureCapsuleServiceRunning(
        capsuleEnabled: Boolean = uiState.value.preferences.capsuleEnabled,
        overlayGranted: Boolean = uiState.value.permissions.overlayGranted,
        hasPinnedApps: Boolean = uiState.value.apps.any { it.isPinnedToCapsule },
        hasEnabledTimeHolders: Boolean = uiState.value.timeHolders.any { it.enabled }
    ) {
        val ctx = getApplication<Application>()
        val needsWatcher = (capsuleEnabled && hasPinnedApps) || hasEnabledTimeHolders
        // Only skip fallback service when RewindAccessibilityService is ACTUALLY connected.
        // After sideloaded APK updates or OEM kills, Settings can still report enabled while disconnected.
        if (!needsWatcher || RewindAccessibilityService.isConnected) {
            FloatingCapsuleService.stop(ctx)
            if (!needsWatcher) {
                CapsuleOverlayController.cancelNotification(ctx)
            }
            return
        }
        if (overlayGranted && PermissionHelper.hasOverlayPermission(ctx)) {
            FloatingCapsuleService.start(ctx)
        }
    }

    fun triggerSync() {
        viewModelScope.launch {
            repository.reconcileAndFlushSync()
            _toastEvent.emit("Synced just now")
        }
    }

    fun setDailyWastedLimit(minutes: Int) {
        viewModelScope.launch { repository.setDailyWastedLimit(minutes) }
    }

    fun setRoastTone(tone: RoastTone) {
        viewModelScope.launch { repository.setRoastTone(tone) }
    }

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch { repository.setTheme(theme) }
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDemoMode(enabled)
            _toastEvent.emit(if (enabled) "Switched to Demo Mode" else "Switched to Live UsageStats")
        }
    }

    fun setCapsuleEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        val hasTrigger = PermissionHelper.hasOverlayPermission(ctx) ||
            RewindAccessibilityService.isConnected ||
            PermissionHelper.hasAccessibilityServiceEnabled(ctx)
        if (enabled && !hasTrigger) {
            PermissionHelper.launchSafely(ctx, PermissionHelper.overlaySettingsIntent(ctx))
            viewModelScope.launch { _toastEvent.emit("Grant Display Over Other Apps or Accessibility to launch the pill") }
            return
        }
        viewModelScope.launch {
            repository.setCapsuleEnabled(enabled)
            val hasPinned = uiState.value.apps.any { it.isPinnedToCapsule }
            if (enabled) {
                ensureCapsuleServiceRunning(
                    capsuleEnabled = true,
                    overlayGranted = PermissionHelper.hasOverlayPermission(ctx),
                    hasPinnedApps = hasPinned
                )
            } else {
                FloatingCapsuleService.stop(ctx)
                CapsuleOverlayController.cancelNotification(ctx)
            }
        }
    }

    fun setCapsuleAutoSwitch(autoSwitch: Boolean) {
        viewModelScope.launch { repository.setCapsuleAutoSwitch(autoSwitch) }
    }

    fun setCapsuleAutoHide(autoHide: Boolean) {
        viewModelScope.launch {
            repository.setCapsuleAutoHide(autoHide)
            _toastEvent.emit(
                if (autoHide) "Auto Hide enabled for captures & fullscreen video"
                else "Auto Hide turned off"
            )
        }
    }

    fun setCapsuleOpacity(opacity: Float) {
        viewModelScope.launch { repository.setCapsuleOpacity(opacity) }
    }

    fun setCapsuleScale(scale: Float) {
        viewModelScope.launch { repository.setCapsuleScale(scale) }
    }

    fun setCapsuleCorner(corner: CapsuleCorner) {
        viewModelScope.launch { repository.setCapsuleCorner(corner) }
    }

    fun setCapsuleTimerMode(mode: PillTimerMode) {
        viewModelScope.launch {
            repository.setCapsuleTimerMode(mode)
            _toastEvent.emit("Pop Timer Pill: ${mode.label}")
        }
    }

    fun openWrappedHub() {
        wrappedHubOpen.value = true
    }

    fun closeWrappedHub() {
        wrappedSelection.value = null
        wrappedHubOpen.value = false
    }

    fun openMonthWrapped(yearMonth: String) {
        val st = uiState.value.wrappedState
        if (!st.isUnlocked) {
            val left = (30 - st.daysTracked).coerceAtLeast(1)
            viewModelScope.launch { _toastEvent.emit("Unlocks after 30 days tracked ($left days left)") }
            return
        }
        wrappedSelection.value = WrappedSelection.Month(yearMonth)
    }

    fun openWrapped(isAnnual: Boolean) {
        val st = uiState.value.wrappedState
        if (!st.isUnlocked) {
            val left = (30 - st.daysTracked).coerceAtLeast(1)
            viewModelScope.launch { _toastEvent.emit("Unlocks after 30 days tracked ($left days left)") }
            return
        }
        if (isAnnual) {
            if (!st.annualUnlocked) {
                viewModelScope.launch { _toastEvent.emit("Annual Wrapped unlocks after completing the year") }
                return
            }
            wrappedSelection.value = WrappedSelection.Annual
        } else {
            val latestYm = st.latestEndedMonth?.yearMonth ?: DateUtil.currentYearMonth()
            wrappedSelection.value = WrappedSelection.Month(latestYm)
        }
    }

    fun closeWrapped() {
        wrappedSelection.value = null
    }

    fun shareWrappedCard() {
        val st = uiState.value.wrappedState
        val stats = st.stats ?: return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val periodLabel = st.periodTitle.takeIf { it.isNotBlank() }
            val bmp = ShareCardRenderer.renderWrappedCard(st.isAnnual, stats, periodLabel)
            val slug = periodLabel?.lowercase()?.replace(Regex("[^a-z0-9]+"), "-")?.trim('-')
                ?: if (st.isAnnual) "annual" else "monthly"
            val ok = ShareCardRenderer.shareBitmap(
                ctx,
                bmp,
                "rewind-wrapped-$slug.png"
            )
            if (!ok) _toastEvent.emit("Could not share card image")
        }
    }

    suspend fun generateJsonBackup(): String = repository.exportJson()
    suspend fun generateCsvBackup(): String = repository.exportCsv()

    fun importBackup(raw: String, isJson: Boolean) {
        viewModelScope.launch {
            importStatus.value = true to "Validating backup..."
            val res = repository.importBackup(raw, isJson)
            res.onSuccess {
                importStatus.value = false to it.summaryMessage
                _toastEvent.emit("Backup imported cleanly")
            }.onFailure { err ->
                importStatus.value = false to "Import error: ${err.message}"
                _toastEvent.emit("Import failed")
            }
        }
    }

    fun resetDemoData() {
        viewModelScope.launch {
            selectedAppPkg.value = null
            repository.seedDemoData(forceReset = true)
            _toastEvent.emit("Fresh 380-day Demo dataset restored")
        }
    }

    fun clearAllDemoData() {
        viewModelScope.launch {
            selectedAppPkg.value = null
            repository.clearAllDemoData()
            _toastEvent.emit("All usage & demo data cleared")
        }
    }

    fun testPopTimerPill() {
        val ctx = getApplication<Application>()
        val result = CapsuleDiagnostics.showTestPill(ctx, durationSeconds = 5)
        viewModelScope.launch {
            _toastEvent.emit(result.message)
        }
    }

    fun emitToast(msg: String) {
        viewModelScope.launch { _toastEvent.emit(msg) }
    }

    private data class DataSnapshot(
        val preferences: UserPreferences,
        val apps: List<AppMeta>,
        val usage: List<DailyAppUsage>,
        val summaries: List<DailySummary>,
        val hourlyByDate: Map<String, List<HourlyBucket>>
    )

    private data class BaseAggregates(
        val data: DataSnapshot,
        val sortedKeys: List<String>,
        val appMap: Map<String, AppMeta>,
        val unlocksMap: Map<String, Int>,
        val usageByDate: Map<String, List<DailyAppUsage>>,
        val todayAgg: UsageAggregate,
        val yesterdayTotalMinutes: Int?,
        val weekAgg: UsageAggregate,
        val monthAgg: UsageAggregate,
        val prevMonthAgg: UsageAggregate?,
        val quarterAgg: UsageAggregate,
        val yearAgg: UsageAggregate,
        val allAgg: UsageAggregate,
        val regret: RegretSummary,
        val trend: List<MonthlyTrendPoint>,
        val latestEndedMonth: MonthlyWrappedSummary?,
        val previousEndedMonths: List<MonthlyWrappedSummary>,
        val annualUnlocked: Boolean
    )

    private data class AggregatedSnapshot(
        val data: DataSnapshot,
        val preset: DateRangePreset,
        val customStart: String?,
        val customEnd: String?,
        val sortedKeys: List<String>,
        val todayAgg: UsageAggregate,
        val yesterdayTotalMinutes: Int?,
        val analyticsAgg: UsageAggregate,
        val quarterAgg: UsageAggregate,
        val yearAgg: UsageAggregate,
        val allAgg: UsageAggregate,
        val monthAgg: UsageAggregate,
        val prevMonthAgg: UsageAggregate?,
        val regret: RegretSummary,
        val trend: List<MonthlyTrendPoint>,
        val latestEndedMonth: MonthlyWrappedSummary?,
        val previousEndedMonths: List<MonthlyWrappedSummary>,
        val annualUnlocked: Boolean
    )

    private data class MetaExtraSnapshot(
        val wrappedHubOpen: Boolean,
        val wrappedSelection: WrappedSelection?,
        val permissions: PermissionStatusSnapshot,
        val importInProgress: Boolean,
        val importMessage: String?,
        val timeHolders: List<TimeHolderRule>,
        val activeSession: ActiveSessionSnapshot
    )

    class Factory(private val app: RewindApplication) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            return RewindViewModel(app, app.container.repository) as T
        }
    }
}
