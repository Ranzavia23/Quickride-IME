package com.quickride.ime.data

import android.content.Context
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class QuickRideRepository(
    private val store: LocalKeyValueStore,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {

    fun getTemplates(): List<QuickTemplate> {
        if (!store.getBoolean(KEY_TEMPLATES_INITIALIZED, false)) {
            saveTemplates(DEFAULT_TEMPLATES)
            store.putBoolean(KEY_TEMPLATES_INITIALIZED, true)
            return DEFAULT_TEMPLATES
        }

        val rawJson = store.getString(KEY_TEMPLATES_JSON) ?: return DEFAULT_TEMPLATES
        return try {
            deserializeTemplates(rawJson)
        } catch (_: SerializationException) {
            saveTemplates(DEFAULT_TEMPLATES)
            DEFAULT_TEMPLATES
        } catch (_: IllegalArgumentException) {
            saveTemplates(DEFAULT_TEMPLATES)
            DEFAULT_TEMPLATES
        }
    }

    fun addTemplate(label: String, message: String): QuickTemplate {
        val cleanLabel = label.trim()
        val cleanMessage = message.trim()
        require(cleanLabel.isNotEmpty()) { "Label template tidak boleh kosong." }
        require(cleanMessage.isNotEmpty()) { "Isi pesan tidak boleh kosong." }

        val updated = getTemplates().toMutableList()
        val created = QuickTemplate(
            id = idGenerator(),
            label = cleanLabel,
            message = cleanMessage,
        )
        updated.add(created)
        saveTemplates(updated)
        return created
    }

    fun updateTemplate(id: String, label: String, message: String): QuickTemplate? {
        val cleanLabel = label.trim()
        val cleanMessage = message.trim()
        require(cleanLabel.isNotEmpty()) { "Label template tidak boleh kosong." }
        require(cleanMessage.isNotEmpty()) { "Isi pesan tidak boleh kosong." }

        val updated = getTemplates().toMutableList()
        val index = updated.indexOfFirst { it.id == id }
        if (index == -1) return null

        val edited = updated[index].copy(label = cleanLabel, message = cleanMessage)
        updated[index] = edited
        saveTemplates(updated)
        return edited
    }

    fun deleteTemplate(id: String): Boolean {
        val updated = getTemplates().toMutableList()
        val removed = updated.removeAll { it.id == id }
        if (removed) {
            saveTemplates(updated)
        }
        return removed
    }

    fun moveTemplateUp(id: String): Boolean {
        val updated = getTemplates().toMutableList()
        val index = updated.indexOfFirst { it.id == id }
        if (index <= 0) return false

        val item = updated.removeAt(index)
        updated.add(index - 1, item)
        saveTemplates(updated)
        return true
    }

    fun moveTemplateDown(id: String): Boolean {
        val updated = getTemplates().toMutableList()
        val index = updated.indexOfFirst { it.id == id }
        if (index == -1 || index >= updated.lastIndex) return false

        val item = updated.removeAt(index)
        updated.add(index + 1, item)
        saveTemplates(updated)
        return true
    }

    fun restoreDefaultTemplates(): List<QuickTemplate> {
        saveTemplates(DEFAULT_TEMPLATES)
        store.putBoolean(KEY_TEMPLATES_INITIALIZED, true)
        return DEFAULT_TEMPLATES
    }

    fun getPreferences(): ImePreferences {
        val rawPrefsJson = store.getString(KEY_PREFERENCES_JSON)
        if (rawPrefsJson != null) {
            try {
                return deserializePreferences(rawPrefsJson)
            } catch (_: SerializationException) {
                // Fall through to legacy key lookup without wiping valid legacy settings.
            } catch (_: IllegalArgumentException) {
                // Fall through to legacy key lookup without wiping valid legacy settings.
            }
        }

        val autoSend = store.getBoolean(KEY_AUTO_SEND, true)
        val autoSwitch = store.getBoolean(KEY_AUTO_SWITCH_QWERTY, false)
        val themeName = store.getString(KEY_THEME_MODE)
        val themeMode = KeyboardThemeMode.entries.firstOrNull { it.name == themeName }
            ?: KeyboardThemeMode.HIGH_CONTRAST_DARK
        val hapticEnabled = store.getBoolean(KEY_HAPTIC_FEEDBACK, false)

        return ImePreferences(
            autoSend = autoSend,
            autoSwitchToQwerty = autoSwitch,
            themeMode = themeMode,
            hapticFeedbackEnabled = hapticEnabled,
        )
    }

    fun setAutoSend(enabled: Boolean): ImePreferences =
        savePreferences(getPreferences().copy(autoSend = enabled))

    fun setAutoSwitchToQwerty(enabled: Boolean): ImePreferences =
        savePreferences(getPreferences().copy(autoSwitchToQwerty = enabled))

    fun setThemeMode(themeMode: KeyboardThemeMode): ImePreferences =
        savePreferences(getPreferences().copy(themeMode = themeMode))

    fun setHapticFeedbackEnabled(enabled: Boolean): ImePreferences =
        savePreferences(getPreferences().copy(hapticFeedbackEnabled = enabled))

    private fun savePreferences(prefs: ImePreferences): ImePreferences {
        store.putString(KEY_PREFERENCES_JSON, serializePreferences(prefs))
        store.putBoolean(KEY_AUTO_SEND, prefs.autoSend)
        store.putBoolean(KEY_AUTO_SWITCH_QWERTY, prefs.autoSwitchToQwerty)
        store.putString(KEY_THEME_MODE, prefs.themeMode.name)
        store.putBoolean(KEY_HAPTIC_FEEDBACK, prefs.hapticFeedbackEnabled)
        return prefs
    }

    private fun saveTemplates(templates: List<QuickTemplate>) {
        store.putString(KEY_TEMPLATES_JSON, serializeTemplates(templates))
        store.putBoolean(KEY_TEMPLATES_INITIALIZED, true)
    }

    companion object {
        const val TEMPLATES_PER_PAGE = 8
        const val KEY_TEMPLATES_JSON = "quick_templates_json"
        const val KEY_TEMPLATES_INITIALIZED = "quick_templates_initialized"
        const val KEY_PREFERENCES_JSON = "ime_preferences_json"
        const val KEY_AUTO_SEND = "pref_auto_send"
        const val KEY_AUTO_SWITCH_QWERTY = "pref_auto_switch_qwerty"
        const val KEY_THEME_MODE = "pref_keyboard_theme_mode"
        const val KEY_HAPTIC_FEEDBACK = "pref_haptic_feedback"

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            coerceInputValues = true
        }

        val DEFAULT_TEMPLATES: List<QuickTemplate> = listOf(
            QuickTemplate(
                id = "default_1",
                label = "Otw",
                message = "Otw kak",
            ),
            QuickTemplate(
                id = "default_2",
                label = "Sesuai titik?",
                message = "Sesuai titik ya kak?",
            ),
            QuickTemplate(
                id = "default_3",
                label = "Sudah sampai",
                message = "Sudah sampai di depan kak",
            ),
            QuickTemplate(
                id = "default_4",
                label = "Tunggu sebentar",
                message = "Mohon tunggu sebentar ya kak",
            ),
            QuickTemplate(
                id = "default_5",
                label = "Posisi tepat?",
                message = "Posisi tepatnya di sebelah mana kak?",
            ),
            QuickTemplate(
                id = "default_6",
                label = "Siap, terima kasih",
                message = "Siap kak, terima kasih",
            ),
        )

        fun fromContext(context: Context): QuickRideRepository =
            QuickRideRepository(SharedPreferencesKeyValueStore(context))

        fun serializeTemplates(templates: List<QuickTemplate>): String =
            json.encodeToString(templates)

        fun deserializeTemplates(rawJson: String): List<QuickTemplate> =
            json.decodeFromString(rawJson)

        fun serializePreferences(preferences: ImePreferences): String =
            json.encodeToString(preferences)

        fun deserializePreferences(rawJson: String): ImePreferences =
            json.decodeFromString(rawJson)

        fun pageCount(totalItems: Int, pageSize: Int = TEMPLATES_PER_PAGE): Int {
            if (totalItems <= 0 || pageSize <= 0) return 1
            return (totalItems + pageSize - 1) / pageSize
        }

        fun clampPage(pageIndex: Int, totalItems: Int, pageSize: Int = TEMPLATES_PER_PAGE): Int {
            val maxPage = pageCount(totalItems, pageSize) - 1
            return pageIndex.coerceIn(0, maxPage)
        }

        fun pageItems(
            items: List<QuickTemplate>,
            pageIndex: Int,
            pageSize: Int = TEMPLATES_PER_PAGE,
        ): List<QuickTemplate> {
            if (items.isEmpty() || pageSize <= 0) return emptyList()
            val safePage = clampPage(pageIndex, items.size, pageSize)
            val start = safePage * pageSize
            val end = (start + pageSize).coerceAtMost(items.size)
            return items.subList(start, end)
        }
    }
}
