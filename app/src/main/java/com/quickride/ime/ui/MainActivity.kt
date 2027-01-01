package com.quickride.ime.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickride.ime.ui.theme.QuickRideTheme

class MainActivity : ComponentActivity() {

    private val viewModel: QuickRideViewModel by viewModels {
        QuickRideViewModel.factory(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            QuickRideTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                QuickRideScreen(
                    uiState = uiState,
                    onOpenImeSettings = ::openInputMethodSettings,
                    onShowImePicker = ::openInputMethodPicker,
                    onAddTemplate = viewModel::addTemplate,
                    onUpdateTemplate = viewModel::updateTemplate,
                    onDeleteTemplate = viewModel::deleteTemplate,
                    onMoveTemplateUp = viewModel::moveTemplateUp,
                    onMoveTemplateDown = viewModel::moveTemplateDown,
                    onRestoreDefaults = viewModel::restoreDefaults,
                    onAutoSendChange = viewModel::setAutoSend,
                    onAutoSwitchChange = viewModel::setAutoSwitchToQwerty,
                    onHapticFeedbackChange = viewModel::setHapticFeedbackEnabled,
                    onThemeModeChange = viewModel::setThemeMode,
                    onRetryLoad = viewModel::loadAll,
                    onDismissError = viewModel::dismissError,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshActivationStatus()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Refreshes status immediately after the system InputMethodPicker dialog closes.
        if (hasFocus) {
            viewModel.refreshActivationStatus()
        }
    }

    private fun openInputMethodSettings() {
        try {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                viewModel.reportActionError(
                    "Setelan keyboard tidak dapat dibuka di perangkat ini. Buka Setelan Android secara manual.",
                )
            }
        }
    }

    private fun openInputMethodPicker() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        if (imm == null) {
            viewModel.reportActionError("Layanan InputMethodManager tidak tersedia di perangkat ini.")
            return
        }
        imm.showInputMethodPicker()
    }
}
