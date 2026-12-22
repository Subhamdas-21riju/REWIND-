package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import com.example.data.model.UserPreferences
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
import com.example.service.FloatingCapsuleService
import com.example.util.DateUtil
import com.example.util.PermissionHelper
import com.example.util.PermissionStatusSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class WrappedState(
    val isOpen: Boolean = false,
    val isAnnual: Boolean = true,
    val slides: List<WrappedSlide> = emptyList(),
    val stats: UsageAggregate? = null,
    val daysTracked: Int = 0,
    val isPreviewLocked: Boolean = false
) {
    val isUnlocked: Boolean get() = daysTracked >= 30 && !isPreviewLocked
}

@Immutable
data class RewindUiState(
    val isLoading: Boolean = true,
    val preferences: UserPreferences = UserPreferences(),
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(false, false, false, false),
    val activeTab: NavTab = NavTab.HOME,
    val apps: List<AppMeta> = emptyList(),
    val todayAggregate: UsageAggregate = UsageAggregator.aggregate(emptyList(), emptyList(), emptyList(), emptyList()),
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
    val roastAlert: RoastAlert? = null,
    val syncStatus: SyncStatus = SyncStatus(),
    val selectedAppForSheet: AppMeta? = null,
    val selectedAppHistory: List<Pair<String, Int>> = emptyList(),
    val wrappedState: WrappedState = WrappedState(),
    val importStatusMessage: String? = null,
    val importInProgress: Boolean = false,
    val allSortedDates: List<String> = emptyList(),
    val rawDailyUsage: List<DailyAppUsage> = emptyList()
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
    private val wrappedOpen = MutableStateFlow<Boolean?>(null) // null=closed, true=annual, false=monthly
    private val wrappedPreviewLocked = MutableStateFlow(false)
    private val permissionsState = MutableStateFlow(PermissionHelper.snapshot(application))
    private val importStatus = MutableStateFlow<Pair<Boolean, String?>>(false to null)

    private val _toastEvent = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastEvent: SharedFlow<String> = _toastEvent.asSharedFlow()

    private val uiExtras = combine(
        activeTab,
        analyticsPreset,
        customRange,
        roastVariant,
        selectedAppPkg
    ) { tab, preset, custom, variant, sheetPkg ->
        UiExtraSnapshot(tab, preset, custom.first, custom.second, variant, sheetPkg)
    }

    private val metaExtras = combine(
        wrappedOpen,
        wrappedPreviewLocked,
        permissionsState,
        importStatus
    ) { wOpen, wLock, perms, imp ->
        MetaExtraSnapshot(wOpen, wLock, perms, imp.first, imp.second)
    }

    private val dataFlow = combine(
        repository.preferencesFlow,
        repository.appsFlow,
        repository.dailyUsageFlow,
        repository.dailySummariesFlow,
        repository.todayHourlyFlow
    ) { prefs, apps, usage, summaries, hourly ->
        DataSnapshot(prefs, apps, usage, summaries, hourly)
    }

    val uiState: StateFlow<RewindUiState> = combine(
        dataFlow,
        repository.syncStatusFlow,
        uiExtras,
        metaExtras
    ) { data, sync, ui, meta ->
        val sortedKeys = data.summaries.map { it.dateKey }.distinct().sorted()
        val todayKeys = UsageAggregator.filterKeys(sortedKeys, DateRangePreset.TODAY)
        val analyticsKeys = UsageAggregator.filterKeys(sortedKeys, ui.preset, ui.customStart, ui.customEnd)
        val monthKeys = UsageAggregator.filterKeys(sortedKeys, DateRangePreset.MONTH)
        val quarterKeys = UsageAggregator.filterKeys(sortedKeys, DateRangePreset.QUARTER)
        val yearKeys = UsageAggregator.filterKeys(sortedKeys, DateRangePreset.YEAR)

        val todayAgg = UsageAggregator.aggregate(data.apps, data.usage, data.summaries, todayKeys)
        val analyticsAgg = UsageAggregator.aggregate(data.apps, data.usage, data.summaries, analyticsKeys)
        val monthAgg = UsageAggregator.aggregate(data.apps, data.usage, data.summaries, monthKeys)
        val quarterAgg = UsageAggregator.aggregate(data.apps, data.usage, data.summaries, quarterKeys)
        val yearAgg = UsageAggregator.aggregate(data.apps, data.usage, data.summaries, yearKeys)
        val allAgg = UsageAggregator.aggregate(data.apps, data.usage, data.summaries, sortedKeys)

        val regret = UsageAggregator.buildRegretSummary(data.apps, data.usage, data.summaries, sortedKeys)
        val trend = UsageAggregator.monthlyTrend(data.apps, data.usage, 12)
        val roast = RoastEngine.evaluate(todayAgg, data.preferences.dailyWastedLimitMinutes, data.preferences.roastTone, ui.roastVariant)

        val selectedApp = ui.sheetPkg?.let { pkg -> data.apps.firstOrNull { it.packageName == pkg } }
        val selectedHistory = if (selectedApp != null) {
            val byDate = data.usage.filter { it.packageName == selectedApp.packageName }.associate { it.dateKey to it.minutes }
            sortedKeys.map { dk -> dk to (byDate[dk] ?: 0) }
        } else emptyList()

        val daysTracked = if (meta.wrappedPreviewLocked) 14 else sortedKeys.size
        val wIsAnnual = meta.wrappedOpen ?: true
        val wStats = if (wIsAnnual) yearAgg else monthAgg
        val wSlides = if (meta.wrappedOpen != null) {
            WrappedGenerator.generate(isAnnual = wIsAnnual, stats = wStats)
        } else emptyList()

        RewindUiState(
            isLoading = false,
            preferences = data.preferences,
            permissions = meta.permissions,
            activeTab = ui.tab,
            apps = data.apps,
            todayAggregate = todayAgg,
            analyticsPreset = ui.preset,
            customStartDate = ui.customStart,
            customEndDate = ui.customEnd,
            analyticsAggregate = analyticsAgg,
            quarterPreview = quarterAgg,
            yearPreview = yearAgg,
            allTimePreview = allAgg,
            monthAggregate = monthAgg,
            yearAggregate = yearAgg,
            regretSummary = regret,
            trend12Months = trend,
            todayHourly = data.hourly,
            roastAlert = roast,
            syncStatus = sync,
            selectedAppForSheet = selectedApp,
            selectedAppHistory = selectedHistory,
            wrappedState = WrappedState(
                isOpen = meta.wrappedOpen != null,
                isAnnual = wIsAnnual,
                slides = wSlides,
                stats = wStats,
                daysTracked = daysTracked,
                isPreviewLocked = meta.wrappedPreviewLocked
            ),
            importStatusMessage = meta.importMessage,
            importInProgress = meta.importInProgress,
            allSortedDates = sortedKeys,
            rawDailyUsage = data.usage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RewindUiState()
    )

    init {
        refreshPermissions()
        viewModelScope.launch {
            val perms = PermissionHelper.snapshot(getApplication())
            if (perms.usageAccessGranted) {
                repository.syncLiveUsage(daysBack = 10)
            }
        }
    }

    fun loadAppIcon(packageName: String): Bitmap? = repository.loadAppIcon(packageName)

    fun refreshPermissions() {
        val snap = PermissionHelper.snapshot(getApplication())
        permissionsState.value = snap
        if (snap.usageAccessGranted) {
            viewModelScope.launch { repository.syncLiveUsage(daysBack = 10) }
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
        viewModelScope.launch {
            repository.updateAppPinned(packageName, pinned)
            _toastEvent.emit(if (pinned) "Pinned to Floating Capsule" else "Removed from Floating Capsule")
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
        if (enabled && !PermissionHelper.hasOverlayPermission(ctx)) {
            PermissionHelper.launchSafely(ctx, PermissionHelper.overlaySettingsIntent(ctx))
            viewModelScope.launch { _toastEvent.emit("Grant Display Over Other Apps to launch the capsule") }
            return
        }
        viewModelScope.launch {
            repository.setCapsuleEnabled(enabled)
            if (enabled) FloatingCapsuleService.start(ctx) else FloatingCapsuleService.stop(ctx)
        }
    }

    fun setCapsuleAutoSwitch(autoSwitch: Boolean) {
        viewModelScope.launch { repository.setCapsuleAutoSwitch(autoSwitch) }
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

    fun toggleWrappedLockPreview() {
        wrappedPreviewLocked.value = !wrappedPreviewLocked.value
        viewModelScope.launch {
            _toastEvent.emit(
                if (wrappedPreviewLocked.value) "Previewing 14/30d locked state"
                else "Showing live unlock state"
            )
        }
    }

    fun openWrapped(isAnnual: Boolean) {
        val st = uiState.value.wrappedState
        if (!st.isUnlocked) {
            val left = (30 - st.daysTracked).coerceAtLeast(1)
            viewModelScope.launch { _toastEvent.emit("Unlocks after 30 days tracked ($left days left)") }
            return
        }
        wrappedOpen.value = isAnnual
    }

    fun closeWrapped() {
        wrappedOpen.value = null
    }

    fun shareWrappedCard() {
        val st = uiState.value.wrappedState
        val stats = st.stats ?: return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val bmp = ShareCardRenderer.renderWrappedCard(st.isAnnual, stats)
            val ok = ShareCardRenderer.shareBitmap(
                ctx,
                bmp,
                if (st.isAnnual) "rewind-wrapped-annual.png" else "rewind-wrapped-monthly.png"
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
            repository.seedDemoData(forceReset = true)
            _toastEvent.emit("Demo dataset restored (380 days)")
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
        val hourly: List<HourlyBucket>
    )

    private data class UiExtraSnapshot(
        val tab: NavTab,
        val preset: DateRangePreset,
        val customStart: String?,
        val customEnd: String?,
        val roastVariant: Int,
        val sheetPkg: String?
    )

    private data class MetaExtraSnapshot(
        val wrappedOpen: Boolean?,
        val wrappedPreviewLocked: Boolean,
        val permissions: PermissionStatusSnapshot,
        val importInProgress: Boolean,
        val importMessage: String?
    )

    class Factory(private val app: RewindApplication) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            return RewindViewModel(app, app.container.repository) as T
        }
    }
}
