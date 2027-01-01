package com.quickride.ime.ime

import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeLogicTest {

    private class FakeQuickDeleteConnection(
        initialText: String = "",
        cursorPos: Int = initialText.length,
        var selectionEndPos: Int = cursorPos,
        var allowExtractedText: Boolean = true,
        var allowDeleteSurrounding: Boolean = true,
        var allowSelectAll: Boolean = true,
    ) : QuickDeleteConnection {

        private val buffer = StringBuilder(initialText)
        var cursor: Int = cursorPos
        var deleteKeyEventsSent: Int = 0
        var selectAllCalls: Int = 0

        val currentText: String
            get() = buffer.toString()

        fun insertTextAtCursor(text: String) {
            buffer.insert(cursor, text)
            cursor += text.length
            selectionEndPos = cursor
        }

        override fun getTextBeforeCursor(length: Int): String {
            val start = (cursor - length).coerceAtLeast(0)
            return buffer.substring(start, cursor)
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            if (!allowDeleteSurrounding) return false
            val start = (cursor - beforeLength).coerceAtLeast(0)
            val end = (cursor + afterLength).coerceAtMost(buffer.length)
            buffer.delete(start, end)
            cursor = start
            selectionEndPos = start
            return true
        }

        override fun getExtractedTextSnapshot(): ExtractedTextSnapshot? {
            if (!allowExtractedText) return null
            return ExtractedTextSnapshot(
                length = buffer.length,
                selectionStart = cursor,
                selectionEnd = selectionEndPos,
            )
        }

        override fun selectAll(): Boolean {
            selectAllCalls += 1
            if (!allowSelectAll) return false
            cursor = 0
            selectionEndPos = buffer.length
            return true
        }

        override fun commitEmptyText(): Boolean {
            val start = minOf(cursor, selectionEndPos).coerceIn(0, buffer.length)
            val end = maxOf(cursor, selectionEndPos).coerceIn(0, buffer.length)
            buffer.delete(start, end)
            cursor = start
            selectionEndPos = start
            return true
        }

        override fun sendDeleteKeyEvent() {
            deleteKeyEventsSent += 1
            if (cursor > 0) {
                buffer.deleteCharAt(cursor - 1)
                cursor -= 1
                selectionEndPos = cursor
            }
        }
    }

    @Test
    fun shouldTriggerImeSend_onlyTrueForSendActionWithoutNoEnterFlag() {
        assertTrue(ImeActionResolver.shouldTriggerImeSend(EditorInfo.IME_ACTION_SEND))
        assertTrue(
            ImeActionResolver.shouldTriggerImeSend(
                EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI,
            ),
        )

        assertFalse(ImeActionResolver.shouldTriggerImeSend(EditorInfo.IME_ACTION_NONE))
        assertFalse(ImeActionResolver.shouldTriggerImeSend(EditorInfo.IME_ACTION_DONE))
        assertFalse(ImeActionResolver.shouldTriggerImeSend(EditorInfo.IME_ACTION_GO))
        assertFalse(ImeActionResolver.shouldTriggerImeSend(EditorInfo.IME_ACTION_SEARCH))
        assertFalse(ImeActionResolver.shouldTriggerImeSend(EditorInfo.IME_ACTION_NEXT))
        assertFalse(
            ImeActionResolver.shouldTriggerImeSend(
                EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION,
            ),
        )
    }

    @Test
    fun resolveManualSend_usesDirectActionForSendGoSearchAndEnterKeyOtherwise() {
        assertEquals(
            ManualSendAction.PerformEditorAction(EditorInfo.IME_ACTION_SEND),
            ImeActionResolver.resolveManualSend(EditorInfo.IME_ACTION_SEND),
        )
        assertEquals(
            ManualSendAction.PerformEditorAction(EditorInfo.IME_ACTION_GO),
            ImeActionResolver.resolveManualSend(EditorInfo.IME_ACTION_GO),
        )
        assertEquals(
            ManualSendAction.PerformEditorAction(EditorInfo.IME_ACTION_SEARCH),
            ImeActionResolver.resolveManualSend(EditorInfo.IME_ACTION_SEARCH),
        )

        assertEquals(
            ManualSendAction.SendEnterKeyEvent,
            ImeActionResolver.resolveManualSend(EditorInfo.IME_ACTION_DONE),
        )
        assertEquals(
            ManualSendAction.SendEnterKeyEvent,
            ImeActionResolver.resolveManualSend(EditorInfo.IME_ACTION_NONE),
        )
        assertEquals(
            ManualSendAction.SendEnterKeyEvent,
            ImeActionResolver.resolveManualSend(
                EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION,
            ),
        )
    }

    @Test
    fun quickChatDelete_popsStackedTemplatesOneByOne() {
        val handler = QuickChatDeleteHandler()
        val conn = FakeQuickDeleteConnection()

        conn.insertTextAtCursor("Otw kak")
        handler.recordTemplateCommit("Otw kak")
        conn.insertTextAtCursor("Sudah sampai di depan kak")
        handler.recordTemplateCommit("Sudah sampai di depan kak")

        assertEquals(2, handler.historySize())

        val firstDelete = handler.executeDelete(conn)
        assertEquals(QuickDeleteOutcome.DELETED_LAST_TEMPLATE, firstDelete)
        assertEquals("Otw kak", conn.currentText)
        assertEquals(1, handler.historySize())

        val secondDelete = handler.executeDelete(conn)
        assertEquals(QuickDeleteOutcome.DELETED_LAST_TEMPLATE, secondDelete)
        assertEquals("", conn.currentText)
        assertEquals(0, handler.historySize())
    }

    @Test
    fun quickChatDelete_clearsFullFieldWhenTextWasEditedManually() {
        val handler = QuickChatDeleteHandler()
        val conn = FakeQuickDeleteConnection("Otw kak gang mawar 12", cursorPos = 7)
        handler.recordTemplateCommit("Sudah sampai di depan kak")

        val outcome = handler.executeDelete(conn)

        assertEquals(QuickDeleteOutcome.CLEARED_VIA_EXTRACTED_TEXT, outcome)
        assertEquals("", conn.currentText)
        assertEquals(0, handler.historySize())
        assertEquals(0, conn.deleteKeyEventsSent)
    }

    @Test
    fun quickChatDelete_clearsFullFieldWithActiveSelection() {
        val handler = QuickChatDeleteHandler()
        val conn = FakeQuickDeleteConnection(
            initialText = "Blok B No 14",
            cursorPos = 5,
            selectionEndPos = 9,
        )

        val outcome = handler.executeDelete(conn)

        assertEquals(QuickDeleteOutcome.CLEARED_VIA_EXTRACTED_TEXT, outcome)
        assertEquals("", conn.currentText)
    }

    @Test
    fun quickChatDelete_returnsAlreadyEmptyWithoutKeycodeDelFallback() {
        val handler = QuickChatDeleteHandler()
        val conn = FakeQuickDeleteConnection("")

        val outcome = handler.executeDelete(conn)

        assertEquals(QuickDeleteOutcome.ALREADY_EMPTY, outcome)
        assertEquals(0, conn.deleteKeyEventsSent)
    }

    @Test
    fun quickChatDelete_fallsBackToSelectAllWhenExtractedTextUnavailable() {
        val handler = QuickChatDeleteHandler()
        val conn = FakeQuickDeleteConnection(
            initialText = "Pesan di Maxim",
            allowExtractedText = false,
            allowSelectAll = true,
        )

        val outcome = handler.executeDelete(conn)

        assertEquals(QuickDeleteOutcome.CLEARED_VIA_SELECT_ALL, outcome)
        assertEquals("", conn.currentText)
        assertEquals(1, conn.selectAllCalls)
        assertEquals(0, conn.deleteKeyEventsSent)
    }

    @Test
    fun quickChatDelete_fallsBackToKeycodeDelOnlyWhenAllFullClearMechanismsFail() {
        val handler = QuickChatDeleteHandler()
        val conn = FakeQuickDeleteConnection(
            initialText = "abc",
            allowExtractedText = false,
            allowDeleteSurrounding = false,
            allowSelectAll = false,
        )

        val outcome = handler.executeDelete(conn)

        assertEquals(QuickDeleteOutcome.FALLBACK_SINGLE_KEY_DEL, outcome)
        assertEquals("ab", conn.currentText)
        assertEquals(1, conn.deleteKeyEventsSent)
    }

    @Test
    fun keyboardModeController_switchesModesAndResetsOnNewInput() {
        val controller = KeyboardModeController(doubleTapWindowMs = 350L)

        assertEquals(KeyboardViewMode.QUICK_CHAT, controller.mode)
        assertEquals(ShiftState.LOWERCASE, controller.shiftState)

        controller.switchMode(KeyboardViewMode.QWERTY)
        assertEquals(KeyboardViewMode.QWERTY, controller.mode)

        controller.onShiftTap(1_000L)
        assertEquals(ShiftState.SHIFT_ONCE, controller.shiftState)

        controller.switchMode(KeyboardViewMode.SYMBOLS)
        assertEquals(KeyboardViewMode.SYMBOLS, controller.mode)

        controller.switchMode(KeyboardViewMode.QUICK_CHAT)
        assertEquals(KeyboardViewMode.QUICK_CHAT, controller.mode)
        assertEquals(ShiftState.LOWERCASE, controller.shiftState)

        controller.switchMode(KeyboardViewMode.QWERTY)
        controller.onShiftTap(2_000L)
        controller.onShiftTap(2_150L)
        assertEquals(ShiftState.CAPS_LOCK, controller.shiftState)

        controller.resetForNewInput()
        assertEquals(KeyboardViewMode.QUICK_CHAT, controller.mode)
        assertEquals(ShiftState.LOWERCASE, controller.shiftState)
    }

    @Test
    fun keyboardModeController_handlesShiftOnceDoubleTapCapsLockAndCancel() {
        val controller = KeyboardModeController(doubleTapWindowMs = 350L)
        controller.switchMode(KeyboardViewMode.QWERTY)

        assertEquals("a", controller.transformLetter("a"))

        // Single tap enables Shift for one character.
        assertEquals(ShiftState.SHIFT_ONCE, controller.onShiftTap(1_000L))
        assertEquals("A", controller.transformLetter("a"))
        controller.onLetterCommitted()
        assertEquals(ShiftState.LOWERCASE, controller.shiftState)
        assertEquals("b", controller.transformLetter("b"))

        // Double tap within window locks Caps Lock across multiple characters.
        assertEquals(ShiftState.SHIFT_ONCE, controller.onShiftTap(2_000L))
        assertEquals(ShiftState.CAPS_LOCK, controller.onShiftTap(2_250L))
        assertEquals("C", controller.transformLetter("c"))
        controller.onLetterCommitted()
        assertEquals(ShiftState.CAPS_LOCK, controller.shiftState)
        assertEquals("D", controller.transformLetter("d"))

        // Next tap turns Caps Lock off.
        assertEquals(ShiftState.LOWERCASE, controller.onShiftTap(3_000L))

        // Slow second tap cancels SHIFT_ONCE instead of locking Caps Lock.
        assertEquals(ShiftState.SHIFT_ONCE, controller.onShiftTap(4_000L))
        assertEquals(ShiftState.LOWERCASE, controller.onShiftTap(4_600L))
    }
}
