package cofrinho.cli.tui

import cofrinho.finance.ResolvedIncome
import cofrinho.finance.ResolvedRecurringExpense
import com.googlecode.lanterna.TerminalSize

/** Keeps lists and feedback in separate rows. Example: frame.field(4, "Amount", "10", true). */
internal class TuiFrame(private val terminal: TerminalPort, val size: TerminalSize) {
    fun line(row: Int, value: String, bold: Boolean = false) {
        if (row !in 0 until size.rows) return
        val width = size.columns.coerceAtLeast(1)
        terminal.write(0, row, value.take(width).padEnd(width, ' '), bold)
    }

    fun field(row: Int, label: String, value: String, focused: Boolean) {
        line(row, "${if (focused) ">" else " "} ${label.padEnd(13)} $value", focused)
    }

    fun button(row: Int, label: String, focused: Boolean) {
        line(row, "${if (focused) ">" else " "} [ $label ]", focused)
    }

    fun notice(message: String?) {
        if (message == null) return
        line(size.rows - 4, "Notice: $message")
    }

    /** Shows a pending confirmation prompt in place of the notice, so the question is never hidden. */
    fun feedback(notice: String?, prompt: String?) {
        if (prompt != null) line(size.rows - 4, prompt, true) else notice(notice)
    }

    fun listCapacity(firstRow: Int): Int = (size.rows - 5 - firstRow).coerceAtLeast(1)

    fun actions(value: String): Unit = line(size.rows - 5, value)

    fun footer(value: String): Unit = line(size.rows - 2, value)

    fun fixedCostRow(row: Int, expense: ResolvedRecurringExpense, amount: String, selected: Boolean) {
        val marker = if (selected) ">" else " "
        val day = (expense.chargeDay?.toString() ?: "-").padStart(2)
        val stop = stopText(expense.isStopped, expense.stoppedFromMonth)
        line(row, "$marker $day ${expense.name.padEnd(20)} ${amount.padStart(12)} ${expense.paymentMethod.name.lowercase().padEnd(6)} $stop", selected)
    }

    fun incomeRow(row: Int, source: ResolvedIncome, amount: String, selected: Boolean) {
        val marker = if (selected) ">" else " "
        line(row, "$marker ${source.name.padEnd(20)} ${amount.padStart(12)} ${stopText(source.isStopped, source.stoppedFromMonth)}", selected)
    }

    private fun stopText(isStopped: Boolean, stoppedFromMonth: String?): String = when {
        stoppedFromMonth == null -> ""
        isStopped -> "stopped $stoppedFromMonth"
        else -> "stops $stoppedFromMonth"
    }

    /** Lays out whatever fields the draft has, then Save and Cancel below them. */
    fun costForm(draft: RecurringDraft) {
        line(2, draft.title)
        draft.fields.forEachIndexed { index, field -> field(4 + index, fieldLabel(field, draft.monthLabel), fieldText(draft, field), draft.focus == index) }
        button(5 + draft.fields.size, "Save", draft.focus == draft.saveFocus)
        button(6 + draft.fields.size, "Cancel", draft.focus == draft.cancelFocus)
        line(8 + draft.fields.size, draft.hint)
        formHelp(draft.editing)
        if (draft.error != null) line(15, "Error: ${draft.error}")
    }

    private fun fieldLabel(field: DraftField, monthLabel: String): String = when (field) {
        DraftField.NAME -> "Name"
        DraftField.AMOUNT -> "Amount"
        DraftField.RATE -> "Rate %"
        DraftField.DAY -> "Day (optional)"
        DraftField.MONTH -> monthLabel
        DraftField.PAYMENT -> "Payment"
    }

    private fun fieldText(draft: RecurringDraft, field: DraftField): String =
        if (field == DraftField.PAYMENT) draft.payment.name.lowercase() else draft.value(field)

    fun expenseForm(draft: ExpenseDraft) {
        line(2, draft.title)
        field(4, "Amount", draft.amount, draft.focus == 0)
        field(5, "Description", draft.description, draft.focus == 1)
        field(6, "Date", draft.date, draft.focus == 2)
        field(7, "Payment", draft.payment.name.lowercase(), draft.focus == 3)
        button(9, "Save", draft.focus == 4)
        button(10, "Cancel", draft.focus == 5)
        line(12, "Default date is today at save; default payment is credit.")
        if (draft.confirmation) line(14, "Discard edited expense? Press y to discard or n to continue.")
        formHelp(draft.editing)
        if (draft.error != null) line(15, "Error: ${draft.error}")
    }

    private fun formHelp(editing: Boolean) {
        val help = if (editing) "EDIT · type text · Enter/Esc finish · Tab/↑↓ focus" else "NAV · jk/↑↓ focus · i/Enter edit · Tab next · Enter save · Esc cancel"
        footer(help)
    }
}
