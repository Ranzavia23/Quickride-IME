package com.quickride.ime.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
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
import android.widget.ImageButton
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
    private var currentActionType: ImeActionType = ImeActionType.ENTER_ONLY
    private var lastEditorInfo: EditorInfo? = null

    private var appliedThemeMode: KeyboardThemeMode? = null
    private var appliedUppercase: Boolean? = null
    private var appliedShiftState: ShiftState? = null
    private var appliedActionType: ImeActionType? = null
    private var cachedDrawables: CachedThemeDrawables? = null

    private class CachedThemeDrawables(
        val shiftLowerBg: Drawable,
        val shiftOnceBg: Drawable,
        val shiftCapsBg: Drawable,
        val quickChatActionAccentBg: Drawable,
        val quickChatActionDisabledBg: Drawable,
        val qwertyActionAccentBg: Drawable,
        val qwertyActionNeutralBg: Drawable,
        val symbolsActionAccentBg: Drawable,
        val symbolsActionNeutralBg: Drawable,
    )

    override fun onCreate() {
        super.onCreate()
        repository = QuickRideRepository.fromContext(this)
    }

    override fun onCreateInputView(): View {
        val viewBinding = KeyboardQuickChatBinding.inflate(layoutInflater)
        binding = viewBinding
        resetRenderCaches()

        configureWindowInsets(viewBinding.keyboardRoot)
        wireQuickChatControls(viewBinding)
        wireQwertyControls(viewBinding)
        wireSymbolsControls(viewBinding)

        currentActionType = ImeActionResolver.resolveActionType(currentInputEditorInfo?.imeOptions ?: 0)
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

        currentActionType = ImeActionResolver.resolveActionType(info?.imeOptions ?: 0)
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
        resetRenderCaches()
        super.onDestroy()
    }

    private fun resetRenderCaches() {
        appliedThemeMode = null
        appliedUppercase = null
        appliedShiftState = null
        appliedActionType = null
        cachedDrawables = null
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
            performKeyHaptic(view)
            cancelPendingAutoSwitch()
            switchInternalMode(KeyboardViewMode.QWERTY)
        }

        viewBinding.btnSwitchAbc.setOnLongClickListener { view ->
            performKeyHaptic(view, HapticFeedbackConstants.LONG_PRESS)
            cancelPendingAutoSwitch()
            switchToSystemInputMethod()
            true
        }

        viewBinding.btnDelete.setOnClickListener { view ->
            performKeyHaptic(view)
            handleQuickChatDelete()
        }

        viewBinding.btnSend.setOnClickListener { view ->
            if (!view.isEnabled) return@setOnClickListener
            performKeyHaptic(view)
            triggerQuickChatAction()
        }

        viewBinding.btnPrevPage.setOnClickListener { view ->
            if (currentPage > 0) {
                performKeyHaptic(view)
                currentPage -= 1
                renderCurrentPage()
            }
        }

        viewBinding.btnNextPage.setOnClickListener { view ->
            val totalPages = QuickRideRepository.pageCount(templates.size)
            if (currentPage < totalPages - 1) {
                performKeyHaptic(view)
                currentPage += 1
                renderCurrentPage()
            }
        }
    }

    private fun wireQwertyControls(viewBinding: KeyboardQuickChatBinding) {
        for ((button, baseLetter) in qwertyLetterButtons(viewBinding)) {
            attachInstantKeyTouch(button) {
                onQwertyLetterTapped(baseLetter)
            }
        }

        attachInstantKeyTouch(viewBinding.btnShift) {
            modeController.onShiftTap(SystemClock.elapsedRealtime())
            updateQwertyKeyCaseAndShift()
        }

        attachRepeatableBackspace(viewBinding.btnQwertyBackspace)

        viewBinding.btnQwertyToQuick.setOnClickListener { view ->
            performKeyHaptic(view)
            switchInternalMode(KeyboardViewMode.QUICK_CHAT)
        }

        viewBinding.btnQwertyToSymbols.setOnClickListener { view ->
            performKeyHaptic(view)
            switchInternalMode(KeyboardViewMode.SYMBOLS)
        }

        attachInstantKeyTouch(viewBinding.btnQwertySpace) {
            commitManualText(" ")
        }

        viewBinding.btnQwertySwitchIme.setOnClickListener { view ->
            performKeyHaptic(view)
            switchToSystemInputMethod()
        }

        viewBinding.btnQwertySend.setOnClickListener { view ->
            performKeyHaptic(view)
            triggerTypingAction()
        }
    }

    private fun wireSymbolsControls(viewBinding: KeyboardQuickChatBinding) {
        for ((button, symbolText) in symbolButtons(viewBinding)) {
            attachInstantKeyTouch(button) {
                commitManualText(symbolText)
            }
        }

        attachRepeatableBackspace(viewBinding.btnSymbolsBackspace)

        viewBinding.btnSymbolsToQuick.setOnClickListener { view ->
            performKeyHaptic(view)
            switchInternalMode(KeyboardViewMode.QUICK_CHAT)
        }

        viewBinding.btnSymbolsToQwerty.setOnClickListener { view ->
            performKeyHaptic(view)
            switchInternalMode(KeyboardViewMode.QWERTY)
        }

        attachInstantKeyTouch(viewBinding.btnSymbolsSpace) {
            commitManualText(" ")
        }

        viewBinding.btnSymbolsSwitchIme.setOnClickListener { view ->
            performKeyHaptic(view)
            switchToSystemInputMethod()
        }

        viewBinding.btnSymbolsSend.setOnClickListener { view ->
            performKeyHaptic(view)
            triggerTypingAction()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachInstantKeyTouch(view: View, onPress: () -> Unit) {
        // Commit on ACTION_DOWN for zero-lag typing while keeping performClick() safe for accessibility.
        var handledByTouch = false
        view.setOnClickListener {
            if (handledByTouch) {
                handledByTouch = false
                return@setOnClickListener
            }
            performKeyHaptic(view)
            onPress()
        }
        view.setOnTouchListener { target, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    handledByTouch = true
                    target.drawableHotspotChanged(event.x, event.y)
                    target.isPressed = true
                    performKeyHaptic(target)
                    onPress()
                    true
                }
                MotionEvent.ACTION_UP -> {
                    target.isPressed = false
                    target.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handledByTouch = false
                    target.isPressed = false
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachRepeatableBackspace(button: ImageButton) {
        var handledByTouch = false
        button.setOnClickListener { view ->
            if (handledByTouch) {
                handledByTouch = false
                return@setOnClickListener
            }
            performKeyHaptic(view)
            deleteSingleCharacter()
        }

        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    handledByTouch = true
                    view.drawableHotspotChanged(event.x, event.y)
                    view.isPressed = true
                    performKeyHaptic(view)
                    deleteSingleCharacter()
                    startBackspaceRepeat(view)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.isPressed = false
                    stopBackspaceRepeat()
                    view.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handledByTouch = false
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

        val palette = ImeThemePalette.forMode(preferences.themeMode)
        val themeChanged = applyThemeIfNeeded(palette)
        syncHapticFeedbackEnabled(preferences.hapticFeedbackEnabled)
        syncNavigationBarAppearance(palette)
        applyActionButtonsIfNeeded(palette, force = themeChanged)
        renderCurrentPage()
        renderActiveModeVisibility()
        updateQwertyKeyCaseAndShift(forceShift = themeChanged)
    }

    private fun performKeyHaptic(
        view: View,
        feedbackConstant: Int = HapticFeedbackConstants.KEYBOARD_TAP,
    ) {
        if (preferences.hapticFeedbackEnabled) {
            view.performHapticFeedback(feedbackConstant)
        }
    }

    private fun syncHapticFeedbackEnabled(enabled: Boolean) {
        val viewBinding = binding ?: return
        // Disable framework-managed long-press haptics when user turns key vibration off.
        viewBinding.keyboardRoot.isHapticFeedbackEnabled = enabled
        for (interactiveView in allInteractiveKeyViews(viewBinding)) {
            interactiveView.isHapticFeedbackEnabled = enabled
        }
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

    private fun applyThemeIfNeeded(palette: ImeThemePalette): Boolean {
        val viewBinding = binding ?: return false
        if (appliedThemeMode == preferences.themeMode && cachedDrawables != null) {
            return false
        }

        appliedThemeMode = preferences.themeMode
        cachedDrawables = CachedThemeDrawables(
            shiftLowerBg = palette.buildInsetKeyBackground(
                context = this,
                fillColor = palette.utilityNeutralFill,
                borderColor = palette.utilityNeutralBorder,
                rippleColor = palette.keyRipple,
                cornerRadiusDp = 8f,
                strokeWidthDp = 1.5f,
            ),
            shiftOnceBg = palette.buildInsetKeyBackground(
                context = this,
                fillColor = palette.shiftOnceFill,
                borderColor = palette.shiftOnceBorder,
                rippleColor = palette.keyRipple,
                cornerRadiusDp = 8f,
                strokeWidthDp = 2f,
            ),
            shiftCapsBg = palette.buildInsetKeyBackground(
                context = this,
                fillColor = palette.sendFill,
                borderColor = palette.sendBorder,
                rippleColor = palette.sendRipple,
                cornerRadiusDp = 8f,
                strokeWidthDp = 1.5f,
            ),
            quickChatActionAccentBg = palette.buildKeyBackground(
                context = this,
                fillColor = palette.sendFill,
                borderColor = palette.sendBorder,
                rippleColor = palette.sendRipple,
                cornerRadiusDp = 8f,
                strokeWidthDp = 1.5f,
            ),
            quickChatActionDisabledBg = palette.buildKeyBackground(
                context = this,
                fillColor = palette.disabledFill,
                borderColor = palette.disabledBorder,
                rippleColor = palette.keyRipple,
                cornerRadiusDp = 8f,
                strokeWidthDp = 1f,
            ),
            qwertyActionAccentBg = palette.buildInsetKeyBackground(
                context = this,
                fillColor = palette.sendFill,
                borderColor = palette.sendBorder,
                rippleColor = palette.sendRipple,
                cornerRadiusDp = 8f,
                strokeWidthDp = 1.5f,
            ),
            qwertyActionNeutralBg = palette.buildInsetKeyBackground(
                context = this,
                fillColor = palette.utilityNeutralFill,
                borderColor = palette.utilityNeutralBorder,
                rippleColor = palette.keyRipple,
                cornerRadiusDp = 8f,
                strokeWidthDp = 1.5f,
            ),
            symbolsActionAccentBg = palette.buildInsetKeyBackground(
                context = this,
                fillColor = palette.sendFill,
                borderColor = palette.sendBorder,
                rippleColor = palette.sendRipple,
                cornerRadiusDp = 8f,
                strokeWidthDp = 1.5f,
            ),
            symbolsActionNeutralBg = palette.buildInsetKeyBackground(
                context = this,
                fillColor = palette.utilityNeutralFill,
                borderColor = palette.utilityNeutralBorder,
                rippleColor = palette.keyRipple,
                cornerRadiusDp = 8f,
                strokeWidthDp = 1.5f,
            ),
        )

        viewBinding.keyboardRoot.setBackgroundColor(palette.rootBackground)
        viewBinding.utilityDivider.setBackgroundColor(palette.dividerColor)
        viewBinding.qwertyDivider.setBackgroundColor(palette.dividerColor)
        viewBinding.symbolsDivider.setBackgroundColor(palette.dividerColor)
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

        styleQuickChatNeutralButton(viewBinding.btnSwitchAbc, palette)
        styleQuickChatDeleteButton(viewBinding.btnDelete, palette)

        for ((button, baseLetter) in qwertyLetterButtons(viewBinding)) {
            val insetLeftDp = if (baseLetter == "a") EDGE_KEY_OUTER_INSET_DP else KEY_INSET_H_DP
            val insetRightDp = if (baseLetter == "l") EDGE_KEY_OUTER_INSET_DP else KEY_INSET_H_DP
            styleInsetCharacterKey(
                button = button,
                palette = palette,
                insetLeftDp = insetLeftDp,
                insetRightDp = insetRightDp,
            )
        }

        styleInsetIconKey(
            button = viewBinding.btnQwertyBackspace,
            palette = palette,
            fillColor = palette.deleteFill,
            borderColor = palette.deleteBorder,
            iconTint = palette.deleteText,
        )
        styleInsetQuickReturnButton(viewBinding.btnQwertyToQuick, palette)
        styleInsetUtilityButton(viewBinding.btnQwertyToSymbols, palette)
        styleInsetCharacterKey(
            button = viewBinding.btnQwertySpace,
            palette = palette,
            cornerRadiusDp = 8f,
            extraHorizontalPadDp = 2f,
        )
        styleInsetUtilityButton(viewBinding.btnQwertySwitchIme, palette)

        for ((button, symbol) in symbolButtons(viewBinding)) {
            val extraPad = if (symbol.length > 1) 2f else 0f
            styleInsetCharacterKey(
                button = button,
                palette = palette,
                extraHorizontalPadDp = extraPad,
            )
        }
        styleInsetIconKey(
            button = viewBinding.btnSymbolsBackspace,
            palette = palette,
            fillColor = palette.deleteFill,
            borderColor = palette.deleteBorder,
            iconTint = palette.deleteText,
        )
        styleInsetQuickReturnButton(viewBinding.btnSymbolsToQuick, palette)
        styleInsetUtilityButton(viewBinding.btnSymbolsToQwerty, palette)
        styleInsetCharacterKey(
            button = viewBinding.btnSymbolsSpace,
            palette = palette,
            cornerRadiusDp = 8f,
            extraHorizontalPadDp = 2f,
        )
        styleInsetUtilityButton(viewBinding.btnSymbolsSwitchIme, palette)

        val shiftInsetH = palette.dpToPxInt(this, KEY_INSET_H_DP)
        val shiftInsetV = palette.dpToPxInt(this, KEY_INSET_V_DP)
        viewBinding.btnShift.setPadding(shiftInsetH, shiftInsetV, shiftInsetH, shiftInsetV)

        return true
    }

    private fun applyActionButtonsIfNeeded(palette: ImeThemePalette, force: Boolean) {
        val viewBinding = binding ?: return
        val cached = cachedDrawables ?: return
        if (!force && appliedActionType == currentActionType) return

        appliedActionType = currentActionType

        val quickSpec = ImeActionResolver.quickChatButtonSpec(currentActionType)
        viewBinding.btnSend.text = quickSpec.label
        viewBinding.btnSend.isEnabled = quickSpec.enabled
        viewBinding.btnSend.background = if (quickSpec.useAccentStyle) {
            cached.quickChatActionAccentBg
        } else {
            cached.quickChatActionDisabledBg
        }
        viewBinding.btnSend.setTextColor(
            if (quickSpec.useAccentStyle) palette.sendText else palette.disabledText,
        )
        viewBinding.btnSend.contentDescription = if (quickSpec.enabled) {
            quickSpec.label
        } else {
            getString(R.string.ime_cd_send_via_app)
        }

        val typingSpec = ImeActionResolver.typingButtonSpec(currentActionType)
        val padH = palette.dpToPxInt(this, KEY_INSET_H_DP + 2f)
        val padV = palette.dpToPxInt(this, KEY_INSET_V_DP)

        viewBinding.btnQwertySend.text = typingSpec.label
        viewBinding.btnQwertySend.isEnabled = typingSpec.enabled
        viewBinding.btnQwertySend.background = if (typingSpec.useAccentStyle) {
            cached.qwertyActionAccentBg
        } else {
            cached.qwertyActionNeutralBg
        }
        viewBinding.btnQwertySend.setPadding(padH, padV, padH, padV)
        viewBinding.btnQwertySend.setTextColor(
            if (typingSpec.useAccentStyle) palette.sendText else palette.utilityNeutralText,
        )
        viewBinding.btnQwertySend.contentDescription = if (typingSpec.useAccentStyle) {
            typingSpec.label
        } else {
            getString(R.string.ime_cd_enter)
        }

        viewBinding.btnSymbolsSend.text = typingSpec.label
        viewBinding.btnSymbolsSend.isEnabled = typingSpec.enabled
        viewBinding.btnSymbolsSend.background = if (typingSpec.useAccentStyle) {
            cached.symbolsActionAccentBg
        } else {
            cached.symbolsActionNeutralBg
        }
        viewBinding.btnSymbolsSend.setPadding(padH, padV, padH, padV)
        viewBinding.btnSymbolsSend.setTextColor(
            if (typingSpec.useAccentStyle) palette.sendText else palette.utilityNeutralText,
        )
        viewBinding.btnSymbolsSend.contentDescription = if (typingSpec.useAccentStyle) {
            typingSpec.label
        } else {
            getString(R.string.ime_cd_enter)
        }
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

    private fun styleInsetCharacterKey(
        button: Button,
        palette: ImeThemePalette,
        cornerRadiusDp: Float = 7f,
        insetLeftDp: Float = KEY_INSET_H_DP,
        insetRightDp: Float = KEY_INSET_H_DP,
        extraHorizontalPadDp: Float = 0f,
    ) {
        button.background = palette.buildInsetKeyBackground(
            context = this,
            fillColor = palette.keyFill,
            borderColor = palette.keyBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1.25f,
            insetLeftDp = insetLeftDp,
            insetTopDp = KEY_INSET_V_DP,
            insetRightDp = insetRightDp,
            insetBottomDp = KEY_INSET_V_DP,
        )
        button.setPadding(
            palette.dpToPxInt(this, insetLeftDp + extraHorizontalPadDp),
            palette.dpToPxInt(this, KEY_INSET_V_DP),
            palette.dpToPxInt(this, insetRightDp + extraHorizontalPadDp),
            palette.dpToPxInt(this, KEY_INSET_V_DP),
        )
        button.setTextColor(palette.keyText)
    }

    private fun styleInsetUtilityButton(button: Button, palette: ImeThemePalette) {
        button.background = palette.buildInsetKeyBackground(
            context = this,
            fillColor = palette.utilityNeutralFill,
            borderColor = palette.utilityNeutralBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 1.5f,
            insetLeftDp = KEY_INSET_H_DP,
            insetTopDp = KEY_INSET_V_DP,
            insetRightDp = KEY_INSET_H_DP,
            insetBottomDp = KEY_INSET_V_DP,
        )
        val padH = palette.dpToPxInt(this, KEY_INSET_H_DP + 2f)
        val padV = palette.dpToPxInt(this, KEY_INSET_V_DP)
        button.setPadding(padH, padV, padH, padV)
        button.setTextColor(palette.utilityNeutralText)
    }

    private fun styleInsetQuickReturnButton(button: Button, palette: ImeThemePalette) {
        button.background = palette.buildInsetKeyBackground(
            context = this,
            fillColor = palette.utilityNeutralFill,
            borderColor = palette.quickSwitchBorder,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 2f,
            insetLeftDp = KEY_INSET_H_DP,
            insetTopDp = KEY_INSET_V_DP,
            insetRightDp = KEY_INSET_H_DP,
            insetBottomDp = KEY_INSET_V_DP,
        )
        val padH = palette.dpToPxInt(this, KEY_INSET_H_DP + 2f)
        val padV = palette.dpToPxInt(this, KEY_INSET_V_DP)
        button.setPadding(padH, padV, padH, padV)
        button.setTextColor(palette.utilityNeutralText)
    }

    private fun styleInsetIconKey(
        button: ImageButton,
        palette: ImeThemePalette,
        fillColor: Int,
        borderColor: Int,
        iconTint: Int,
    ) {
        button.background = palette.buildInsetKeyBackground(
            context = this,
            fillColor = fillColor,
            borderColor = borderColor,
            rippleColor = palette.keyRipple,
            cornerRadiusDp = 8f,
            strokeWidthDp = 1.5f,
            insetLeftDp = KEY_INSET_H_DP,
            insetTopDp = KEY_INSET_V_DP,
            insetRightDp = KEY_INSET_H_DP,
            insetBottomDp = KEY_INSET_V_DP,
        )
        val padH = palette.dpToPxInt(this, KEY_INSET_H_DP)
        val padV = palette.dpToPxInt(this, KEY_INSET_V_DP)
        button.setPadding(padH, padV, padH, padV)
        button.imageTintList = ColorStateList.valueOf(iconTint)
    }

    private fun styleQuickChatNeutralButton(button: Button, palette: ImeThemePalette) {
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

    private fun styleQuickChatDeleteButton(button: Button, palette: ImeThemePalette) {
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

    private fun updateQwertyKeyCaseAndShift(forceShift: Boolean = false) {
        val viewBinding = binding ?: return
        val cached = cachedDrawables ?: return
        val palette = ImeThemePalette.forMode(preferences.themeMode)

        val isUppercase = modeController.isUppercaseActive()
        if (appliedUppercase != isUppercase) {
            appliedUppercase = isUppercase
            for ((button, baseLetter) in qwertyLetterButtons(viewBinding)) {
                val rendered = if (isUppercase) baseLetter.uppercase() else baseLetter
                button.text = rendered
                button.contentDescription = rendered
            }
        }

        val currentShift = modeController.shiftState
        if (!forceShift && appliedShiftState == currentShift) return
        appliedShiftState = currentShift

        val shiftButton = viewBinding.btnShift
        val padH = palette.dpToPxInt(this, KEY_INSET_H_DP)
        val padV = palette.dpToPxInt(this, KEY_INSET_V_DP)
        when (currentShift) {
            ShiftState.LOWERCASE -> {
                shiftButton.setImageResource(R.drawable.ic_key_shift_normal)
                shiftButton.imageTintList = ColorStateList.valueOf(palette.utilityNeutralText)
                shiftButton.background = cached.shiftLowerBg
                shiftButton.setPadding(padH, padV, padH, padV)
                shiftButton.contentDescription = getString(R.string.ime_cd_shift_lower)
            }
            ShiftState.SHIFT_ONCE -> {
                shiftButton.setImageResource(R.drawable.ic_key_shift_once)
                shiftButton.imageTintList = ColorStateList.valueOf(palette.shiftOnceText)
                shiftButton.background = cached.shiftOnceBg
                shiftButton.setPadding(padH, padV, padH, padV)
                shiftButton.contentDescription = getString(R.string.ime_cd_shift_once)
            }
            ShiftState.CAPS_LOCK -> {
                shiftButton.setImageResource(R.drawable.ic_key_shift_caps)
                shiftButton.imageTintList = ColorStateList.valueOf(palette.sendText)
                shiftButton.background = cached.shiftCapsBg
                shiftButton.setPadding(padH, padV, padH, padV)
                shiftButton.contentDescription = getString(R.string.ime_cd_shift_caps)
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
        performKeyHaptic(view)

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

    private fun triggerQuickChatAction() {
        val ic = currentInputConnection ?: return
        when (val execution = ImeActionResolver.resolveQuickChatExecution(currentActionType)) {
            is ActionExecution.PerformEditorAction -> {
                ic.performEditorAction(execution.actionId)
                deleteHandler.clearHistory()
            }
            ActionExecution.SendEnterKeyEvent,
            ActionExecution.NoOp,
            -> Unit
        }
    }

    private fun triggerTypingAction() {
        val ic = currentInputConnection ?: return
        when (val execution = ImeActionResolver.resolveTypingExecution(currentActionType)) {
            is ActionExecution.PerformEditorAction -> {
                ic.performEditorAction(execution.actionId)
                deleteHandler.clearHistory()
            }
            ActionExecution.SendEnterKeyEvent -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
            ActionExecution.NoOp -> Unit
        }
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

    private fun allInteractiveKeyViews(viewBinding: KeyboardQuickChatBinding): List<View> = buildList {
        add(viewBinding.btnPrevPage)
        add(viewBinding.btnNextPage)
        addAll(templateButtons(viewBinding))
        add(viewBinding.btnSwitchAbc)
        add(viewBinding.btnDelete)
        add(viewBinding.btnSend)
        qwertyLetterButtons(viewBinding).forEach { add(it.first) }
        add(viewBinding.btnShift)
        add(viewBinding.btnQwertyBackspace)
        add(viewBinding.btnQwertyToQuick)
        add(viewBinding.btnQwertyToSymbols)
        add(viewBinding.btnQwertySpace)
        add(viewBinding.btnQwertySwitchIme)
        add(viewBinding.btnQwertySend)
        symbolButtons(viewBinding).forEach { add(it.first) }
        add(viewBinding.btnSymbolsBackspace)
        add(viewBinding.btnSymbolsToQuick)
        add(viewBinding.btnSymbolsToQwerty)
        add(viewBinding.btnSymbolsSpace)
        add(viewBinding.btnSymbolsSwitchIme)
        add(viewBinding.btnSymbolsSend)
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
        private const val KEY_INSET_H_DP = 2f
        private const val KEY_INSET_V_DP = 3f
        private const val EDGE_KEY_OUTER_INSET_DP = 16f
    }
}
