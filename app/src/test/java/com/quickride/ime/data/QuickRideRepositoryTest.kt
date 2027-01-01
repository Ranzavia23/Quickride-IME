package com.quickride.ime.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickRideRepositoryTest {

    private class InMemoryKeyValueStore : LocalKeyValueStore {
        private val strings = mutableMapOf<String, String>()
        private val booleans = mutableMapOf<String, Boolean>()

        override fun getString(key: String, defaultValue: String?): String? =
            strings[key] ?: defaultValue

        override fun putString(key: String, value: String) {
            strings[key] = value
        }

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            booleans[key] ?: defaultValue

        override fun putBoolean(key: String, value: Boolean) {
            booleans[key] = value
        }

        override fun contains(key: String): Boolean =
            strings.containsKey(key) || booleans.containsKey(key)
    }

    private fun createRepository(
        store: InMemoryKeyValueStore = InMemoryKeyValueStore(),
    ): Pair<QuickRideRepository, InMemoryKeyValueStore> {
        var nextId = 1
        val repo = QuickRideRepository(
            store = store,
            idGenerator = { "tpl_${nextId++}" },
        )
        return repo to store
    }

    @Test
    fun firstLaunch_seedsDefaultSixTemplatesAndPreferences() {
        val (repo, _) = createRepository()

        val templates = repo.getTemplates()
        assertEquals(6, templates.size)
        assertEquals("Otw", templates[0].label)
        assertEquals("Otw kak", templates[0].message)
        assertEquals("Sesuai titik?", templates[1].label)
        assertEquals("Sesuai titik ya kak?", templates[1].message)
        assertEquals("Sudah sampai", templates[2].label)
        assertEquals("Sudah sampai di depan kak", templates[2].message)
        assertEquals("Tunggu sebentar", templates[3].label)
        assertEquals("Mohon tunggu sebentar ya kak", templates[3].message)
        assertEquals("Posisi tepat?", templates[4].label)
        assertEquals("Posisi tepatnya di sebelah mana kak?", templates[4].message)
        assertEquals("Siap, terima kasih", templates[5].label)
        assertEquals("Siap kak, terima kasih", templates[5].message)

        val prefs = repo.getPreferences()
        assertTrue(prefs.autoSend)
        assertFalse(prefs.autoSwitchToQwerty)
        assertEquals(KeyboardThemeMode.HIGH_CONTRAST_DARK, prefs.themeMode)
        assertFalse(prefs.hapticFeedbackEnabled)
    }

    @Test
    fun addTemplate_trimsAndPersistsNewItem() {
        val (repo, store) = createRepository()

        val added = repo.addTemplate("  Parkir depan  ", "  Saya tunggu di gerbang depan kak  ")
        assertEquals("tpl_1", added.id)
        assertEquals("Parkir depan", added.label)
        assertEquals("Saya tunggu di gerbang depan kak", added.message)

        val reloaded = QuickRideRepository(store).getTemplates()
        assertEquals(7, reloaded.size)
        assertEquals(added, reloaded.last())
    }

    @Test(expected = IllegalArgumentException::class)
    fun addTemplate_rejectsBlankLabel() {
        val (repo, _) = createRepository()
        repo.addTemplate("   ", "Pesan valid")
    }

    @Test(expected = IllegalArgumentException::class)
    fun addTemplate_rejectsBlankMessage() {
        val (repo, _) = createRepository()
        repo.addTemplate("Label valid", "   ")
    }

    @Test
    fun updateTemplate_editsInPlaceAndPreservesOrder() {
        val (repo, store) = createRepository()
        val targetId = repo.getTemplates()[1].id

        val updated = repo.updateTemplate(
            id = targetId,
            label = "Cek titik",
            message = "Titik jemput sudah sesuai peta ya kak?",
        )

        assertNotNull(updated)
        assertEquals(targetId, updated?.id)
        assertEquals("Cek titik", updated?.label)

        val reloaded = QuickRideRepository(store).getTemplates()
        assertEquals(6, reloaded.size)
        assertEquals("Cek titik", reloaded[1].label)
        assertEquals("Titik jemput sudah sesuai peta ya kak?", reloaded[1].message)
        assertNull(repo.updateTemplate("missing_id", "Label", "Pesan"))
    }

    @Test
    fun deleteTemplate_removesItemAndAllowsEmptyStateUntilRestored() {
        val (repo, store) = createRepository()
        val allIds = repo.getTemplates().map { it.id }

        assertTrue(repo.deleteTemplate(allIds.first()))
        assertFalse(repo.deleteTemplate("non_existent"))
        assertEquals(5, repo.getTemplates().size)

        allIds.drop(1).forEach { id ->
            assertTrue(repo.deleteTemplate(id))
        }

        val reloadedEmpty = QuickRideRepository(store).getTemplates()
        assertTrue(reloadedEmpty.isEmpty())

        val restored = repo.restoreDefaultTemplates()
        assertEquals(6, restored.size)
        assertEquals("Otw", QuickRideRepository(store).getTemplates().first().label)
    }

    @Test
    fun reorderTemplates_movesUpAndDownWithBoundaryChecks() {
        val (repo, store) = createRepository()
        val initial = repo.getTemplates()

        assertFalse(repo.moveTemplateUp(initial.first().id))
        assertFalse(repo.moveTemplateDown(initial.last().id))
        assertFalse(repo.moveTemplateUp("unknown_id"))
        assertFalse(repo.moveTemplateDown("unknown_id"))

        assertTrue(repo.moveTemplateUp(initial[2].id))
        val afterMoveUp = repo.getTemplates()
        assertEquals(initial[2].id, afterMoveUp[1].id)
        assertEquals(initial[1].id, afterMoveUp[2].id)

        assertTrue(repo.moveTemplateDown(initial[0].id))
        val reloaded = QuickRideRepository(store).getTemplates()
        assertEquals(initial[2].id, reloaded[0].id)
        assertEquals(initial[0].id, reloaded[1].id)
    }

    @Test
    fun serialization_roundTripsTemplatesAndRecoversFromCorruptedJson() {
        val sample = listOf(
            QuickTemplate("a", "Patokan \"gerbang\"", "Saya di depan gerbang blok A/2, kak?"),
            QuickTemplate("b", "Hujan deras", "Mohon tunggu sebentar, saya pakai jas hujan dulu kak."),
        )

        val encoded = QuickRideRepository.serializeTemplates(sample)
        val decoded = QuickRideRepository.deserializeTemplates(encoded)
        assertEquals(sample, decoded)

        val store = InMemoryKeyValueStore()
        store.putBoolean(QuickRideRepository.KEY_TEMPLATES_INITIALIZED, true)
        store.putString(QuickRideRepository.KEY_TEMPLATES_JSON, "{corrupted_json")

        val recovered = QuickRideRepository(store).getTemplates()
        assertEquals(QuickRideRepository.DEFAULT_TEMPLATES, recovered)
    }

    @Test
    fun preferences_persistAcrossInstancesIncludingHapticToggle() {
        val (repo, store) = createRepository()

        assertFalse(repo.getPreferences().hapticFeedbackEnabled)

        repo.setAutoSend(false)
        repo.setAutoSwitchToQwerty(true)
        repo.setThemeMode(KeyboardThemeMode.HIGH_CONTRAST_LIGHT)
        repo.setHapticFeedbackEnabled(true)

        val enabledReloaded = QuickRideRepository(store).getPreferences()
        assertFalse(enabledReloaded.autoSend)
        assertTrue(enabledReloaded.autoSwitchToQwerty)
        assertEquals(KeyboardThemeMode.HIGH_CONTRAST_LIGHT, enabledReloaded.themeMode)
        assertTrue(enabledReloaded.hapticFeedbackEnabled)

        repo.setHapticFeedbackEnabled(false)
        val disabledReloaded = QuickRideRepository(store).getPreferences()
        assertFalse(disabledReloaded.hapticFeedbackEnabled)
        assertFalse(disabledReloaded.autoSend)
        assertTrue(disabledReloaded.autoSwitchToQwerty)
        assertEquals(KeyboardThemeMode.HIGH_CONTRAST_LIGHT, disabledReloaded.themeMode)
    }

    @Test
    fun preferences_legacyJsonAndLegacyKeysMigrateWithoutResettingData() {
        val legacyJsonStore = InMemoryKeyValueStore()
        legacyJsonStore.putString(
            QuickRideRepository.KEY_PREFERENCES_JSON,
            """{"autoSend":false,"autoSwitchToQwerty":true,"themeMode":"HIGH_CONTRAST_LIGHT"}""",
        )

        val migratedFromJson = QuickRideRepository(legacyJsonStore).getPreferences()
        assertFalse(migratedFromJson.autoSend)
        assertTrue(migratedFromJson.autoSwitchToQwerty)
        assertEquals(KeyboardThemeMode.HIGH_CONTRAST_LIGHT, migratedFromJson.themeMode)
        assertFalse(migratedFromJson.hapticFeedbackEnabled)

        val legacyKeyStore = InMemoryKeyValueStore()
        legacyKeyStore.putBoolean(QuickRideRepository.KEY_AUTO_SEND, false)
        legacyKeyStore.putBoolean(QuickRideRepository.KEY_AUTO_SWITCH_QWERTY, true)
        legacyKeyStore.putString(QuickRideRepository.KEY_THEME_MODE, KeyboardThemeMode.HIGH_CONTRAST_LIGHT.name)

        val migratedFromKeys = QuickRideRepository(legacyKeyStore).getPreferences()
        assertFalse(migratedFromKeys.autoSend)
        assertTrue(migratedFromKeys.autoSwitchToQwerty)
        assertEquals(KeyboardThemeMode.HIGH_CONTRAST_LIGHT, migratedFromKeys.themeMode)
        assertFalse(migratedFromKeys.hapticFeedbackEnabled)
    }

    @Test
    fun pagination_splitsEightTemplatesPerPageCleanly() {
        assertEquals(1, QuickRideRepository.pageCount(0))
        assertEquals(1, QuickRideRepository.pageCount(6))
        assertEquals(1, QuickRideRepository.pageCount(8))
        assertEquals(2, QuickRideRepository.pageCount(9))
        assertEquals(3, QuickRideRepository.pageCount(17))

        val elevenItems = (1..11).map { index ->
            QuickTemplate("id_$index", "Label $index", "Pesan $index")
        }
        val page0 = QuickRideRepository.pageItems(elevenItems, 0)
        val page1 = QuickRideRepository.pageItems(elevenItems, 1)
        val clampedHigh = QuickRideRepository.pageItems(elevenItems, 99)

        assertEquals(8, page0.size)
        assertEquals("id_1", page0.first().id)
        assertEquals("id_8", page0.last().id)

        assertEquals(3, page1.size)
        assertEquals("id_9", page1.first().id)
        assertEquals("id_11", page1.last().id)

        assertEquals(page1, clampedHigh)
    }
}
