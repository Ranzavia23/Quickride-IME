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

enum class ImeActionType {
    ACTION_SEND,
    ACTION_GO,
    ACTION_SEARCH,
    ACTION_NEXT,
    ENTER_ONLY,
}

data class ActionButtonSpec(
    val label: String,
    val enabled: Boolean,
    val useAccentStyle: Boolean,
)

sealed class ActionExecution {
    data class PerformEditorAction(val actionId: Int) : ActionExecution()
    data object SendEnterKeyEvent : ActionExecution()
    data object NoOp : ActionExecution()
}

object ImeActionResolver {

    fun resolveActionType(imeOptions: Int): ImeActionType {
        val action = imeOptions and EditorInfo.IME_MASK_ACTION
        val isNoEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (isNoEnterAction) return ImeActionType.ENTER_ONLY

        return when (action) {
            EditorInfo.IME_ACTION_SEND -> ImeActionType.ACTION_SEND
            EditorInfo.IME_ACTION_GO -> ImeActionType.ACTION_GO
            EditorInfo.IME_ACTION_SEARCH -> ImeActionType.ACTION_SEARCH
            EditorInfo.IME_ACTION_NEXT -> ImeActionType.ACTION_NEXT
            else -> ImeActionType.ENTER_ONLY
        }
    }

    fun shouldTriggerImeSend(imeOptions: Int): Boolean =
        resolveActionType(imeOptions) == ImeActionType.ACTION_SEND

    fun quickChatButtonSpec(actionType: ImeActionType): ActionButtonSpec = when (actionType) {
        ImeActionType.ACTION_SEND -> ActionButtonSpec(
            label = "Kirim",
            enabled = true,
            useAccentStyle = true,
        )
        ImeActionType.ACTION_GO -> ActionButtonSpec(
            label = "Buka",
            enabled = true,
            useAccentStyle = true,
        )
        ImeActionType.ACTION_SEARCH -> ActionButtonSpec(
            label = "Cari",
            enabled = true,
            useAccentStyle = true,
        )
        ImeActionType.ACTION_NEXT -> ActionButtonSpec(
            label = "Lanjut",
            enabled = true,
            useAccentStyle = true,
        )
        ImeActionType.ENTER_ONLY -> ActionButtonSpec(
            label = "Via App",
            enabled = false,
            useAccentStyle = false,
        )
    }

    fun typingButtonSpec(actionType: ImeActionType): ActionButtonSpec = when (actionType) {
        ImeActionType.ACTION_SEND -> ActionButtonSpec(
            label = "Kirim",
            enabled = true,
            useAccentStyle = true,
        )
        ImeActionType.ACTION_GO -> ActionButtonSpec(
            label = "Buka",
            enabled = true,
            useAccentStyle = true,
        )
        ImeActionType.ACTION_SEARCH -> ActionButtonSpec(
            label = "Cari",
            enabled = true,
            useAccentStyle = true,
        )
        ImeActionType.ACTION_NEXT -> ActionButtonSpec(
            label = "Lanjut",
            enabled = true,
            useAccentStyle = true,
        )
        ImeActionType.ENTER_ONLY -> ActionButtonSpec(
            label = "Enter",
            enabled = true,
            useAccentStyle = false,
        )
    }

    fun resolveQuickChatExecution(actionType: ImeActionType): ActionExecution = when (actionType) {
        ImeActionType.ACTION_SEND -> ActionExecution.PerformEditorAction(EditorInfo.IME_ACTION_SEND)
        ImeActionType.ACTION_GO -> ActionExecution.PerformEditorAction(EditorInfo.IME_ACTION_GO)
        ImeActionType.ACTION_SEARCH -> ActionExecution.PerformEditorAction(EditorInfo.IME_ACTION_SEARCH)
        ImeActionType.ACTION_NEXT -> ActionExecution.PerformEditorAction(EditorInfo.IME_ACTION_NEXT)
        ImeActionType.ENTER_ONLY -> ActionExecution.NoOp
    }

    fun resolveTypingExecution(actionType: ImeActionType): ActionExecution = when (actionType) {
        ImeActionType.ACTION_SEND -> ActionExecution.PerformEditorAction(EditorInfo.IME_ACTION_SEND)
        ImeActionType.ACTION_GO -> ActionExecution.PerformEditorAction(EditorInfo.IME_ACTION_GO)
        ImeActionType.ACTION_SEARCH -> ActionExecution.PerformEditorAction(EditorInfo.IME_ACTION_SEARCH)
        ImeActionType.ACTION_NEXT -> ActionExecution.PerformEditorAction(EditorInfo.IME_ACTION_NEXT)
        ImeActionType.ENTER_ONLY -> ActionExecution.SendEnterKeyEvent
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
