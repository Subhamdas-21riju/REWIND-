package com.example.data.provider

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.local.DailySummaryEntity
import com.example.data.local.UsageSessionDao
import com.example.data.local.UsageSessionEntity
import com.example.data.model.AppCategory
import com.example.data.model.AppMeta
import com.example.domain.UsageSessionSplitter
import com.example.util.DateUtil
import com.example.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class RawForegroundSession(
    val packageName: String,
    val appName: String,
    val startTime: Long,
    val endTime: Long
)

data class BackfillResult(
    val fromDateKey: String,
    val insertedSessionCount: Int,
    val affectedDateKeys: Set<String>,
    val discoveredApps: List<AppMeta>,
    val dailySummaries: List<DailySummaryEntity>
)

/**
 * Queries UsageStatsManager.queryEvents() for up to the last 7 days, reconstructs app
 * foreground sessions, skips/carves out any intervals already covered by ACCESSIBILITY
 * tracking, splits across midnight (00:00), and persists them as USAGE_STATS_BACKFILL rows.
 */
class UsageBackfillManager(
    private val context: Context,
    private val usageSessionDao: UsageSessionDao
) {
    private val labelCache = ConcurrentHashMap<String, String>()

    suspend fun runBackfill(
        daysBack: Int = 7,
        knownAppNames: Map<String, String> = emptyMap()
    ): BackfillResult = withContext(Dispatchers.IO) {
        val effectiveDays = daysBack.coerceIn(1, 7)
        val fromDateKey = DateUtil.dateKeyDaysAgo(effectiveDays - 1)
        val windowStartMs = DateUtil.startOfDayMillis(fromDateKey)
        val now = System.currentTimeMillis()

        if (!PermissionHelper.hasUsageStatsPermission(context) || now <= windowStartMs) {
            return@withContext BackfillResult(
                fromDateKey = fromDateKey,
                insertedSessionCount = 0,
                affectedDateKeys = emptySet(),
                discoveredApps = emptyList(),
                dailySummaries = emptyList()
            )
        }

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext BackfillResult(fromDateKey, 0, emptySet(), emptyList(), emptyList())

        val pm = context.packageManager
        val launcherPackages = loadLauncherPackages(pm)
        val launchableApps = loadLaunchableApps(pm)
        val resolvedLabels = HashMap<String, String>(knownAppNames.size + launchableApps.size + 4).apply {
            putAll(knownAppNames)
            putAll(launchableApps)
            putIfAbsent(context.packageName, "REWIND")
        }

        // Look back 12h before windowStart so already-open sessions crossing into the 7d window are captured
        val queryStart = windowStartMs - 12 * 3_600_000L
        val events = runCatching { usm.queryEvents(queryStart, now) }.getOrNull()
            ?: return@withContext BackfillResult(fromDateKey, 0, emptySet(), emptyList(), emptyList())

        val rawSessions = mutableListOf<RawForegroundSession>()
        val activeClasses = mutableMapOf<String, MutableSet<String>>()
        val pkgStartMs = mutableMapOf<String, Long>()
        val keyguardHiddensByDate = mutableMapOf<String, Int>()
        val screenWakeupsByDate = mutableMapOf<String, Int>()

        fun resolveLabelIfTracked(pkg: String): String? {
            if (pkg in launcherPackages || UsageSessionSplitter.isTransientOverlayOrKeyboard(pkg)) {
                return null
            }
            resolvedLabels[pkg]?.let { return it }
            return resolvePackageLabel(pm, pkg)?.also { resolvedLabels[pkg] = it }
        }

        fun closePackage(pkg: String, closeTs: Long) {
            val openedAt = pkgStartMs.remove(pkg) ?: return
            activeClasses.remove(pkg)
            val appName = resolveLabelIfTracked(pkg) ?: return
            val clampedStart = maxOf(windowStartMs, openedAt)
            val clampedEnd = minOf(now, closeTs)
            if (clampedEnd - clampedStart >= MIN_SESSION_MS) {
                rawSessions.add(
                    RawForegroundSession(
                        packageName = pkg,
                        appName = appName,
                        startTime = clampedStart,
                        endTime = clampedEnd
                    )
                )
            }
        }

        fun closeAll(closeTs: Long) {
            pkgStartMs.keys.toList().forEach { openPkg ->
                closePackage(openPkg, closeTs)
            }
            pkgStartMs.clear()
            activeClasses.clear()
        }

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val ts = event.timeStamp

            when (event.eventType) {
                UsageEvents.Event.KEYGUARD_HIDDEN -> {
                    if (ts >= windowStartMs) {
                        val dk = DateUtil.formatKeyFromMillis(ts)
                        keyguardHiddensByDate[dk] = (keyguardHiddensByDate[dk] ?: 0) + 1
                    }
                }
                UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    if (ts >= windowStartMs) {
                        val dk = DateUtil.formatKeyFromMillis(ts)
                        screenWakeupsByDate[dk] = (screenWakeupsByDate[dk] ?: 0) + 1
                    }
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    closeAll(ts)
                }
                @Suppress("DEPRECATION")
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    val cls = event.className
                    if (pkg in launcherPackages) {
                        closeAll(ts)
                    } else if (!UsageSessionSplitter.isTransientOverlayOrKeyboard(pkg, cls) &&
                        resolveLabelIfTracked(pkg) != null
                    ) {
                        val classKey = cls ?: ""
                        activeClasses.getOrPut(pkg) { mutableSetOf() }.add(classKey)
                        if (pkgStartMs[pkg] == null) {
                            pkgStartMs[pkg] = ts
                        }
                    }
                }
                @Suppress("DEPRECATION")
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    val classKey = event.className ?: ""
                    val classes = activeClasses[pkg]
                    if (classes != null) {
                        if (classKey.isEmpty() || !classes.remove(classKey)) {
                            if (classes.size <= 1) classes.clear()
                        }
                        if (classes.isEmpty()) {
                            closePackage(pkg, ts)
                        }
                    }
                }
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        event.eventType == EVENT_ACTIVITY_DESTROYED
                    ) {
                        val classKey = event.className ?: ""
                        val classes = activeClasses[pkg]
                        if (classes != null) {
                            classes.remove(classKey)
                            if (classes.isEmpty()) {
                                closePackage(pkg, ts)
                            }
                        }
                    }
                }
            }
        }
        closeAll(now)

        // Fetch ACCESSIBILITY intervals inside this 7-day window so we never double-count
        val accessibilityIntervals = usageSessionDao
            .getIntervalsForSource(UsageSessionSplitter.SOURCE_ACCESSIBILITY, windowStartMs, now)
            .map { it.startTime to it.endTime }

        val backfillSessions = extractNonOverlappingSessions(
            rawSessions = rawSessions,
            accessibilityIntervals = accessibilityIntervals
        )

        usageSessionDao.replaceBackfillFromDate(
            fromDateKey = fromDateKey,
            sessions = backfillSessions
        )

        val summaries = (0 until effectiveDays).map { daysAgo ->
            val dk = DateUtil.dateKeyDaysAgo(daysAgo)
            val unlocks = keyguardHiddensByDate[dk] ?: screenWakeupsByDate[dk] ?: 0
            DailySummaryEntity(dateKey = dk, source = "LIVE", unlocks = unlocks, updatedAt = now)
        }

        val discoveredApps = resolvedLabels.entries
            .filter { (pkg, _) -> pkg !in launcherPackages && !UsageSessionSplitter.isTransientOverlayOrKeyboard(pkg) }
            .map { (pkg, label) ->
                val cat = if (pkg == context.packageName) AppCategory.PRODUCTIVE else inferCategory(pkg)
                AppMeta(
                    packageName = pkg,
                    appName = label,
                    category = cat,
                    dailyLimitMinutes = if (cat == AppCategory.WASTED) 45 else 0,
                    isPinnedToCapsule = false,
                    colorHex = colorForPackage(pkg)
                )
            }

        val affectedDates = backfillSessions.mapTo(linkedSetOf()) { it.dateKey }
        (0 until effectiveDays).forEach { affectedDates.add(DateUtil.dateKeyDaysAgo(it)) }

        BackfillResult(
            fromDateKey = fromDateKey,
            insertedSessionCount = backfillSessions.size,
            affectedDateKeys = affectedDates,
            discoveredApps = discoveredApps,
            dailySummaries = summaries
        )
    }

    private fun resolvePackageLabel(pm: PackageManager, pkg: String): String? {
        labelCache[pkg]?.let { return it }
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
            (pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() } ?: pkg).also {
                labelCache[pkg] = it
            }
        }.getOrNull()
    }

    private fun loadLauncherPackages(pm: PackageManager): Set<String> {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(homeIntent, 0)
        }
        return infos.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun loadLaunchableApps(pm: PackageManager): Map<String, String> {
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val map = linkedMapOf<String, String>()
        infos.forEach { info ->
            val pkg = info.activityInfo?.packageName ?: return@forEach
            val label = info.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: pkg
            map[pkg] = label
        }
        return map
    }

    private fun inferCategory(packageName: String): AppCategory {
        val lower = packageName.lowercase()
        val wasted = listOf(
            "instagram", "youtube", "netflix", "tiktok", "musically", "twitter", "reddit",
            "facebook", "snapchat", "twitch", "pinterest", "threads", "primevideo", "disney",
            "hulu", "hotstar", "shorts", "reels"
        )
        val productive = listOf(
            "kindle", "keep", "notion", "docs", "sheets", "slides", "chatgpt", "openai",
            "duolingo", "coursera", "udemy", "anki", "obsidian", "github", "calendar", "classroom",
            "khan", "slack", "teams", "zoom", "adobe.reader", "pdf", "medium", "linkedin"
        )
        if (wasted.any { lower.contains(it) }) return AppCategory.WASTED
        if (productive.any { lower.contains(it) }) return AppCategory.PRODUCTIVE
        return AppCategory.NEUTRAL
    }

    private fun colorForPackage(pkg: String): Long {
        val palette = listOf(
            0xFF0D9488, 0xFF2563EB, 0xFFDC2626, 0xFFD946EF,
            0xFFEA580C, 0xFF0284C7, 0xFF16A34A, 0xFF059669,
            0xFFCA8A04, 0xFF4F46E5, 0xFF334155, 0xFF9333EA
        )
        val idx = (pkg.hashCode() and Int.MAX_VALUE) % palette.size
        return palette[idx]
    }

    companion object {
        private const val EVENT_ACTIVITY_DESTROYED = 24
        private const val MIN_SESSION_MS = 300L

        /**
         * Carves out any portion of [rawSessions] covered by [accessibilityIntervals] and
         * splits remaining spans across midnight into USAGE_STATS_BACKFILL entities.
         */
        fun extractNonOverlappingSessions(
            rawSessions: List<RawForegroundSession>,
            accessibilityIntervals: List<Pair<Long, Long>>
        ): List<UsageSessionEntity> {
            val out = mutableListOf<UsageSessionEntity>()
            rawSessions.forEach { raw ->
                val remainingSlices = UsageSessionSplitter.subtractOverlaps(
                    candidateStart = raw.startTime,
                    candidateEnd = raw.endTime,
                    blockingIntervals = accessibilityIntervals
                )
                remainingSlices.forEach { (sliceStart, sliceEnd) ->
                    if (sliceEnd - sliceStart >= MIN_SESSION_MS) {
                        out.addAll(
                            UsageSessionSplitter.splitByMidnight(
                                packageName = raw.packageName,
                                appName = raw.appName,
                                startTime = sliceStart,
                                endTime = sliceEnd,
                                source = UsageSessionSplitter.SOURCE_USAGE_STATS_BACKFILL
                            )
                        )
                    }
                }
            }
            return out
        }
    }
}
