package com.example.data.backup

import com.example.data.local.AppMetaEntity
import com.example.data.local.DailySummaryEntity
import com.example.data.local.DailyUsageEntity
import com.example.data.local.HourlyUsageEntity
import com.example.data.local.TimeHolderRuleEntity
import com.example.data.local.UsageSessionEntity
import com.example.data.model.AppCategory
import com.example.data.model.CapsuleCorner
import com.example.data.model.PillTimerMode
import com.example.data.model.RoastTone
import com.example.data.model.ThemePreference
import com.example.data.model.TimeHolderTargetMode
import com.example.data.model.UserPreferences
import org.json.JSONArray
import org.json.JSONObject

data class ImportedBackup(
    val apps: List<AppMetaEntity>,
    val dailyUsage: List<DailyUsageEntity>,
    val dailySummaries: List<DailySummaryEntity>,
    val hourlyUsage: List<HourlyUsageEntity> = emptyList(),
    val timeHolders: List<TimeHolderRuleEntity> = emptyList(),
    val usageSessions: List<UsageSessionEntity> = emptyList(),
    val preferences: UserPreferences?,
    val summaryMessage: String
)

object BackupSerializer {

    fun exportToJson(
        apps: List<AppMetaEntity>,
        dailyUsage: List<DailyUsageEntity>,
        dailySummaries: List<DailySummaryEntity>,
        prefs: UserPreferences,
        hourlyUsage: List<HourlyUsageEntity> = emptyList(),
        timeHolders: List<TimeHolderRuleEntity> = emptyList(),
        usageSessions: List<UsageSessionEntity> = emptyList()
    ): String {
        val root = JSONObject()
        root.put("app", "REWIND")
        root.put("schemaVersion", 4)
        root.put("exportedAt", System.currentTimeMillis())

        val prefsObj = JSONObject().apply {
            put("dailyWastedLimitMinutes", prefs.dailyWastedLimitMinutes)
            put("roastTone", prefs.roastTone.name)
            put("themePreference", prefs.themePreference.name)
            put("demoModeEnabled", prefs.demoModeEnabled)
            put("capsuleEnabled", prefs.capsuleEnabled)
            put("capsuleAutoSwitch", prefs.capsuleAutoSwitch)
            put("capsuleAutoHide", prefs.capsuleAutoHide)
            put("capsuleOpacity", prefs.capsuleOpacity.toDouble())
            put("capsuleScale", prefs.capsuleScale.toDouble())
            put("capsuleCorner", prefs.capsuleCorner.name)
            put("capsuleTimerMode", prefs.capsuleTimerMode.name)
        }
        root.put("preferences", prefsObj)

        val appsArr = JSONArray()
        apps.forEach { a ->
            appsArr.put(JSONObject().apply {
                put("packageName", a.packageName)
                put("appName", a.appName)
                put("category", a.category)
                put("dailyLimitMinutes", a.dailyLimitMinutes)
                put("isPinnedToCapsule", a.isPinnedToCapsule)
                put("colorHex", a.colorHex)
                put("iconKey", a.iconKey)
                put("updatedAt", a.updatedAt)
            })
        }
        root.put("apps", appsArr)

        val summaryArr = JSONArray()
        dailySummaries.forEach { s ->
            summaryArr.put(JSONObject().apply {
                put("dateKey", s.dateKey)
                put("source", s.source)
                put("unlocks", s.unlocks)
                put("updatedAt", s.updatedAt)
            })
        }
        root.put("dailySummaries", summaryArr)

        val usageArr = JSONArray()
        dailyUsage.forEach { u ->
            usageArr.put(JSONObject().apply {
                put("dateKey", u.dateKey)
                put("packageName", u.packageName)
                put("source", u.source)
                put("minutes", u.minutes)
                put("openCount", u.openCount)
                put("updatedAt", u.updatedAt)
            })
        }
        root.put("dailyUsage", usageArr)

        val hourlyArr = JSONArray()
        hourlyUsage.forEach { h ->
            hourlyArr.put(JSONObject().apply {
                put("dateKey", h.dateKey)
                put("hour", h.hour)
                put("source", h.source)
                put("activeMinutes", h.activeMinutes)
                put("dominantPackage", h.dominantPackage)
                put("updatedAt", h.updatedAt)
            })
        }
        root.put("hourlyUsage", hourlyArr)

        val holdersArr = JSONArray()
        timeHolders.forEach { h ->
            holdersArr.put(JSONObject().apply {
                put("label", h.label)
                put("startMinutes", h.startMinutes)
                put("endMinutes", h.endMinutes)
                put("daysMask", h.daysMask)
                put("targetMode", h.targetMode)
                put("targetPackagesCsv", h.targetPackagesCsv)
                put("enabled", h.enabled)
                put("updatedAt", h.updatedAt)
            })
        }
        root.put("timeHolders", holdersArr)

        val sessionsArr = JSONArray()
        usageSessions.forEach { s ->
            sessionsArr.put(JSONObject().apply {
                put("packageName", s.packageName)
                put("appName", s.appName)
                put("startTime", s.startTime)
                put("endTime", s.endTime)
                put("durationMs", s.durationMs)
                put("dateKey", s.dateKey)
                put("source", s.source)
            })
        }
        root.put("usageSessions", sessionsArr)

        return root.toString(2)
    }

    fun exportToCsv(
        dailyUsage: List<DailyUsageEntity>,
        dailySummaries: List<DailySummaryEntity>
    ): String {
        val unlocksByDate = dailySummaries.associate { "${it.dateKey}_${it.source}" to it.unlocks }
        val sb = StringBuilder()
        sb.appendLine("date,source,unlocks,package_name,minutes,open_count")
        dailyUsage.sortedWith(compareBy({ it.dateKey }, { it.packageName })).forEach { u ->
            val unlocks = unlocksByDate["${u.dateKey}_${u.source}"] ?: 0
            sb.appendLine("${u.dateKey},${u.source},$unlocks,${u.packageName},${u.minutes},${u.openCount}")
        }
        return sb.toString()
    }

    fun importFromJson(raw: String): Result<ImportedBackup> = runCatching {
        val root = JSONObject(raw)
        require(root.has("apps") && root.has("dailyUsage")) {
            "Invalid REWIND JSON backup: missing 'apps' or 'dailyUsage' section."
        }
        val now = System.currentTimeMillis()
        val appsArr = root.getJSONArray("apps")
        val apps = buildList {
            for (i in 0 until appsArr.length()) {
                val o = appsArr.getJSONObject(i)
                val catStr = o.optString("category", "NEUTRAL")
                val safeCat = runCatching { AppCategory.valueOf(catStr).name }.getOrDefault("NEUTRAL")
                add(
                    AppMetaEntity(
                        packageName = o.getString("packageName"),
                        appName = o.optString("appName", o.getString("packageName")),
                        category = safeCat,
                        dailyLimitMinutes = o.optInt("dailyLimitMinutes", 0).coerceAtLeast(0),
                        isPinnedToCapsule = o.optBoolean("isPinnedToCapsule", false),
                        colorHex = o.optLong("colorHex", 0xFF0D9488),
                        iconKey = o.optString("iconKey", ""),
                        updatedAt = o.optLong("updatedAt", now)
                    )
                )
            }
        }

        val usageArr = root.getJSONArray("dailyUsage")
        val usageMap = linkedMapOf<String, DailyUsageEntity>()
        for (i in 0 until usageArr.length()) {
            val o = usageArr.getJSONObject(i)
            val dateKey = o.getString("dateKey")
            val pkg = o.getString("packageName")
            val src = o.optString("source", "LIVE")
            val entity = DailyUsageEntity(
                dateKey = dateKey,
                packageName = pkg,
                source = src,
                minutes = o.optInt("minutes", 0).coerceAtLeast(0),
                openCount = o.optInt("openCount", 0).coerceAtLeast(0),
                updatedAt = o.optLong("updatedAt", now)
            )
            // Deduplicate by keeping latest updatedAt
            val key = "${dateKey}_${pkg}_${src}"
            val existing = usageMap[key]
            if (existing == null || entity.updatedAt >= existing.updatedAt) {
                usageMap[key] = entity
            }
        }

        val inferredSource = usageMap.values.firstOrNull()?.source ?: "LIVE"

        val summaryArr = root.optJSONArray("dailySummaries") ?: JSONArray()
        val summaries = buildList {
            for (i in 0 until summaryArr.length()) {
                val o = summaryArr.getJSONObject(i)
                add(
                    DailySummaryEntity(
                        dateKey = o.getString("dateKey"),
                        source = o.optString("source", inferredSource),
                        unlocks = o.optInt("unlocks", 0).coerceAtLeast(0),
                        updatedAt = o.optLong("updatedAt", now)
                    )
                )
            }
        }

        val hourlyArr = root.optJSONArray("hourlyUsage") ?: JSONArray()
        val hourlyMap = linkedMapOf<String, HourlyUsageEntity>()
        for (i in 0 until hourlyArr.length()) {
            val o = hourlyArr.getJSONObject(i)
            val dateKey = o.getString("dateKey")
            val hour = o.optInt("hour", -1)
            if (hour !in 0..23) continue
            val src = o.optString("source", inferredSource)
            val entity = HourlyUsageEntity(
                dateKey = dateKey,
                hour = hour,
                source = src,
                activeMinutes = o.optInt("activeMinutes", 0).coerceIn(0, 60),
                dominantPackage = o.optString("dominantPackage", ""),
                updatedAt = o.optLong("updatedAt", now)
            )
            val key = "${dateKey}_${hour}_${src}"
            val existing = hourlyMap[key]
            if (existing == null || entity.updatedAt >= existing.updatedAt) {
                hourlyMap[key] = entity
            }
        }

        val prefsObj = root.optJSONObject("preferences")
        val prefs = prefsObj?.let { p ->
            UserPreferences(
                dailyWastedLimitMinutes = p.optInt("dailyWastedLimitMinutes", 120).coerceIn(15, 720),
                roastTone = runCatching { RoastTone.valueOf(p.optString("roastTone", "BRUTAL")) }.getOrDefault(RoastTone.BRUTAL),
                themePreference = runCatching { ThemePreference.valueOf(p.optString("themePreference", "SYSTEM")) }.getOrDefault(ThemePreference.SYSTEM),
                demoModeEnabled = p.optBoolean("demoModeEnabled", false),
                onboardingCompleted = true,
                capsuleEnabled = p.optBoolean("capsuleEnabled", false),
                capsuleAutoSwitch = p.optBoolean("capsuleAutoSwitch", true),
                capsuleAutoHide = p.optBoolean("capsuleAutoHide", true),
                capsuleOpacity = p.optDouble("capsuleOpacity", 0.88).toFloat().coerceIn(0.45f, 1.0f),
                capsuleScale = p.optDouble("capsuleScale", 1.0).toFloat().coerceIn(0.8f, 1.25f),
                capsuleCorner = runCatching { CapsuleCorner.valueOf(p.optString("capsuleCorner", "TOP_RIGHT")) }.getOrDefault(CapsuleCorner.TOP_RIGHT),
                capsuleTimerMode = runCatching { PillTimerMode.valueOf(p.optString("capsuleTimerMode", "TODAYS_TOTAL")) }.getOrDefault(PillTimerMode.TODAYS_TOTAL),
                lastSyncedAt = now
            )
        }

        val holdersArr = root.optJSONArray("timeHolders") ?: JSONArray()
        val holders = buildList {
            for (i in 0 until holdersArr.length()) {
                val o = holdersArr.optJSONObject(i) ?: continue
                val modeStr = o.optString("targetMode", "ALL_WASTED")
                val safeMode = runCatching { TimeHolderTargetMode.valueOf(modeStr).name }.getOrDefault("ALL_WASTED")
                add(
                    TimeHolderRuleEntity(
                        id = 0L,
                        label = o.optString("label", "Time Holder").ifBlank { "Time Holder" },
                        startMinutes = o.optInt("startMinutes", 540).coerceIn(0, 1439),
                        endMinutes = o.optInt("endMinutes", 720).coerceIn(0, 1439),
                        daysMask = o.optInt("daysMask", 127).coerceIn(1, 127),
                        targetMode = safeMode,
                        targetPackagesCsv = o.optString("targetPackagesCsv", ""),
                        enabled = o.optBoolean("enabled", true),
                        updatedAt = o.optLong("updatedAt", now)
                    )
                )
            }
        }

        val sessionsArr = root.optJSONArray("usageSessions") ?: JSONArray()
        val sessions = buildList {
            for (i in 0 until sessionsArr.length()) {
                val o = sessionsArr.optJSONObject(i) ?: continue
                val pkg = o.optString("packageName", "")
                val dateKey = o.optString("dateKey", "")
                val startTime = o.optLong("startTime", 0L)
                val endTime = o.optLong("endTime", 0L)
                val durationMs = o.optLong("durationMs", (endTime - startTime).coerceAtLeast(0L))
                if (pkg.isBlank() || dateKey.isBlank() || endTime <= startTime || durationMs <= 0L) continue
                add(
                    UsageSessionEntity(
                        id = 0L,
                        packageName = pkg,
                        appName = o.optString("appName", pkg),
                        startTime = startTime,
                        endTime = endTime,
                        durationMs = durationMs,
                        dateKey = dateKey,
                        source = o.optString("source", "ACCESSIBILITY")
                    )
                )
            }
        }

        val hourlyList = hourlyMap.values.toList()
        ImportedBackup(
            apps = apps,
            dailyUsage = usageMap.values.toList(),
            dailySummaries = summaries,
            hourlyUsage = hourlyList,
            timeHolders = holders,
            usageSessions = sessions,
            preferences = prefs,
            summaryMessage = "Imported ${apps.size} apps, ${usageMap.size} daily, ${hourlyList.size} hourly & ${sessions.size} sessions."
        )
    }

    fun importFromCsv(raw: String, fallbackSource: String): Result<ImportedBackup> = runCatching {
        val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        require(lines.size >= 2) { "CSV file is empty or missing header row." }
        val header = lines.first().lowercase()
        require(header.contains("date") && header.contains("package")) {
            "Invalid CSV columns. Expected: date,source,unlocks,package_name,minutes,open_count"
        }

        val now = System.currentTimeMillis()
        val usageMap = linkedMapOf<String, DailyUsageEntity>()
        val summaryMap = linkedMapOf<String, DailySummaryEntity>()
        var duplicatesMerged = 0

        lines.drop(1).forEach { line ->
            val cols = line.split(",").map { it.trim() }
            if (cols.size < 5) return@forEach
            val dateKey = cols[0]
            if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(dateKey)) return@forEach
            val src = cols[1].ifBlank { fallbackSource }
            val unlocks = cols[2].toIntOrNull()?.coerceAtLeast(0) ?: 0
            val pkg = cols[3]
            val minutes = cols[4].toIntOrNull()?.coerceAtLeast(0) ?: 0
            val opens = cols.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(0) ?: 1

            val key = "${dateKey}_${pkg}_${src}"
            if (usageMap.containsKey(key)) duplicatesMerged++
            usageMap[key] = DailyUsageEntity(dateKey, pkg, src, minutes, opens, now)

            val sKey = "${dateKey}_${src}"
            val prevS = summaryMap[sKey]
            if (prevS == null || unlocks > prevS.unlocks) {
                summaryMap[sKey] = DailySummaryEntity(dateKey, src, unlocks, now)
            }
        }

        require(usageMap.isNotEmpty()) { "No valid daily rows found in CSV file." }

        ImportedBackup(
            apps = emptyList(),
            dailyUsage = usageMap.values.toList(),
            dailySummaries = summaryMap.values.toList(),
            preferences = null,
            summaryMessage = "Merged ${usageMap.size} CSV rows ($duplicatesMerged duplicates resolved)."
        )
    }
}
