package com.quickride.ime.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.quickride.ime.data.ImePreferences
import com.quickride.ime.data.KeyboardThemeMode
import com.quickride.ime.data.QuickRideRepository
import com.quickride.ime.data.QuickTemplate
import com.quickride.ime.ime.ImeActivationStatus
import com.quickride.ime.ime.ImeStatusChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class QuickRideUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val status: ImeActivationStatus = ImeActivationStatus(isEnabled = false, isSelected = false),
    val templates: List<QuickTemplate> = emptyList(),
    val preferences: ImePreferences = ImePreferences(),
)

class QuickRideViewModel(
    private val repository: QuickRideRepository,
    private val statusProvider: () -> ImeActivationStatus,
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickRideUiState())
    val uiState: StateFlow<QuickRideUiState> = _uiState.asStateFlow()

    init {
        loadAll()
    }

    fun loadAll() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        try {
            val templates = repository.getTemplates()
            val preferences = repository.getPreferences()
            val status = statusProvider()
            _uiState.value = QuickRideUiState(
                isLoading = false,
                errorMessage = null,
                status = status,
                templates = templates,
                preferences = preferences,
            )
        } catch (ex: Exception) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = ex.message ?: "Gagal memuat data lokal QuickRide IME.",
                )
            }
        }
    }

    fun refreshActivationStatus() {
        try {
            val status = statusProvider()
            _uiState.update { it.copy(status = status) }
        } catch (_: Exception) {
            // Keep last known status when system service is temporarily unavailable.
        }
    }

    fun reportActionError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun addTemplate(label: String, message: String): Boolean {
        return runRepositoryAction {
            repository.addTemplate(label, message)
            _uiState.update {
                it.copy(
                    templates = repository.getTemplates(),
                    errorMessage = null,
                )
            }
        }
    }

    fun updateTemplate(id: String, label: String, message: String): Boolean {
        return runRepositoryAction {
            repository.updateTemplate(id, label, message)
            _uiState.update {
                it.copy(
                    templates = repository.getTemplates(),
                    errorMessage = null,
                )
            }
        }
    }

    fun deleteTemplate(id: String) {
        runRepositoryAction {
            repository.deleteTemplate(id)
            _uiState.update {
                it.copy(
                    templates = repository.getTemplates(),
                    errorMessage = null,
                )
            }
        }
    }

    fun moveTemplateUp(id: String) {
        runRepositoryAction {
            if (repository.moveTemplateUp(id)) {
                _uiState.update {
                    it.copy(
                        templates = repository.getTemplates(),
                        errorMessage = null,
                    )
                }
            }
        }
    }

    fun moveTemplateDown(id: String) {
        runRepositoryAction {
            if (repository.moveTemplateDown(id)) {
                _uiState.update {
                    it.copy(
                        templates = repository.getTemplates(),
                        errorMessage = null,
                    )
                }
            }
        }
    }

    fun restoreDefaults() {
        runRepositoryAction {
            val defaults = repository.restoreDefaultTemplates()
            _uiState.update {
                it.copy(
                    templates = defaults,
                    errorMessage = null,
                )
            }
        }
    }

    fun setAutoSend(enabled: Boolean) {
        runRepositoryAction {
            val prefs = repository.setAutoSend(enabled)
            _uiState.update { it.copy(preferences = prefs, errorMessage = null) }
        }
    }

    fun setAutoSwitchToQwerty(enabled: Boolean) {
        runRepositoryAction {
            val prefs = repository.setAutoSwitchToQwerty(enabled)
            _uiState.update { it.copy(preferences = prefs, errorMessage = null) }
        }
    }

    fun setThemeMode(themeMode: KeyboardThemeMode) {
        runRepositoryAction {
            val prefs = repository.setThemeMode(themeMode)
            _uiState.update { it.copy(preferences = prefs, errorMessage = null) }
        }
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        runRepositoryAction {
            val prefs = repository.setHapticFeedbackEnabled(enabled)
            _uiState.update { it.copy(preferences = prefs, errorMessage = null) }
        }
    }

    private fun runRepositoryAction(block: () -> Unit): Boolean {
        return try {
            block()
            true
        } catch (ex: Exception) {
            _uiState.update {
                it.copy(errorMessage = ex.message ?: "Gagal menyimpan perubahan.")
            }
            false
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val repo = QuickRideRepository.fromContext(appContext)
                    return QuickRideViewModel(
                        repository = repo,
                        statusProvider = { ImeStatusChecker.checkStatus(appContext) },
                    ) as T
                }
            }
        }
    }
}
