package com.example.data.provider

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import com.example.data.model.AppCategory
import com.example.data.model.AppMeta
import com.example.data.model.DailyAppUsage
import com.example.data.model.DailySummary
import com.example.data.model.HourlyBucket
import com.example.util.DateUtil
import com.example.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

class AndroidUsageDataProvider(
    private val context: Context
) : UsageDataProvider {

    override val sourceId: String = "LIVE"

    private val iconCache = object : LruCache<String, Bitmap>(128) {}
    private var lastEventTimestampMs: Long = 0L
    private var lastKnownForegroundPkg: String? = null
    @Volatile
    private var cachedLaunchableApps: Map<String, String> = emptyMap()
    @Volatile
    private var cachedLaunchableAtMs: Long = 0L

    fun resetForegroundTracking() {
        lastEventTimestampMs = 0L
        lastKnownForegroundPkg = null
    }

    private val knownWastedKeywords = listOf(
        "instagram", "youtube", "netflix", "tiktok", "musically", "twitter", "reddit",
        "facebook", "snapchat", "twitch", "pinterest", "threads", "primevideo", "disney",
        "hulu", "hotstar", "shorts", "reels", "tiktok"
    )
    private val knownProductiveKeywords = listOf(
        "kindle", "keep", "notion", "docs", "sheets", "slides", "chatgpt", "openai",
        "duolingo", "coursera", "udemy", "anki", "obsidian", "github", "calendar", "classroom",
        "khan", "slack", "teams", "zoom", "adobe.reader", "pdf", "medium", "linkedin"
    )

    override suspend fun fetchHistory(daysBack: Int, knownApps: Map<String, String>): UsageSnapshotPayload = withContext(Dispatchers.IO) {
        if (!PermissionHelper.hasUsageStatsPermission(context)) {
            return@withContext UsageSnapshotPayload(
                source = sourceId,
                apps = emptyList(),
                dailyUsage = emptyList(),
                dailySummaries = emptyList(),
                hourlyBuckets = emptyList()
            )
        }

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext UsageSnapshotPayload(sourceId, emptyList(), emptyList(), emptyList(), emptyList())

        val pm = context.packageManager
        val launchableMap = loadLaunchableApps(pm)
        // Merge saved known apps + currently installed apps so deleted/reinstalled apps never lose residual events
        val trackedAppNames = LinkedHashMap<String, String>(knownApps.size + launchableMap.size).apply {
            putAll(knownApps)
            putAll(launchableMap)
        }
        val selfPkg = context.packageName

        val dailyUsage = mutableListOf<DailyAppUsage>()
        val dailySummaries = mutableListOf<DailySummary>()
        val hourlyBuckets = mutableListOf<HourlyBucket>()
        val seenPackages = mutableSetOf<String>()

        val effectiveDays = daysBack.coerceIn(1, 30)
        val now = System.currentTimeMillis()

        for (daysAgo in effectiveDays - 1 downTo 0) {
            val dateKey = DateUtil.dateKeyDaysAgo(daysAgo)
            val start = DateUtil.startOfDayMillis(dateKey)
            val end = if (daysAgo == 0) now else DateUtil.endOfDayMillis(dateKey)
            if (start >= end) continue

            val appMillis = mutableMapOf<String, Long>()
            val appOpens = mutableMapOf<String, Int>()
            val hourMillis = Array(24) { mutableMapOf<String, Long>() }
            var unlocks = 0

            val activeClasses = mutableMapOf<String, MutableSet<String>>()
            val pkgStartMs = mutableMapOf<String, Long>()
            val lastPausedMs = mutableMapOf<String, Long>()
            var lastScreenInteractive = true

            val events = runCatching { usm.queryEvents(start, end) }.getOrNull()
            if (events != null) {
                val event = UsageEvents.Event()
                while (events.hasNextEvent()) {
                    events.getNextEvent(event)
                    val pkg = event.packageName ?: continue
                    val ts = event.timeStamp

                    when (event.eventType) {
                        UsageEvents.Event.KEYGUARD_HIDDEN -> {
                            unlocks++
                        }
                        UsageEvents.Event.SCREEN_INTERACTIVE -> {
                            lastScreenInteractive = true
                        }
                        UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                        UsageEvents.Event.DEVICE_SHUTDOWN -> {
                            lastScreenInteractive = (event.eventType != UsageEvents.Event.SCREEN_NON_INTERACTIVE)
                            pkgStartMs.entries.forEach { (openPkg, openedAt) ->
                                if (openPkg != selfPkg && trackedAppNames.containsKey(openPkg)) {
                                    accumulateDuration(openPkg, openedAt, ts, appMillis, hourMillis)
                                }
                            }
                            pkgStartMs.clear()
                            activeClasses.clear()
                        }
                        @Suppress("DEPRECATION")
                        UsageEvents.Event.ACTIVITY_RESUMED,
                        UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                            if (!isTransientSystemOverlay(pkg)) {
                                // Flush any other package still left open before switching foreground
                                val toFlush = pkgStartMs.keys.filter { it != pkg }
                                toFlush.forEach { other ->
                                    val openedAt = pkgStartMs.remove(other)
                                    activeClasses.remove(other)
                                    if (openedAt != null && other != selfPkg && trackedAppNames.containsKey(other)) {
                                        accumulateDuration(other, openedAt, ts, appMillis, hourMillis)
                                        lastPausedMs[other] = ts
                                    }
                                }
                                if (pkg != selfPkg && trackedAppNames.containsKey(pkg) && lastScreenInteractive) {
                                    val classKey = event.className ?: ""
                                    activeClasses.getOrPut(pkg) { mutableSetOf() }.add(classKey)
                                    if (pkgStartMs[pkg] == null) {
                                        pkgStartMs[pkg] = ts
                                        val prevPause = lastPausedMs[pkg] ?: 0L
                                        if (ts - prevPause > 2_000L) {
                                            appOpens[pkg] = (appOpens[pkg] ?: 0) + 1
                                        }
                                    }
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
                                classes.remove(classKey)
                                if (classes.isEmpty()) {
                                    activeClasses.remove(pkg)
                                    val openedAt = pkgStartMs.remove(pkg)
                                    if (openedAt != null && pkg != selfPkg && trackedAppNames.containsKey(pkg)) {
                                        accumulateDuration(pkg, openedAt, ts, appMillis, hourMillis)
                                    }
                                    lastPausedMs[pkg] = ts
                                }
                            }
                        }
                    }
                }
                // Flush still-open activities up to window end
                pkgStartMs.entries.forEach { (openPkg, openedAt) ->
                    if (openPkg != selfPkg && trackedAppNames.containsKey(openPkg)) {
                        accumulateDuration(openPkg, openedAt, end, appMillis, hourMillis)
                    }
                }
            }

            // Fallback to aggregated queryUsageStats if queryEvents returned sparse data (older days)
            if (appMillis.isEmpty()) {
                val stats = runCatching {
                    usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                }.getOrNull().orEmpty()
                stats.forEach { stat ->
                    val pkg = stat.packageName ?: return@forEach
                    if (pkg != selfPkg && trackedAppNames.containsKey(pkg) && stat.totalTimeInForeground > 0L) {
                        appMillis[pkg] = maxOf(appMillis[pkg] ?: 0L, stat.totalTimeInForeground)
                        if (appOpens[pkg] == null) appOpens[pkg] = 1
                    }
                }
            }

            appMillis.forEach { (pkg, ms) ->
                val minutes = (ms / 60_000L).toInt()
                if (minutes > 0) {
                    seenPackages.add(pkg)
                    dailyUsage.add(
                        DailyAppUsage(
                            dateKey = dateKey,
                            packageName = pkg,
                            minutes = minutes,
                            openCount = appOpens[pkg] ?: 1
                        )
                    )
                }
            }

            dailySummaries.add(DailySummary(dateKey = dateKey, unlocks = unlocks, source = sourceId))

            if (daysAgo == 0) {
                for (h in 0..23) {
                    val map = hourMillis[h]
                    val totalHrMin = (map.values.sum() / 60_000L).toInt()
                    val topPkg = map.maxByOrNull { it.value }?.key ?: ""
                    hourlyBuckets.add(
                        HourlyBucket(
                            dateKey = dateKey,
                            hour = h,
                            activeMinutes = totalHrMin,
                            dominantPackage = topPkg
                        )
                    )
                }
            }
        }

        // Build metadata for all tracked & installed launchable apps
        val apps = trackedAppNames.entries.map { (pkg, label) ->
            val defaultCategory = inferCategory(pkg)
            val defaultLimit = if (defaultCategory == AppCategory.WASTED) 45 else 0
            AppMeta(
                packageName = pkg,
                appName = label,
                category = defaultCategory,
                dailyLimitMinutes = defaultLimit,
                isPinnedToCapsule = false,
                colorHex = colorForPackage(pkg)
            )
        }

        UsageSnapshotPayload(
            source = sourceId,
            apps = apps,
            dailyUsage = dailyUsage,
            dailySummaries = dailySummaries,
            hourlyBuckets = hourlyBuckets
        )
    }

    private fun isTransientSystemOverlay(pkg: String): Boolean {
        if (pkg == "android" ||
            pkg == "com.android.systemui" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.google.android.permissioncontroller"
        ) return true
        val lower = pkg.lowercase()
        return lower.contains("inputmethod") ||
            lower.contains("honeyboard") ||
            lower.contains("gboard") ||
            lower.contains("swiftkey")
    }

    override fun getForegroundPackage(): String? {
        if (!PermissionHelper.hasUsageStatsPermission(context)) {
            resetForegroundTracking()
            return null
        }
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val isColdStart = lastEventTimestampMs <= 0L
        val start = if (isColdStart) {
            now - 1_800_000L // 30 minutes initial lookback so long sessions are detected
        } else {
            (lastEventTimestampMs - 1_500L).coerceAtLeast(now - 3_600_000L)
        }

        val events = runCatching { usm.queryEvents(start, now) }.getOrNull()
        var sawStateEvent = false
        var latestPkg: String? = lastKnownForegroundPkg
        var maxTs = lastEventTimestampMs

        if (events != null) {
            val ev = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                val ts = ev.timeStamp
                if (ts > maxTs) maxTs = ts

                @Suppress("DEPRECATION")
                val isForegroundEvent = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND

                when {
                    isForegroundEvent -> {
                        val pkg = ev.packageName
                        if (!pkg.isNullOrBlank() && !isTransientSystemOverlay(pkg)) {
                            latestPkg = pkg
                            sawStateEvent = true
                        }
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                        (ev.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE ||
                            ev.eventType == UsageEvents.Event.KEYGUARD_SHOWN) -> {
                        latestPkg = null
                        sawStateEvent = true
                    }
                }
            }
        }

        if (sawStateEvent) {
            lastKnownForegroundPkg = latestPkg
        } else if (isColdStart && lastKnownForegroundPkg == null) {
            // Fallback on service cold start if no events fell inside the last 30 min
            val stats = runCatching {
                usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 7_200_000L, now)
            }.getOrNull()
            val recent = stats
                ?.filter {
                    val pkg = it.packageName
                    !pkg.isNullOrBlank() && !isTransientSystemOverlay(pkg) && it.lastTimeUsed >= now - 3_600_000L
                }
                ?.maxByOrNull { it.lastTimeUsed }
            lastKnownForegroundPkg = recent?.packageName
        }

        lastEventTimestampMs = maxTs.coerceAtLeast(now - 1_000L)
        return lastKnownForegroundPkg
    }

    /** Exact live seconds used today for [packageName] directly from UsageStatsManager. */
    fun getTodayPackageSeconds(packageName: String): Long {
        if (!PermissionHelper.hasUsageStatsPermission(context)) return 0L
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return 0L
        val todayKey = DateUtil.todayKey()
        val start = DateUtil.startOfDayMillis(todayKey)
        val now = System.currentTimeMillis()
        if (start >= now) return 0L

        val events = runCatching { usm.queryEvents(start, now) }.getOrNull() ?: return 0L
        val ev = UsageEvents.Event()
        val activeClasses = mutableSetOf<String>()
        var openStartMs: Long? = null
        var totalMs = 0L
        var screenOn = true

        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val pkg = ev.packageName ?: continue
            val ts = ev.timeStamp
            when (ev.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> screenOn = true
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    if (ev.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE) screenOn = false
                    openStartMs?.let { s ->
                        if (ts > s) totalMs += (ts - s).coerceAtMost(8 * 3_600_000L)
                    }
                    openStartMs = null
                    activeClasses.clear()
                }
                @Suppress("DEPRECATION")
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    if (pkg == packageName && screenOn) {
                        activeClasses.add(ev.className ?: "")
                        if (openStartMs == null) openStartMs = ts
                    } else if (pkg != packageName && !isTransientSystemOverlay(pkg)) {
                        openStartMs?.let { s ->
                            if (ts > s) totalMs += (ts - s).coerceAtMost(8 * 3_600_000L)
                        }
                        openStartMs = null
                        activeClasses.clear()
                    }
                }
                @Suppress("DEPRECATION")
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    if (pkg == packageName) {
                        activeClasses.remove(ev.className ?: "")
                        if (activeClasses.isEmpty()) {
                            openStartMs?.let { s ->
                                if (ts > s) totalMs += (ts - s).coerceAtMost(8 * 3_600_000L)
                            }
                            openStartMs = null
                        }
                    }
                }
            }
        }
        openStartMs?.let { s ->
            if (now > s) totalMs += (now - s).coerceAtMost(8 * 3_600_000L)
        }
        return (totalMs / 1_000L).coerceAtLeast(0L)
    }

    fun getCachedIcon(packageName: String): Bitmap? = iconCache.get(packageName)

    fun loadAppIcon(packageName: String): Bitmap? {
        iconCache.get(packageName)?.let { return it }
        val pm = context.packageManager
        val drawable = runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
            ?: runCatching {
                pm.getLaunchIntentForPackage(packageName)?.let { intent ->
                    pm.getActivityIcon(intent)
                }
            }.getOrNull()
            ?: return null
        return runCatching {
            drawableToBitmap(drawable, 112).also { iconCache.put(packageName, it) }
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap
    }

    private fun accumulateDuration(
        pkg: String,
        startMs: Long,
        endMs: Long,
        appMillis: MutableMap<String, Long>,
        hourMillis: Array<MutableMap<String, Long>>
    ) {
        if (endMs <= startMs) return
        val clamped = (endMs - startMs).coerceAtMost(8 * 3_600_000L)
        appMillis[pkg] = (appMillis[pkg] ?: 0L) + clamped

        // Attribute duration to hour buckets safely
        val cal = Calendar.getInstance()
        cal.timeInMillis = startMs
        var cursor = startMs
        val targetEnd = startMs + clamped
        var guard = 0
        while (cursor < targetEnd && guard < 26) {
            guard++
            cal.timeInMillis = cursor
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            val sliceEnd = minOf(targetEnd, cal.timeInMillis + 1L)
            val slice = (sliceEnd - cursor).coerceAtLeast(0L)
            hourMillis[hour][pkg] = (hourMillis[hour][pkg] ?: 0L) + slice
            cursor = sliceEnd
        }
    }

    private fun loadLaunchableApps(pm: PackageManager): Map<String, String> {
        val now = System.currentTimeMillis()
        if (cachedLaunchableApps.isNotEmpty() && now - cachedLaunchableAtMs < 60_000L) {
            return cachedLaunchableApps
        }
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val map = linkedMapOf<String, String>()
        resolveInfos.forEach { info ->
            val pkg = info.activityInfo?.packageName ?: return@forEach
            val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
            map[pkg] = label
        }
        cachedLaunchableApps = map
        cachedLaunchableAtMs = now
        return map
    }

    private fun inferCategory(packageName: String): AppCategory {
        val lower = packageName.lowercase()
        if (knownWastedKeywords.any { lower.contains(it) }) return AppCategory.WASTED
        if (knownProductiveKeywords.any { lower.contains(it) }) return AppCategory.PRODUCTIVE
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
}
