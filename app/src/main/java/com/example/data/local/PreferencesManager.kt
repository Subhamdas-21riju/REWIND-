package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CapsuleCorner
import com.example.data.model.PillTimerMode
import com.example.data.model.RoastTone
import com.example.data.model.ThemePreference
import com.example.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.rewindDataStore by preferencesDataStore(name = "rewind_preferences")

class PreferencesManager(private val context: Context) {

    private object Keys {
        val DAILY_WASTED_LIMIT = intPreferencesKey("daily_wasted_limit_min")
        val ROAST_TONE = stringPreferencesKey("roast_tone")
        val THEME = stringPreferencesKey("theme_preference")
        val DEMO_MODE = booleanPreferencesKey("demo_mode_enabled")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val CAPSULE_ENABLED = booleanPreferencesKey("capsule_enabled")
        val CAPSULE_AUTO_SWITCH = booleanPreferencesKey("capsule_auto_switch")
        val CAPSULE_AUTO_HIDE = booleanPreferencesKey("capsule_auto_hide")
        val CAPSULE_OPACITY = floatPreferencesKey("capsule_opacity")
        val CAPSULE_SCALE = floatPreferencesKey("capsule_scale")
        val CAPSULE_CORNER = stringPreferencesKey("capsule_corner")
        val CAPSULE_TIMER_MODE = stringPreferencesKey("capsule_timer_mode")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
        val WRAPPED_UNLOCK_SHOWN = booleanPreferencesKey("wrapped_unlock_shown")
    }

    val preferencesFlow: Flow<UserPreferences> = context.rewindDataStore.data.map { p ->
        UserPreferences(
            dailyWastedLimitMinutes = p[Keys.DAILY_WASTED_LIMIT] ?: 120,
            roastTone = runCatching { RoastTone.valueOf(p[Keys.ROAST_TONE] ?: "BRUTAL") }
                .getOrDefault(RoastTone.BRUTAL),
            themePreference = runCatching { ThemePreference.valueOf(p[Keys.THEME] ?: "SYSTEM") }
                .getOrDefault(ThemePreference.SYSTEM),
            demoModeEnabled = p[Keys.DEMO_MODE] ?: false,
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: false,
            capsuleEnabled = p[Keys.CAPSULE_ENABLED] ?: false,
            capsuleAutoSwitch = p[Keys.CAPSULE_AUTO_SWITCH] ?: true,
            capsuleAutoHide = p[Keys.CAPSULE_AUTO_HIDE] ?: true,
            capsuleOpacity = (p[Keys.CAPSULE_OPACITY] ?: 0.88f).coerceIn(0.45f, 1.0f),
            capsuleScale = (p[Keys.CAPSULE_SCALE] ?: 1.0f).coerceIn(0.8f, 1.25f),
            capsuleCorner = runCatching { CapsuleCorner.valueOf(p[Keys.CAPSULE_CORNER] ?: "TOP_RIGHT") }
                .getOrDefault(CapsuleCorner.TOP_RIGHT),
            capsuleTimerMode = runCatching { PillTimerMode.valueOf(p[Keys.CAPSULE_TIMER_MODE] ?: "TODAYS_TOTAL") }
                .getOrDefault(PillTimerMode.TODAYS_TOTAL),
            lastSyncedAt = p[Keys.LAST_SYNCED_AT] ?: 0L,
            wrappedUnlockShown = p[Keys.WRAPPED_UNLOCK_SHOWN] ?: false
        )
    }

    suspend fun setDailyWastedLimit(minutes: Int) {
        context.rewindDataStore.edit { it[Keys.DAILY_WASTED_LIMIT] = minutes.coerceIn(15, 720) }
    }

    suspend fun setRoastTone(tone: RoastTone) {
        context.rewindDataStore.edit { it[Keys.ROAST_TONE] = tone.name }
    }

    suspend fun setTheme(theme: ThemePreference) {
        context.rewindDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.rewindDataStore.edit { it[Keys.DEMO_MODE] = enabled }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.rewindDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setCapsuleEnabled(enabled: Boolean) {
        context.rewindDataStore.edit { it[Keys.CAPSULE_ENABLED] = enabled }
    }

    suspend fun setCapsuleAutoSwitch(autoSwitch: Boolean) {
        context.rewindDataStore.edit { it[Keys.CAPSULE_AUTO_SWITCH] = autoSwitch }
    }

    suspend fun setCapsuleAutoHide(autoHide: Boolean) {
        context.rewindDataStore.edit { it[Keys.CAPSULE_AUTO_HIDE] = autoHide }
    }

    suspend fun setCapsuleOpacity(opacity: Float) {
        context.rewindDataStore.edit { it[Keys.CAPSULE_OPACITY] = opacity.coerceIn(0.45f, 1.0f) }
    }

    suspend fun setCapsuleScale(scale: Float) {
        context.rewindDataStore.edit { it[Keys.CAPSULE_SCALE] = scale.coerceIn(0.8f, 1.25f) }
    }

    suspend fun setCapsuleCorner(corner: CapsuleCorner) {
        context.rewindDataStore.edit { it[Keys.CAPSULE_CORNER] = corner.name }
    }

    suspend fun setCapsuleTimerMode(mode: PillTimerMode) {
        context.rewindDataStore.edit { it[Keys.CAPSULE_TIMER_MODE] = mode.name }
    }

    suspend fun setLastSyncedAt(timestamp: Long) {
        context.rewindDataStore.edit { it[Keys.LAST_SYNCED_AT] = timestamp }
    }

    suspend fun setWrappedUnlockShown(shown: Boolean) {
        context.rewindDataStore.edit { it[Keys.WRAPPED_UNLOCK_SHOWN] = shown }
    }

    suspend fun replaceAll(prefs: UserPreferences) {
        context.rewindDataStore.edit {
            it[Keys.DAILY_WASTED_LIMIT] = prefs.dailyWastedLimitMinutes.coerceIn(15, 720)
            it[Keys.ROAST_TONE] = prefs.roastTone.name
            it[Keys.THEME] = prefs.themePreference.name
            it[Keys.DEMO_MODE] = prefs.demoModeEnabled
            it[Keys.ONBOARDING_DONE] = prefs.onboardingCompleted
            it[Keys.CAPSULE_ENABLED] = prefs.capsuleEnabled
            it[Keys.CAPSULE_AUTO_SWITCH] = prefs.capsuleAutoSwitch
            it[Keys.CAPSULE_AUTO_HIDE] = prefs.capsuleAutoHide
            it[Keys.CAPSULE_OPACITY] = prefs.capsuleOpacity.coerceIn(0.45f, 1.0f)
            it[Keys.CAPSULE_SCALE] = prefs.capsuleScale.coerceIn(0.8f, 1.25f)
            it[Keys.CAPSULE_CORNER] = prefs.capsuleCorner.name
            it[Keys.CAPSULE_TIMER_MODE] = prefs.capsuleTimerMode.name
            it[Keys.LAST_SYNCED_AT] = prefs.lastSyncedAt
            it[Keys.WRAPPED_UNLOCK_SHOWN] = prefs.wrappedUnlockShown
        }
    }
}
