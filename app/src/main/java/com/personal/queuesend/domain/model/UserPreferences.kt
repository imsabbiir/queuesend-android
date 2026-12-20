package com.personal.queuesend.domain.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class UserPreferences(
    val minDelayFloorMs: Long = 1500L,
    val defaultJitterPercent: Int = 25,
    val highCountConfirmThreshold: Int = 50,
    val sessionHardCap: Int = 200,
    val cooldownEveryN: Int = 0,
    val cooldownDurationMs: Long = 15_000L,
    val pauseOnAppSwitch: Boolean = true,
    val pauseOnScreenOff: Boolean = true,
    val pauseOnChatChange: Boolean = true,
    val volumeDownEmergencyStop: Boolean = true,
    val clipboardRestoreEnabled: Boolean = true,
    val overlayOpacity: Float = 0.92f,
    val snapOverlayToEdge: Boolean = true,
    val hapticFeedback: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLanguage: String = "en",
    val onboardingCompleted: Boolean = false,
    val tosRiskAcknowledged: Boolean = false,
    val overlaySavedNormX: Float = 0.08f,
    val overlaySavedNormY: Float = 0.18f,
    val lowDelayWarningAccepted: Boolean = false
)
