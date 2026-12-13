package cofrinho.cli

import cofrinho.cli.tui.CostSubject
import cofrinho.cli.tui.DraftField
import cofrinho.cli.tui.RecurringDraft
import cofrinho.cli.tui.RecurringFormMode
import cofrinho.cli.tui.TerminalKey
import cofrinho.cli.tui.TerminalKeyKind
import cofrinho.cli.tui.appendDecimal
import cofrinho.cli.tui.focusStep
import kotlin.test.Test
import kotlin.test.assertEquals

class RecurringDraftTest {
    @Test
    fun typingReplacesPrefilledAmountsInChangeAndOverrideForms() {
        for (mode in listOf(RecurringFormMode.CHANGE, RecurringFormMode.OVERRIDE)) {
            val draft = RecurringDraft(mode, "rent", "2026-11", "100.00")
            "25.50".forEach { draft.append(it, 2) }
            assertEquals("25.50", draft.amount)
        }
    }

    @Test
    fun invalidCharactersKeepPrefilledAmountAndZeroCanReplaceIt() {
        val draft = RecurringDraft(RecurringFormMode.OVERRIDE, "rent", "2026-11", "100.00")
        "bad-".forEach { draft.append(it, 2) }
        assertEquals("100.00", draft.amount)
        draft.append('0', 2)
        assertEquals("0", draft.amount)
    }

    @Test
    fun backspaceEditsExistingAmountInsteadOfReplacingIt() {
        val draft = RecurringDraft(RecurringFormMode.OVERRIDE, "rent", "2026-11", "100.00")
        draft.backspace()
        draft.append('5', 2)
        assertEquals("100.05", draft.amount)
    }

    @Test
    fun editingMonthDoesNotPreventReplacingAmount() {
        val draft = RecurringDraft(RecurringFormMode.OVERRIDE, "rent", "2026-11", "100.00")
        draft.focus = 1
        draft.backspace()
        draft.append('2', 2)
        draft.focus = 0
        draft.append('5', 2)
        assertEquals("2026-12", draft.fromMonth)
        assertEquals("5", draft.amount)
    }

    @Test
    fun jkMoveFocusExceptWhileEditingText() {
        val down = TerminalKey(TerminalKeyKind.CHARACTER, 'j')
        val up = TerminalKey(TerminalKeyKind.CHARACTER, 'k')
        assertEquals(1, down.focusStep(false))
        assertEquals(-1, up.focusStep(false))
        assertEquals(0, down.focusStep(true))
        assertEquals(0, up.focusStep(true))
        assertEquals(1, TerminalKey(TerminalKeyKind.TAB).focusStep(true))
        assertEquals(-1, TerminalKey(TerminalKeyKind.UP).focusStep(true))
        assertEquals(0, TerminalKey(TerminalKeyKind.ENTER).focusStep(false))
    }
}

class CostDraftFieldsTest {
    @Test
    fun fieldsDependOnSubjectAndMode() {
        val add = RecurringDraft(RecurringFormMode.ADD, null, "2026-11")
        assertEquals(listOf(DraftField.NAME, DraftField.AMOUNT, DraftField.DAY, DraftField.MONTH, DraftField.PAYMENT), add.fields)
        assertEquals(7, add.focusCount)
        assertEquals(listOf(DraftField.NAME), RecurringDraft(RecurringFormMode.EDIT, "s", "2026-11", subject = CostSubject.INCOME).fields)
        assertEquals(listOf(DraftField.RATE, DraftField.MONTH), RecurringDraft(RecurringFormMode.ADD, null, "2026-11", subject = CostSubject.INVESTING).fields)
    }

    @Test
    fun dayAcceptsTwoDigitsAndPrefilledDayIsReplaced() {
        val draft = RecurringDraft(RecurringFormMode.EDIT, "rent", "2026-11", initialValues = mapOf(DraftField.NAME to "Rent", DraftField.DAY to "5"))
        draft.focus = 1
        "x72".forEach { draft.append(it, 2) }
        assertEquals("72", draft.day)
        draft.append('9', 2)
        assertEquals("72", draft.day)
        draft.backspace()
        draft.backspace()
        assertEquals("", draft.day)
    }

    @Test
    fun rateAllowsTwoDecimalsAndReplacesPrefill() {
        val draft = RecurringDraft(RecurringFormMode.ADD, null, "2026-11", subject = CostSubject.INVESTING, initialValues = mapOf(DraftField.RATE to "10.00"))
        "21.567".forEach { draft.append(it, 2) }
        assertEquals("21.56", draft.rate)
    }

    @Test
    fun appendDecimalHonorsScale() {
        assertEquals("1.5", appendDecimal("1.", '5', 2))
        assertEquals("1.55", appendDecimal("1.55", '9', 2))
        assertEquals("", appendDecimal("", '.', 2))
        assertEquals("12", appendDecimal("1", '2', 0))
        assertEquals("12", appendDecimal("12", '.', 0))
    }
}
