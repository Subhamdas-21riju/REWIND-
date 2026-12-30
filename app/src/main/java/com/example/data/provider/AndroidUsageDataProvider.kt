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

    fun selfPackageName(): String = context.packageName

    private val resolvedLabelCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val iconCache = object : LruCache<String, Bitmap>(160) {}
    private var lastEventTimestampMs: Long = 0L
    private var lastKnownForegroundPkg: String? = null
    @Volatile
    private var lastKnownForegroundClass: String? = null
    @Volatile
    private var lastCaptureUiActive: Boolean = false
    @Volatile
    private var lastCaptureUiTs: Long = 0L
    @Volatile
    private var cachedLaunchableApps: Map<String, String> = emptyMap()
    @Volatile
    private var cachedLaunchableAtMs: Long = 0L

    fun resetForegroundTracking() {
        lastEventTimestampMs = 0L
        lastKnownForegroundPkg = null
        lastKnownForegroundClass = null
        lastCaptureUiActive = false
        lastCaptureUiTs = 0L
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
        val launcherPackages = loadLauncherPackages(pm)
        val selfPkg = context.packageName

        val trackedAppNames = LinkedHashMap<String, String>(knownApps.size + launchableMap.size + 4).apply {
            putAll(knownApps)
            putAll(launchableMap)
            if (!containsKey(selfPkg)) put(selfPkg, "REWIND")
        }

        val dailyUsage = mutableListOf<DailyAppUsage>()
        val dailySummaries = mutableListOf<DailySummary>()
        val hourlyBuckets = mutableListOf<HourlyBucket>()
        val resolvedLabels = HashMap<String, String>(trackedAppNames)

        val effectiveDays = daysBack.coerceIn(1, 30)
        val now = System.currentTimeMillis()

        for (daysAgo in effectiveDays - 1 downTo 0) {
            val dateKey = DateUtil.dateKeyDaysAgo(daysAgo)
            val start = DateUtil.startOfDayMillis(dateKey)
            val end = if (daysAgo == 0) now else DateUtil.endOfDayMillis(dateKey)
            if (start >= end) continue

            // Look back 12h before midnight so overnight or evening sessions still open at 00:00 are captured accurately
            val queryStart = start - 12 * 3_600_000L

            val appMillis = mutableMapOf<String, Long>()
            val appOpens = mutableMapOf<String, Int>()
            val hourMillis = Array(24) { mutableMapOf<String, Long>() }
            var keyguardHiddens = 0
            var screenWakeups = 0
            var eventCount = 0

            val activeClasses = mutableMapOf<String, MutableSet<String>>()
            val pkgStartMs = mutableMapOf<String, Long>()
            val lastPausedMs = mutableMapOf<String, Long>()

            fun isTrackedApp(pkg: String): Boolean {
                if (pkg in launcherPackages || isTransientSystemOverlay(pkg)) return false
                if (resolvedLabels.containsKey(pkg)) return true
                val label = resolvePackageLabel(pm, pkg) ?: return false
                resolvedLabels[pkg] = label
                return true
            }

            fun flushPkg(pkg: String, closeTs: Long) {
                val openedAt = pkgStartMs.remove(pkg) ?: return
                activeClasses.remove(pkg)
                if (!isTrackedApp(pkg)) return
                val clampedStart = maxOf(start, openedAt)
                val clampedEnd = minOf(end, closeTs)
                if (clampedEnd > clampedStart) {
                    accumulateDuration(pkg, clampedStart, clampedEnd, appMillis, hourMillis)
                }
                if (closeTs >= start) lastPausedMs[pkg] = closeTs
            }

            fun flushAll(closeTs: Long) {
                pkgStartMs.keys.toList().forEach { openPkg ->
                    flushPkg(openPkg, closeTs)
                }
                pkgStartMs.clear()
                activeClasses.clear()
            }

            val events = runCatching { usm.queryEvents(queryStart, end) }.getOrNull()
            if (events != null) {
                val event = UsageEvents.Event()
                while (events.hasNextEvent()) {
                    events.getNextEvent(event)
                    eventCount++
                    val pkg = event.packageName ?: continue
                    val ts = event.timeStamp

                    when (event.eventType) {
                        UsageEvents.Event.KEYGUARD_HIDDEN -> {
                            if (ts >= start) keyguardHiddens++
                        }
                        UsageEvents.Event.SCREEN_INTERACTIVE -> {
                            if (ts >= start) screenWakeups++
                        }
                        UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                        UsageEvents.Event.KEYGUARD_SHOWN,
                        UsageEvents.Event.DEVICE_SHUTDOWN -> {
                            flushAll(ts)
                        }
                        @Suppress("DEPRECATION")
                        UsageEvents.Event.ACTIVITY_RESUMED,
                        UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                            if (!isTransientSystemOverlay(pkg) && pkg !in launcherPackages && isTrackedApp(pkg)) {
                                // Do not kill other active apps here: Split Screen, Pop-up View, PiP,
                                // and overlays allow multiple activities to remain resumed simultaneously.
                                val classKey = event.className ?: ""
                                activeClasses.getOrPut(pkg) { mutableSetOf() }.add(classKey)
                                if (pkgStartMs[pkg] == null) {
                                    pkgStartMs[pkg] = ts
                                    if (ts >= start) {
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
                                if (classKey.isEmpty() || !classes.remove(classKey)) {
                                    if (classes.size <= 1) classes.clear()
                                }
                                if (classes.isEmpty()) {
                                    flushPkg(pkg, ts)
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
                                        flushPkg(pkg, ts)
                                    }
                                }
                            }
                        }
                    }
                }
                // Flush still-open foreground apps up to window end
                flushAll(end)
            }

            // Fallback to aggregated queryUsageStats only if UsageEvents were pruned by OS (older days)
            if (appMillis.isEmpty() && eventCount == 0) {
                val stats = runCatching {
                    usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                }.getOrNull().orEmpty()
                stats.forEach { stat ->
                    val pkg = stat.packageName ?: return@forEach
                    if (isTrackedApp(pkg) && stat.totalTimeInForeground > 0L) {
                        appMillis[pkg] = maxOf(appMillis[pkg] ?: 0L, stat.totalTimeInForeground)
                        if (appOpens[pkg] == null) appOpens[pkg] = 1
                    }
                }
            }

            // Allocate minutes via Largest Remainder so short sessions (< 30s) still sum accurately to total ms
            val allocatedMinutes = allocateRoundedMinutes(appMillis)
            allocatedMinutes.forEach { (pkg, minutes) ->
                if (minutes > 0) {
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

            val unlocks = if (keyguardHiddens > 0) keyguardHiddens else screenWakeups
            dailySummaries.add(DailySummary(dateKey = dateKey, unlocks = unlocks, source = sourceId))

            if (daysAgo == 0 || eventCount > 0) {
                for (h in 0..23) {
                    val map = hourMillis[h]
                    val sumMs = map.values.sum()
                    val totalHrMin = ((sumMs + 30_000L) / 60_000L).toInt().coerceIn(0, 60)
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

        val apps = resolvedLabels.entries
            .filter { (pkg, _) -> pkg !in launcherPackages && !isTransientSystemOverlay(pkg) }
            .map { (pkg, label) ->
                val defaultCategory = if (pkg == selfPkg) AppCategory.PRODUCTIVE else inferCategory(pkg)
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

    private fun isCaptureOrSystemUiPackage(pkg: String, cls: String?): Boolean {
        val lowerPkg = pkg.lowercase()
        val lowerCls = cls?.lowercase().orEmpty()
        return lowerPkg.contains("screenshot") ||
            lowerPkg.contains("smartcapture") ||
            lowerPkg.contains("screenrecord") ||
            lowerCls.contains("screenshot") ||
            lowerCls.contains("smartcapture") ||
            lowerCls.contains("screenrecord") ||
            lowerCls.contains("mediaprojection")
    }

    private fun isTransientSystemOverlay(pkg: String): Boolean {
        if (pkg == "android" ||
            pkg == "com.android.systemui" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.google.android.permissioncontroller" ||
            pkg == "com.android.intentresolver" ||
            pkg == "com.samsung.android.app.sharesheet" ||
            pkg == "com.samsung.android.app.cocktailbarservice" ||
            pkg == "com.samsung.android.app.smartcapture" ||
            pkg == "com.samsung.android.game.gametools" ||
            pkg == "com.google.android.gms"
        ) return true
        val lower = pkg.lowercase()
        return lower.contains("inputmethod") ||
            lower.contains("honeyboard") ||
            lower.contains("gboard") ||
            lower.contains("swiftkey") ||
            lower.contains("biometrics")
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

    private fun resolvePackageLabel(pm: PackageManager, pkg: String): String? {
        resolvedLabelCache[pkg]?.let { return it }
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
            (pm.getApplicationLabel(info)?.toString()?.takeIf { it.isNotBlank() } ?: pkg).also {
                resolvedLabelCache[pkg] = it
            }
        }.getOrNull()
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
        var latestClass: String? = lastKnownForegroundClass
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
                @Suppress("DEPRECATION")
                val isBackgroundEvent = ev.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                    ev.eventType == UsageEvents.Event.ACTIVITY_STOPPED ||
                    ev.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND

                when {
                    isForegroundEvent -> {
                        val pkg = ev.packageName
                        if (!pkg.isNullOrBlank()) {
                            if (isCaptureOrSystemUiPackage(pkg, ev.className)) {
                                lastCaptureUiActive = true
                                lastCaptureUiTs = ts
                            } else if (!isTransientSystemOverlay(pkg)) {
                                lastCaptureUiActive = false
                                latestPkg = pkg
                                latestClass = ev.className
                                sawStateEvent = true
                            }
                        }
                    }
                    isBackgroundEvent -> {
                        val pkg = ev.packageName
                        val cls = ev.className
                        if (!pkg.isNullOrBlank() && pkg == latestPkg &&
                            (cls.isNullOrEmpty() || latestClass.isNullOrEmpty() || cls == latestClass)
                        ) {
                            latestPkg = null
                            latestClass = null
                            sawStateEvent = true
                        }
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                        (ev.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE ||
                            ev.eventType == UsageEvents.Event.KEYGUARD_SHOWN) -> {
                        lastCaptureUiActive = false
                        latestPkg = null
                        latestClass = null
                        sawStateEvent = true
                    }
                }
            }
        }

        if (sawStateEvent) {
            lastKnownForegroundPkg = latestPkg
            lastKnownForegroundClass = latestClass
        } else if (isColdStart && lastKnownForegroundPkg == null) {
            val launcherPkgs = loadLauncherPackages(context.packageManager)
            val stats = runCatching {
                usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 7_200_000L, now)
            }.getOrNull()
            val recent = stats
                ?.filter {
                    val pkg = it.packageName
                    !pkg.isNullOrBlank() &&
                        pkg !in launcherPkgs &&
                        !isTransientSystemOverlay(pkg) &&
                        it.lastTimeUsed >= now - 3_600_000L
                }
                ?.maxByOrNull { it.lastTimeUsed }
            lastKnownForegroundPkg = recent?.packageName
        }

        lastEventTimestampMs = maxTs.coerceAtLeast(now - 1_000L)
        return lastKnownForegroundPkg
    }

    fun isForegroundCaptureOrShadeActive(): Boolean {
        if (!lastCaptureUiActive) return false
        return System.currentTimeMillis() - lastCaptureUiTs <= 3_000L
    }

    fun isForegroundFullscreenPlayer(): Boolean {
        val cls = lastKnownForegroundClass?.lowercase() ?: return false
        return cls.contains("fullscreen") ||
            cls.contains("videoplayer") ||
            cls.contains("playeractivity") ||
            cls.contains("movieactivity") ||
            cls.contains("watchactivity") ||
            cls.contains("exoplayer") ||
            cls.contains("playback") ||
            cls.contains("streamplayer") ||
            cls.contains("cinema")
    }

    /** Exact live seconds used today for [packageName] directly from UsageStatsManager (matches fetchHistory). */
    fun getTodayPackageSeconds(packageName: String): Long {
        if (!PermissionHelper.hasUsageStatsPermission(context)) return 0L
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return 0L
        val todayKey = DateUtil.todayKey()
        val start = DateUtil.startOfDayMillis(todayKey)
        val now = System.currentTimeMillis()
        if (start >= now) return 0L

        val queryStart = start - 12 * 3_600_000L
        val events = runCatching { usm.queryEvents(queryStart, now) }.getOrNull() ?: return 0L
        val ev = UsageEvents.Event()
        val activeClasses = mutableSetOf<String>()
        var openStartMs: Long? = null
        var totalMs = 0L

        fun closeOpen(ts: Long) {
            val s = openStartMs ?: return
            val clampedStart = maxOf(start, s)
            val clampedEnd = minOf(now, ts)
            if (clampedEnd > clampedStart) {
                totalMs += (clampedEnd - clampedStart).coerceAtMost(8 * 3_600_000L)
            }
            openStartMs = null
            activeClasses.clear()
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val pkg = ev.packageName ?: continue
            val ts = ev.timeStamp
            when (ev.eventType) {
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    closeOpen(ts)
                }
                @Suppress("DEPRECATION")
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    if (pkg == packageName) {
                        activeClasses.add(ev.className ?: "")
                        if (openStartMs == null) openStartMs = ts
                    }
                }
                @Suppress("DEPRECATION")
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    if (pkg == packageName) {
                        val cls = ev.className ?: ""
                        if (cls.isEmpty() || !activeClasses.remove(cls)) {
                            if (activeClasses.size <= 1) activeClasses.clear()
                        }
                        if (activeClasses.isEmpty()) {
                            closeOpen(ts)
                        }
                    }
                }
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        ev.eventType == EVENT_ACTIVITY_DESTROYED &&
                        pkg == packageName
                    ) {
                        activeClasses.remove(ev.className ?: "")
                        if (activeClasses.isEmpty()) {
                            closeOpen(ts)
                        }
                    }
                }
            }
        }
        closeOpen(now)
        return (totalMs / 1_000L).coerceAtLeast(0L)
    }

    internal companion object {
        private const val EVENT_ACTIVITY_DESTROYED = 24

        internal fun allocateRoundedMinutes(appMillis: Map<String, Long>): Map<String, Int> {
            val totalMs = appMillis.values.sum()
            if (totalMs <= 0L) return emptyMap()
            val targetTotalMinutes = ((totalMs + 30_000L) / 60_000L).toInt()
            if (targetTotalMinutes <= 0) return emptyMap()

            val base = LinkedHashMap<String, Int>(appMillis.size)
            var sumBase = 0
            val remainders = ArrayList<Pair<String, Long>>(appMillis.size)
            appMillis.forEach { (pkg, ms) ->
                if (ms > 0L) {
                    val mins = (ms / 60_000L).toInt()
                    base[pkg] = mins
                    sumBase += mins
                    remainders.add(pkg to (ms % 60_000L))
                }
            }
            var extra = (targetTotalMinutes - sumBase).coerceAtLeast(0)
            if (extra > 0) {
                remainders.sortByDescending { it.second }
                for (i in 0 until minOf(extra, remainders.size)) {
                    val (pkg, rem) = remainders[i]
                    if (rem <= 0L) break
                    base[pkg] = (base[pkg] ?: 0) + 1
                }
            }
            return base
        }
    }

    fun getCachedIcon(packageName: String): Bitmap? = iconCache.get(packageName)

    fun loadAppIcon(packageName: String): Bitmap? {
        synchronized(iconCache) {
            iconCache.get(packageName)?.let { return it }
        }
        val pm = context.packageManager
        val drawable = runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
            ?: runCatching {
                pm.getLaunchIntentForPackage(packageName)?.let { intent ->
                    pm.getActivityIcon(intent)
                }
            }.getOrNull()
            ?: return null
        return runCatching {
            drawableToBitmap(drawable, 96).also { bmp ->
                synchronized(iconCache) { iconCache.put(packageName, bmp) }
            }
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

    fun inferCategory(packageName: String): AppCategory {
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
