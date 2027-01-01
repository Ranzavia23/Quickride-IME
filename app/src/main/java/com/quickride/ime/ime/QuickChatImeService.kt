package com.quickride.ime.ime

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import com.quickride.ime.R
import com.quickride.ime.data.ImePreferences
import com.quickride.ime.data.QuickRideRepository
import com.quickride.ime.data.QuickTemplate
import com.quickride.ime.databinding.KeyboardQuickChatBinding

class QuickChatImeService : InputMethodService() {

    private var binding: KeyboardQuickChatBinding? = null
    private lateinit var repository: QuickRideRepository

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingSwitchRunnable: Runnable? = null

    private var templates: List<QuickTemplate> = emptyList()
    private var preferences: ImePreferences = ImePreferences()
    private var currentPage: Int = 0
    private var lastCommittedMessage: String? = null

    override fun onCreate() {
        super.onCreate()
        repository = QuickRideRepository.fromContext(this)
    }

    override fun onCreateInputView(): View {
        val viewBinding = KeyboardQuickChatBinding.inflate(layoutInflater)
        binding = viewBinding

        viewBinding.btnSwitchAbc.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            cancelPendingAutoSwitch()
            switchToPreviousOrNextInputMethod()
        }

        viewBinding.btnDelete.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            handleDeleteAction()
        }

        viewBinding.btnSend.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            triggerManualSend()
        }

        viewBinding.btnPrevPage.setOnClickListener { view ->
            if (currentPage > 0) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                currentPage -= 1
                renderCurrentPage()
            }
        }

        viewBinding.btnNextPage.setOnClickListener { view ->
            val totalPages = QuickRideRepository.pageCount(templates.size)
            if (currentPage < totalPages - 1) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                currentPage += 1
                renderCurrentPage()
            }
        }

        reloadStateAndRender()
        return viewBinding.root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        cancelPendingAutoSwitch()
        lastCommittedMessage = null
        reloadStateAndRender()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        cancelPendingAutoSwitch()
        lastCommittedMessage = null
    }

    override fun onDestroy() {
        cancelPendingAutoSwitch()
        binding = null
        super.onDestroy()
    }

    private fun reloadStateAndRender() {
        templates = repository.getTemplates()
        preferences = repository.getPreferences()
        currentPage = QuickRideRepository.clampPage(currentPage, templates.size)
        applyTheme(ImeThemePalette.forMode(preferences.themeMode))
        renderCurrentPage()
    }

    private fun applyTheme(palette: ImeThemePalette) {
        val viewBinding = binding ?: return

        viewBinding.keyboardRoot.setBackgroundColor(palette.rootBackground)
        viewBinding.utilityDivider.setBackgroundColor(palette.dividerColor)
        viewBinding.tvPageIndicator.setTextColor(palette.secondaryText)
        viewBinding.tvEmptyState.setTextColor(palette.secondaryText)

        for (button in templateButtons(viewBinding)) {
            button.background = palette.buildKeyBackground(
                context = this,
                fillColor = palette.keyFill,
                borderColor = palette.keyBorder,
                rippleColor = palette.keyRipple,
                cornerRadiusDp = 10f,
                strokeWidthDp = 1.5f,
            )
            button.setTextColor(palette.keyText)
        }

        viewBinding.btnSwitchAbc.background = palette.buildKeyBackground(
            context = this,
            fillColor = palette.utilityNeutralFill,
            borderColor = palette.utilityNeutralBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 1.5f,
        )
        viewBinding.btnSwitchAbc.setTextColor(palette.utilityNeutralText)

        viewBinding.btnDelete.background = palette.buildKeyBackground(
            context = this,
            fillColor = palette.deleteFill,
            borderColor = palette.deleteBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 1.5f,
        )
        viewBinding.btnDelete.setTextColor(palette.deleteText)

        viewBinding.btnSend.background = palette.buildKeyBackground(
            context = this,
            fillColor = palette.sendFill,
            borderColor = palette.sendBorder,
            rippleColor = palette.sendRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 1.5f,
        )
        viewBinding.btnSend.setTextColor(palette.sendText)
    }

    private fun renderCurrentPage() {
        val viewBinding = binding ?: return
        val palette = ImeThemePalette.forMode(preferences.themeMode)
        val totalPages = QuickRideRepository.pageCount(templates.size)
        currentPage = QuickRideRepository.clampPage(currentPage, templates.size)

        if (totalPages > 1) {
            viewBinding.paginationBar.visibility = View.VISIBLE
            viewBinding.tvPageIndicator.text = getString(
                R.string.ime_page_indicator,
                currentPage + 1,
                totalPages,
            )
            val canGoPrev = currentPage > 0
            val canGoNext = currentPage < totalPages - 1
            stylePageButton(viewBinding.btnPrevPage, canGoPrev, palette)
            stylePageButton(viewBinding.btnNextPage, canGoNext, palette)
        } else {
            viewBinding.paginationBar.visibility = View.GONE
        }

        if (templates.isEmpty()) {
            viewBinding.templateGridContainer.visibility = View.GONE
            viewBinding.tvEmptyState.visibility = View.VISIBLE
            return
        }

        viewBinding.tvEmptyState.visibility = View.GONE
        viewBinding.templateGridContainer.visibility = View.VISIBLE

        val pageItems = QuickRideRepository.pageItems(templates, currentPage)
        val rows = listOf(
            viewBinding.rowTemplate1,
            viewBinding.rowTemplate2,
            viewBinding.rowTemplate3,
            viewBinding.rowTemplate4,
        )
        val buttons = templateButtons(viewBinding)

        val visibleRowCount = ((pageItems.size + 1) / 2).coerceIn(1, rows.size)
        for (rowIndex in rows.indices) {
            rows[rowIndex].visibility = if (rowIndex < visibleRowCount) View.VISIBLE else View.GONE
        }

        for (slotIndex in buttons.indices) {
            val button = buttons[slotIndex]
            val template = pageItems.getOrNull(slotIndex)
            if (template != null) {
                button.visibility = View.VISIBLE
                button.text = template.label
                button.contentDescription = template.message
                button.setOnClickListener { view ->
                    onTemplateTapped(view, template)
                }
            } else {
                button.visibility = View.INVISIBLE
                button.text = ""
                button.contentDescription = null
                button.setOnClickListener(null)
            }
        }
    }

    private fun stylePageButton(button: Button, enabled: Boolean, palette: ImeThemePalette) {
        button.isEnabled = enabled
        button.background = palette.buildKeyBackground(
            context = this,
            fillColor = if (enabled) palette.utilityNeutralFill else palette.disabledFill,
            borderColor = if (enabled) palette.utilityNeutralBorder else palette.disabledBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 1f,
        )
        button.setTextColor(if (enabled) palette.utilityNeutralText else palette.disabledText)
    }

    private fun onTemplateTapped(view: View, template: QuickTemplate) {
        cancelPendingAutoSwitch()
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

        val ic = currentInputConnection ?: return
        ic.commitText(template.message, 1)
        lastCommittedMessage = template.message

        if (preferences.autoSend) {
            ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
        }

        if (preferences.autoSwitchToQwerty) {
            val switchTask = Runnable {
                pendingSwitchRunnable = null
                switchToPreviousOrNextInputMethod()
            }
            pendingSwitchRunnable = switchTask
            mainHandler.postDelayed(switchTask, AUTO_SWITCH_DELAY_MS)
        }
    }

    private fun handleDeleteAction() {
        val ic = currentInputConnection ?: return

        val lastMessage = lastCommittedMessage
        if (!lastMessage.isNullOrEmpty()) {
            val textBefore = ic.getTextBeforeCursor(lastMessage.length, 0)?.toString()
            if (textBefore == lastMessage) {
                ic.deleteSurroundingText(lastMessage.length, 0)
                lastCommittedMessage = null
                return
            }
            lastCommittedMessage = null
        }

        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }

        // Fall back to KEYCODE_DEL for chat WebViews or editors that ignore deleteSurroundingText.
        val hasCharBefore = !ic.getTextBeforeCursor(1, 0).isNullOrEmpty()
        val deleted = if (hasCharBefore) ic.deleteSurroundingText(1, 0) else false
        if (!deleted) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        }
    }

    private fun triggerManualSend() {
        val ic = currentInputConnection ?: return
        ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
        lastCommittedMessage = null
    }

    @Suppress("DEPRECATION")
    private fun switchToPreviousOrNextInputMethod() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val switched = switchToPreviousInputMethod()
            if (!switched) {
                switchToNextInputMethod(false)
            }
            return
        }

        // API 26-27 lacks InputMethodService.switchToPreviousInputMethod; route via InputMethodManager.
        val token = window?.window?.attributes?.token ?: return
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        if (!imm.switchToLastInputMethod(token)) {
            imm.switchToNextInputMethod(token, false)
        }
    }

    private fun cancelPendingAutoSwitch() {
        pendingSwitchRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingSwitchRunnable = null
    }

    private fun templateButtons(viewBinding: KeyboardQuickChatBinding): List<Button> = listOf(
        viewBinding.btnTemplate0,
        viewBinding.btnTemplate1,
        viewBinding.btnTemplate2,
        viewBinding.btnTemplate3,
        viewBinding.btnTemplate4,
        viewBinding.btnTemplate5,
        viewBinding.btnTemplate6,
        viewBinding.btnTemplate7,
    )

    companion object {
        private const val AUTO_SWITCH_DELAY_MS = 150L
    }
}
