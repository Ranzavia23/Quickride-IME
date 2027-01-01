package com.quickride.ime.ime

import android.annotation.SuppressLint
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnAttach
import com.quickride.ime.R
import com.quickride.ime.data.ImePreferences
import com.quickride.ime.data.KeyboardThemeMode
import com.quickride.ime.data.QuickRideRepository
import com.quickride.ime.data.QuickTemplate
import com.quickride.ime.databinding.KeyboardQuickChatBinding

class QuickChatImeService : InputMethodService() {

    private var binding: KeyboardQuickChatBinding? = null
    private lateinit var repository: QuickRideRepository

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingSwitchRunnable: Runnable? = null
    private var pendingBackspaceRepeatRunnable: Runnable? = null

    private val modeController = KeyboardModeController()
    private val deleteHandler = QuickChatDeleteHandler()

    private var templates: List<QuickTemplate> = emptyList()
    private var preferences: ImePreferences = ImePreferences()
    private var currentPage: Int = 0
    private var lastEditorInfo: EditorInfo? = null

    override fun onCreate() {
        super.onCreate()
        repository = QuickRideRepository.fromContext(this)
    }

    override fun onCreateInputView(): View {
        val viewBinding = KeyboardQuickChatBinding.inflate(layoutInflater)
        binding = viewBinding

        configureWindowInsets(viewBinding.keyboardRoot)
        wireQuickChatControls(viewBinding)
        wireQwertyControls(viewBinding)
        wireSymbolsControls(viewBinding)

        reloadStateAndRender()
        return viewBinding.root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        cancelPendingAutoSwitch()
        stopBackspaceRepeat()

        val isNewInputField = !restarting || !isSameInputField(lastEditorInfo, info)
        lastEditorInfo = info
        if (isNewInputField) {
            modeController.resetForNewInput()
            deleteHandler.clearHistory()
        }

        reloadStateAndRender()
        binding?.keyboardRoot?.let { ViewCompat.requestApplyInsets(it) }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        cancelPendingAutoSwitch()
        stopBackspaceRepeat()
        deleteHandler.clearHistory()
        lastEditorInfo = null
    }

    override fun onDestroy() {
        cancelPendingAutoSwitch()
        stopBackspaceRepeat()
        binding = null
        super.onDestroy()
    }

    private fun configureWindowInsets(rootView: View) {
        val baseLeft = rootView.paddingLeft
        val baseTop = rootView.paddingTop
        val baseRight = rootView.paddingRight
        val baseBottom = rootView.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val navAndCutout = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val bottomInset = maxOf(navAndCutout.bottom, systemBars.bottom)
            view.setPadding(
                baseLeft + navAndCutout.left,
                baseTop,
                baseRight + navAndCutout.right,
                baseBottom + bottomInset,
            )
            insets
        }

        rootView.doOnAttach { attached ->
            ViewCompat.requestApplyInsets(attached)
        }
    }

    private fun wireQuickChatControls(viewBinding: KeyboardQuickChatBinding) {
        viewBinding.btnSwitchAbc.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            cancelPendingAutoSwitch()
            switchInternalMode(KeyboardViewMode.QWERTY)
        }

        viewBinding.btnSwitchAbc.setOnLongClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            cancelPendingAutoSwitch()
            switchToSystemInputMethod()
            true
        }

        viewBinding.btnDelete.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            handleQuickChatDelete()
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
    }

    private fun wireQwertyControls(viewBinding: KeyboardQuickChatBinding) {
        for ((button, baseLetter) in qwertyLetterButtons(viewBinding)) {
            button.setOnClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onQwertyLetterTapped(baseLetter)
            }
        }

        viewBinding.btnShift.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            modeController.onShiftTap(SystemClock.elapsedRealtime())
            updateQwertyKeyCaseAndShift()
        }

        attachRepeatableBackspace(viewBinding.btnQwertyBackspace)

        viewBinding.btnQwertyToQuick.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            switchInternalMode(KeyboardViewMode.QUICK_CHAT)
        }

        viewBinding.btnQwertyToSymbols.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            switchInternalMode(KeyboardViewMode.SYMBOLS)
        }

        viewBinding.btnQwertySpace.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            commitManualText(" ")
        }

        viewBinding.btnQwertySwitchIme.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            switchToSystemInputMethod()
        }

        viewBinding.btnQwertySend.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            triggerManualSend()
        }
    }

    private fun wireSymbolsControls(viewBinding: KeyboardQuickChatBinding) {
        for ((button, symbolText) in symbolButtons(viewBinding)) {
            button.setOnClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                commitManualText(symbolText)
            }
        }

        attachRepeatableBackspace(viewBinding.btnSymbolsBackspace)

        viewBinding.btnSymbolsToQuick.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            switchInternalMode(KeyboardViewMode.QUICK_CHAT)
        }

        viewBinding.btnSymbolsToQwerty.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            switchInternalMode(KeyboardViewMode.QWERTY)
        }

        viewBinding.btnSymbolsSpace.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            commitManualText(" ")
        }

        viewBinding.btnSymbolsSwitchIme.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            switchToSystemInputMethod()
        }

        viewBinding.btnSymbolsSend.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            triggerManualSend()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachRepeatableBackspace(button: Button) {
        button.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            deleteSingleCharacter()
        }

        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.drawableHotspotChanged(event.x, event.y)
                    view.isPressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    deleteSingleCharacter()
                    startBackspaceRepeat(view)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    stopBackspaceRepeat()
                    true
                }
                else -> false
            }
        }
    }

    private fun startBackspaceRepeat(view: View) {
        stopBackspaceRepeat()
        val repeatTask = object : Runnable {
            override fun run() {
                if (!view.isPressed || !view.isAttachedToWindow) {
                    stopBackspaceRepeat()
                    return
                }
                deleteSingleCharacter()
                mainHandler.postDelayed(this, BACKSPACE_REPEAT_INTERVAL_MS)
            }
        }
        pendingBackspaceRepeatRunnable = repeatTask
        mainHandler.postDelayed(repeatTask, BACKSPACE_INITIAL_REPEAT_DELAY_MS)
    }

    private fun stopBackspaceRepeat() {
        pendingBackspaceRepeatRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingBackspaceRepeatRunnable = null
    }

    private fun reloadStateAndRender() {
        templates = repository.getTemplates()
        preferences = repository.getPreferences()
        currentPage = QuickRideRepository.clampPage(currentPage, templates.size)
        applyTheme(ImeThemePalette.forMode(preferences.themeMode))
        renderCurrentPage()
        renderActiveModeVisibility()
        updateQwertyKeyCaseAndShift()
    }

    private fun switchInternalMode(newMode: KeyboardViewMode) {
        cancelPendingAutoSwitch()
        stopBackspaceRepeat()
        modeController.switchMode(newMode)
        renderActiveModeVisibility()
        if (newMode == KeyboardViewMode.QWERTY) {
            updateQwertyKeyCaseAndShift()
        }
    }

    private fun renderActiveModeVisibility() {
        val viewBinding = binding ?: return
        viewBinding.viewQuickChat.visibility =
            if (modeController.mode == KeyboardViewMode.QUICK_CHAT) View.VISIBLE else View.GONE
        viewBinding.viewQwerty.visibility =
            if (modeController.mode == KeyboardViewMode.QWERTY) View.VISIBLE else View.GONE
        viewBinding.viewSymbols.visibility =
            if (modeController.mode == KeyboardViewMode.SYMBOLS) View.VISIBLE else View.GONE
    }

    private fun applyTheme(palette: ImeThemePalette) {
        val viewBinding = binding ?: return

        viewBinding.keyboardRoot.setBackgroundColor(palette.rootBackground)
        viewBinding.utilityDivider.setBackgroundColor(palette.dividerColor)
        viewBinding.qwertyDivider.setBackgroundColor(palette.dividerColor)
        viewBinding.symbolsDivider.setBackgroundColor(palette.dividerColor)
        viewBinding.tvPageIndicator.setTextColor(palette.secondaryText)
        viewBinding.tvEmptyState.setTextColor(palette.secondaryText)

        syncNavigationBarAppearance(palette)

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

        styleNeutralUtilityButton(viewBinding.btnSwitchAbc, palette)
        styleDeleteButton(viewBinding.btnDelete, palette)
        styleSendButton(viewBinding.btnSend, palette)

        for ((button, _) in qwertyLetterButtons(viewBinding)) {
            styleCharacterKey(button, palette)
        }
        styleDeleteButton(viewBinding.btnQwertyBackspace, palette)
        styleQuickReturnButton(viewBinding.btnQwertyToQuick, palette)
        styleNeutralUtilityButton(viewBinding.btnQwertyToSymbols, palette)
        styleCharacterKey(viewBinding.btnQwertySpace, palette, cornerRadiusDp = 8f)
        styleNeutralUtilityButton(viewBinding.btnQwertySwitchIme, palette)
        styleSendButton(viewBinding.btnQwertySend, palette)

        for ((button, _) in symbolButtons(viewBinding)) {
            styleCharacterKey(button, palette)
        }
        styleDeleteButton(viewBinding.btnSymbolsBackspace, palette)
        styleQuickReturnButton(viewBinding.btnSymbolsToQuick, palette)
        styleNeutralUtilityButton(viewBinding.btnSymbolsToQwerty, palette)
        styleCharacterKey(viewBinding.btnSymbolsSpace, palette, cornerRadiusDp = 8f)
        styleNeutralUtilityButton(viewBinding.btnSymbolsSwitchIme, palette)
        styleSendButton(viewBinding.btnSymbolsSend, palette)

        updateQwertyKeyCaseAndShift()
    }

    private fun syncNavigationBarAppearance(palette: ImeThemePalette) {
        val imeWindow = window?.window ?: return
        @Suppress("DEPRECATION")
        imeWindow.navigationBarColor = palette.rootBackground
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            imeWindow.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(imeWindow, imeWindow.decorView)
            .isAppearanceLightNavigationBars =
            preferences.themeMode == KeyboardThemeMode.HIGH_CONTRAST_LIGHT
    }

    private fun styleCharacterKey(
        button: Button,
        palette: ImeThemePalette,
        cornerRadiusDp: Float = 7f,
    ) {
        button.background = palette.buildKeyBackground(
            context = this,
            fillColor = palette.keyFill,
            borderColor = palette.keyBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1.25f,
        )
        button.setTextColor(palette.keyText)
    }

    private fun styleNeutralUtilityButton(button: Button, palette: ImeThemePalette) {
        button.background = palette.buildKeyBackground(
            context = this,
            fillColor = palette.utilityNeutralFill,
            borderColor = palette.utilityNeutralBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 1.5f,
        )
        button.setTextColor(palette.utilityNeutralText)
    }

    private fun styleQuickReturnButton(button: Button, palette: ImeThemePalette) {
        button.background = palette.buildKeyBackground(
            context = this,
            fillColor = palette.utilityNeutralFill,
            borderColor = palette.quickSwitchBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 2f,
        )
        button.setTextColor(palette.utilityNeutralText)
    }

    private fun styleDeleteButton(button: Button, palette: ImeThemePalette) {
        button.background = palette.buildKeyBackground(
            context = this,
            fillColor = palette.deleteFill,
            borderColor = palette.deleteBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 1.5f,
        )
        button.setTextColor(palette.deleteText)
    }

    private fun styleSendButton(button: Button, palette: ImeThemePalette) {
        button.background = palette.buildKeyBackground(
            context = this,
            fillColor = palette.sendFill,
            borderColor = palette.sendBorder,
            rippleColor = palette.sendRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 1.5f,
        )
        button.setTextColor(palette.sendText)
    }

    private fun updateQwertyKeyCaseAndShift() {
        val viewBinding = binding ?: return
        val palette = ImeThemePalette.forMode(preferences.themeMode)

        for ((button, baseLetter) in qwertyLetterButtons(viewBinding)) {
            val rendered = modeController.transformLetter(baseLetter)
            button.text = rendered
            button.contentDescription = rendered
        }

        val shiftButton = viewBinding.btnShift
        when (modeController.shiftState) {
            ShiftState.LOWERCASE -> {
                shiftButton.text = getString(R.string.ime_btn_shift_lower)
                shiftButton.contentDescription = getString(R.string.ime_cd_shift_lower)
                styleNeutralUtilityButton(shiftButton, palette)
            }
            ShiftState.SHIFT_ONCE -> {
                shiftButton.text = getString(R.string.ime_btn_shift_once)
                shiftButton.contentDescription = getString(R.string.ime_cd_shift_once)
                shiftButton.background = palette.buildKeyBackground(
                    context = this,
                    fillColor = palette.shiftOnceFill,
                    borderColor = palette.shiftOnceBorder,
                    rippleColor = palette.keyRipple,
                    cornerRadiusDp = 8f,
                    strokeWidthDp = 2f,
                )
                shiftButton.setTextColor(palette.shiftOnceText)
            }
            ShiftState.CAPS_LOCK -> {
                shiftButton.text = getString(R.string.ime_btn_shift_caps)
                shiftButton.contentDescription = getString(R.string.ime_cd_shift_caps)
                styleSendButton(shiftButton, palette)
            }
        }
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
            stylePageButton(viewBinding.btnPrevPage, currentPage > 0, palette)
            stylePageButton(viewBinding.btnNextPage, currentPage < totalPages - 1, palette)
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
        deleteHandler.recordTemplateCommit(template.message)

        val imeOptions = currentInputEditorInfo?.imeOptions ?: 0
        if (preferences.autoSend && ImeActionResolver.shouldTriggerImeSend(imeOptions)) {
            ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
            deleteHandler.clearHistory()
        }

        if (preferences.autoSwitchToQwerty) {
            val switchTask = Runnable {
                pendingSwitchRunnable = null
                switchInternalMode(KeyboardViewMode.QWERTY)
            }
            pendingSwitchRunnable = switchTask
            mainHandler.postDelayed(switchTask, AUTO_SWITCH_DELAY_MS)
        }
    }

    private fun onQwertyLetterTapped(baseLetter: String) {
        val text = modeController.transformLetter(baseLetter)
        commitManualText(text)
        val prevShift = modeController.shiftState
        modeController.onLetterCommitted()
        if (prevShift != modeController.shiftState) {
            updateQwertyKeyCaseAndShift()
        }
    }

    private fun commitManualText(text: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
    }

    private fun handleQuickChatDelete() {
        val ic = currentInputConnection ?: return
        deleteHandler.executeDelete(InputConnectionQuickDeleteAdapter(ic))
    }

    private fun deleteSingleCharacter() {
        val ic = currentInputConnection ?: return

        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }

        // Fall back to KEYCODE_DEL for editors or WebViews that ignore deleteSurroundingText.
        val hasCharBefore = !ic.getTextBeforeCursor(1, 0).isNullOrEmpty()
        val deleted = if (hasCharBefore) ic.deleteSurroundingText(1, 0) else false
        if (!deleted) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        }
    }

    private fun triggerManualSend() {
        val ic = currentInputConnection ?: return
        val imeOptions = currentInputEditorInfo?.imeOptions ?: 0
        when (val behavior = ImeActionResolver.resolveManualSend(imeOptions)) {
            is ManualSendAction.PerformEditorAction -> {
                ic.performEditorAction(behavior.actionId)
            }
            ManualSendAction.SendEnterKeyEvent -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }
        deleteHandler.clearHistory()
    }

    @Suppress("DEPRECATION")
    private fun switchToSystemInputMethod() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (switchToPreviousInputMethod()) return
            if (switchToNextInputMethod(false)) return
            imm?.showInputMethodPicker()
            return
        }

        // API 26-27 lacks InputMethodService.switchToPreviousInputMethod; route via InputMethodManager.
        val token = window?.window?.attributes?.token
        if (token != null && imm != null) {
            if (imm.switchToLastInputMethod(token)) return
            if (imm.switchToNextInputMethod(token, false)) return
        }
        imm?.showInputMethodPicker()
    }

    private fun cancelPendingAutoSwitch() {
        pendingSwitchRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingSwitchRunnable = null
    }

    private fun isSameInputField(previous: EditorInfo?, current: EditorInfo?): Boolean {
        if (previous == null || current == null) return false
        return previous.packageName == current.packageName &&
            previous.fieldId == current.fieldId &&
            previous.inputType == current.inputType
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

    private fun qwertyLetterButtons(viewBinding: KeyboardQuickChatBinding): List<Pair<Button, String>> = listOf(
        viewBinding.btnKeyQ to "q",
        viewBinding.btnKeyW to "w",
        viewBinding.btnKeyE to "e",
        viewBinding.btnKeyR to "r",
        viewBinding.btnKeyT to "t",
        viewBinding.btnKeyY to "y",
        viewBinding.btnKeyU to "u",
        viewBinding.btnKeyI to "i",
        viewBinding.btnKeyO to "o",
        viewBinding.btnKeyP to "p",
        viewBinding.btnKeyA to "a",
        viewBinding.btnKeyS to "s",
        viewBinding.btnKeyD to "d",
        viewBinding.btnKeyF to "f",
        viewBinding.btnKeyG to "g",
        viewBinding.btnKeyH to "h",
        viewBinding.btnKeyJ to "j",
        viewBinding.btnKeyK to "k",
        viewBinding.btnKeyL to "l",
        viewBinding.btnKeyZ to "z",
        viewBinding.btnKeyX to "x",
        viewBinding.btnKeyC to "c",
        viewBinding.btnKeyV to "v",
        viewBinding.btnKeyB to "b",
        viewBinding.btnKeyN to "n",
        viewBinding.btnKeyM to "m",
    )

    private fun symbolButtons(viewBinding: KeyboardQuickChatBinding): List<Pair<Button, String>> = listOf(
        viewBinding.btnSym1 to "1",
        viewBinding.btnSym2 to "2",
        viewBinding.btnSym3 to "3",
        viewBinding.btnSym4 to "4",
        viewBinding.btnSym5 to "5",
        viewBinding.btnSym6 to "6",
        viewBinding.btnSym7 to "7",
        viewBinding.btnSym8 to "8",
        viewBinding.btnSym9 to "9",
        viewBinding.btnSym0 to "0",
        viewBinding.btnSymDash to "-",
        viewBinding.btnSymSlash to "/",
        viewBinding.btnSymColon to ":",
        viewBinding.btnSymSemicolon to ";",
        viewBinding.btnSymLParen to "(",
        viewBinding.btnSymRParen to ")",
        viewBinding.btnSymRp to "Rp",
        viewBinding.btnSymAmp to "&",
        viewBinding.btnSymAt to "@",
        viewBinding.btnSymQuote to "\"",
        viewBinding.btnSymDot to ".",
        viewBinding.btnSymComma to ",",
        viewBinding.btnSymQuestion to "?",
        viewBinding.btnSymExclaim to "!",
        viewBinding.btnSymApostrophe to "'",
        viewBinding.btnSymPlus to "+",
        viewBinding.btnSymHash to "#",
    )

    private class InputConnectionQuickDeleteAdapter(
        private val ic: InputConnection,
    ) : QuickDeleteConnection {
        override fun getTextBeforeCursor(length: Int): String? =
            ic.getTextBeforeCursor(length, 0)?.toString()

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean =
            ic.deleteSurroundingText(beforeLength, afterLength)

        override fun getExtractedTextSnapshot(): ExtractedTextSnapshot? {
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return null
            val text = extracted.text ?: return null
            return ExtractedTextSnapshot(
                length = text.length,
                selectionStart = extracted.selectionStart,
                selectionEnd = extracted.selectionEnd,
            )
        }

        override fun selectAll(): Boolean =
            ic.performContextMenuAction(android.R.id.selectAll)

        override fun commitEmptyText(): Boolean =
            ic.commitText("", 1)

        override fun sendDeleteKeyEvent() {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        }
    }

    companion object {
        private const val AUTO_SWITCH_DELAY_MS = 150L
        private const val BACKSPACE_INITIAL_REPEAT_DELAY_MS = 400L
        private const val BACKSPACE_REPEAT_INTERVAL_MS = 65L
    }
}
