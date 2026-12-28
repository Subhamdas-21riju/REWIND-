package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupSerializer
import com.example.data.local.AppMetaEntity
import com.example.data.local.DailySummaryEntity
import com.example.data.local.DailyUsageEntity
import com.example.data.local.HourlyUsageEntity
import com.example.data.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun jsonBackupRoundTrip_preservesHourlyUsage() {
    val apps = listOf(
      AppMetaEntity("com.instagram.android", "Instagram", "WASTED", 45, true, 0xFFDC2626, "", 100L)
    )
    val usage = listOf(
      DailyUsageEntity("2026-12-27", "com.instagram.android", "LIVE", 52, 4, 100L)
    )
    val summaries = listOf(
      DailySummaryEntity("2026-12-27", "LIVE", 18, 100L)
    )
    val hourly = listOf(
      HourlyUsageEntity("2026-12-27", 21, "LIVE", 38, "com.instagram.android", 100L),
      HourlyUsageEntity("2026-12-28", 9, "LIVE", 14, "com.instagram.android", 200L)
    )
    val json = BackupSerializer.exportToJson(apps, usage, summaries, UserPreferences(), hourly)
    val imported = BackupSerializer.importFromJson(json).getOrThrow()
    assertEquals(2, imported.hourlyUsage.size)
    assertEquals("2026-12-27", imported.hourlyUsage[0].dateKey)
    assertEquals(21, imported.hourlyUsage[0].hour)
    assertEquals(38, imported.hourlyUsage[0].activeMinutes)
    assertEquals("com.instagram.android", imported.hourlyUsage[0].dominantPackage)
  }
}

