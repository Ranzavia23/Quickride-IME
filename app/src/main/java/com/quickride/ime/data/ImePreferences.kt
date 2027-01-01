package com.quickride.ime.data

data class ImePreferences(
    val autoSend: Boolean = true,
    val autoSwitchToQwerty: Boolean = false,
    val themeMode: KeyboardThemeMode = KeyboardThemeMode.HIGH_CONTRAST_DARK,
)
