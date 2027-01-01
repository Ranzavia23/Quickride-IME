package com.quickride.ime.ime

import android.view.inputmethod.EditorInfo

enum class KeyboardViewMode {
    QUICK_CHAT,
    QWERTY,
    SYMBOLS,
}

enum class ShiftState {
    LOWERCASE,
    SHIFT_ONCE,
    CAPS_LOCK,
}

class KeyboardModeController(
    private val doubleTapWindowMs: Long = DEFAULT_DOUBLE_TAP_WINDOW_MS,
) {
    var mode: KeyboardViewMode = KeyboardViewMode.QUICK_CHAT
        private set

    var shiftState: ShiftState = ShiftState.LOWERCASE
        private set

    private var lastShiftTapTimeMs: Long = -1L

    fun resetForNewInput() {
        mode = KeyboardViewMode.QUICK_CHAT
        shiftState = ShiftState.LOWERCASE
        lastShiftTapTimeMs = -1L
    }

    fun switchMode(newMode: KeyboardViewMode) {
        mode = newMode
        if (newMode == KeyboardViewMode.QUICK_CHAT) {
            shiftState = ShiftState.LOWERCASE
            lastShiftTapTimeMs = -1L
        }
    }

    fun onShiftTap(nowMs: Long): ShiftState {
        shiftState = when (shiftState) {
            ShiftState.LOWERCASE -> {
                lastShiftTapTimeMs = nowMs
                ShiftState.SHIFT_ONCE
            }
            ShiftState.SHIFT_ONCE -> {
                val delta = nowMs - lastShiftTapTimeMs
                lastShiftTapTimeMs = -1L
                if (delta in 0..doubleTapWindowMs) {
                    ShiftState.CAPS_LOCK
                } else {
                    ShiftState.LOWERCASE
                }
            }
            ShiftState.CAPS_LOCK -> {
                lastShiftTapTimeMs = -1L
                ShiftState.LOWERCASE
            }
        }
        return shiftState
    }

    fun isUppercaseActive(): Boolean = shiftState != ShiftState.LOWERCASE

    fun transformLetter(letter: String): String =
        if (isUppercaseActive()) letter.uppercase() else letter.lowercase()

    fun onLetterCommitted() {
        if (shiftState == ShiftState.SHIFT_ONCE) {
            shiftState = ShiftState.LOWERCASE
            lastShiftTapTimeMs = -1L
        }
    }

    companion object {
        const val DEFAULT_DOUBLE_TAP_WINDOW_MS = 350L
    }
}

sealed class ManualSendAction {
    data class PerformEditorAction(val actionId: Int) : ManualSendAction()
    data object SendEnterKeyEvent : ManualSendAction()
}

object ImeActionResolver {

    fun shouldTriggerImeSend(imeOptions: Int): Boolean {
        val action = imeOptions and EditorInfo.IME_MASK_ACTION
        val isNoEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        return !isNoEnterAction && action == EditorInfo.IME_ACTION_SEND
    }

    fun resolveManualSend(imeOptions: Int): ManualSendAction {
        val action = imeOptions and EditorInfo.IME_MASK_ACTION
        val isNoEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val supportsDirectAction = !isNoEnterAction && (
            action == EditorInfo.IME_ACTION_SEND ||
                action == EditorInfo.IME_ACTION_GO ||
                action == EditorInfo.IME_ACTION_SEARCH
            )
        return if (supportsDirectAction) {
            ManualSendAction.PerformEditorAction(action)
        } else {
            ManualSendAction.SendEnterKeyEvent
        }
    }
}

data class ExtractedTextSnapshot(
    val length: Int,
    val selectionStart: Int,
    val selectionEnd: Int,
)

interface QuickDeleteConnection {
    fun getTextBeforeCursor(length: Int): String?
    fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean
    fun getExtractedTextSnapshot(): ExtractedTextSnapshot?
    fun selectAll(): Boolean
    fun commitEmptyText(): Boolean
    fun sendDeleteKeyEvent()
}

enum class QuickDeleteOutcome {
    DELETED_LAST_TEMPLATE,
    CLEARED_VIA_EXTRACTED_TEXT,
    CLEARED_VIA_SELECT_ALL,
    ALREADY_EMPTY,
    FALLBACK_SINGLE_KEY_DEL,
}

class QuickChatDeleteHandler {

    private val historyStack = ArrayDeque<String>()

    fun recordTemplateCommit(message: String) {
        if (message.isNotEmpty()) {
            historyStack.addLast(message)
        }
    }

    fun clearHistory() {
        historyStack.clear()
    }

    fun historySize(): Int = historyStack.size

    fun executeDelete(connection: QuickDeleteConnection): QuickDeleteOutcome {
        if (historyStack.isNotEmpty()) {
            val lastMessage = historyStack.removeLast()
            val textBefore = connection.getTextBeforeCursor(lastMessage.length)
            if (textBefore == lastMessage && connection.deleteSurroundingText(lastMessage.length, 0)) {
                return QuickDeleteOutcome.DELETED_LAST_TEMPLATE
            }
            // Input diverged from committed templates; drop stale stack before clearing the field.
            historyStack.clear()
        }

        val snapshot = connection.getExtractedTextSnapshot()
        if (snapshot != null) {
            if (snapshot.length == 0) {
                return QuickDeleteOutcome.ALREADY_EMPTY
            }
            if (snapshot.selectionStart >= 0 && snapshot.selectionEnd >= 0) {
                val start = minOf(snapshot.selectionStart, snapshot.selectionEnd)
                    .coerceIn(0, snapshot.length)
                val end = maxOf(snapshot.selectionStart, snapshot.selectionEnd)
                    .coerceIn(0, snapshot.length)

                if (end > start) {
                    connection.commitEmptyText()
                }
                val beforeCursor = start
                val afterCursor = snapshot.length - end
                if (beforeCursor == 0 && afterCursor == 0) {
                    return QuickDeleteOutcome.CLEARED_VIA_EXTRACTED_TEXT
                }
                if (connection.deleteSurroundingText(beforeCursor, afterCursor)) {
                    return QuickDeleteOutcome.CLEARED_VIA_EXTRACTED_TEXT
                }
            }
        }

        if (connection.selectAll() && connection.commitEmptyText()) {
            return QuickDeleteOutcome.CLEARED_VIA_SELECT_ALL
        }

        connection.sendDeleteKeyEvent()
        return QuickDeleteOutcome.FALLBACK_SINGLE_KEY_DEL
    }
}
