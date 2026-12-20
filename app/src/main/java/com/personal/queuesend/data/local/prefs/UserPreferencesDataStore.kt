package com.personal.queuesend.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.personal.queuesend.domain.model.ThemeMode
import com.personal.queuesend.domain.model.UserPreferences
import com.personal.queuesend.domain.repository.PreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

@Singleton
class UserPreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) : PreferencesRepository {

    private object Keys {
        val MIN_DELAY_FLOOR_MS = longPreferencesKey("min_delay_floor_ms")
        val DEFAULT_JITTER_PERCENT = intPreferencesKey("default_jitter_percent")
        val HIGH_COUNT_CONFIRM_THRESHOLD = intPreferencesKey("high_count_confirm_threshold")
        val SESSION_HARD_CAP = intPreferencesKey("session_hard_cap")
        val COOLDOWN_EVERY_N = intPreferencesKey("cooldown_every_n")
        val COOLDOWN_DURATION_MS = longPreferencesKey("cooldown_duration_ms")
        val PAUSE_ON_APP_SWITCH = booleanPreferencesKey("pause_on_app_switch")
        val PAUSE_ON_SCREEN_OFF = booleanPreferencesKey("pause_on_screen_off")
        val PAUSE_ON_CHAT_CHANGE = booleanPreferencesKey("pause_on_chat_change")
        val VOLUME_DOWN_EMERGENCY_STOP = booleanPreferencesKey("volume_down_emergency_stop")
        val CLIPBOARD_RESTORE_ENABLED = booleanPreferencesKey("clipboard_restore_enabled")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val SNAP_OVERLAY_TO_EDGE = booleanPreferencesKey("snap_overlay_to_edge")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val TOS_RISK_ACKNOWLEDGED = booleanPreferencesKey("tos_risk_acknowledged")
        val OVERLAY_SAVED_NORM_X = floatPreferencesKey("overlay_saved_norm_x")
        val OVERLAY_SAVED_NORM_Y = floatPreferencesKey("overlay_saved_norm_y")
        val LOW_DELAY_WARNING_ACCEPTED = booleanPreferencesKey("low_delay_warning_accepted")
    }

    override val preferences: Flow<UserPreferences> = context.userPrefsDataStore.data.map { p ->
        p.toUserPreferences()
    }

    override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        context.userPrefsDataStore.edit { mutable ->
            val current = mutable.toUserPreferences()
            val updated = transform(current)
            mutable[Keys.MIN_DELAY_FLOOR_MS] = updated.minDelayFloorMs
            mutable[Keys.DEFAULT_JITTER_PERCENT] = updated.defaultJitterPercent
            mutable[Keys.HIGH_COUNT_CONFIRM_THRESHOLD] = updated.highCountConfirmThreshold
            mutable[Keys.SESSION_HARD_CAP] = updated.sessionHardCap
            mutable[Keys.COOLDOWN_EVERY_N] = updated.cooldownEveryN
            mutable[Keys.COOLDOWN_DURATION_MS] = updated.cooldownDurationMs
            mutable[Keys.PAUSE_ON_APP_SWITCH] = updated.pauseOnAppSwitch
            mutable[Keys.PAUSE_ON_SCREEN_OFF] = updated.pauseOnScreenOff
            mutable[Keys.PAUSE_ON_CHAT_CHANGE] = updated.pauseOnChatChange
            mutable[Keys.VOLUME_DOWN_EMERGENCY_STOP] = updated.volumeDownEmergencyStop
            mutable[Keys.CLIPBOARD_RESTORE_ENABLED] = updated.clipboardRestoreEnabled
            mutable[Keys.OVERLAY_OPACITY] = updated.overlayOpacity.coerceIn(0.75f, 1.0f)
            mutable[Keys.SNAP_OVERLAY_TO_EDGE] = updated.snapOverlayToEdge
            mutable[Keys.HAPTIC_FEEDBACK] = updated.hapticFeedback
            mutable[Keys.THEME_MODE] = updated.themeMode.name
            mutable[Keys.APP_LANGUAGE] = updated.appLanguage
            mutable[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
            mutable[Keys.TOS_RISK_ACKNOWLEDGED] = updated.tosRiskAcknowledged
            mutable[Keys.OVERLAY_SAVED_NORM_X] = updated.overlaySavedNormX.coerceIn(0f, 1f)
            mutable[Keys.OVERLAY_SAVED_NORM_Y] = updated.overlaySavedNormY.coerceIn(0f, 1f)
            mutable[Keys.LOW_DELAY_WARNING_ACCEPTED] = updated.lowDelayWarningAccepted
        }
    }

    private fun Preferences.toUserPreferences(): UserPreferences {
        val d = UserPreferences()
        val themeStr = this[Keys.THEME_MODE] ?: d.themeMode.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        return UserPreferences(
            minDelayFloorMs = this[Keys.MIN_DELAY_FLOOR_MS] ?: d.minDelayFloorMs,
            defaultJitterPercent = this[Keys.DEFAULT_JITTER_PERCENT] ?: d.defaultJitterPercent,
            highCountConfirmThreshold = this[Keys.HIGH_COUNT_CONFIRM_THRESHOLD] ?: d.highCountConfirmThreshold,
            sessionHardCap = this[Keys.SESSION_HARD_CAP] ?: d.sessionHardCap,
            cooldownEveryN = this[Keys.COOLDOWN_EVERY_N] ?: d.cooldownEveryN,
            cooldownDurationMs = this[Keys.COOLDOWN_DURATION_MS] ?: d.cooldownDurationMs,
            pauseOnAppSwitch = this[Keys.PAUSE_ON_APP_SWITCH] ?: d.pauseOnAppSwitch,
            pauseOnScreenOff = this[Keys.PAUSE_ON_SCREEN_OFF] ?: d.pauseOnScreenOff,
            pauseOnChatChange = this[Keys.PAUSE_ON_CHAT_CHANGE] ?: d.pauseOnChatChange,
            volumeDownEmergencyStop = this[Keys.VOLUME_DOWN_EMERGENCY_STOP] ?: d.volumeDownEmergencyStop,
            clipboardRestoreEnabled = this[Keys.CLIPBOARD_RESTORE_ENABLED] ?: d.clipboardRestoreEnabled,
            overlayOpacity = (this[Keys.OVERLAY_OPACITY] ?: d.overlayOpacity).coerceIn(0.75f, 1.0f),
            snapOverlayToEdge = this[Keys.SNAP_OVERLAY_TO_EDGE] ?: d.snapOverlayToEdge,
            hapticFeedback = this[Keys.HAPTIC_FEEDBACK] ?: d.hapticFeedback,
            themeMode = theme,
            appLanguage = this[Keys.APP_LANGUAGE] ?: d.appLanguage,
            onboardingCompleted = this[Keys.ONBOARDING_COMPLETED] ?: d.onboardingCompleted,
            tosRiskAcknowledged = this[Keys.TOS_RISK_ACKNOWLEDGED] ?: d.tosRiskAcknowledged,
            overlaySavedNormX = this[Keys.OVERLAY_SAVED_NORM_X] ?: d.overlaySavedNormX,
            overlaySavedNormY = this[Keys.OVERLAY_SAVED_NORM_Y] ?: d.overlaySavedNormY,
            lowDelayWarningAccepted = this[Keys.LOW_DELAY_WARNING_ACCEPTED] ?: d.lowDelayWarningAccepted
        )
    }
}
