package com.quickride.ime.data

import kotlinx.serialization.Serializable

@Serializable
data class ImePreferences(
    val autoSend: Boolean = true,
    val autoSwitchToQwerty: Boolean = false,
    val themeMode: KeyboardThemeMode = KeyboardThemeMode.HIGH_CONTRAST_DARK,
    val hapticFeedbackEnabled: Boolean = false,
)
